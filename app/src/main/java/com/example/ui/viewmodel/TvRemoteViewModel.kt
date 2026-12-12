package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AdbClientManager
import com.example.data.ApkInstallState
import com.example.data.AppFilterMode
import com.example.data.DiscoveredTvDevice
import com.example.data.RemoteKeyEvent
import com.example.data.SavedTvDevice
import com.example.data.ShellEntry
import com.example.data.TvAppInfo
import com.example.data.TvConnectionState
import com.example.data.TvPreferencesRepository
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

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

  private val _allApps = MutableStateFlow<List<TvAppInfo>>(emptyList())
  private val _appSearchQuery = MutableStateFlow("")
  val appSearchQuery: StateFlow<String> = _appSearchQuery.asStateFlow()

  private val _appFilterMode = MutableStateFlow(AppFilterMode.USER)
  val appFilterMode: StateFlow<AppFilterMode> = _appFilterMode.asStateFlow()

  private val _isLoadingApps = MutableStateFlow(false)
  val isLoadingApps: StateFlow<Boolean> = _isLoadingApps.asStateFlow()

  private val _busyPackage = MutableStateFlow<String?>(null)
  val busyPackage: StateFlow<String?> = _busyPackage.asStateFlow()

  val filteredApps: StateFlow<List<TvAppInfo>> =
    combine(_allApps, _appSearchQuery, _appFilterMode) { apps, query, filter ->
      val q = query.trim().lowercase(Locale.getDefault())
      apps.filter { app ->
        val matchesFilter =
          when (filter) {
            AppFilterMode.ALL -> true
            AppFilterMode.USER -> !app.isSystem
            AppFilterMode.SYSTEM -> app.isSystem
            AppFilterMode.DISABLED -> !app.isEnabled
          }
        val matchesQuery =
          q.isEmpty() ||
            app.packageName.lowercase(Locale.getDefault()).contains(q) ||
            app.displayName.lowercase(Locale.getDefault()).contains(q)
        matchesFilter && matchesQuery
      }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

  private val _apkInstallState = MutableStateFlow<ApkInstallState>(ApkInstallState.Idle)
  val apkInstallState: StateFlow<ApkInstallState> = _apkInstallState.asStateFlow()

  private val _shellEntries = MutableStateFlow<List<ShellEntry>>(emptyList())
  val shellEntries: StateFlow<List<ShellEntry>> = _shellEntries.asStateFlow()

  private val _isRunningShell = MutableStateFlow(false)
  val isRunningShell: StateFlow<Boolean> = _isRunningShell.asStateFlow()

  private val _toastMessages = MutableSharedFlow<String>(extraBufferCapacity = 8)
  val toastMessages = _toastMessages.asSharedFlow()

  private var shellIdCounter = 1L

  fun refreshSubnetHint() {
    _localSubnetHint.value = adbClient.detectLocalSubnetPrefix()
  }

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
          loadInstalledApps()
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
    viewModelScope.launch {
      adbClient.disconnect()
      _connectionState.value = TvConnectionState.Disconnected
      _allApps.value = emptyList()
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

  fun sendRemoteKey(key: RemoteKeyEvent) {
    viewModelScope.launch {
      adbClient.sendKeyEvent(key.keyCode).onFailure { err ->
        _toastMessages.tryEmit(err.message ?: "Không gửi được phím ${key.vietnameseLabel}")
      }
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

  fun updateAppSearch(query: String) {
    _appSearchQuery.value = query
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

  fun runShellCommand(rawCommand: String) {
    val cmd = rawCommand.trim()
    if (cmd.isEmpty()) return
    if (_isRunningShell.value) return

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
