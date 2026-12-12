package com.example.data

import android.graphics.PixelFormat
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import dadb.AdbShellPacket
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class TvLiveMirrorController(
  private val adbClient: AdbClientManager,
  private val scope: CoroutineScope,
  private val onVideoSizeChanged: (width: Int, height: Int) -> Unit,
  private val onFirstFrameRendered: () -> Unit,
  private val onFallbackToFrameMode: (reason: String) -> Unit,
) {

  private val running = AtomicBoolean(false)
  private val codecLock = Any()

  private var streamJob: Job? = null
  private var outputDrainerJob: Job? = null
  private var activeStream: RawCommandStream? = null

  @Volatile private var mediaCodec: MediaCodec? = null
  @Volatile private var isCodecConfigured = false
  private var activeSurface: Surface? = null

  private var drainReader: ImageReader? = null
  private var drainThread: HandlerThread? = null

  private var spsUnit: ByteArray? = null
  private var ppsUnit: ByteArray? = null
  private val pendingVclUnits = ArrayDeque<ByteArray>()
  private var streamWidth = 1024
  private var streamHeight = 576
  @Volatile private var firstFrameNotified = false

  fun attachSurface(surface: Surface) {
    val needsFlush =
      synchronized(codecLock) {
        activeSurface = surface
        val codec = mediaCodec
        if (codec != null && isCodecConfigured) {
          runCatching { codec.setOutputSurface(surface) }
          false
        } else if (spsUnit != null && ppsUnit != null && running.get()) {
          configureAndStartCodecLocked(surface)
          pendingVclUnits.isNotEmpty()
        } else {
          false
        }
      }
    if (needsFlush) {
      scope.launch(Dispatchers.IO) { flushPendingUnitsOutsideLock() }
    }
  }

  fun detachSurface(surface: Surface) {
    synchronized(codecLock) {
      if (activeSurface !== surface) return
      activeSurface = null
      val codec = mediaCodec
      if (codec != null && isCodecConfigured) {
        runCatching { codec.setOutputSurface(getOrCreateDrainSurfaceLocked()) }
      }
    }
  }

  fun start(tvWidth: Int, tvHeight: Int) {
    val previousJob = streamJob
    val hadPrevious = running.getAndSet(false) || previousJob != null
    runCatching { activeStream?.close() }
    activeStream = null
    releaseCodecAndDrain()

    running.set(true)
    firstFrameNotified = false

    val (targetW, targetH) = computeStreamSize(tvWidth, tvHeight)
    val nativeW = if (tvWidth > 0) tvWidth else 1920
    val nativeH = if (tvHeight > 0) tvHeight else 1080
    streamWidth = targetW
    streamHeight = targetH

    streamJob =
      scope.launch(Dispatchers.IO) {
        // Chờ luồng cũ đóng hẳn trước khi mở luồng mới để tránh pkill giết nhầm phiên mới
        if (hadPrevious) {
          runCatching { previousJob?.cancelAndJoin() }
          adbClient.stopRemoteScreenRecord()
          delay(120)
        }
        if (!isActive || !running.get()) return@launch

        val commands =
          listOf(
            MirrorCommand(
              cmd = "screenrecord --output-format=h264 --bit-rate 1400000 --time-limit 180 --size ${targetW}x${targetH} -",
              initW = targetW,
              initH = targetH,
            ),
            MirrorCommand(
              cmd = "screenrecord --output-format=h264 --bit-rate 1100000 --time-limit 180 --size 768x432 -",
              initW = 768,
              initH = 432,
            ),
            MirrorCommand(
              cmd = "screenrecord --output-format=h264 --bit-rate 1400000 --time-limit 180 -",
              initW = nativeW,
              initH = nativeH,
            ),
          )

        var workingCommand: MirrorCommand? = null
        var commandIndex = 0
        var lastErrorMsg = "TV không hỗ trợ luồng video H.264 trực tiếp"

        while (isActive && running.get()) {
          val candidate = workingCommand ?: commands.getOrNull(commandIndex)
          if (candidate == null) {
            onFallbackToFrameMode(lastErrorMsg)
            break
          }

          streamWidth = candidate.initW
          streamHeight = candidate.initH

          val sessionResult = runSingleH264Session(candidate.cmd)
          if (!running.get() || !isActive) break

          when (sessionResult) {
            SessionOutcome.RENEW_NEEDED -> {
              workingCommand = candidate
              delay(60)
            }
            is SessionOutcome.Failed -> {
              lastErrorMsg = sessionResult.reason
              if (workingCommand != null) {
                workingCommand = null
                commandIndex = commands.indexOf(candidate).coerceAtLeast(0)
                delay(150)
              } else {
                commandIndex++
              }
            }
          }
        }
      }
  }

  fun stop() {
    val wasRunning = running.getAndSet(false)
    val job = streamJob
    streamJob = null
    runCatching { activeStream?.close() }
    activeStream = null

    releaseCodecAndDrain()

    if (wasRunning || job != null) {
      scope.launch(Dispatchers.IO) {
        runCatching { job?.cancelAndJoin() }
        adbClient.stopRemoteScreenRecord()
      }
    }
  }

  private data class MirrorCommand(
    val cmd: String,
    val initW: Int,
    val initH: Int,
  )

  private sealed interface SessionOutcome {
    data object RENEW_NEEDED : SessionOutcome
    data class Failed(val reason: String) : SessionOutcome
  }

  private suspend fun runSingleH264Session(command: String): SessionOutcome {
    val openResult = adbClient.openShellOrExecStream(command)
    val stream =
      openResult.getOrElse { err ->
        return SessionOutcome.Failed(err.message ?: "Không mở được luồng screenrecord")
      }

    activeStream = stream
    val chunkChannel = Channel<ByteArray>(capacity = 32)
    val sessionStartMs = System.currentTimeMillis()
    var receivedHeader = false
    var decodedAnyFrame = false
    var failureReason: String? = null
    val stderrBuffer = StringBuilder()

    val readerJob =
      scope.launch(Dispatchers.IO) {
        try {
          when (stream) {
            is RawCommandStream.ShellV2 -> {
              while (isActive && running.get()) {
                val packet = stream.stream.read()
                when (packet) {
                  is AdbShellPacket.StdOut -> {
                    if (packet.payload.isNotEmpty()) {
                      chunkChannel.send(packet.payload)
                    }
                  }
                  is AdbShellPacket.StdError -> {
                    if (packet.payload.isNotEmpty() && stderrBuffer.length < 300) {
                      stderrBuffer.append(String(packet.payload, Charsets.UTF_8))
                    }
                  }
                  is AdbShellPacket.Exit -> {
                    val code = packet.payload.firstOrNull()?.toInt()?.and(0xFF) ?: 0
                    if (code != 0 && failureReason == null) {
                      val errDetail = stderrBuffer.toString().trim()
                      failureReason =
                        if (errDetail.isNotEmpty()) "screenrecord lỗi ($code): $errDetail"
                        else "screenrecord thoát với mã $code"
                    }
                    break
                  }
                }
              }
            }
            is RawCommandStream.Exec -> {
              val input = stream.stream.source.inputStream()
              val buf = ByteArray(16 * 1024)
              while (isActive && running.get()) {
                val readCount = input.read(buf)
                if (readCount < 0) break
                if (readCount > 0) {
                  chunkChannel.send(buf.copyOf(readCount))
                }
              }
            }
          }
        } catch (_: Throwable) {
          // Stream closed or interrupted
        } finally {
          chunkChannel.close()
        }
      }

    try {
      val extractor = AnnexBExtractor()
      val basePtsUs = System.nanoTime() / 1000L

      while (currentCoroutineContext().isActive && running.get()) {
        val idleFlushMs =
          if (firstFrameNotified) {
            if (extractor.trailingLooksLikeIdr()) 40L else 14L
          } else {
            60L
          }
        val chunk = withTimeoutOrNull(idleFlushMs) { chunkChannel.receiveCatching() }

        if (chunk != null) {
          if (chunk.isClosed) {
            extractor.flushAll { nal ->
              if (handleNalUnit(nal, basePtsUs)) decodedAnyFrame = true
              if (spsUnit != null && ppsUnit != null) receivedHeader = true
            }
            break
          }
          val bytes = chunk.getOrNull()
          if (bytes != null) {
            if (!extractor.append(bytes)) {
              val textMsg = stderrBuffer.toString().trim()
              failureReason = textMsg.ifEmpty { "TV trả về dữ liệu không phải luồng H.264" }
              break
            }
            extractor.drainCompleteUnits { nal ->
              if (handleNalUnit(nal, basePtsUs)) decodedAnyFrame = true
              if (spsUnit != null && ppsUnit != null) receivedHeader = true
            }
          }
        } else {
          // Không có byte mới trong 14ms -> TV đang đứng hình, đẩy nốt NAL cuối để hiển thị ngay
          extractor.flushTrailingUnit { nal ->
            if (handleNalUnit(nal, basePtsUs)) decodedAnyFrame = true
            if (spsUnit != null && ppsUnit != null) receivedHeader = true
          }

          val elapsed = System.currentTimeMillis() - sessionStartMs
          if ((!receivedHeader && elapsed > 2_400L) || (!firstFrameNotified && elapsed > 3_400L)) {
            val errDetail = stderrBuffer.toString().trim()
            failureReason =
              if (errDetail.isNotEmpty()) errDetail
              else "TV không phản hồi khung hình video trực tiếp kịp thời"
            break
          }
        }
      }
    } catch (t: Throwable) {
      failureReason = t.message ?: "Lỗi giải mã video trực tiếp"
    } finally {
      runCatching { stream.close() }
      if (activeStream === stream) activeStream = null
      readerJob.cancel()
    }

    if (!running.get()) return SessionOutcome.Failed("Đã dừng")
    if (failureReason != null) return SessionOutcome.Failed(failureReason!!)
    return if (receivedHeader || decodedAnyFrame || firstFrameNotified) {
      SessionOutcome.RENEW_NEEDED
    } else {
      val errDetail = stderrBuffer.toString().trim()
      SessionOutcome.Failed(errDetail.ifEmpty { "Luồng screenrecord kết thúc mà không có khung hình" })
    }
  }

  private fun handleNalUnit(rawNal: ByteArray, basePtsUs: Long): Boolean {
    val nal = ensureFourByteStartCode(rawNal)
    if (nal.size <= 4) return false
    val nalType = nal[4].toInt() and 0x1F

    val queuedAll = synchronized(codecLock) {
      when (nalType) {
        7 -> {
          val spsChanged = spsUnit == null || !nal.contentEquals(spsUnit)
          spsUnit = nal
          if (spsChanged && isCodecConfigured) {
            resetCodecLocked()
          } else if (ppsUnit != null && !isCodecConfigured) {
            activeSurface?.let { surface ->
              configureAndStartCodecLocked(surface)
              true
            }
          }
          return false
        }
        8 -> {
          val ppsChanged = ppsUnit == null || !nal.contentEquals(ppsUnit)
          ppsUnit = nal
          if (ppsChanged && isCodecConfigured) {
            resetCodecLocked()
          } else if (spsUnit != null && !isCodecConfigured) {
            activeSurface?.let { surface ->
              configureAndStartCodecLocked(surface)
              true
            }
          }
          return false
        }
        else -> {
          if (!isCodecConfigured) {
            val surface = activeSurface
            if (spsUnit != null && ppsUnit != null && surface != null) {
              configureAndStartCodecLocked(surface)
            } else {
              if (nalType == 5) {
                pendingVclUnits.clear()
              }
              if (pendingVclUnits.size < 20) {
                pendingVclUnits.addLast(nal)
              }
              return false
            }
          }
          true
        }
      }
    }
    if (!queuedAll) return false
    flushPendingUnitsOutsideLock()
    return feedNalToCodec(nal, nalType, basePtsUs)
  }

  private fun resetCodecLocked() {
    isCodecConfigured = false
    outputDrainerJob?.cancel()
    outputDrainerJob = null
    runCatching {
      mediaCodec?.stop()
      mediaCodec?.release()
    }
    mediaCodec = null
    pendingVclUnits.clear()
  }

  private fun configureAndStartCodecLocked(surface: Surface) {
    val sps = spsUnit ?: return
    val pps = ppsUnit ?: return
    outputDrainerJob?.cancel()
    outputDrainerJob = null
    runCatching {
      mediaCodec?.stop()
      mediaCodec?.release()
    }

    val csdCombined = ByteArray(sps.size + pps.size)
    System.arraycopy(sps, 0, csdCombined, 0, sps.size)
    System.arraycopy(pps, 0, csdCombined, sps.size, pps.size)

    val format =
      MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, streamWidth, streamHeight).apply {
        setByteBuffer("csd-0", ByteBuffer.wrap(csdCombined))
        setInteger(MediaFormat.KEY_PRIORITY, 0)
        setInteger(MediaFormat.KEY_OPERATING_RATE, 120)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
          setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
        }
      }

    val decoder = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    try {
      decoder.configure(format, surface, null, 0)
    } catch (_: Throwable) {
      val basicFormat =
        MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, streamWidth, streamHeight).apply {
          setByteBuffer("csd-0", ByteBuffer.wrap(csdCombined))
        }
      decoder.configure(basicFormat, surface, null, 0)
    }
    decoder.start()
    mediaCodec = decoder
    isCodecConfigured = true

    startOutputDrainerLocked(decoder)
  }

  private fun startOutputDrainerLocked(decoder: MediaCodec) {
    outputDrainerJob?.cancel()
    outputDrainerJob =
      scope.launch(Dispatchers.IO) {
        val bufferInfo = MediaCodec.BufferInfo()
        while (isActive && running.get() && isCodecConfigured && mediaCodec === decoder) {
          try {
            val outIdx = decoder.dequeueOutputBuffer(bufferInfo, 20_000L)
            if (outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
              val outFmt = decoder.outputFormat
              val w = outFmt.getIntegerOrNull(MediaFormat.KEY_WIDTH)
              val h = outFmt.getIntegerOrNull(MediaFormat.KEY_HEIGHT)
              if (w != null && h != null && w > 0 && h > 0) {
                streamWidth = w
                streamHeight = h
                onVideoSizeChanged(w, h)
              }
            } else if (outIdx >= 0) {
              val doRender = bufferInfo.size > 0
              decoder.releaseOutputBuffer(outIdx, doRender)
              if (doRender && !firstFrameNotified) {
                firstFrameNotified = true
                onFirstFrameRendered()
              }
            }
          } catch (_: Throwable) {
            break
          }
        }
      }
  }

  private fun flushPendingUnitsOutsideLock() {
    val units =
      synchronized(codecLock) {
        if (pendingVclUnits.isEmpty()) return
        val copy = pendingVclUnits.toList()
        pendingVclUnits.clear()
        copy
      }
    val basePts = System.nanoTime() / 1000L
    for (unit in units) {
      val nalType = unit[4].toInt() and 0x1F
      feedNalToCodec(unit, nalType, basePts)
    }
  }

  private fun feedNalToCodecLockedQuick(nal: ByteArray, nalType: Int, basePtsUs: Long): Boolean {
    val decoder = mediaCodec ?: return false
    val inputIdx = decoder.dequeueInputBuffer(0L)
    if (inputIdx >= 0) {
      val inputBuffer = decoder.getInputBuffer(inputIdx) ?: return false
      inputBuffer.clear()
      inputBuffer.put(nal)
      val ptsUs = (System.nanoTime() / 1000L - basePtsUs).coerceAtLeast(0L)
      val flags = if (nalType == 5) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
      decoder.queueInputBuffer(inputIdx, 0, nal.size, ptsUs, flags)
      return true
    }
    return false
  }

  private fun feedNalToCodec(nal: ByteArray, nalType: Int, basePtsUs: Long): Boolean {
    for (attempt in 0..50) {
      if (!running.get() || !isCodecConfigured) return false
      val queued =
        synchronized(codecLock) {
          feedNalToCodecLockedQuick(nal, nalType, basePtsUs)
        }
      if (queued) return true
      Thread.sleep(1)
    }
    return false
  }

  private fun getOrCreateDrainSurfaceLocked(): Surface {
    drainReader?.let { return it.surface }
    val thread = HandlerThread("MirrorDrainThread").apply { start() }
    drainThread = thread
    val reader =
      ImageReader.newInstance(16, 16, PixelFormat.RGBA_8888, 2).apply {
        setOnImageAvailableListener(
          { r -> runCatching { r.acquireLatestImage()?.close() } },
          Handler(thread.looper),
        )
      }
    drainReader = reader
    return reader.surface
  }

  private fun releaseCodecAndDrain() {
    synchronized(codecLock) {
      isCodecConfigured = false
      outputDrainerJob?.cancel()
      outputDrainerJob = null
      spsUnit = null
      ppsUnit = null
      pendingVclUnits.clear()
      runCatching {
        mediaCodec?.stop()
        mediaCodec?.release()
      }
      mediaCodec = null
      runCatching { drainReader?.close() }
      drainReader = null
      runCatching { drainThread?.quitSafely() }
      drainThread = null
    }
  }

  private fun computeStreamSize(tvWidth: Int, tvHeight: Int): Pair<Int, Int> {
    val w = if (tvWidth > 0) tvWidth else 1920
    val h = if (tvHeight > 0) tvHeight else 1080
    val maxSide = maxOf(w, h)
    val scale = if (maxSide > 1024) 1024f / maxSide.toFloat() else 1f
    val scaledW = ((w * scale).toInt() / 16) * 16
    val scaledH = ((h * scale).toInt() / 16) * 16
    return scaledW.coerceAtLeast(320) to scaledH.coerceAtLeast(240)
  }

  private fun ensureFourByteStartCode(nal: ByteArray): ByteArray {
    if (nal.size >= 4 && nal[0] == 0.toByte() && nal[1] == 0.toByte() && nal[2] == 0.toByte() && nal[3] == 1.toByte()) {
      return nal
    }
    return byteArrayOf(0) + nal
  }

  private fun MediaFormat.getIntegerOrNull(key: String): Int? =
    if (containsKey(key)) getInteger(key) else null

  private class AnnexBExtractor {
    private var bytes = ByteArray(128 * 1024)
    private var length = 0

    fun append(chunk: ByteArray): Boolean {
      if (length + chunk.size > bytes.size) {
        val newCap = maxOf(bytes.size * 2, length + chunk.size)
        bytes = bytes.copyOf(newCap)
      }
      System.arraycopy(chunk, 0, bytes, length, chunk.size)
      length += chunk.size

      val firstStart = findStartCode(0)
      if (firstStart < 0 && length > 16 * 1024) {
        return false
      }
      if (firstStart > 0) {
        trimPrefix(firstStart)
      }
      return true
    }

    fun trailingLooksLikeIdr(): Boolean {
      if (length < 5) return false
      val sc = findStartCode(0)
      if (sc != 0) return false
      val scLen = startCodeLength(0)
      if (scLen >= length) return false
      return (bytes[scLen].toInt() and 0x1F) == 5
    }

    fun drainCompleteUnits(onUnit: (ByteArray) -> Unit) {
      var cursor = findStartCode(0)
      if (cursor < 0) return

      while (true) {
        val scLen = startCodeLength(cursor)
        val next = findStartCode(cursor + scLen)
        if (next < 0) break
        onUnit(bytes.copyOfRange(cursor, next))
        cursor = next
      }

      if (cursor > 0) {
        trimPrefix(cursor)
      }
    }

    fun flushTrailingUnit(onUnit: (ByteArray) -> Unit) {
      val first = findStartCode(0)
      if (first == 0 && length > startCodeLength(0) + 4) {
        onUnit(bytes.copyOfRange(0, length))
        length = 0
      }
    }

    fun flushAll(onUnit: (ByteArray) -> Unit) {
      drainCompleteUnits(onUnit)
      flushTrailingUnit(onUnit)
    }

    private fun trimPrefix(offset: Int) {
      val remaining = length - offset
      if (remaining > 0) {
        System.arraycopy(bytes, offset, bytes, 0, remaining)
      }
      length = remaining.coerceAtLeast(0)
    }

    private fun findStartCode(from: Int): Int {
      var i = from
      val limit = length - 3
      while (i <= limit) {
        if (bytes[i] == 0.toByte() && bytes[i + 1] == 0.toByte()) {
          if (bytes[i + 2] == 1.toByte()) {
            return if (i > 0 && bytes[i - 1] == 0.toByte() && i - 1 >= from) i - 1 else i
          }
          if (i <= length - 4 && bytes[i + 2] == 0.toByte() && bytes[i + 3] == 1.toByte()) {
            return i
          }
        }
        i++
      }
      return -1
    }

    private fun startCodeLength(pos: Int): Int {
      return if (pos + 3 < length && bytes[pos + 2] == 0.toByte() && bytes[pos + 3] == 1.toByte()) 4 else 3
    }
  }
}
