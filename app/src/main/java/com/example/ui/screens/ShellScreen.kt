package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.ShellEntry
import com.example.data.TvConnectionState
import com.example.ui.components.CollapsibleGuideCard
import com.example.ui.components.ConfirmDangerDialog
import com.example.ui.components.GlassActionButton
import com.example.ui.components.GlassCard
import com.example.ui.components.SectionHeaderWithHelp
import com.example.ui.theme.AccentCyan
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

private data class QuickShellPreset(
  val label: String,
  val command: String,
  val requiresConfirm: Boolean = false,
)

private val QuickPresets =
  listOf(
    QuickShellPreset("Bộ nhớ (df -h)", "df -h /data"),
    QuickShellPreset("RAM trống", "free -m"),
    QuickShellPreset("Địa chỉ IP TV", "ip addr show wlan0"),
    QuickShellPreset("Thông tin máy", "getprop ro.product.model && getprop ro.build.version.release"),
    QuickShellPreset("Độ phân giải", "wm size && wm density"),
    QuickShellPreset("Tiến trình chạy", "ps -A | head -n 20"),
    QuickShellPreset("Khởi động lại TV", "reboot", requiresConfirm = true),
  )

@Composable
fun ShellScreen(
  connectionState: TvConnectionState,
  entries: List<ShellEntry>,
  isRunning: Boolean,
  onRunCommand: (String) -> Unit,
  onClearHistory: () -> Unit,
  onGoToConnect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isConnected = connectionState is TvConnectionState.Connected
  var commandInput by rememberSaveable { mutableStateOf("") }
  var pendingDangerousCommand by remember { mutableStateOf<String?>(null) }
  val focusManager = LocalFocusManager.current

  pendingDangerousCommand?.let { cmd ->
    ConfirmDangerDialog(
      title = "Xác nhận chạy lệnh hệ thống",
      message =
        "Lệnh '$cmd' có thể làm TV khởi động lại hoặc thay đổi trạng thái hệ thống ngay lập tức. Bạn chắc chắn muốn thực thi?",
      confirmLabel = "Chạy lệnh",
      onConfirm = {
        onRunCommand(cmd)
        pendingDangerousCommand = null
      },
      onDismiss = { pendingDangerousCommand = null },
    )
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      item {
        SectionHeaderWithHelp(
          title = "Bảng lệnh ADB Shell",
          subtitle = "Thực thi dòng lệnh Linux trực tiếp trên Android TV",
          helpTitle = "Hướng dẫn chạy lệnh Shell",
          helpSteps =
            listOf(
              "Nếu mới làm quen, hãy chạm vào các nút 'Lệnh nhanh an toàn' (như Bộ nhớ, RAM trống, IP TV) để kiểm tra tình trạng TV.",
              "Bạn có thể tự gõ các lệnh ADB shell hợp lệ (không cần gõ chữ 'adb shell' ở đầu, chỉ nhập phần lệnh như: getprop, pm list packages, wm size).",
              "Kết quả trả về gồm mã thoát (exit=0 là thành công) và nội dung văn bản có thể bôi đen để sao chép.",
            ),
          helpSafetyNote =
            "CẢNH BÁO: Tránh tự chạy các lệnh xóa file (rm -rf), đổi phân giải sai (wm size quá lớn) hoặc sửa thiết lập hệ thống nếu chưa hiểu rõ hậu quả.",
          helpTestTag = "help_shell_button",
        )
      }

      if (!isConnected) {
        item {
          GlassCard(modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "Chưa kết nối với TV",
              style = MaterialTheme.typography.titleMedium,
              color = StatusWarning,
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
              text = "Hãy kết nối tới Android TV qua IP:5555 để gửi lệnh Shell.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            GlassActionButton(
              onClick = onGoToConnect,
              accent = true,
              modifier = Modifier.fillMaxWidth().testTag("shell_goto_connect_button"),
            ) {
              Text("Đi tới màn hình Kết nối", color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }

      // Ô nhập lệnh & Lệnh nhanh
      item {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
              Icon(
                imageVector = Icons.Rounded.Terminal,
                contentDescription = null,
                tint = AccentCyan,
              )
              Text(text = "Nhập lệnh Shell", style = MaterialTheme.typography.titleMedium)
            }
            if (entries.isNotEmpty()) {
              IconButton(
                onClick = onClearHistory,
                modifier = Modifier.testTag("clear_shell_history_button"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.DeleteSweep,
                  contentDescription = "Xóa lịch sử kết quả Shell",
                  tint = TextMuted,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = commandInput,
              onValueChange = { commandInput = it },
              placeholder = { Text("Ví dụ: getprop ro.product.model", color = TextMuted) },
              prefix = {
                Text(
                  text = "$ ",
                  color = AccentCyan,
                  fontFamily = JetBrainsMonoFontFamily,
                )
              },
              singleLine = true,
              enabled = isConnected && !isRunning,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
              keyboardActions =
                KeyboardActions(
                  onSend = {
                    val cmd = commandInput.trim()
                    if (cmd.isNotEmpty()) {
                      focusManager.clearFocus()
                      onRunCommand(cmd)
                      commandInput = ""
                    }
                  }
                ),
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
              modifier = Modifier.weight(1f).testTag("shell_command_input"),
            )
            GlassActionButton(
              onClick = {
                val cmd = commandInput.trim()
                if (cmd.isNotEmpty()) {
                  focusManager.clearFocus()
                  onRunCommand(cmd)
                  commandInput = ""
                }
              },
              enabled = isConnected && !isRunning && commandInput.isNotBlank(),
              accent = true,
              modifier = Modifier.height(54.dp).testTag("shell_run_button"),
            ) {
              if (isRunning) {
                CircularProgressIndicator(
                  modifier = Modifier.size(18.dp),
                  color = AccentCyan,
                  strokeWidth = 2.dp,
                )
              } else {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.Send,
                  contentDescription = "Chạy lệnh Shell",
                  tint = AccentCyan,
                )
              }
            }
          }

          Spacer(modifier = Modifier.height(12.dp))
          Text(
            text = "Lệnh nhanh gợi ý:",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
          )
          Spacer(modifier = Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            QuickPresets.forEach { preset ->
              Surface(
                onClick = {
                  if (preset.requiresConfirm) {
                    pendingDangerousCommand = preset.command
                  } else {
                    onRunCommand(preset.command)
                  }
                },
                enabled = isConnected && !isRunning,
                shape = RoundedCornerShape(14.dp),
                color =
                  if (preset.requiresConfirm) StatusWarning.copy(alpha = 0.16f) else GlassFillElevated,
                border =
                  BorderStroke(
                    1.dp,
                    if (preset.requiresConfirm) StatusWarning.copy(alpha = 0.45f) else GlassBorderLight,
                  ),
              ) {
                Text(
                  text = preset.label,
                  style = MaterialTheme.typography.labelMedium,
                  color = if (preset.requiresConfirm) StatusWarning else TextPrimary,
                  modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
              }
            }
          }
        }
      }

      // Lịch sử kết quả Shell
      if (entries.isEmpty()) {
        item {
          GlassCard(darkGlass = true, modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "Chưa có lệnh nào được chạy.\nHãy chọn một lệnh nhanh phía trên hoặc nhập lệnh để xem phản hồi trực tiếp từ TV.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextMuted,
            )
          }
        }
      } else {
        items(entries, key = { it.id }) { entry ->
          GlassCard(
            darkGlass = true,
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(14.dp),
            modifier = Modifier.fillMaxWidth(),
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Text(
                text = "$ ${entry.command}",
                style = MaterialTheme.typography.labelLarge,
                fontFamily = JetBrainsMonoFontFamily,
                color = AccentCyan,
                modifier = Modifier.weight(1f),
              )
              Spacer(modifier = Modifier.width(8.dp))
              Text(
                text = "${entry.timestampText} • exit=${entry.exitCode}",
                style = MaterialTheme.typography.labelSmall,
                color = if (entry.exitCode == 0) StatusConnected else StatusError,
              )
            }
            Spacer(modifier = Modifier.height(8.dp))
            SelectionContainer {
              Text(
                text = entry.output,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = JetBrainsMonoFontFamily,
                color = TextSecondary,
              )
            }
          }
        }
      }

      item {
        CollapsibleGuideCard(
          title = "Lưu ý an toàn khi dùng ADB Shell",
          summary = "Các lệnh nên biết và những lệnh cần tránh cho người mới",
          steps =
            listOf(
              "Không cần gõ tiền tố 'adb shell' trước lệnh vì ứng dụng đã mở sẵn phiên shell trực tiếp với TV.",
              "Các lệnh kiểm tra (df -h, free -m, getprop, dumpsys) chỉ đọc thông tin nên hoàn toàn an toàn.",
              "Nếu cần khởi động lại TV từ xa khi TV bị đơ, hãy dùng nút 'Khởi động lại TV' (lệnh reboot).",
            ),
          safetyNote =
            "Không tự ý chạy lệnh chỉnh sửa tệp hệ thống hoặc xóa thư mục /data khi chưa sao lưu dữ liệu quan trọng.",
        )
      }

      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}
