package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import dadb.AdbAuthException
import dadb.AdbConnectException
import dadb.AdbConnectionClosedException
import dadb.AdbException
import dadb.AdbKeyPair
import dadb.AdbShellPacket
import dadb.AdbShellResponse
import dadb.AdbShellStream
import dadb.AdbStream
import dadb.AdbTimeoutException
import dadb.Dadb
import dadb.InstallResult
import dadb.SyncResult
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.StringReader
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ShortBuffer
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

sealed interface RawCommandStream : AutoCloseable {
  data class ShellV2(val stream: AdbShellStream) : RawCommandStream {
    override fun close() = stream.close()
  }

  data class Exec(val stream: AdbStream) : RawCommandStream {
    override fun close() = stream.close()
  }
}

class AdbClientManager(private val context: Context) {

  private val connectionMutex = Mutex()
  private val screenCaptureMutex = Mutex()
  private val fastShellMutex = Mutex()
  private var activeDadb: Dadb? = null
  private var fastShellStream: AdbShellStream? = null
  private var lastHost: String? = null
  private var lastPort: Int = 5555
  @Volatile private var rawGzipSupported = true
  @Volatile private var priorityYieldUntilMs = 0L
  private var reusableRawScreencapBuf = ByteArray(0)
  private var savedHardKeyboardSetting: String? = null
  private var hasChangedHardKeyboardSetting = false

  fun markUserInteraction(durationMs: Long = 180L) {
    val target = System.currentTimeMillis() + durationMs
    if (target > priorityYieldUntilMs) {
      priorityYieldUntilMs = target
    }
  }

  fun shouldYieldFrameStream(): Boolean {
    return System.currentTimeMillis() < priorityYieldUntilMs
  }

  private fun closeFastShellLocked() {
    runCatching { fastShellStream?.close() }
    fastShellStream = null
  }

  private fun getOrCreateKeyPair(): AdbKeyPair {
    val privateKeyFile = File(context.filesDir, "adbkey")
    val publicKeyFile = File(context.filesDir, "adbkey.pub")
    if (!privateKeyFile.exists() || !publicKeyFile.exists()) {
      AdbKeyPair.generate(privateKeyFile, publicKeyFile)
    }
    return AdbKeyPair.read(privateKeyFile, publicKeyFile)
  }

  suspend fun connect(ip: String, port: Int): Result<TvDeviceInfo> =
    withContext(Dispatchers.IO) {
      connectionMutex.withLock {
        runCatching {
          val hadPrevious = activeDadb != null
          closeFastShellLocked()
          runCatching { activeDadb?.close() }
          activeDadb = null
          if (hadPrevious) {
            delay(300)
          }

          val keyPair = getOrCreateKeyPair()
          var dadb: Dadb? = null
          var lastError: Throwable? = null

          // Thử tối đa 2 lần nếu TV vừa đóng socket cũ hoặc mới thức dậy Wi-Fi
          for (attempt in 1..2) {
            try {
              val candidate = Dadb.create(ip, port, keyPair)
              val model =
                candidate.shell("getprop ro.product.model").output.trim().ifEmpty { "Android TV" }
              dadb = candidate
              activeDadb = candidate
              lastHost = ip
              lastPort = port
              rawGzipSupported = true

              val manufacturer =
                runCatching {
                  candidate.shell("getprop ro.product.manufacturer").output.trim()
                }.getOrNull().orEmpty().ifEmpty { "Thiết bị TV" }
              val androidVer =
                runCatching {
                  candidate.shell("getprop ro.build.version.release").output.trim()
                }.getOrNull().orEmpty().ifEmpty { "?" }
              val sdkVer =
                runCatching {
                  candidate.shell("getprop ro.build.version.sdk").output.trim()
                }.getOrNull().orEmpty().ifEmpty { "?" }

              val wmSize =
                runCatching {
                  candidate
                    .shell("wm size")
                    .output
                    .lineSequence()
                    .firstOrNull { it.contains("Physical size:") }
                    ?.substringAfter("Physical size:")
                    ?.trim()
                }.getOrNull().orEmpty().ifEmpty { "1920x1080" }

              val dims = wmSize.split("x")
              val tvW = dims.getOrNull(0)?.trim()?.toIntOrNull() ?: 1920
              val tvH = dims.getOrNull(1)?.trim()?.toIntOrNull() ?: 1080

              return@runCatching TvDeviceInfo(
                ip = ip,
                port = port,
                model = model,
                manufacturer = manufacturer,
                androidVersion = androidVer,
                sdkVersion = sdkVer,
                resolution = wmSize,
                tvWidth = tvW,
                tvHeight = tvH,
              )
            } catch (t: Throwable) {
              lastError = t
              runCatching { dadb?.close() }
              dadb = null
              activeDadb = null
              if (t is AdbAuthException || attempt == 2) {
                throw t
              }
              delay(450)
            }
          }
          throw (lastError ?: IllegalStateException("Không thể kết nối tới $ip:$port"))
        }.recoverCatching { throwable ->
          closeFastShellLocked()
          runCatching { activeDadb?.close() }
          activeDadb = null
          throw IllegalStateException(mapAdbErrorToVietnamese(throwable), throwable)
        }
      }
    }

  suspend fun disconnect() =
    withContext(Dispatchers.IO) {
      if (hasChangedHardKeyboardSetting) {
        val restoreVal = savedHardKeyboardSetting ?: "1"
        runCatching { runFastShellCommand("settings put secure show_ime_with_hard_keyboard $restoreVal") }
        hasChangedHardKeyboardSetting = false
      }
      connectionMutex.withLock {
        lastHost = null
        closeFastShellLocked()
        runCatching { activeDadb?.shell("pkill -2 screenrecord || killall -2 screenrecord") }
        runCatching { activeDadb?.shell("rm -f /data/local/tmp/atv_screen.png /data/local/tmp/atv_ui.xml") }
        runCatching { activeDadb?.close() }
        activeDadb = null
      }
    }

  private fun requireDadb(): Dadb {
    return activeDadb
      ?: throw IllegalStateException("Chưa kết nối tới Android TV. Vui lòng kết nối IP:5555 trước.")
  }

  private suspend fun <T> withReconnect(block: suspend (Dadb) -> T): T {
    return try {
      val current = requireDadb()
      block(current)
    } catch (e: Throwable) {
      val isClosed = e is AdbConnectionClosedException || e is IOException
      val host = lastHost
      if (isClosed && host != null) {
        val reconnected =
          connectionMutex.withLock {
            closeFastShellLocked()
            runCatching { activeDadb?.close() }
            activeDadb = null
            delay(250)
            val keyPair = getOrCreateKeyPair()
            Dadb.create(host, lastPort, keyPair).also { activeDadb = it }
          }
        block(reconnected)
      } else {
        throw e
      }
    }
  }

  private suspend fun runFastShellCommand(command: String): Pair<Int, String> {
    return fastShellMutex.withLock {
      val dadb = requireDadb()
      if (dadb.supportsFeature("shell_v2")) {
        try {
          val stream = fastShellStream ?: dadb.openShell("").also { fastShellStream = it }
          val marker = "__ATV_END_${System.nanoTime()}__"
          stream.write("$command; echo $marker:$?\n")
          val out = StringBuilder()
          while (true) {
            when (val packet = stream.read()) {
              is AdbShellPacket.StdOut -> {
                val chunk = String(packet.payload, Charsets.UTF_8)
                out.append(chunk)
                val markerIdx = out.indexOf(marker)
                if (markerIdx >= 0) {
                  val afterMarker = out.substring(markerIdx)
                  if (afterMarker.contains('\n') || afterMarker.contains('\r')) {
                    val codeStr = afterMarker.substringAfter(':').trim().lineSequence().firstOrNull().orEmpty()
                    val code = codeStr.toIntOrNull() ?: 0
                    val outputBody = out.substring(0, markerIdx).trimEnd('\r', '\n')
                    return@withLock code to outputBody
                  }
                }
              }
              is AdbShellPacket.StdError -> {
                out.append(String(packet.payload, Charsets.UTF_8))
              }
              is AdbShellPacket.Exit -> {
                closeFastShellLocked()
                break
              }
            }
          }
        } catch (_: Throwable) {
          closeFastShellLocked()
        }
      }
      val resp = withReconnect { it.shell(command) }
      resp.exitCode to resp.allOutput
    }
  }

  suspend fun openShellOrExecStream(command: String): Result<RawCommandStream> =
    withContext(Dispatchers.IO) {
      runCatching {
        withReconnect { dadb ->
          if (dadb.supportsFeature("shell_v2")) {
            RawCommandStream.ShellV2(dadb.openShell(command))
          } else {
            RawCommandStream.Exec(dadb.open("exec:$command"))
          }
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun stopRemoteScreenRecord() =
    withContext(Dispatchers.IO) {
      runCatching { activeDadb?.shell("pkill -2 screenrecord || killall -2 screenrecord") }
    }

  suspend fun sendKeyEvent(keyCode: Int): Result<Unit> =
    withContext(Dispatchers.IO) {
      markUserInteraction(160L)
      runCatching {
        val (exitCode, output) = runFastShellCommand("input keyevent $keyCode")
        if (exitCode != 0) {
          throw IllegalStateException("TV từ chối phím lệnh (mã $exitCode): $output")
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun sendTap(x: Int, y: Int): Result<Unit> =
    withContext(Dispatchers.IO) {
      markUserInteraction(200L)
      runCatching {
        val (exitCode, output) = runFastShellCommand("input tap $x $y")
        if (exitCode != 0) {
          throw IllegalStateException("Không thể chạm tại ($x, $y): $output")
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun clearBackgroundApps(): Result<String> =
    withContext(Dispatchers.IO) {
      markUserInteraction(300L)
      runCatching {
        withReconnect { dadb ->
          val resp = dadb.shell("am kill-all")
          if (resp.exitCode != 0) {
            throw IllegalStateException(
              "Không thể xóa đa nhiệm trên TV: ${resp.allOutput.ifBlank { "Lỗi am kill-all" }}"
            )
          }
          runCatching { dadb.shell("pm trim-caches 512M") }
          "Đã xóa đa nhiệm nền và giải phóng RAM trên TV"
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun captureTvScreenBitmap(highRes: Boolean = true): Result<Bitmap> =
    withContext(Dispatchers.IO) {
      screenCaptureMutex.withLock {
        val targetMaxDim = if (highRes) 1280 else 768
        val targetConfig = if (highRes) Bitmap.Config.ARGB_8888 else Bitmap.Config.RGB_565
        val localFile = File(context.cacheDir, "tv_screen_capture.png")
        runCatching {
          withReconnect { dadb ->
            // 1. Nhanh nhất: đọc raw framebuffer nén gzip -1 (tránh nén PNG chậm trên CPU TV)
            if (rawGzipSupported) {
              val gzBytes = runCatching { readCommandStdoutBytes(dadb, "screencap | gzip -1") }.getOrNull()
              if (gzBytes != null && isGzipHeader(gzBytes)) {
                val rawBmp =
                  runCatching {
                    decodeGzipRawScreencap(gzBytes, maxDimension = targetMaxDim, config = targetConfig)
                  }.getOrNull()
                if (rawBmp != null) {
                  return@withReconnect rawBmp
                }
              }
              rawGzipSupported = false
            }

            // 2. Luồng PNG trực tiếp qua shell_v2 hoặc exec (không cần ghi file tạm)
            val pngBytes = runCatching { readCommandStdoutBytes(dadb, "screencap -p") }.getOrNull()
            if (pngBytes != null && isPngHeader(pngBytes)) {
              return@withReconnect decodeSampledBitmapFromBytes(
                pngBytes,
                maxDimension = targetMaxDim,
                config = targetConfig,
              )
                ?: throw IllegalStateException("Không giải mã được khung hình trực tiếp từ TV.")
            }

            // 3. Dự phòng ghi file tạm và pull
            val remotePath = "/data/local/tmp/atv_screen.png"
            val capResp = dadb.shell("screencap -p $remotePath")
            if (capResp.exitCode != 0) {
              throw IllegalStateException(
                "Không chụp được màn hình TV: ${capResp.allOutput.ifBlank { "Lỗi screencap" }}"
              )
            }

            when (val pullResult = dadb.pull(localFile, remotePath)) {
              is SyncResult.Success -> Unit
              is SyncResult.Failure ->
                throw IllegalStateException("Không tải được ảnh màn hình TV: ${pullResult.reason}")
            }

            decodeSampledBitmapFromFile(
              localFile.absolutePath,
              maxDimension = targetMaxDim,
              config = targetConfig,
            )
              ?: throw IllegalStateException("Không giải mã được khung hình màn hình TV.")
          }
        }.also {
          localFile.delete()
        }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
      }
    }

  private fun readCommandStdoutBytes(dadb: Dadb, command: String): ByteArray? {
    if (dadb.supportsFeature("shell_v2")) {
      dadb.openShell(command).use { shellStream ->
        val out = ByteArrayOutputStream(256 * 1024)
        while (true) {
          val packet = runCatching { shellStream.read() }.getOrNull() ?: break
          when (packet) {
            is AdbShellPacket.StdOut -> out.write(packet.payload)
            is AdbShellPacket.Exit -> {
              val code = packet.payload.firstOrNull()?.toInt()?.and(0xFF) ?: 0
              return if (code == 0 && out.size() > 0) out.toByteArray() else null
            }
            is AdbShellPacket.StdError -> Unit
          }
        }
        return if (out.size() > 0) out.toByteArray() else null
      }
    } else {
      dadb.open("exec:$command").use { stream ->
        val bytes = stream.source.readByteArray()
        return if (bytes.isNotEmpty()) bytes else null
      }
    }
  }

  private fun isGzipHeader(bytes: ByteArray): Boolean {
    return bytes.size >= 10 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()
  }

  private fun decodeGzipRawScreencap(
    gzBytes: ByteArray,
    maxDimension: Int,
    config: Bitmap.Config,
  ): Bitmap? {
    GZIPInputStream(ByteArrayInputStream(gzBytes), 32 * 1024).use { gz ->
      val header = ByteArray(16)
      var hRead = 0
      while (hRead < 12) {
        val n = gz.read(header, hRead, 12 - hRead)
        if (n < 0) return null
        hRead += n
      }
      val width = readIntLe(header, 0)
      val height = readIntLe(header, 4)
      val format = readIntLe(header, 8)
      // Format 1 = PIXEL_FORMAT_RGBA_8888
      if (format != 1 || width !in 64..7680 || height !in 64..4320) return null

      val expectedPixelBytes = width.toLong() * height.toLong() * 4L
      if (expectedPixelBytes > 64L * 1024L * 1024L) return null
      val totalNeeded = expectedPixelBytes.toInt() + 4 // tối đa 4 byte header bổ sung (API 29+ colorspace)
      if (reusableRawScreencapBuf.size < totalNeeded) {
        reusableRawScreencapBuf = ByteArray(totalNeeded)
      }
      var totalRead = 0
      while (totalRead < totalNeeded) {
        val n = gz.read(reusableRawScreencapBuf, totalRead, totalNeeded - totalRead)
        if (n < 0) break
        totalRead += n
      }
      val extraHeader = totalRead - expectedPixelBytes.toInt()
      if (extraHeader != 0 && extraHeader != 4) return null
      val pixelOffset = extraHeader

      val maxSide = maxOf(width, height)
      if (config == Bitmap.Config.RGB_565) {
        val scale = if (maxSide > maxDimension) maxDimension.toFloat() / maxSide.toFloat() else 1f
        val outW = (width * scale).toInt().coerceAtLeast(1)
        val outH = (height * scale).toInt().coerceAtLeast(1)
        val pixels565 = ShortArray(outW * outH)
        val raw = reusableRawScreencapBuf
        val rowStride = width * 4
        var outIdx = 0
        for (oy in 0 until outH) {
          val sy = (oy * height) / outH
          val rowBase = pixelOffset + sy * rowStride
          for (ox in 0 until outW) {
            val sx = (ox * width) / outW
            val p = rowBase + sx * 4
            val r = raw[p].toInt() and 0xFF
            val g = raw[p + 1].toInt() and 0xFF
            val b = raw[p + 2].toInt() and 0xFF
            pixels565[outIdx++] =
              (((r and 0xF8) shl 8) or ((g and 0xFC) shl 3) or ((b and 0xF8) ushr 3)).toShort()
          }
        }
        return Bitmap.createBitmap(outW, outH, Bitmap.Config.RGB_565).apply {
          copyPixelsFromBuffer(ShortBuffer.wrap(pixels565))
        }
      }

      val fullBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
      fullBitmap.copyPixelsFromBuffer(
        ByteBuffer.wrap(reusableRawScreencapBuf, pixelOffset, expectedPixelBytes.toInt())
      )

      if (maxSide <= maxDimension) {
        return fullBitmap
      }

      val scale = maxDimension.toFloat() / maxSide.toFloat()
      val scaledW = (width * scale).toInt().coerceAtLeast(1)
      val scaledH = (height * scale).toInt().coerceAtLeast(1)
      val scaled = Bitmap.createScaledBitmap(fullBitmap, scaledW, scaledH, true)
      if (scaled !== fullBitmap) {
        fullBitmap.recycle()
      }
      return scaled
    }
  }

  private fun readIntLe(data: ByteArray, offset: Int): Int {
    return (data[offset].toInt() and 0xFF) or
      ((data[offset + 1].toInt() and 0xFF) shl 8) or
      ((data[offset + 2].toInt() and 0xFF) shl 16) or
      ((data[offset + 3].toInt() and 0xFF) shl 24)
  }

  private fun isPngHeader(bytes: ByteArray): Boolean {
    return bytes.size >= 8 &&
      bytes[0] == 0x89.toByte() &&
      bytes[1] == 0x50.toByte() &&
      bytes[2] == 0x4E.toByte() &&
      bytes[3] == 0x47.toByte()
  }

  private fun computeInSampleSize(width: Int, height: Int, maxDimension: Int): Int {
    var sample = 1
    var w = width
    var h = height
    while (w > maxDimension || h > maxDimension) {
      sample *= 2
      w /= 2
      h /= 2
    }
    return sample.coerceAtLeast(1)
  }

  private fun decodeSampledBitmapFromBytes(
    bytes: ByteArray,
    maxDimension: Int,
    config: Bitmap.Config,
  ): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    val opts =
      BitmapFactory.Options().apply {
        inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        inPreferredConfig = config
      }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
  }

  private fun decodeSampledBitmapFromFile(
    path: String,
    maxDimension: Int,
    config: Bitmap.Config,
  ): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, bounds)
    val opts =
      BitmapFactory.Options().apply {
        inSampleSize = computeInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
        inPreferredConfig = config
      }
    return BitmapFactory.decodeFile(path, opts)
  }

  suspend fun isTvTextInputFocused(): Boolean =
    withContext(Dispatchers.IO) {
      runCatching {
        val (_, out) =
          runFastShellCommand(
            "dumpsys input_method | grep -E 'inputType=|mInputStarted=|mStartedInputConnection=|mShowRequested=|mIsInputViewShown=|isInputViewShown=|mInputShown='"
          )
        val inputTypeMatch = Regex("inputType=0x([0-9a-fA-F]+)").find(out)
        val inputTypeVal = inputTypeMatch?.groupValues?.getOrNull(1)?.toLongOrNull(16) ?: 0L
        val hasInputActive =
          out.contains("mInputStarted=true") ||
            out.contains("mStartedInputConnection=true") ||
            out.contains("mShowRequested=true") ||
            out.contains("mIsInputViewShown=true") ||
            out.contains("isInputViewShown=true") ||
            out.contains("mInputShown=true")
        inputTypeVal != 0L && hasInputActive
      }.getOrDefault(false)
    }

  suspend fun suppressTvSoftKeyboard(suppress: Boolean) {
    withContext(Dispatchers.IO) {
      runCatching {
        if (suppress) {
          if (!hasChangedHardKeyboardSetting) {
            val (_, current) = runFastShellCommand("settings get secure show_ime_with_hard_keyboard")
            val trimmed = current.trim()
            val prev = if (trimmed == "0" || trimmed == "1") trimmed else "1"
            savedHardKeyboardSetting = prev
            if (prev != "0") {
              runFastShellCommand("settings put secure show_ime_with_hard_keyboard 0")
              hasChangedHardKeyboardSetting = true
            }
          }
        } else if (hasChangedHardKeyboardSetting) {
          val restoreVal = savedHardKeyboardSetting ?: "1"
          runFastShellCommand("settings put secure show_ime_with_hard_keyboard $restoreVal")
          hasChangedHardKeyboardSetting = false
        }
      }
    }
  }

  suspend fun readFocusedTvInputText(): String? =
    withContext(Dispatchers.IO) {
      runCatching {
        markUserInteraction(450L)
        val (_, xmlOut) =
          runFastShellCommand(
            "(uiautomator dump --compressed /data/local/tmp/atv_ui.xml >/dev/null 2>&1 || uiautomator dump /data/local/tmp/atv_ui.xml >/dev/null 2>&1) && cat /data/local/tmp/atv_ui.xml"
          )
        val xmlStart = xmlOut.indexOf("<?xml").takeIf { it >= 0 } ?: xmlOut.indexOf("<hierarchy")
        if (xmlStart < 0) return@runCatching null
        parseFocusedInputTextFromHierarchyXml(xmlOut.substring(xmlStart))
      }.getOrNull()
    }

  private fun parseFocusedInputTextFromHierarchyXml(xml: String): String? {
    val parser = Xml.newPullParser()
    parser.setInput(StringReader(xml))

    var event = parser.eventType
    while (event != XmlPullParser.END_DOCUMENT) {
      if (event == XmlPullParser.START_TAG && parser.name == "node") {
        val isFocused = parser.getAttributeValue(null, "focused") == "true"
        val isEditableAttr = parser.getAttributeValue(null, "editable") == "true"
        val isPassword = parser.getAttributeValue(null, "password") == "true"
        val isShowingHint = parser.getAttributeValue(null, "showing-hint") == "true"
        val cls = parser.getAttributeValue(null, "class").orEmpty()
        val hint = parser.getAttributeValue(null, "hint").orEmpty()
        val rawText = parser.getAttributeValue(null, "text").orEmpty()

        val isRealTextInput =
          isEditableAttr ||
            cls.contains("EditText", ignoreCase = true) ||
            cls.contains("AutoCompleteTextView", ignoreCase = true) ||
            cls.contains("ExtractEditText", ignoreCase = true)

        if (isFocused && isRealTextInput && !isPassword) {
          val normalizedHintCheck = rawText.trim().lowercase().trimEnd('.', '…')
          val looksLikeCommonHint =
            normalizedHintCheck in
              setOf(
                "tìm kiếm",
                "tim kiem",
                "search",
                "tìm kiếm trên youtube",
                "search youtube",
                "nhập nội dung tìm kiếm",
                "nhập từ khóa",
                "type to search",
                "search apps and games",
                "tìm kiếm ứng dụng và trò chơi",
                "nói để tìm kiếm",
                "speak to search",
                "search or type url",
                "nhập văn bản",
              )
          return if (
            isShowingHint ||
              (hint.isNotEmpty() && rawText == hint) ||
              looksLikeCommonHint
          ) {
            ""
          } else {
            rawText
          }
        }
      }
      event = parser.next()
    }
    return null
  }

  private fun normalizeForAdbInput(text: String): String {
    val nfc = Normalizer.normalize(text, Normalizer.Form.NFC)
      .replace('đ', 'd')
      .replace('Đ', 'D')
    val decomposed = Normalizer.normalize(nfc, Normalizer.Form.NFD)
    return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
  }

  private fun escapeForAdbInputText(asciiText: String): String {
    val sb = StringBuilder(asciiText.length * 2)
    for (ch in asciiText) {
      when (ch) {
        ' ' -> sb.append("%s")
        '\\', '"', '\'', '&', '<', '>', '(', ')', ';', '|', '$', '`', '*', '?', '~', '!' -> {
          sb.append('\\').append(ch)
        }
        else -> {
          if (ch.code in 33..126) {
            sb.append(ch)
          }
        }
      }
    }
    return sb.toString()
  }

  suspend fun syncTextDiffToTv(
    previousText: String,
    currentText: String,
    pressEnter: Boolean = false,
  ): Result<Unit> =
    withContext(Dispatchers.IO) {
      markUserInteraction(650L)
      runCatching {
        val prevAscii = normalizeForAdbInput(previousText)
        val currAscii = normalizeForAdbInput(currentText)

        val minLen = minOf(prevAscii.length, currAscii.length)
        var commonPrefix = 0
        while (commonPrefix < minLen && prevAscii[commonPrefix] == currAscii[commonPrefix]) {
          commonPrefix++
        }

        val deletesNeeded = prevAscii.length - commonPrefix
        val toInsert = currAscii.substring(commonPrefix)

        val cmds = mutableListOf<String>()
        if (deletesNeeded > 0) {
          val dels = List(deletesNeeded.coerceAtMost(80)) { "67" }.joinToString(" ")
          cmds.add("input keyevent $dels")
        }
        if (toInsert.isNotEmpty()) {
          val escaped = escapeForAdbInputText(toInsert)
          if (escaped.isNotEmpty()) {
            cmds.add("input text \"$escaped\"")
          }
        }
        if (pressEnter) {
          cmds.add("input keyevent 66")
        }

        if (cmds.isNotEmpty()) {
          val combined = cmds.joinToString(" && ")
          val (exitCode, output) = runFastShellCommand(combined)
          if (exitCode != 0) {
            throw IllegalStateException("Không thể đồng bộ chữ lên TV: $output")
          }
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun sendTextToTv(rawText: String, pressEnter: Boolean): Result<Unit> =
    withContext(Dispatchers.IO) {
      markUserInteraction(650L)
      runCatching {
        val ascii = normalizeForAdbInput(rawText)
        val escaped = escapeForAdbInputText(ascii)
        val cmd =
          buildList {
            if (escaped.isNotEmpty()) add("input text \"$escaped\"")
            if (pressEnter) add("input keyevent 66")
          }.joinToString(" && ")
        if (cmd.isNotEmpty()) {
          val (exitCode, output) = runFastShellCommand(cmd)
          if (exitCode != 0) {
            throw IllegalStateException("Không thể nhập chữ lên TV: $output")
          }
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun listInstalledApps(): Result<List<TvAppInfo>> =
    withContext(Dispatchers.IO) {
      runCatching {
        withReconnect { dadb ->
          val systemSet =
            dadb
              .shell("pm list packages -s")
              .output
              .lineSequence()
              .mapNotNull { parsePackageLine(it) }
              .toSet()

          val disabledSet =
            dadb
              .shell("pm list packages -d")
              .output
              .lineSequence()
              .mapNotNull { parsePackageLine(it) }
              .toSet()

          val allPackages =
            dadb
              .shell("pm list packages")
              .output
              .lineSequence()
              .mapNotNull { parsePackageLine(it) }
              .distinct()
              .sorted()
              .toList()

          allPackages.map { pkg ->
            TvAppInfo(
              packageName = pkg,
              displayName = prettifyPackageName(pkg),
              isSystem = pkg in systemSet,
              isEnabled = pkg !in disabledSet,
            )
          }
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun launchApp(packageName: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
        val resp = dadb.shell("monkey -p $packageName -c android.intent.category.LEANBACK_LAUNCHER 1")
        if (resp.exitCode != 0 || resp.allOutput.contains("No activities found", ignoreCase = true)) {
          val fallback = dadb.shell("monkey -p $packageName -c android.intent.category.LAUNCHER 1")
          if (fallback.exitCode != 0) {
            throw IllegalStateException("Không thể mở ứng dụng $packageName: ${fallback.allOutput}")
          }
        }
        "Đã mở $packageName trên TV"
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun setAppEnabled(packageName: String, enable: Boolean): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
        val cmd =
          if (enable) "pm enable $packageName" else "pm disable-user --user 0 $packageName"
        val resp = dadb.shell(cmd)
        if (resp.exitCode != 0) {
          throw IllegalStateException(
            resp.allOutput.ifBlank { "Không đủ quyền thay đổi trạng thái $packageName" }
          )
        }
        if (enable) "Đã bật lại $packageName" else "Đã đóng băng $packageName"
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun clearAppDataAndCache(packageName: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
        val resp = dadb.shell("pm clear $packageName")
        if (resp.exitCode != 0 || !resp.output.contains("Success", ignoreCase = true)) {
          throw IllegalStateException(
            resp.allOutput.ifBlank { "Không thể xóa dữ liệu của $packageName" }
          )
        }
        "Đã xóa bộ nhớ đệm và dữ liệu của $packageName"
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun trimAllTvCaches(): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
        val resp = dadb.shell("pm trim-caches 4G")
        if (resp.exitCode != 0) {
          throw IllegalStateException("Lệnh dọn đệm thất bại: ${resp.allOutput}")
        }
        "Đã dọn sạch bộ nhớ đệm tạm thời trên toàn bộ TV (giữ nguyên đăng nhập)."
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun uninstallApp(packageName: String): Result<String> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
        val resp = dadb.shell("pm uninstall $packageName")
        if (resp.exitCode != 0 || resp.output.contains("Failure", ignoreCase = true)) {
          val fallback = dadb.shell("pm uninstall -k --user 0 $packageName")
          if (fallback.exitCode != 0 || fallback.output.contains("Failure", ignoreCase = true)) {
            throw IllegalStateException(
              "Không thể gỡ $packageName: ${resp.allOutput.ifBlank { fallback.allOutput }}"
            )
          }
          return@runCatching "Đã gỡ cài đặt (user 0) $packageName"
        }
        "Đã gỡ cài đặt hoàn toàn $packageName"
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun installApkFromUri(
    uri: Uri,
    onProgress: (fileName: String, sizeMb: String) -> Unit,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      var tempFile: File? = null
      runCatching {
        val dadb = requireDadb()
        val fileName = resolveFileName(uri, "ung_dung.apk")
        val temp = File(context.cacheDir, "remote_install_${System.currentTimeMillis()}.apk")
        tempFile = temp

        context.contentResolver.openInputStream(uri)?.use { input ->
          FileOutputStream(temp).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Không thể đọc file APK đã chọn từ bộ nhớ điện thoại.")

        val sizeMb = String.format("%.2f MB", temp.length() / (1024.0 * 1024.0))
        onProgress(fileName, sizeMb)

        when (val result = dadb.install(temp, "-r", "-d")) {
          is InstallResult.Success -> "Đã cài đặt thành công \"$fileName\" ($sizeMb) lên TV!"
          is InstallResult.Failure ->
            throw IllegalStateException("TV từ chối cài APK: ${result.reason ?: "Không rõ nguyên nhân"}")
        }
      }.also {
        tempFile?.delete()
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun pushFileFromUri(
    uri: Uri,
    remoteDir: String,
    onProgress: (fileName: String, sizeMb: String) -> Unit,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      var tempFile: File? = null
      runCatching {
        val dadb = requireDadb()
        val fileName = resolveFileName(uri, "tep_gui_${System.currentTimeMillis()}").replace("/", "_")
        val temp = File(context.cacheDir, "push_${System.currentTimeMillis()}_$fileName")
        tempFile = temp

        context.contentResolver.openInputStream(uri)?.use { input ->
          FileOutputStream(temp).use { output -> input.copyTo(output) }
        } ?: throw IllegalStateException("Không thể đọc file đã chọn từ điện thoại.")

        val sizeMb = String.format("%.2f MB", temp.length() / (1024.0 * 1024.0))
        onProgress(fileName, sizeMb)

        val cleanDir = remoteDir.trim().trimEnd('/').ifEmpty { "/sdcard/Download" }
        dadb.shell("mkdir -p \"$cleanDir\"")
        val remotePath = "$cleanDir/$fileName"

        when (val syncResult = dadb.push(temp, remotePath)) {
          is SyncResult.Success -> "Đã gửi \"$fileName\" ($sizeMb) tới $remotePath"
          is SyncResult.Failure ->
            throw IllegalStateException("Gửi file thất bại: ${syncResult.reason}")
        }
      }.also {
        tempFile?.delete()
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun listRemoteFiles(remoteDir: String): Result<List<RemoteTvFile>> =
    withContext(Dispatchers.IO) {
      runCatching {
        withReconnect { dadb ->
          val cleanDir = remoteDir.trim().trimEnd('/').ifEmpty { "/sdcard/Download" }
          val resp = dadb.shell("ls -1p \"$cleanDir\"")
          if (resp.exitCode != 0 && resp.output.isBlank()) {
            throw IllegalStateException("Không mở được thư mục $cleanDir trên TV")
          }
          resp.output
            .lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("ls:") }
            .map { raw ->
              val isDir = raw.endsWith("/")
              val name = raw.removeSuffix("/")
              RemoteTvFile(
                name = name,
                fullPath = "$cleanDir/$name",
                isDirectory = isDir,
              )
            }
            .sortedWith(compareByDescending<RemoteTvFile> { it.isDirectory }.thenBy { it.name.lowercase() })
            .take(40)
            .toList()
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun pullFileToUri(
    remotePath: String,
    destUri: Uri,
  ): Result<String> =
    withContext(Dispatchers.IO) {
      val fileName = remotePath.substringAfterLast('/').ifBlank { "tv_file" }
      val temp = File(context.cacheDir, "pull_${System.currentTimeMillis()}_$fileName")
      runCatching {
        withReconnect { dadb ->
          when (val syncResult = dadb.pull(temp, remotePath)) {
            is SyncResult.Success -> Unit
            is SyncResult.Failure ->
              throw IllegalStateException("Tải file từ TV thất bại: ${syncResult.reason}")
          }
          context.contentResolver.openOutputStream(destUri)?.use { out ->
            FileInputStream(temp).use { input -> input.copyTo(out) }
          } ?: throw IllegalStateException("Không ghi được file vào bộ nhớ điện thoại.")

          "Đã tải về \"$fileName\" từ TV!"
        }
      }.also {
        temp.delete()
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun executeShell(command: String): Result<AdbShellResponse> =
    withContext(Dispatchers.IO) {
      runCatching {
        withReconnect { dadb -> dadb.shell(command) }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  fun detectLocalSubnetPrefix(): String? {
    return runCatching {
      val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
      for (intf in interfaces) {
        if (!intf.isUp || intf.isLoopback) continue
        for (addr in intf.inetAddresses) {
          if (addr is Inet4Address && !addr.isLoopbackAddress) {
            val host = addr.hostAddress ?: continue
            if (host.startsWith("192.168.") || host.startsWith("10.") || host.startsWith("172.")) {
              return host.substringBeforeLast(".")
            }
          }
        }
      }
      null
    }.getOrNull()
  }

  suspend fun scanLanForAdbDevices(port: Int = 5555): Result<List<DiscoveredTvDevice>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val prefix =
          detectLocalSubnetPrefix()
            ?: throw IllegalStateException(
              "Không tìm thấy mạng Wi-Fi LAN. Hãy kết nối điện thoại vào cùng Wi-Fi với TV."
            )

        val semaphore = Semaphore(32)
        coroutineScope {
          (1..254)
            .map { lastOctet ->
              async {
                semaphore.withPermit {
                  val targetIp = "$prefix.$lastOctet"
                  val start = System.currentTimeMillis()
                  try {
                    Socket().use { socket ->
                      socket.connect(InetSocketAddress(targetIp, port), 450)
                      DiscoveredTvDevice(
                        ip = targetIp,
                        port = port,
                        latencyMs = (System.currentTimeMillis() - start).coerceAtLeast(1L),
                      )
                    }
                  } catch (_: Exception) {
                    null
                  }
                }
              }
            }
            .awaitAll()
            .filterNotNull()
            .sortedBy { it.latencyMs }
        }
      }
    }

  private fun resolveFileName(uri: Uri, fallback: String): String {
    context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
      val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
      if (nameIndex >= 0 && cursor.moveToFirst()) {
        return cursor.getString(nameIndex) ?: fallback
      }
    }
    return uri.lastPathSegment?.substringAfterLast('/') ?: fallback
  }

  private fun parsePackageLine(line: String): String? {
    val trimmed = line.trim()
    return if (trimmed.startsWith("package:")) trimmed.removePrefix("package:").trim() else null
  }

  private fun prettifyPackageName(pkg: String): String {
    val tail = pkg.substringAfterLast('.').ifBlank { pkg }
    return tail.replaceFirstChar { it.uppercaseChar() }
  }

  private fun mapAdbErrorToVietnamese(throwable: Throwable): String {
    return when (throwable) {
      is AdbAuthException ->
        "TV đang chờ xác nhận! Hãy nhìn lên màn hình TV và bấm 'Luôn cho phép từ máy tính này' rồi thử kết nối lại."
      is AdbConnectException ->
        "Không thể kết nối tới TV qua cổng 5555. Kiểm tra điện thoại & TV có chung Wi-Fi và đã bật 'Gỡ lỗi qua mạng / ADB' trên TV chưa."
      is AdbTimeoutException ->
        "Kết nối tới TV bị quá thời gian chờ. Có thể bạn chưa bấm 'Cho phép' trên màn hình TV hoặc tín hiệu Wi-Fi yếu."
      is AdbConnectionClosedException ->
        "Phiên kết nối ADB với TV đã bị ngắt. Vui lòng kết nối lại."
      is AdbException ->
        "Lỗi giao thức ADB: ${throwable.message ?: "Không xác định"}"
      else -> throwable.message ?: "Đã xảy ra lỗi không xác định khi giao tiếp với TV."
    }
  }
}
