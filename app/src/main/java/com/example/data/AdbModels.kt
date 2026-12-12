package com.example.data

import kotlinx.serialization.Serializable

@Serializable
data class SavedTvDevice(
  val ip: String,
  val port: Int = 5555,
  val name: String = "",
  val lastConnectedAt: Long = 0L,
)

data class DiscoveredTvDevice(
  val ip: String,
  val port: Int = 5555,
  val latencyMs: Long,
)

data class TvDeviceInfo(
  val ip: String,
  val port: Int,
  val model: String,
  val manufacturer: String,
  val androidVersion: String,
  val sdkVersion: String,
  val resolution: String,
  val tvWidth: Int = 1920,
  val tvHeight: Int = 1080,
)

sealed interface TvConnectionState {
  data object Disconnected : TvConnectionState
  data class Connecting(val ip: String, val port: Int) : TvConnectionState
  data class Connected(val device: TvDeviceInfo) : TvConnectionState
  data class Error(val message: String, val needsTvAuthorization: Boolean = false) : TvConnectionState
}

data class TvAppInfo(
  val packageName: String,
  val displayName: String,
  val isSystem: Boolean,
  val isEnabled: Boolean,
)

enum class AppFilterMode(val label: String) {
  ALL("Tất cả"),
  USER("Người dùng"),
  SYSTEM("Hệ thống"),
  DISABLED("Đóng băng"),
}

sealed interface ApkInstallState {
  data object Idle : ApkInstallState
  data class Preparing(val fileName: String) : ApkInstallState
  data class Installing(val fileName: String, val fileSizeMb: String) : ApkInstallState
  data class Success(val fileName: String, val message: String) : ApkInstallState
  data class Failure(val message: String) : ApkInstallState
}

sealed interface FileTransferState {
  data object Idle : FileTransferState
  data class Transferring(val message: String) : FileTransferState
  data class Success(val message: String) : FileTransferState
  data class Failure(val message: String) : FileTransferState
}

data class RemoteTvFile(
  val name: String,
  val fullPath: String,
  val isDirectory: Boolean,
)

data class ShellEntry(
  val id: Long,
  val command: String,
  val output: String,
  val exitCode: Int,
  val timestampText: String,
)

enum class RemoteKeyEvent(
  val keyCode: Int,
  val vietnameseLabel: String,
) {
  POWER(26, "Nguồn TV"),
  SETTINGS(176, "Cài đặt"),
  TV_INPUT(178, "Nguồn vào (HDMI)"),
  MUTE(164, "Tắt tiếng"),
  DPAD_UP(19, "Lên"),
  DPAD_DOWN(20, "Xuống"),
  DPAD_LEFT(21, "Trái"),
  DPAD_RIGHT(22, "Phải"),
  DPAD_CENTER(23, "OK / Chọn"),
  BACK(4, "Quay lại"),
  HOME(3, "Trang chủ"),
  MENU(82, "Menu"),
  VOLUME_UP(24, "Tăng âm lượng"),
  VOLUME_DOWN(25, "Giảm âm lượng"),
  CHANNEL_UP(166, "Kênh tiếp"),
  CHANNEL_DOWN(167, "Kênh trước"),
  MEDIA_REWIND(89, "Tua lùi"),
  MEDIA_PLAY_PAUSE(85, "Phát / Tạm dừng"),
  MEDIA_FAST_FORWARD(90, "Tua tới"),
  APP_SWITCH(187, "Đa nhiệm"),
  VOICE_ASSIST(231, "Mic / Giọng nói"),
}

enum class LiveMirrorMode {
  IDLE,
  VIDEO_H264,
  FRAME_STREAM,
}

