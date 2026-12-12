package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import com.example.data.TvAppInfo
import com.example.data.TvConnectionState
import com.example.ui.components.CollapsibleGuideCard
import com.example.ui.components.ConfirmDangerDialog
import com.example.ui.components.GlassActionButton
import com.example.ui.components.GlassCard
import com.example.ui.components.HelpQuestionButton
import com.example.ui.components.SectionHeaderWithHelp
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

@Composable
fun AppsAndApkScreen(
  connectionState: TvConnectionState,
  apps: List<TvAppInfo>,
  searchQuery: String,
  filterMode: AppFilterMode,
  isLoadingApps: Boolean,
  busyPackage: String?,
  apkInstallState: ApkInstallState,
  onSearchChange: (String) -> Unit,
  onFilterChange: (AppFilterMode) -> Unit,
  onRefreshApps: () -> Unit,
  onPickApkUri: (Uri) -> Unit,
  onResetApkState: () -> Unit,
  onTrimAllCaches: () -> Unit,
  onLaunchApp: (String) -> Unit,
  onToggleFreeze: (TvAppInfo) -> Unit,
  onClearAppCache: (String) -> Unit,
  onUninstallApp: (String) -> Unit,
  onGoToConnect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isConnected = connectionState is TvConnectionState.Connected
  var pendingAction by remember { mutableStateOf<PendingAppAction?>(null) }

  val apkPickerLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        onPickApkUri(uri)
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
              "Ứng dụng ${action.app.packageName} sẽ bị tạm khóa (pm disable-user) và ẩn khỏi màn hình TV. " +
                if (action.app.isSystem) {
                  "CẢNH BÁO: Đây là ứng dụng HỆ THỐNG, đóng băng nhầm gói lõi có thể khiến TV lỗi giao diện!"
                } else {
                  "Bạn có thể mở lại bất cứ lúc nào trong mục 'Đang đóng băng'."
                }
            } else {
              "Ứng dụng ${action.app.packageName} sẽ được kích hoạt lại bình thường trên TV."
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
            "Lệnh ADB 'pm clear' sẽ xóa toàn bộ bộ nhớ đệm và dữ liệu đăng nhập của ${action.app.packageName} để giải phóng dung lượng và sửa lỗi treo app. Nếu chỉ muốn dọn file đệm tạm thời mà không mất tài khoản, hãy dùng nút 'Dọn đệm toàn TV' ở phía trên.",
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
          message =
            "Bạn sắp gỡ ${action.app.packageName} khỏi Android TV. " +
              if (action.app.isSystem) {
                "Đây là ứng dụng hệ thống, gỡ nhầm có thể gây mất ổn định hệ điều hành TV."
              } else {
                "Thao tác này không thể hoàn tác nếu bạn không có file APK cài lại."
              },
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
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        SectionHeaderWithHelp(
          title = "Ứng dụng & Cài APK",
          subtitle = "Cài APK từ xa, dọn bộ nhớ đệm và đóng băng app TV",
          helpTitle = "Quản lý Ứng dụng & Đóng băng app",
          helpSteps =
            listOf(
              "Cài APK từ xa: Chọn file .apk trên điện thoại để đẩy thẳng sang TV và cài đặt tự động qua ADB.",
              "Đóng băng (Freeze): Tạm vô hiệu hóa app quảng cáo hoặc app chạy ngầm gây lag TV mà không cần xóa vĩnh viễn.",
              "Xóa bộ nhớ đệm: Dùng 'Dọn đệm toàn TV' để giải phóng cache an toàn, hoặc 'Xóa đệm & dữ liệu' riêng từng app bị lỗi.",
            ),
          helpSafetyNote =
            "KHÔNG đóng băng hay gỡ các gói hệ thống quan trọng như com.android.systemui, com.android.settings hoặc Launcher chính của TV nếu chưa cài Launcher thay thế.",
          helpTestTag = "help_apps_header_button",
        )
      }

      if (!isConnected) {
        item {
          GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "Cần kết nối TV để quản lý ứng dụng",
              style = MaterialTheme.typography.titleMedium,
              color = StatusWarning,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Hãy kết nối tới Android TV qua IP:5555 để cài APK từ xa và xem danh sách ứng dụng.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            GlassActionButton(
              onClick = onGoToConnect,
              accent = true,
              modifier = Modifier.fillMaxWidth().testTag("apps_goto_connect_button"),
            ) {
              Text("Kết nối TV ngay", color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }

      // Thẻ Cài APK từ xa
      item {
        GlassCard(highlighted = apkInstallState is ApkInstallState.Installing, modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.InstallMobile,
                contentDescription = null,
                tint = AccentCyan,
              )
              Text(
                text = "Cài file APK từ xa lên TV",
                style = MaterialTheme.typography.titleMedium,
              )
            }
            HelpQuestionButton(
              title = "Hướng dẫn cài APK từ xa",
              steps =
                listOf(
                  "Tải sẵn file .apk dành cho Android TV vào bộ nhớ điện thoại của bạn.",
                  "Nhấn nút 'Chọn file APK để cài lên TV' bên dưới và chọn file .apk cần cài.",
                  "Giữ màn hình mở trong vài giây đến vài chục giây (tùy dung lượng APK) để truyền qua Wi-Fi và chạy pm install trên TV.",
                ),
              safetyNote =
                "Chỉ cài APK từ nguồn uy tín. Một số TV yêu cầu bật 'Cho phép cài đặt ứng dụng không rõ nguồn gốc' hoặc xác nhận trên màn hình TV.",
              testTag = "help_apk_install_button",
            )
          }

          Spacer(modifier = Modifier.height(12.dp))

          when (apkInstallState) {
            is ApkInstallState.Idle -> {
              Text(
                text = "Đẩy trực tiếp file .apk từ điện thoại sang TV qua mạng LAN mà không cần USB.",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
              )
            }
            is ApkInstallState.Preparing -> {
              Text(text = apkInstallState.fileName, style = MaterialTheme.typography.bodyMedium)
              Spacer(modifier = Modifier.height(8.dp))
              LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)),
                color = AccentCyan,
              )
            }
            is ApkInstallState.Installing -> {
              Text(
                text = "Đang đẩy & cài đặt ${apkInstallState.fileName} (${apkInstallState.fileSizeMb})...",
                style = MaterialTheme.typography.bodyMedium,
                color = AccentCyan,
              )
              Spacer(modifier = Modifier.height(8.dp))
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
          }

          Spacer(modifier = Modifier.height(12.dp))
          val isBusyApk =
            apkInstallState is ApkInstallState.Preparing ||
              apkInstallState is ApkInstallState.Installing

          Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassActionButton(
              onClick = {
                apkPickerLauncher.launch(
                  arrayOf("application/vnd.android.package-archive", "*/*")
                )
              },
              enabled = isConnected && !isBusyApk,
              accent = true,
              modifier = Modifier.weight(1f).testTag("pick_apk_button"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.UploadFile,
                  contentDescription = null,
                  tint = AccentCyan,
                )
                Text(
                  text = if (isBusyApk) "Đang cài đặt..." else "Chọn file APK cài lên TV",
                  color = TextPrimary,
                  fontWeight = FontWeight.SemiBold,
                )
              }
            }
            if (apkInstallState is ApkInstallState.Success || apkInstallState is ApkInstallState.Failure) {
              GlassActionButton(
                onClick = onResetApkState,
                modifier = Modifier.testTag("reset_apk_state_button"),
              ) {
                Text("Đóng", color = TextSecondary)
              }
            }
          }
        }
      }

      // Thẻ Xóa bộ nhớ đệm toàn TV an toàn
      item {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Row(
              modifier = Modifier.weight(1f),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.CleaningServices,
                contentDescription = null,
                tint = AccentIndigo,
              )
              Column {
                Text(
                  text = "Dọn bộ nhớ đệm toàn TV",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text = "Giải phóng cache tạm thời mà không làm mất tài khoản đăng nhập",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextMuted,
                )
              }
            }
            HelpQuestionButton(
              title = "Xóa bộ nhớ đệm (Cache) đúng cách",
              steps =
                listOf(
                  "Nút 'Dọn đệm toàn TV' chạy lệnh 'pm trim-caches', chỉ xóa file rác tạm thời và giữ nguyên toàn bộ đăng nhập YouTube/Netflix.",
                  "Nếu một app riêng lẻ bị treo hoặc lỗi giao diện, hãy bấm nút biểu tượng Chổi ở ngay thẻ app đó để chạy 'pm clear' (xóa sạch cả cache lẫn dữ liệu app).",
                ),
              safetyNote =
                "Lưu ý: Chức năng 'Xóa dữ liệu & đệm' trên từng app sẽ đăng xuất tài khoản của riêng app đó và đưa app về trạng thái mới cài.",
              testTag = "help_clear_cache_button",
            )
          }

          Spacer(modifier = Modifier.height(12.dp))
          GlassActionButton(
            onClick = onTrimAllCaches,
            enabled = isConnected,
            accent = true,
            modifier = Modifier.fillMaxWidth().testTag("trim_all_caches_button"),
          ) {
            Text(
              text = "Dọn sạch bộ nhớ đệm tạm thời (An toàn)",
              color = TextPrimary,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }

      // Bộ lọc & tìm kiếm danh sách app TV
      item {
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text(
              text = "Danh sách ứng dụng trên TV (${apps.size})",
              style = MaterialTheme.typography.titleMedium,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
              HelpQuestionButton(
                title = "Hướng dẫn Đóng băng app TV",
                steps =
                  listOf(
                    "Bấm nút Bông tuyết (Đóng băng) để tạm ngừng chạy app quảng cáo, app mặc định ít dùng giúp TV nhẹ và mượt hơn.",
                    "Chuyển bộ lọc sang 'Đang đóng băng' để xem lại các app đã khóa và bấm Mở lại bất kỳ lúc nào.",
                    "Bấm nút Tam giác (Play) để khởi chạy nhanh ứng dụng đó lên màn hình TV.",
                  ),
                safetyNote =
                  "Tuyệt đối không đóng băng các gói lõi có chữ systemui, settings, keyguard hoặc packageinstaller.",
                testTag = "help_freeze_apps_button",
              )
              Spacer(modifier = Modifier.width(6.dp))
              IconButton(
                onClick = onRefreshApps,
                enabled = isConnected && !isLoadingApps,
                modifier = Modifier.testTag("refresh_apps_button"),
              ) {
                if (isLoadingApps) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = AccentCyan,
                    strokeWidth = 2.dp,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "Tải lại danh sách ứng dụng",
                    tint = AccentCyan,
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            placeholder = { Text("Tìm tên gói hoặc ứng dụng...", color = TextMuted) },
            leadingIcon = {
              Icon(imageVector = Icons.Rounded.Search, contentDescription = null, tint = TextMuted)
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedBorderColor = AccentCyan,
                unfocusedBorderColor = GlassBorderLight,
                focusedContainerColor = GlassFillBase,
                unfocusedContainerColor = GlassFillBase,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
              ),
            modifier = Modifier.fillMaxWidth().testTag("apps_search_input"),
          )

          Spacer(modifier = Modifier.height(10.dp))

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
          GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "Không tìm thấy ứng dụng phù hợp với bộ lọc hiện tại.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextMuted,
            )
          }
        }
      }

      items(apps, key = { it.packageName }) { app ->
        val isAppBusy = busyPackage == app.packageName
        TvAppItemCard(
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
          title = "Giải thích thao tác ứng dụng",
          summary = "Phân biệt Mở, Đóng băng, Xóa đệm và Gỡ cài đặt",
          steps =
            listOf(
              "Mở app: Khởi chạy ứng dụng trực tiếp trên TV không cần tìm icon.",
              "Đóng băng / Mở lại: Dùng lệnh pm disable-user để tắt hẳn app chạy ngầm, dễ dàng khôi phục lại.",
              "Xóa dữ liệu & đệm: Dùng pm clear để đưa app bị lỗi về trạng thái ban đầu.",
              "Gỡ cài đặt: Xóa hẳn ứng dụng người dùng khỏi bộ nhớ TV.",
            ),
          safetyNote =
            "Luôn kiểm tra kỹ tên gói (package name) trước khi Đóng băng hoặc Gỡ các ứng dụng có nhãn Hệ thống.",
        )
      }

      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun TvAppItemCard(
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
    cornerRadius = 20.dp,
    contentPadding = PaddingValues(14.dp),
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(42.dp)
            .clip(CircleShape)
            .background(
              if (app.isEnabled) AccentCyan.copy(alpha = 0.16f) else StatusWarning.copy(alpha = 0.16f)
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
            modifier = Modifier.size(18.dp),
            color = AccentCyan,
            strokeWidth = 2.dp,
          )
        } else {
          Icon(
            imageVector = if (app.isEnabled) Icons.Rounded.Android else Icons.Rounded.AcUnit,
            contentDescription = null,
            tint = if (app.isEnabled) AccentCyan else StatusWarning,
            modifier = Modifier.size(22.dp),
          )
        }
      }

      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = app.displayName,
          style = MaterialTheme.typography.titleMedium,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Text(
          text = app.packageName,
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          fontFamily = JetBrainsMonoFontFamily,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
          AppBadge(
            text = if (app.isSystem) "Hệ thống" else "Người dùng",
            isAlert = app.isSystem,
          )
          if (!app.isEnabled) {
            AppBadge(text = "Đã đóng băng", isAlert = true)
          }
        }
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      GlassActionButton(
        onClick = onLaunch,
        enabled = enabled && app.isEnabled,
        accent = true,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Rounded.PlayArrow,
          contentDescription = "Mở ${app.displayName}",
          tint = AccentCyan,
          modifier = Modifier.size(18.dp),
        )
      }
      GlassActionButton(
        onClick = onFreezeClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = Modifier.weight(1.4f),
      ) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          Icon(
            imageVector = Icons.Rounded.AcUnit,
            contentDescription = null,
            tint = if (app.isEnabled) AccentIndigo else StatusConnected,
            modifier = Modifier.size(16.dp),
          )
          Text(
            text = if (app.isEnabled) "Đóng băng" else "Mở lại",
            style = MaterialTheme.typography.labelMedium,
            color = TextPrimary,
          )
        }
      }
      GlassActionButton(
        onClick = onClearCacheClick,
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Rounded.CleaningServices,
          contentDescription = "Xóa dữ liệu và bộ nhớ đệm ${app.displayName}",
          tint = StatusWarning,
          modifier = Modifier.size(18.dp),
        )
      }
      GlassActionButton(
        onClick = onUninstallClick,
        enabled = enabled,
        danger = true,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Rounded.DeleteForever,
          contentDescription = "Gỡ cài đặt ${app.displayName}",
          tint = StatusError,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun AppBadge(text: String, isAlert: Boolean) {
  Box(
    modifier =
      Modifier
        .clip(RoundedCornerShape(8.dp))
        .background(
          if (isAlert) StatusWarning.copy(alpha = 0.16f) else GlassFillElevated
        )
        .border(
          width = 0.8.dp,
          color = if (isAlert) StatusWarning.copy(alpha = 0.45f) else GlassBorderLight,
          shape = RoundedCornerShape(8.dp),
        )
        .padding(horizontal = 8.dp, vertical = 2.dp),
  ) {
    Text(
      text = text,
      style = MaterialTheme.typography.labelSmall,
      color = if (isAlert) StatusWarning else TextSecondary,
    )
  }
}
