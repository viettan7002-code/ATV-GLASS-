package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.view.Surface
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdbClientManager
import com.example.data.ApkInstallState
import com.example.data.AppFilterMode
import com.example.data.DiscoveredTvDevice
import com.example.data.FileTransferState
import com.example.data.LiveMirrorMode
import com.example.data.RemoteKeyEvent
import com.example.data.RemoteTvFile
import com.example.data.SavedTvDevice
import com.example.data.ShellEntry
import com.example.data.TvAppInfo
import com.example.data.TvConnectionState
import com.example.data.TvLiveMirrorController
import com.example.data.TvPreferencesRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class TvRemoteViewModel(application: Application) : AndroidViewModel(application) {

  private val adbClient = AdbClientManager(application.applicationContext)
  private val prefsRepo = TvPreferencesRepository(application.applicationContext)

  private val _connectionState = MutableStateFlow<TvConnectionState>(TvConnectionState.Disconnected)
  val connectionState: StateFlow<TvConnectionState> = _connectionState.asStateFlow()

  val savedDevices: StateFlow<List<SavedTvDevice>> =
    prefsRepo.savedDevicesFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  val lastIp: StateFlow<String> =
    prefsRepo.lastIpFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "")

  val lastPort: StateFlow<String> =
    prefsRepo.lastPortFlow.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), "5555")

  private val _discoveredDevices = MutableStateFlow<List<DiscoveredTvDevice>>(emptyList())
  val discoveredDevices: StateFlow<List<DiscoveredTvDevice>> = _discoveredDevices.asStateFlow()

  private val _isScanningLan = MutableStateFlow(false)
  val isScanningLan: StateFlow<Boolean> = _isScanningLan.asStateFlow()

  private val _localSubnetHint = MutableStateFlow<String?>(adbClient.detectLocalSubnetPrefix())
  val localSubnetHint: StateFlow<String?> = _localSubnetHint.asStateFlow()

  // Màn hình TV trực tiếp
  private val _tvScreenBitmap = MutableStateFlow<Bitmap?>(null)
  val tvScreenBitmap: StateFlow<Bitmap?> = _tvScreenBitmap.asStateFlow()

  private val _isMirroringLive = MutableStateFlow(false)
  val isMirroringLive: StateFlow<Boolean> = _isMirroringLive.asStateFlow()

  private val _liveMirrorMode = MutableStateFlow(LiveMirrorMode.IDLE)
  val liveMirrorMode: StateFlow<LiveMirrorMode> = _liveMirrorMode.asStateFlow()

  private val _hasRenderedVideoFrame = MutableStateFlow(false)
  val hasRenderedVideoFrame: StateFlow<Boolean> = _hasRenderedVideoFrame.asStateFlow()

  private val _videoAspectRatio = MutableStateFlow(16f / 9f)
  val videoAspectRatio: StateFlow<Float> = _videoAspectRatio.asStateFlow()

  private val _isCapturingFrame = MutableStateFlow(false)
  val isCapturingFrame: StateFlow<Boolean> = _isCapturingFrame.asStateFlow()

  private val _mirrorError = MutableStateFlow<String?>(null)
  val mirrorError: StateFlow<String?> = _mirrorError.asStateFlow()

  private var liveMirrorJob: Job? = null

  private val liveMirrorController =
    TvLiveMirrorController(
      adbClient = adbClient,
      scope = viewModelScope,
      onVideoSizeChanged = { w, h ->
        if (w > 0 && h > 0) {
          _videoAspectRatio.value = (w.toFloat() / h.toFloat()).coerceIn(0.5f, 2.5f)
        }
      },
      onFirstFrameRendered = {
        _hasRenderedVideoFrame.value = true
        _isCapturingFrame.value = false
        _mirrorError.value = null
      },
      onFallbackToFrameMode = { _ ->
        if (_isMirroringLive.value) {
          startFastFrameMirrorLoop()
        }
      },
    )

  // Ứng dụng TV (đã bỏ ô tìm kiếm, chỉ giữ lọc gọn)
  private val _allApps = MutableStateFlow<List<TvAppInfo>>(emptyList())
  private val _appFilterMode = MutableStateFlow(AppFilterMode.USER)
  val appFilterMode: StateFlow<AppFilterMode> = _appFilterMode.asStateFlow()

  private val _isLoadingApps = MutableStateFlow(false)
  val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

  private val _busyPackage = MutableStateFlow<String?>(null)
  val busyPackage: StateFlow<String?> = _busyPackage.asStateFlow()

  val filteredApps: StateFlow<List<TvAppInfo>> =
    combine(_allApps, _appFilterMode) { apps, filter ->
      apps.filter { app ->
        when (filter) {
          AppFilterMode.ALL -> true
          AppFilterMode.USER -> !app.isSystem
          AppFilterMode.SYSTEM -> app.isSystem
          AppFilterMode.DISABLED -> !app.isEnabled
        }
      }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val _apkInstallState = MutableStateFlow<ApkInstallState>(ApkInstallState.Idle)
  val apkInstallState: StateFlow<ApkInstallState> = _apkInstallState.asStateFlow()

  // Truyền tải file
  private val _fileTransferState = MutableStateFlow<FileTransferState>(FileTransferState.Idle)
  val fileTransferState: StateFlow<FileTransferState> = _fileTransferState.asStateFlow()

  private val _remoteDir = MutableStateFlow("/sdcard/Download")
  val remoteDir: StateFlow<String> = _remoteDir.asStateFlow()

  private val _remoteFiles = MutableStateFlow<List<RemoteTvFile>>(emptyList())
  val remoteFiles: StateFlow<List<RemoteTvFile>> = _remoteFiles.asStateFlow()

  private val _isLoadingRemoteFiles = MutableStateFlow(false)
  val isLoadingRemoteFiles: StateFlow<Boolean> = _isLoadingRemoteFiles.asStateFlow()

  private val _shellEntries = MutableStateFlow<List<ShellEntry>>(emptyList())
  val shellEntries: StateFlow<List<ShellEntry>> = _shellEntries.asStateFlow()

  private val _isRunningShell = MutableStateFlow(false)
  val isRunningShell: StateFlow<Boolean> = _isRunningShell.asStateFlow()

  private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val toastMessages = _toastMessages.asSharedFlow()

  private val _openKeyboardEvents = MutableSharedFlow<String>(extraBufferCapacity = 4)
  val openKeyboardEvents = _openKeyboardEvents.asSharedFlow()

  private val textSyncMutex = Mutex()
  private var confirmedTvText = ""

  private var shellIdCounter = 1L
  private var connectJob: Job? = null
  private var keyboardCheckJob: Job? = null

  fun connectToTv(ipRaw: String, portRaw: String, customName: String = "") {
    val ip = ipRaw.trim()
    val port = portRaw.trim().toIntOrNull() ?: 5555

    if (!isValidIpv4OrHost(ip)) {
      _connectionState.value =
        TvConnectionState.Error("Địa chỉ IP không hợp lệ. Ví dụ đúng: 192.168.1.50")
      return
    }
    if (port !in 1..65535) {
      _connectionState.value =
        TvConnectionState.Error("Cổng (Port) phải nằm trong khoảng 1 đến 65535 (mặc định 5555).")
      return
    }

    connectJob?.cancel()
    stopLiveMirroring()

    connectJob =
      viewModelScope.launch {
        _connectionState.value = TvConnectionState.Connecting(ip, port)
        val result = adbClient.connect(ip, port)
        result.fold(
          onSuccess = { info ->
            _connectionState.value = TvConnectionState.Connected(info)
            val label = customName.trim().ifEmpty { "${info.manufacturer} ${info.model}".trim() }
            prefsRepo.saveOrUpdateDevice(
              SavedTvDevice(
                ip = ip,
                port = port,
                name = label,
                lastConnectedAt = System.currentTimeMillis(),
              )
            )
            _toastMessages.tryEmit("Đã kết nối tới $label ($ip:$port)")

            // Tải tuần tự để tránh nghẽn luồng ADB trên TV cấu hình thấp
            _isLoadingApps.value = true
            adbClient.listInstalledApps().onSuccess { _allApps.value = it }
            _isLoadingApps.value = false

            _isLoadingRemoteFiles.value = true
            adbClient.listRemoteFiles(_remoteDir.value).onSuccess { _remoteFiles.value = it }
            _isLoadingRemoteFiles.value = false
          },
          onFailure = { error ->
            val msg = error.message ?: "Không thể kết nối tới $ip:$port"
            val needsAuth = msg.contains("Luôn cho phép", ignoreCase = true)
            _connectionState.value = TvConnectionState.Error(msg, needsTvAuthorization = needsAuth)
          },
        )
      }
  }

  fun disconnectTv() {
    stopLiveMirroring()
    viewModelScope.launch {
      adbClient.disconnect()
      _connectionState.value = TvConnectionState.Disconnected
      _allApps.value = emptyList()
      _remoteFiles.value = emptyList()
      _tvScreenBitmap.value = null
      _mirrorError.value = null
      _toastMessages.tryEmit("Đã ngắt kết nối với TV")
    }
  }

  fun removeSavedDevice(ip: String, port: Int) {
    viewModelScope.launch { prefsRepo.removeDevice(ip, port) }
  }

  fun scanLanDevices(portRaw: String) {
    val port = portRaw.trim().toIntOrNull() ?: 5555
    if (_isScanningLan.value) return
    viewModelScope.launch {
      _isScanningLan.value = true
      _localSubnetHint.value = adbClient.detectLocalSubnetPrefix()
      adbClient.scanLanForAdbDevices(port).fold(
        onSuccess = { devices ->
          _discoveredDevices.value = devices
          if (devices.isEmpty()) {
            _toastMessages.tryEmit(
              "Không tìm thấy TV nào đang mở cổng $port trong mạng LAN."
            )
          } else {
            _toastMessages.tryEmit("Tìm thấy ${devices.size} thiết bị đang mở cổng $port.")
          }
        },
        onFailure = { err ->
          _toastMessages.tryEmit(err.message ?: "Không thể quét mạng LAN.")
        },
      )
      _isScanningLan.value = false
    }
  }

  // --- Màn hình TV trực tiếp ---
  fun attachMirrorSurface(surface: Surface) {
    liveMirrorController.attachSurface(surface)
  }

  fun detachMirrorSurface(surface: Surface) {
    liveMirrorController.detachSurface(surface)
  }

  fun toggleLiveMirroring() {
    if (_isMirroringLive.value) {
      stopLiveMirroring()
    } else {
      startLiveMirroring()
    }
  }

  private var initialPreviewJob: Job? = null

  fun startLiveMirroring() {
    val connected = _connectionState.value as? TvConnectionState.Connected ?: return
    if (_isMirroringLive.value) return

    liveMirrorJob?.cancel()
    liveMirrorJob = null
    initialPreviewJob?.cancel()
    _isMirroringLive.value = true
    _mirrorError.value = null
    _hasRenderedVideoFrame.value = false
    _isCapturingFrame.value = true
    if (connected.device.tvHeight > 0) {
      _videoAspectRatio.value =
        (connected.device.tvWidth.toFloat() / connected.device.tvHeight.toFloat()).coerceIn(0.5f, 2.5f)
    }
    _liveMirrorMode.value = LiveMirrorMode.VIDEO_H264
    liveMirrorController.start(connected.device.tvWidth, connected.device.tvHeight)

    // Nếu TV đang đứng hình lúc mới mở, chỉ lấy ảnh dự phòng nếu H.264 chưa vẽ sau 1.35s
    if (_tvScreenBitmap.value == null) {
      initialPreviewJob =
        viewModelScope.launch {
          delay(1_350L)
          if (
            _isMirroringLive.value &&
              _liveMirrorMode.value == LiveMirrorMode.VIDEO_H264 &&
              !_hasRenderedVideoFrame.value &&
              _tvScreenBitmap.value == null
          ) {
            adbClient.captureTvScreenBitmap(highRes = false).onSuccess { bmp ->
              if (_tvScreenBitmap.value == null) {
                _tvScreenBitmap.value = bmp
              }
            }
          }
        }
    }
  }

  private fun startFastFrameMirrorLoop() {
    if (!_isMirroringLive.value || _connectionState.value !is TvConnectionState.Connected) return
    if (liveMirrorJob?.isActive == true) return
    liveMirrorController.stop()
    _liveMirrorMode.value = LiveMirrorMode.FRAME_STREAM
    _hasRenderedVideoFrame.value = false
    _mirrorError.value = null

    liveMirrorJob =
      viewModelScope.launch {
        var consecutiveErrors = 0
        while (
          isActive &&
            _isMirroringLive.value &&
            _liveMirrorMode.value == LiveMirrorMode.FRAME_STREAM
        ) {
          if (adbClient.shouldYieldFrameStream()) {
            delay(50L)
            continue
          }
          if (_tvScreenBitmap.value == null) {
            _isCapturingFrame.value = true
          }
          adbClient.captureTvScreenBitmap(highRes = false).fold(
            onSuccess = { bmp ->
              consecutiveErrors = 0
              _tvScreenBitmap.value = bmp
              _mirrorError.value = null
              _isCapturingFrame.value = false
            },
            onFailure = { err ->
              consecutiveErrors++
              _isCapturingFrame.value = false
              if (consecutiveErrors >= 3 || _connectionState.value !is TvConnectionState.Connected) {
                _mirrorError.value = err.message ?: "Không đọc được màn hình TV"
                _isMirroringLive.value = false
                _liveMirrorMode.value = LiveMirrorMode.IDLE
              }
            },
          )
          if (_isMirroringLive.value && consecutiveErrors > 0) {
            delay(160L)
          }
        }
      }
  }

  fun stopLiveMirroring() {
    _isMirroringLive.value = false
    _liveMirrorMode.value = LiveMirrorMode.IDLE
    _hasRenderedVideoFrame.value = false
    _isCapturingFrame.value = false
    initialPreviewJob?.cancel()
    initialPreviewJob = null
    liveMirrorController.stop()
    liveMirrorJob?.cancel()
    liveMirrorJob = null
  }

  fun captureSingleFrame() {
    if (_connectionState.value !is TvConnectionState.Connected || _isCapturingFrame.value) return
    viewModelScope.launch {
      _isCapturingFrame.value = true
      _mirrorError.value = null
      adbClient.captureTvScreenBitmap(highRes = true).fold(
        onSuccess = { bmp -> _tvScreenBitmap.value = bmp },
        onFailure = { err -> _mirrorError.value = err.message ?: "Lỗi chụp màn hình TV" },
      )
      _isCapturingFrame.value = false
    }
  }

  private fun scheduleTvKeyboardFocusCheck() {
    keyboardCheckJob?.cancel()
    keyboardCheckJob =
      viewModelScope.launch {
        delay(280L)
        if (!isActive || _connectionState.value !is TvConnectionState.Connected) return@launch
        if (adbClient.isTvTextInputFocused()) {
          adbClient.suppressTvSoftKeyboard(true)
          val tvText = adbClient.readFocusedTvInputText().orEmpty()
          textSyncMutex.withLock {
            confirmedTvText = tvText
          }
          _openKeyboardEvents.tryEmit(tvText)
        }
      }
  }

  fun openKeyboardWithTvSync() {
    if (_connectionState.value !is TvConnectionState.Connected) {
      _openKeyboardEvents.tryEmit("")
      return
    }
    keyboardCheckJob?.cancel()
    keyboardCheckJob =
      viewModelScope.launch {
        adbClient.suppressTvSoftKeyboard(true)
        val tvText =
          if (adbClient.isTvTextInputFocused()) {
            adbClient.readFocusedTvInputText().orEmpty()
          } else {
            ""
          }
        textSyncMutex.withLock {
          confirmedTvText = tvText
        }
        _openKeyboardEvents.tryEmit(tvText)
      }
  }

  fun onPhoneKeyboardClosed() {
    if (_connectionState.value !is TvConnectionState.Connected) return
    viewModelScope.launch {
      adbClient.suppressTvSoftKeyboard(false)
    }
  }

  fun sendScreenTap(normalizedX: Float, normalizedY: Float) {
    val state = _connectionState.value as? TvConnectionState.Connected ?: return
    val x = (normalizedX.coerceIn(0f, 1f) * state.device.tvWidth).toInt()
    val y = (normalizedY.coerceIn(0f, 1f) * state.device.tvHeight).toInt()
    keyboardCheckJob?.cancel()
    viewModelScope.launch {
      adbClient.sendTap(x, y).fold(
        onSuccess = {
          if (!_isMirroringLive.value) {
            delay(250L)
            captureSingleFrame()
          }
          scheduleTvKeyboardFocusCheck()
        },
        onFailure = { err -> _toastMessages.tryEmit(err.message ?: "Không gửi được thao tác chạm") },
      )
    }
  }

  fun sendRemoteKey(key: RemoteKeyEvent) {
    keyboardCheckJob?.cancel()
    viewModelScope.launch {
      adbClient.sendKeyEvent(key.keyCode).fold(
        onSuccess = {
          if (key == RemoteKeyEvent.DPAD_CENTER) {
            scheduleTvKeyboardFocusCheck()
          }
        },
        onFailure = { err ->
          _toastMessages.tryEmit(err.message ?: "Không gửi được phím ${key.vietnameseLabel}")
        },
      )
    }
  }

  fun clearBackgroundApps() {
    if (_connectionState.value !is TvConnectionState.Connected) return
    viewModelScope.launch {
      adbClient.clearBackgroundApps().fold(
        onSuccess = { msg -> _toastMessages.tryEmit(msg) },
        onFailure = { err -> _toastMessages.tryEmit(err.message ?: "Không thể xóa đa nhiệm TV") },
      )
    }
  }

  fun syncLiveTvText(newText: String) {
    if (_connectionState.value !is TvConnectionState.Connected) return
    viewModelScope.launch {
      textSyncMutex.withLock {
        if (newText == confirmedTvText) return@withLock
        val result = adbClient.syncTextDiffToTv(confirmedTvText, newText, pressEnter = false)
        result.fold(
          onSuccess = {
            confirmedTvText = newText
          },
          onFailure = { err ->
            _toastMessages.tryEmit(err.message ?: "Lỗi đồng bộ chữ lên TV")
          },
        )
      }
    }
  }

  fun commitTvText(newText: String, pressEnter: Boolean) {
    if (_connectionState.value !is TvConnectionState.Connected) return
    viewModelScope.launch {
      textSyncMutex.withLock {
        val shouldSendEnter = pressEnter && adbClient.isTvTextInputFocused()
        val result = adbClient.syncTextDiffToTv(confirmedTvText, newText, pressEnter = shouldSendEnter)
        result.fold(
          onSuccess = {
            confirmedTvText = if (shouldSendEnter) "" else newText
            _toastMessages.tryEmit(
              if (shouldSendEnter) "Đã gửi chữ và xác nhận trên TV" else "Đã đồng bộ chữ lên ô nhập TV"
            )
          },
          onFailure = { err -> _toastMessages.tryEmit(err.message ?: "Lỗi gửi chữ lên TV") },
        )
      }
      adbClient.suppressTvSoftKeyboard(false)
    }
  }

  fun sendTextInput(text: String, pressEnter: Boolean) {
    if (text.isBlank()) {
      _toastMessages.tryEmit("Vui lòng nhập nội dung cần gửi lên TV.")
      return
    }
    viewModelScope.launch {
      adbClient.sendTextToTv(text, pressEnter).fold(
        onSuccess = { _toastMessages.tryEmit("Đã gửi chữ lên màn hình TV") },
        onFailure = { err -> _toastMessages.tryEmit(err.message ?: "Lỗi gửi chữ lên TV") },
      )
    }
  }

  fun updateAppFilter(mode: AppFilterMode) {
    _appFilterMode.value = mode
  }

  fun loadInstalledApps() {
    if (_connectionState.value !is TvConnectionState.Connected) return
    viewModelScope.launch {
      _isLoadingApps.value = true
      adbClient.listInstalledApps().fold(
        onSuccess = { apps -> _allApps.value = apps },
        onFailure = { err ->
          _toastMessages.tryEmit(err.message ?: "Không tải được danh sách ứng dụng TV.")
        },
      )
      _isLoadingApps.value = false
    }
  }

  fun launchApp(packageName: String) {
    viewModelScope.launch {
      _busyPackage.value = packageName
      adbClient.launchApp(packageName).fold(
        onSuccess = { msg -> _toastMessages.tryEmit(msg) },
        onFailure = { err -> _toastMessages.tryEmit(err.message ?: "Lỗi mở ứng dụng") },
      )
      _busyPackage.value = null
    }
  }

  fun toggleAppFreeze(app: TvAppInfo) {
    val targetEnable = !app.isEnabled
    viewModelScope.launch {
      _busyPackage.value = app.packageName
      adbClient.setAppEnabled(app.packageName, targetEnable).fold(
        onSuccess = { msg ->
          _allApps.value =
            _allApps.value.map {
              if (it.packageName == app.packageName) it.copy(isEnabled = targetEnable) else it
            }
          _toastMessages.tryEmit(msg)
        },
        onFailure = { err -> _toastMessages.tryEmit(err.message ?: "Thao tác thất bại") },
      )
      _busyPackage.value = null
    }
  }

  fun clearAppCacheAndData(packageName: String) {
    viewModelScope.launch {
      _busyPackage.value = packageName
      adbClient.clearAppDataAndCache(packageName).fold(
        onSuccess = { msg -> _toastMessages.tryEmit(msg) },
        onFailure = { err -> _toastMessages.tryEmit(err.message ?: "Không thể xóa đệm ứng dụng") },
      )
      _busyPackage.value = null
    }
  }

  fun trimAllTvCaches() {
    viewModelScope.launch {
      adbClient.trimAllTvCaches().fold(
        onSuccess = { msg -> _toastMessages.tryEmit(msg) },
        onFailure = { err -> _toastMessages.tryEmit(err.message ?: "Không thể dọn đệm TV") },
      )
    }
  }

  fun uninstallApp(packageName: String) {
    viewModelScope.launch {
      _busyPackage.value = packageName
      adbClient.uninstallApp(packageName).fold(
        onSuccess = { msg ->
          _allApps.value = _allApps.value.filterNot { it.packageName == packageName }
          _toastMessages.tryEmit(msg)
        },
        onFailure = { err -> _toastMessages.tryEmit(err.message ?: "Không thể gỡ cài đặt") },
      )
      _busyPackage.value = null
    }
  }

  fun installApkFromUri(uri: Uri) {
    if (_connectionState.value !is TvConnectionState.Connected) {
      _apkInstallState.value =
        ApkInstallState.Failure("Hãy kết nối với Android TV trước khi cài đặt APK từ xa.")
      return
    }
    viewModelScope.launch {
      _apkInstallState.value = ApkInstallState.Preparing("Đang chuẩn bị file APK...")
      val result =
        adbClient.installApkFromUri(uri) { fileName, sizeMb ->
          _apkInstallState.value = ApkInstallState.Installing(fileName, sizeMb)
        }
      result.fold(
        onSuccess = { msg ->
          val fileName = msg.substringAfter("\"").substringBefore("\"").ifEmpty { "APK" }
          _apkInstallState.value = ApkInstallState.Success(fileName, msg)
          loadInstalledApps()
        },
        onFailure = { err ->
          _apkInstallState.value =
            ApkInstallState.Failure(err.message ?: "Cài đặt APK từ xa thất bại.")
        },
      )
    }
  }

  fun resetApkState() {
    _apkInstallState.value = ApkInstallState.Idle
  }

  // --- Truyền tải file ---
  fun changeRemoteDir(dir: String) {
    _remoteDir.value = dir
    loadRemoteFiles(dir)
  }

  fun loadRemoteFiles(dir: String = _remoteDir.value) {
    if (_connectionState.value !is TvConnectionState.Connected) return
    viewModelScope.launch {
      _isLoadingRemoteFiles.value = true
      adbClient.listRemoteFiles(dir).fold(
        onSuccess = { files -> _remoteFiles.value = files },
        onFailure = { err ->
          _toastMessages.tryEmit(err.message ?: "Không đọc được thư mục trên TV")
        },
      )
      _isLoadingRemoteFiles.value = false
    }
  }

  fun pushFileToTv(uri: Uri) {
    if (_connectionState.value !is TvConnectionState.Connected) {
      _fileTransferState.value =
        FileTransferState.Failure("Vui lòng kết nối Android TV trước khi truyền file.")
      return
    }
    val targetDir = _remoteDir.value
    viewModelScope.launch {
      _fileTransferState.value = FileTransferState.Transferring("Đang chuẩn bị file...")
      adbClient.pushFileFromUri(uri, targetDir) { fileName, sizeMb ->
        _fileTransferState.value =
          FileTransferState.Transferring("Đang gửi \"$fileName\" ($sizeMb) sang TV...")
      }.fold(
        onSuccess = { msg ->
          _fileTransferState.value = FileTransferState.Success(msg)
          loadRemoteFiles(targetDir)
        },
        onFailure = { err ->
          _fileTransferState.value =
            FileTransferState.Failure(err.message ?: "Không thể truyền file sang TV.")
        },
      )
    }
  }

  fun pullFileFromTv(remotePath: String, destUri: Uri) {
    if (_connectionState.value !is TvConnectionState.Connected) return
    val name = remotePath.substringAfterLast('/')
    viewModelScope.launch {
      _fileTransferState.value = FileTransferState.Transferring("Đang tải \"$name\" từ TV về máy...")
      adbClient.pullFileToUri(remotePath, destUri).fold(
        onSuccess = { msg -> _fileTransferState.value = FileTransferState.Success(msg) },
        onFailure = { err ->
          _fileTransferState.value =
            FileTransferState.Failure(err.message ?: "Không thể tải file từ TV.")
        },
      )
    }
  }

  fun resetFileTransferState() {
    _fileTransferState.value = FileTransferState.Idle
  }

  fun runShellCommand(rawCommand: String) {
    val cmd = rawCommand.trim()
    if (cmd.isEmpty() || _isRunningShell.value) return

    viewModelScope.launch {
      _isRunningShell.value = true
      val timestamp = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
      adbClient.executeShell(cmd).fold(
        onSuccess = { resp ->
          val combined = resp.allOutput.trim().ifEmpty { "(Lệnh đã chạy xong, không có văn bản trả về)" }
          val entry =
            ShellEntry(
              id = shellIdCounter++,
              command = cmd,
              output = combined,
              exitCode = resp.exitCode,
              timestampText = timestamp,
            )
          _shellEntries.value = listOf(entry) + _shellEntries.value.take(39)
        },
        onFailure = { err ->
          val entry =
            ShellEntry(
              id = shellIdCounter++,
              command = cmd,
              output = err.message ?: "Lỗi thực thi lệnh Shell",
              exitCode = -1,
              timestampText = timestamp,
            )
          _shellEntries.value = listOf(entry) + _shellEntries.value.take(39)
        },
      )
      _isRunningShell.value = false
    }
  }

  fun clearShellHistory() {
    _shellEntries.value = emptyList()
  }

  override fun onCleared() {
    super.onCleared()
    stopLiveMirroring()
    viewModelScope.launch { adbClient.disconnect() }
  }

  private fun isValidIpv4OrHost(value: String): Boolean {
    if (value.isBlank()) return false
    val ipv4Regex =
      Regex("^((25[0-5]|2[0-4]\\d|[01]?\\d\\d?)\\.){3}(25[0-5]|2[0-4]\\d|[01]?\\d\\d?)$")
    val hostRegex = Regex("^[a-zA-Z0-9.-]+$")
    return ipv4Regex.matches(value) || hostRegex.matches(value)
  }
}
