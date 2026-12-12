package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import dadb.AdbAuthException
import dadb.AdbConnectException
import dadb.AdbConnectionClosedException
import dadb.AdbException
import dadb.AdbKeyPair
import dadb.AdbShellResponse
import dadb.AdbTimeoutException
import dadb.Dadb
import dadb.InstallResult
import dadb.SyncResult
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

class AdbClientManager(private val context: Context) {

  private val connectionMutex = Mutex()
  private val screenCaptureMutex = Mutex()
  private var activeDadb: Dadb? = null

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
          activeDadb?.close()
          activeDadb = null

          val keyPair = getOrCreateKeyPair()
          val dadb = Dadb.create(ip, port, keyPair)
          activeDadb = dadb

          val model = dadb.shell("getprop ro.product.model").output.trim().ifEmpty { "Android TV" }
          val manufacturer =
            dadb.shell("getprop ro.product.manufacturer").output.trim().ifEmpty { "Thiết bị TV" }
          val androidVer =
            dadb.shell("getprop ro.build.version.release").output.trim().ifEmpty { "?" }
          val sdkVer = dadb.shell("getprop ro.build.version.sdk").output.trim().ifEmpty { "?" }
          val wmSize =
            dadb
              .shell("wm size")
              .output
              .lineSequence()
              .firstOrNull { it.contains("Physical size:") }
              ?.substringAfter("Physical size:")
              ?.trim()
              ?: "1920x1080"

          val dims = wmSize.split("x")
          val tvW = dims.getOrNull(0)?.trim()?.toIntOrNull() ?: 1920
          val tvH = dims.getOrNull(1)?.trim()?.toIntOrNull() ?: 1080

          TvDeviceInfo(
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
        }.recoverCatching { throwable ->
          activeDadb?.close()
          activeDadb = null
          throw IllegalStateException(mapAdbErrorToVietnamese(throwable), throwable)
        }
      }
    }

  suspend fun disconnect() =
    withContext(Dispatchers.IO) {
      connectionMutex.withLock {
        runCatching { activeDadb?.shell("rm -f /data/local/tmp/atv_screen.png") }
        runCatching { activeDadb?.close() }
        activeDadb = null
      }
    }

  private fun requireDadb(): Dadb {
    return activeDadb
      ?: throw IllegalStateException("Chưa kết nối tới Android TV. Vui lòng kết nối IP:5555 trước.")
  }

  suspend fun sendKeyEvent(keyCode: Int): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
        val resp = dadb.shell("input keyevent $keyCode")
        if (resp.exitCode != 0) {
          throw IllegalStateException("TV từ chối phím lệnh (mã ${resp.exitCode}): ${resp.allOutput}")
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun sendTap(x: Int, y: Int): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
        val resp = dadb.shell("input tap $x $y")
        if (resp.exitCode != 0) {
          throw IllegalStateException("Không thể chạm tại ($x, $y): ${resp.allOutput}")
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun captureTvScreenBitmap(): Result<Bitmap> =
    withContext(Dispatchers.IO) {
      screenCaptureMutex.withLock {
        val localFile = File(context.cacheDir, "tv_screen_capture.png")
        runCatching {
          val dadb = requireDadb()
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

          BitmapFactory.decodeFile(localFile.absolutePath)
            ?: throw IllegalStateException("Không giải mã được khung hình màn hình TV.")
        }.also {
          localFile.delete()
        }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
      }
    }

  suspend fun sendTextToTv(rawText: String, pressEnter: Boolean): Result<Unit> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
        val escaped =
          rawText
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("'", "\\'")
            .replace(" ", "%s")
            .replace("&", "\\&")
            .replace("<", "\\<")
            .replace(">", "\\>")
            .replace("(", "\\(")
            .replace(")", "\\)")
            .replace(";", "\\;")
        val resp = dadb.shell("input text \"$escaped\"")
        if (resp.exitCode != 0) {
          throw IllegalStateException("Không thể nhập chữ lên TV: ${resp.allOutput}")
        }
        if (pressEnter) {
          dadb.shell("input keyevent 66")
        }
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun listInstalledApps(): Result<List<TvAppInfo>> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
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
        val dadb = requireDadb()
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
        val dadb = requireDadb()
        when (val syncResult = dadb.pull(temp, remotePath)) {
          is SyncResult.Success -> Unit
          is SyncResult.Failure ->
            throw IllegalStateException("Tải file từ TV thất bại: ${syncResult.reason}")
        }
        context.contentResolver.openOutputStream(destUri)?.use { out ->
          FileInputStream(temp).use { input -> input.copyTo(out) }
        } ?: throw IllegalStateException("Không ghi được file vào bộ nhớ điện thoại.")

        "Đã tải về \"$fileName\" từ TV!"
      }.also {
        temp.delete()
      }.recoverCatching { throw IllegalStateException(mapAdbErrorToVietnamese(it), it) }
    }

  suspend fun executeShell(command: String): Result<AdbShellResponse> =
    withContext(Dispatchers.IO) {
      runCatching {
        val dadb = requireDadb()
        dadb.shell(command)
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

        val semaphore = Semaphore(28)
        coroutineScope {
          (1..254)
            .map { lastOctet ->
              async {
                semaphore.withPermit {
                  val targetIp = "$prefix.$lastOctet"
                  val start = System.currentTimeMillis()
                  try {
                    Socket().use { socket ->
                      socket.connect(InetSocketAddress(targetIp, port), 280)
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
