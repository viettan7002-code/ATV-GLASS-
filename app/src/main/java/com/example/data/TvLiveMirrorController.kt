package com.example.data

import android.graphics.PixelFormat
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaFormat
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import dadb.AdbStream
import java.io.ByteArrayOutputStream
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
  private var activeStream: AdbStream? = null

  private var mediaCodec: MediaCodec? = null
  private var isCodecConfigured = false
  private var activeSurface: Surface? = null

  private var drainReader: ImageReader? = null
  private var drainThread: HandlerThread? = null

  private var spsUnit: ByteArray? = null
  private var ppsUnit: ByteArray? = null
  private val pendingVclUnits = ArrayDeque<ByteArray>()
  private var streamWidth = 1280
  private var streamHeight = 720
  private var firstFrameNotified = false

  fun attachSurface(surface: Surface) {
    synchronized(codecLock) {
      activeSurface = surface
      val codec = mediaCodec
      if (codec != null && isCodecConfigured) {
        runCatching { codec.setOutputSurface(surface) }
      } else if (spsUnit != null && ppsUnit != null && running.get()) {
        configureAndStartCodecLocked(surface)
        flushPendingUnitsLocked()
      }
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
    stop()
    running.set(true)
    firstFrameNotified = false

    val (targetW, targetH) = computeStreamSize(tvWidth, tvHeight)
    streamWidth = targetW
    streamHeight = targetH

    streamJob =
      scope.launch(Dispatchers.IO) {
        val commands =
          listOf(
            "exec:screenrecord --output-format=h264 --bit-rate 2000000 --time-limit 180 --size ${targetW}x${targetH} -",
            "exec:screenrecord --output-format=h264 --bit-rate 2000000 --time-limit 180 -",
          )

        var workingCommand: String? = null
        var commandIndex = 0
        var lastErrorMsg = "TV không hỗ trợ luồng video H.264 trực tiếp"

        while (isActive && running.get()) {
          val cmd = workingCommand ?: commands.getOrNull(commandIndex)
          if (cmd == null) {
            onFallbackToFrameMode(lastErrorMsg)
            break
          }

          val sessionResult = runSingleH264Session(cmd)
          if (!running.get() || !isActive) break

          when (sessionResult) {
            SessionOutcome.RENEW_NEEDED -> {
              workingCommand = cmd
              delay(80)
            }
            is SessionOutcome.Failed -> {
              lastErrorMsg = sessionResult.reason
              if (workingCommand != null) {
                // Luồng từng hoạt động bị ngắt giữa chừng -> thử mở lại 1 lần trước khi fallback
                workingCommand = null
                commandIndex = commands.indexOf(cmd).coerceAtLeast(0)
                delay(200)
              } else {
                commandIndex++
              }
            }
          }
        }
      }
  }

  fun stop() {
    running.set(false)
    val job = streamJob
    streamJob = null
    runCatching { activeStream?.close() }
    activeStream = null

    scope.launch(Dispatchers.IO) {
      runCatching { job?.cancelAndJoin() }
      adbClient.stopRemoteScreenRecord()
    }

    releaseCodecAndDrain()
  }

  private sealed interface SessionOutcome {
    data object RENEW_NEEDED : SessionOutcome
    data class Failed(val reason: String) : SessionOutcome
  }

  private suspend fun runSingleH264Session(command: String): SessionOutcome {
    val openResult = adbClient.openRawStream(command)
    val stream =
      openResult.getOrElse { err ->
        return SessionOutcome.Failed(err.message ?: "Không mở được luồng screenrecord")
      }

    activeStream = stream
    val chunkChannel = Channel<ByteArray>(capacity = 64)
    val sessionStartMs = System.currentTimeMillis()
    var receivedHeader = false
    var decodedAnyFrame = false
    var failureReason: String? = null

    val readerJob =
      scope.launch(Dispatchers.IO) {
        try {
          val input = stream.source.inputStream()
          val buf = ByteArray(16 * 1024)
          while (isActive && running.get()) {
            val readCount = input.read(buf)
            if (readCount < 0) break
            if (readCount > 0) {
              chunkChannel.send(buf.copyOf(readCount))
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
        val chunk = withTimeoutOrNull(35L) { chunkChannel.receiveCatching() }

        if (chunk != null) {
          if (chunk.isClosed) {
            extractor.flushAll { nal ->
              if (handleNalUnit(nal, basePtsUs)) {
                decodedAnyFrame = true
              }
              if (spsUnit != null && ppsUnit != null) receivedHeader = true
            }
            break
          }
          val bytes = chunk.getOrNull()
          if (bytes != null) {
            if (!extractor.append(bytes)) {
              failureReason = "TV trả về dữ liệu không phải luồng H.264"
              break
            }
            extractor.drainCompleteUnits { nal ->
              if (handleNalUnit(nal, basePtsUs)) {
                decodedAnyFrame = true
              }
              if (spsUnit != null && ppsUnit != null) receivedHeader = true
            }
          }
        } else {
          // Không có byte mới trong 35ms -> đẩy nốt frame hiện tại để màn hình tĩnh hiển thị ngay
          extractor.flushTrailingUnit { nal ->
            if (handleNalUnit(nal, basePtsUs)) {
              decodedAnyFrame = true
            }
            if (spsUnit != null && ppsUnit != null) receivedHeader = true
          }

          val elapsed = System.currentTimeMillis() - sessionStartMs
          if ((!receivedHeader && elapsed > 2_800L) || (!firstFrameNotified && elapsed > 3_800L)) {
            failureReason = "TV không phản hồi khung hình video trực tiếp kịp thời"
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
    return if (receivedHeader || decodedAnyFrame) {
      SessionOutcome.RENEW_NEEDED
    } else {
      SessionOutcome.Failed("Luồng screenrecord kết thúc mà không có khung hình")
    }
  }

  private fun handleNalUnit(rawNal: ByteArray, basePtsUs: Long): Boolean {
    val nal = ensureFourByteStartCode(rawNal)
    if (nal.size <= 4) return false
    val nalType = nal[4].toInt() and 0x1F

    synchronized(codecLock) {
      when (nalType) {
        7 -> {
          spsUnit = nal
          resetCodecIfConfigChangedLocked()
          return false
        }
        8 -> {
          ppsUnit = nal
          if (spsUnit != null && !isCodecConfigured) {
            val targetSurface = activeSurface
            if (targetSurface != null) {
              configureAndStartCodecLocked(targetSurface)
              flushPendingUnitsLocked()
            }
          }
          return false
        }
        else -> {
          if (!isCodecConfigured) {
            if (spsUnit != null && ppsUnit != null && activeSurface != null) {
              configureAndStartCodecLocked(activeSurface!!)
              flushPendingUnitsLocked()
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
          return feedNalToCodecLocked(nal, nalType, basePtsUs)
        }
      }
    }
  }

  private fun resetCodecIfConfigChangedLocked() {
    if (isCodecConfigured) {
      runCatching {
        mediaCodec?.stop()
        mediaCodec?.release()
      }
      mediaCodec = null
      isCodecConfigured = false
      ppsUnit = null
      pendingVclUnits.clear()
    }
  }

  private fun configureAndStartCodecLocked(surface: Surface) {
    val sps = spsUnit ?: return
    val pps = ppsUnit ?: return
    runCatching {
      mediaCodec?.stop()
      mediaCodec?.release()
    }
    val format =
      MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, streamWidth, streamHeight).apply {
        setByteBuffer("csd-0", ByteBuffer.wrap(sps))
        setByteBuffer("csd-1", ByteBuffer.wrap(pps))
      }
    val decoder = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
    decoder.configure(format, surface, null, 0)
    decoder.start()
    mediaCodec = decoder
    isCodecConfigured = true
  }

  private fun flushPendingUnitsLocked() {
    val basePts = System.nanoTime() / 1000L
    while (pendingVclUnits.isNotEmpty() && isCodecConfigured) {
      val unit = pendingVclUnits.removeFirst()
      val nalType = unit[4].toInt() and 0x1F
      feedNalToCodecLocked(unit, nalType, basePts)
    }
  }

  private fun feedNalToCodecLocked(nal: ByteArray, nalType: Int, basePtsUs: Long): Boolean {
    val decoder = mediaCodec ?: return false
    var rendered = false
    val inputIdx = decoder.dequeueInputBuffer(15_000L)
    if (inputIdx >= 0) {
      val inputBuffer = decoder.getInputBuffer(inputIdx)
      if (inputBuffer != null) {
        inputBuffer.clear()
        inputBuffer.put(nal)
        val ptsUs = (System.nanoTime() / 1000L - basePtsUs).coerceAtLeast(0L)
        val flags = if (nalType == 5) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0
        decoder.queueInputBuffer(inputIdx, 0, nal.size, ptsUs, flags)
      }
    }

    val bufferInfo = MediaCodec.BufferInfo()
    var outIdx = decoder.dequeueOutputBuffer(bufferInfo, 0L)
    while (outIdx >= 0 || outIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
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
        if (doRender) {
          rendered = true
          if (!firstFrameNotified) {
            firstFrameNotified = true
            onFirstFrameRendered()
          }
        }
      }
      outIdx = decoder.dequeueOutputBuffer(bufferInfo, 0L)
    }
    return rendered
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
    val scale = if (maxSide > 1280) 1280f / maxSide.toFloat() else 1f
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
    private val buffer = ByteArrayOutputStream(64 * 1024)
    private var bytes = ByteArray(0)

    fun append(chunk: ByteArray): Boolean {
      buffer.write(chunk)
      bytes = buffer.toByteArray()
      val firstStart = findStartCode(bytes, 0)
      if (firstStart < 0 && bytes.size > 16 * 1024) {
        return false
      }
      if (firstStart > 0) {
        trimPrefix(firstStart)
      }
      return true
    }

    fun drainCompleteUnits(onUnit: (ByteArray) -> Unit) {
      var cursor = findStartCode(bytes, 0)
      if (cursor < 0) return

      while (true) {
        val scLen = startCodeLength(bytes, cursor)
        val next = findStartCode(bytes, cursor + scLen)
        if (next < 0) break
        onUnit(bytes.copyOfRange(cursor, next))
        cursor = next
      }

      if (cursor > 0) {
        trimPrefix(cursor)
      }
    }

    fun flushTrailingUnit(onUnit: (ByteArray) -> Unit) {
      val first = findStartCode(bytes, 0)
      if (first == 0 && bytes.size > startCodeLength(bytes, 0)) {
        onUnit(bytes)
        buffer.reset()
        bytes = ByteArray(0)
      }
    }

    fun flushAll(onUnit: (ByteArray) -> Unit) {
      drainCompleteUnits(onUnit)
      flushTrailingUnit(onUnit)
    }

    private fun trimPrefix(offset: Int) {
      val remaining = bytes.copyOfRange(offset, bytes.size)
      buffer.reset()
      buffer.write(remaining)
      bytes = remaining
    }

    private fun findStartCode(data: ByteArray, from: Int): Int {
      var i = from
      while (i <= data.size - 3) {
        if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) {
          if (data[i + 2] == 1.toByte()) {
            return if (i > 0 && data[i - 1] == 0.toByte() && i - 1 >= from) i - 1 else i
          }
          if (i <= data.size - 4 && data[i + 2] == 0.toByte() && data[i + 3] == 1.toByte()) {
            return i
          }
        }
        i++
      }
      return -1
    }

    private fun startCodeLength(data: ByteArray, pos: Int): Int {
      return if (pos + 3 < data.size && data[pos + 2] == 0.toByte() && data[pos + 3] == 1.toByte()) 4 else 3
    }
  }
}
