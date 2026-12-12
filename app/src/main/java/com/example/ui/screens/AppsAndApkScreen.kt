package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Android
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ApkInstallState
import com.example.data.AppFilterMode
import com.example.data.FileTransferState
import com.example.data.RemoteTvFile
import com.example.data.TvAppInfo
import com.example.data.TvConnectionState
import com.example.ui.components.CollapsibleGuideCard
import com.example.ui.components.ConfirmDangerDialog
import com.example.ui.components.GlassActionButton
import com.example.ui.components.GlassCard
import com.example.ui.components.HelpQuestionButton
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassFillBase
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private sealed interface PendingAppAction {
  data class FreezeToggle(val app: TvAppInfo) : PendingAppAction
  data class ClearCache(val app: TvAppInfo) : PendingAppAction
  data class Uninstall(val app: TvAppInfo) : PendingAppAction
}

private val QuickTvFolders =
  listOf(
    "/sdcard/Download" to "Download",
    "/sdcard/Movies" to "Phim",
    "/sdcard/Pictures" to "Ảnh",
    "/sdcard/Documents" to "Tài liệu",
  )

@Composable
fun AppsAndApkScreen(
  connectionState: TvConnectionState,
  apps: List<TvAppInfo>,
  filterMode: AppFilterMode,
  isLoadingApps: Boolean,
  busyPackage: String?,
  apkInstallState: ApkInstallState,
  fileTransferState: FileTransferState,
  remoteDir: String,
  remoteFiles: List<RemoteTvFile>,
  isLoadingRemoteFiles: Boolean,
  onFilterChange: (AppFilterMode) -> Unit,
  onRefreshApps: () -> Unit,
  onPickApkUri: (Uri) -> Unit,
  onResetApkState: () -> Unit,
  onTrimAllCaches: () -> Unit,
  onChangeRemoteDir: (String) -> Unit,
  onRefreshRemoteFiles: () -> Unit,
  onPushFileUri: (Uri) -> Unit,
  onPullRemoteFile: (remotePath: String, destUri: Uri) -> Unit,
  onResetFileTransferState: () -> Unit,
  onLaunchApp: (String) -> Unit,
  onToggleFreeze: (TvAppInfo) -> Unit,
  onClearAppCache: (String) -> Unit,
  onUninstallApp: (String) -> Unit,
  onGoToConnect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isConnected = connectionState is TvConnectionState.Connected
  var pendingAction by remember { mutableStateOf<PendingAppAction?>(null) }
  var pendingPullRemotePath by remember { mutableStateOf<String?>(null) }

  val apkPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) onPickApkUri(uri)
    }

  val pushFileLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) onPushFileUri(uri)
    }

  val pullCreateDocLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { destUri ->
      val source = pendingPullRemotePath
      pendingPullRemotePath = null
      if (destUri != null && source != null) {
        onPullRemoteFile(source, destUri)
      }
    }

  pendingAction?.let { action ->
    when (action) {
      is PendingAppAction.FreezeToggle -> {
        val freezing = action.app.isEnabled
        ConfirmDangerDialog(
          title = if (freezing) "Đóng băng ứng dụng?" else "Mở lại ứng dụng?",
          message =
            if (freezing) {
              "Ứng dụng ${action.app.packageName} sẽ bị tạm khóa (pm disable-user). " +
                if (action.app.isSystem) {
                  "CẢNH BÁO: Đây là ứng dụng HỆ THỐNG, đóng băng nhầm gói lõi có thể khiến TV lỗi!"
                } else {
                  "Có thể mở lại ở mục Đóng băng."
                }
            } else {
              "Ứng dụng ${action.app.packageName} sẽ hoạt động bình thường trở lại."
            },
          confirmLabel = if (freezing) "Đóng băng" else "Mở lại",
          onConfirm = {
            onToggleFreeze(action.app)
            pendingAction = null
          },
          onDismiss = { pendingAction = null },
        )
      }
      is PendingAppAction.ClearCache -> {
        ConfirmDangerDialog(
          title = "Xóa bộ nhớ đệm & dữ liệu?",
          message =
            "Lệnh 'pm clear' sẽ xóa bộ nhớ đệm và dữ liệu đăng nhập của ${action.app.packageName}.",
          confirmLabel = "Xóa sạch",
          onConfirm = {
            onClearAppCache(action.app.packageName)
            pendingAction = null
          },
          onDismiss = { pendingAction = null },
        )
      }
      is PendingAppAction.Uninstall -> {
        ConfirmDangerDialog(
          title = "Gỡ cài đặt ứng dụng?",
          message = "Bạn sắp gỡ ${action.app.packageName} khỏi Android TV.",
          confirmLabel = "Gỡ cài đặt",
          onConfirm = {
            onUninstallApp(action.app.packageName)
            pendingAction = null
          },
          onDismiss = { pendingAction = null },
        )
      }
    }
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      // 1. Thẻ Cài APK từ xa + Dọn đệm gọn gàng
      item {
        GlassCard(
          highlighted = apkInstallState is ApkInstallState.Installing,
          modifier = Modifier.fillMaxWidth(),
          contentPadding = PaddingValues(14.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.InstallMobile,
                contentDescription = null,
                tint = AccentCyan,
              )
              Text(
                text = "Cài APK & Dọn đệm TV",
                style = MaterialTheme.typography.titleMedium,
              )
            }
            HelpQuestionButton(
              title = "Cài APK từ xa & Dọn bộ nhớ đệm",
              steps =
                listOf(
                  "Nhấn 'Cài APK lên TV' để chọn file .apk từ điện thoại, ứng dụng sẽ đẩy sang TV và cài đặt tự động qua Wi-Fi.",
                  "Nhấn 'Dọn đệm TV' để chạy lệnh pm trim-caches xóa rác bộ nhớ đệm toàn TV mà không làm mất tài khoản đăng nhập.",
                ),
              safetyNote =
                "Chỉ cài file APK từ nguồn tin cậy. Một số TV yêu cầu bật 'Nguồn không xác định' trên TV.",
              testTag = "help_apk_install_button",
            )
          }

          if (apkInstallState !is ApkInstallState.Idle) {
            Spacer(modifier = Modifier.height(8.dp))
            when (apkInstallState) {
              is ApkInstallState.Preparing -> {
                Text(text = apkInstallState.fileName, style = MaterialTheme.typography.bodyMedium)
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                  modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                  color = AccentCyan,
                )
              }
              is ApkInstallState.Installing -> {
                Text(
                  text = "Đang cài ${apkInstallState.fileName} (${apkInstallState.fileSizeMb})...",
                  style = MaterialTheme.typography.bodyMedium,
                  color = AccentCyan,
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                  modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                  color = AccentCyan,
                )
              }
              is ApkInstallState.Success -> {
                Text(
                  text = apkInstallState.message,
                  style = MaterialTheme.typography.bodyMedium,
                  color = StatusConnected,
                )
              }
              is ApkInstallState.Failure -> {
                Text(
                  text = apkInstallState.message,
                  style = MaterialTheme.typography.bodyMedium,
                  color = StatusError,
                )
              }
              ApkInstallState.Idle -> Unit
            }
          }

          Spacer(modifier = Modifier.height(10.dp))
          val isBusyApk =
            apkInstallState is ApkInstallState.Preparing ||
              apkInstallState is ApkInstallState.Installing

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            GlassActionButton(
              onClick = {
                apkPickerLauncher.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
              },
              enabled = isConnected && !isBusyApk,
              accent = true,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              modifier = Modifier.weight(1.3f).testTag("pick_apk_button"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.UploadFile,
                  contentDescription = null,
                  tint = AccentCyan,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = if (isBusyApk) "Đang cài..." else "Cài APK lên TV",
                  style = MaterialTheme.typography.labelLarge,
                  color = TextPrimary,
                )
              }
            }
            GlassActionButton(
              onClick = onTrimAllCaches,
              enabled = isConnected,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              modifier = Modifier.weight(1f).testTag("trim_all_caches_button"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.CleaningServices,
                  contentDescription = null,
                  tint = AccentIndigo,
                  modifier = Modifier.size(17.dp),
                )
                Text(
                  text = "Dọn đệm TV",
                  style = MaterialTheme.typography.labelLarge,
                  color = TextPrimary,
                )
              }
            }
          }
          if (apkInstallState is ApkInstallState.Success || apkInstallState is ApkInstallState.Failure) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Đóng thông báo",
              style = MaterialTheme.typography.labelMedium,
              color = TextMuted,
              modifier = Modifier.clickable { onResetApkState() }.padding(vertical = 4.dp),
            )
          }
        }
      }

      // 2. Tính năng Truyền tải File hai chiều (Điện thoại <-> TV)
      item {
        GlassCard(
          highlighted = fileTransferState is FileTransferState.Transferring,
          modifier = Modifier.fillMaxWidth(),
          contentPadding = PaddingValues(14.dp),
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.SwapHoriz,
                contentDescription = null,
                tint = AccentCyan,
              )
              Text(
                text = "Truyền tải file (Điện thoại ↔ TV)",
                style = MaterialTheme.typography.titleMedium,
              )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              HelpQuestionButton(
                title = "Hướng dẫn truyền tải file qua LAN",
                steps =
                  listOf(
                    "Chọn thư mục trên TV (ví dụ Download, Phim, Ảnh) bằng các thẻ bên dưới.",
                    "Nhấn 'Gửi file sang TV' để chọn bất kỳ file nào (phim, nhạc, ảnh, tài liệu, apk...) trên điện thoại và đẩy thẳng vào thư mục TV đang chọn.",
                    "Trong danh sách file trên TV bên dưới, nhấn biểu tượng Tải về bên cạnh file để kéo file từ TV về lưu trên điện thoại.",
                  ),
                safetyNote =
                  "Nên truyền file vào /sdcard/Download hoặc /sdcard/Movies để tránh ghi đè dữ liệu hệ thống TV.",
                testTag = "help_file_transfer_button",
              )
              IconButton(
                onClick = onRefreshRemoteFiles,
                enabled = isConnected && !isLoadingRemoteFiles,
                modifier = Modifier.testTag("refresh_remote_files_button"),
              ) {
                if (isLoadingRemoteFiles) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = AccentCyan,
                    strokeWidth = 2.dp,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Làm mới thư mục TV",
                    tint = AccentCyan,
                  )
                }
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            QuickTvFolders.forEach { (path, label) ->
              val selected = remoteDir == path
              FilterChip(
                selected = selected,
                onClick = { onChangeRemoteDir(path) },
                enabled = isConnected,
                label = { Text(label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    containerColor = GlassFillBase,
                    selectedContainerColor = AccentCyan.copy(alpha = 0.24f),
                    labelColor = TextSecondary,
                    selectedLabelColor = TextPrimary,
                  ),
                border =
                  FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = GlassBorderLight,
                    selectedBorderColor = AccentCyan,
                  ),
              )
            }
          }

          Text(
            text = "Thư mục TV: $remoteDir",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
            fontFamily = JetBrainsMonoFontFamily,
          )

          if (fileTransferState !is FileTransferState.Idle) {
            Spacer(modifier = Modifier.height(8.dp))
            when (fileTransferState) {
              is FileTransferState.Transferring -> {
                Text(
                  text = fileTransferState.message,
                  style = MaterialTheme.typography.bodyMedium,
                  color = AccentCyan,
                )
                Spacer(modifier = Modifier.height(6.dp))
                LinearProgressIndicator(
                  modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                  color = AccentCyan,
                )
              }
              is FileTransferState.Success -> {
                Text(
                  text = fileTransferState.message,
                  style = MaterialTheme.typography.bodyMedium,
                  color = StatusConnected,
                )
              }
              is FileTransferState.Failure -> {
                Text(
                  text = fileTransferState.message,
                  style = MaterialTheme.typography.bodyMedium,
                  color = StatusError,
                )
              }
              FileTransferState.Idle -> Unit
            }
          }

          Spacer(modifier = Modifier.height(8.dp))
          val isTransferring = fileTransferState is FileTransferState.Transferring

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            GlassActionButton(
              onClick = { pushFileLauncher.launch(arrayOf("*/*")) },
              enabled = isConnected && !isTransferring,
              accent = true,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              modifier = Modifier.weight(1f).testTag("push_file_to_tv_button"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.UploadFile,
                  contentDescription = null,
                  tint = AccentCyan,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = if (isTransferring) "Đang truyền..." else "Gửi file sang TV",
                  style = MaterialTheme.typography.labelLarge,
                  color = TextPrimary,
                )
              }
            }
            if (fileTransferState is FileTransferState.Success ||
              fileTransferState is FileTransferState.Failure
            ) {
              GlassActionButton(
                onClick = onResetFileTransferState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              ) {
                Text("Đóng", color = TextSecondary)
              }
            }
          }

          if (isConnected && remoteFiles.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
              remoteFiles.take(8).forEach { file ->
                Surface(
                  onClick = {
                    if (file.isDirectory) {
                      onChangeRemoteDir(file.fullPath)
                    } else if (!isTransferring) {
                      pendingPullRemotePath = file.fullPath
                      pullCreateDocLauncher.launch(file.name)
                    }
                  },
                  shape = RoundedCornerShape(12.dp),
                  color = GlassFillBase,
                  border = BorderStroke(0.8.dp, GlassBorderLight),
                  modifier = Modifier.fillMaxWidth(),
                ) {
                  Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                  ) {
                    Row(
                      modifier = Modifier.weight(1f),
                      verticalAlignment = Alignment.CenterVertically,
                      horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                      Icon(
                        imageVector =
                          if (file.isDirectory) Icons.Rounded.Folder else Icons.Rounded.InsertDriveFile,
                        contentDescription = null,
                        tint = if (file.isDirectory) StatusWarning else AccentCyan,
                        modifier = Modifier.size(18.dp),
                      )
                      Text(
                        text = file.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                      )
                    }
                    if (!file.isDirectory) {
                      Icon(
                        imageVector = Icons.Rounded.Download,
                        contentDescription = "Tải ${file.name} từ TV về điện thoại",
                        tint = AccentCyan,
                        modifier = Modifier.size(18.dp),
                      )
                    }
                  }
                }
              }
            }
          }
        }
      }

      // 3. Phần Quản lý ứng dụng TV gọn gàng (đã loại bỏ ô tìm kiếm)
      item {
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Ứng dụng TV (${apps.size})",
              style = MaterialTheme.typography.titleMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              HelpQuestionButton(
                title = "Quản lý & Đóng băng ứng dụng",
                steps =
                  listOf(
                    "Chọn bộ lọc Người dùng, Hệ thống hoặc Đóng băng để xem nhanh ứng dụng.",
                    "Chạm biểu tượng Play để mở app, Bông tuyết để Đóng băng/Mở lại, Chổi để xóa dữ liệu & đệm, Thùng rác để gỡ app.",
                  ),
                safetyNote =
                  "Không đóng băng hoặc gỡ các gói lõi hệ thống như systemui, settings hay launcher chính của TV.",
                testTag = "help_freeze_apps_button",
              )
              IconButton(
                onClick = onRefreshApps,
                enabled = isConnected && !isLoadingApps,
                modifier = Modifier.testTag("refresh_apps_button"),
              ) {
                if (isLoadingApps) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    color = AccentCyan,
                    strokeWidth = 2.dp,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Tải lại ứng dụng",
                    tint = AccentCyan,
                  )
                }
              }
            }
          }

          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            AppFilterMode.entries.forEach { mode ->
              val selected = mode == filterMode
              FilterChip(
                selected = selected,
                onClick = { onFilterChange(mode) },
                label = { Text(mode.label) },
                colors =
                  FilterChipDefaults.filterChipColors(
                    containerColor = GlassFillBase,
                    selectedContainerColor = AccentCyan.copy(alpha = 0.24f),
                    labelColor = TextSecondary,
                    selectedLabelColor = TextPrimary,
                  ),
                border =
                  FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = GlassBorderLight,
                    selectedBorderColor = AccentCyan,
                  ),
              )
            }
          }
        }
      }

      if (isConnected && apps.isEmpty() && !isLoadingApps) {
        item {
          GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(12.dp)) {
            Text(
              text = "Không có ứng dụng nào trong mục này.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextMuted,
            )
          }
        }
      }

      items(apps, key = { it.packageName }) { app ->
        val isAppBusy = busyPackage == app.packageName
        CompactTvAppRow(
          app = app,
          enabled = isConnected && !isAppBusy,
          isBusy = isAppBusy,
          onLaunch = { onLaunchApp(app.packageName) },
          onFreezeClick = { pendingAction = PendingAppAction.FreezeToggle(app) },
          onClearCacheClick = { pendingAction = PendingAppAction.ClearCache(app) },
          onUninstallClick = { pendingAction = PendingAppAction.Uninstall(app) },
        )
      }

      item {
        CollapsibleGuideCard(
          title = "Ghi chú nhanh về Ứng dụng & Truyền file",
          summary = "Mở, Đóng băng, Xóa đệm và Truyền file qua LAN",
          steps =
            listOf(
              "Đóng băng (pm disable-user) giúp tắt app quảng cáo/chạy ngầm an toàn mà vẫn mở lại được.",
              "Truyền file hỗ trợ đẩy mọi file vào bộ nhớ TV hoặc kéo file từ TV về điện thoại qua Wi-Fi.",
            ),
          safetyNote = "Kiểm tra kỹ tên gói trước khi đóng băng hoặc gỡ ứng dụng hệ thống.",
        )
      }

      item { Spacer(modifier = Modifier.height(10.dp)) }
    }
  }
}

@Composable
private fun CompactTvAppRow(
  app: TvAppInfo,
  enabled: Boolean,
  isBusy: Boolean,
  onLaunch: () -> Unit,
  onFreezeClick: () -> Unit,
  onClearCacheClick: () -> Unit,
  onUninstallClick: () -> Unit,
) {
  GlassCard(
    modifier = Modifier.fillMaxWidth(),
    cornerRadius = 18.dp,
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(
              if (app.isEnabled) AccentCyan.copy(alpha = 0.15f) else StatusWarning.copy(alpha = 0.15f)
            )
            .border(
              1.dp,
              if (app.isEnabled) GlassBorderLight else StatusWarning.copy(alpha = 0.5f),
              CircleShape,
            ),
        contentAlignment = Alignment.Center,
      ) {
        if (isBusy) {
          CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            color = AccentCyan,
            strokeWidth = 2.dp,
          )
        } else {
          Icon(
            imageVector = if (app.isEnabled) Icons.Rounded.Android else Icons.Rounded.AcUnit,
            contentDescription = null,
            tint = if (app.isEnabled) AccentCyan else StatusWarning,
            modifier = Modifier.size(18.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          Text(
            text = app.displayName,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          if (!app.isEnabled) {
            Text(
              text = "Đóng băng",
              style = MaterialTheme.typography.labelSmall,
              color = StatusWarning,
            )
          }
        }
        Text(
          text = app.packageName,
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          fontFamily = JetBrainsMonoFontFamily,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        IconButton(
          onClick = onLaunch,
          enabled = enabled && app.isEnabled,
          modifier = Modifier.size(38.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.PlayArrow,
            contentDescription = "Mở ${app.displayName}",
            tint = if (enabled && app.isEnabled) AccentCyan else TextMuted,
            modifier = Modifier.size(19.dp),
          )
        }
        IconButton(
          onClick = onFreezeClick,
          enabled = enabled,
          modifier = Modifier.size(38.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AcUnit,
            contentDescription = if (app.isEnabled) "Đóng băng ${app.displayName}" else "Mở lại ${app.displayName}",
            tint = if (app.isEnabled) AccentIndigo else StatusConnected,
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(
          onClick = onClearCacheClick,
          enabled = enabled,
          modifier = Modifier.size(38.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.CleaningServices,
            contentDescription = "Xóa dữ liệu và đệm ${app.displayName}",
            tint = StatusWarning,
            modifier = Modifier.size(18.dp),
          )
        }
        IconButton(
          onClick = onUninstallClick,
          enabled = enabled,
          modifier = Modifier.size(38.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.DeleteForever,
            contentDescription = "Gỡ ${app.displayName}",
            tint = StatusError,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    }
  }
}
