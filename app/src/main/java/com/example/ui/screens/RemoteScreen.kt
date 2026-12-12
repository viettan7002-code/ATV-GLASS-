package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.data.RemoteKeyEvent
import com.example.data.TvConnectionState
import com.example.ui.components.CollapsibleGuideCard
import com.example.ui.components.GlassActionButton
import com.example.ui.components.GlassCard
import com.example.ui.components.HelpQuestionButton
import com.example.ui.components.SectionHeaderWithHelp
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassBorderSoft
import com.example.ui.theme.GlassFillBase
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun RemoteScreen(
  connectionState: TvConnectionState,
  onSendKey: (RemoteKeyEvent) -> Unit,
  onSendText: (text: String, pressEnter: Boolean) -> Unit,
  onGoToConnect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isConnected = connectionState is TvConnectionState.Connected
  val haptic = LocalHapticFeedback.current
  val focusManager = LocalFocusManager.current
  var tvTextInput by rememberSaveable { mutableStateOf("") }

  fun triggerKey(key: RemoteKeyEvent) {
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    onSendKey(key)
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      item {
        SectionHeaderWithHelp(
          title = "Remote điều khiển",
          subtitle = "Gửi phím lệnh trực tiếp qua ADB input keyevent",
          helpTitle = "Hướng dẫn dùng Remote LAN",
          helpSteps =
            listOf(
              "Cụm phím điều hướng (Lên/Xuống/Trái/Phải/OK) mô phỏng chính xác điều khiển hồng ngoại hoặc Bluetooth của TV.",
              "Nút Nguồn dùng để đưa TV vào chế độ ngủ hoặc đánh thức TV. Nút Nguồn vào (HDMI) chuyển nhanh cổng HDMI.",
              "Ô 'Gửi chữ lên TV' giúp bạn gõ nhanh tên phim/bài hát từ bàn phím điện thoại vào ô tìm kiếm trên TV.",
            ),
          helpSafetyNote =
            "Nếu bạn tắt hẳn TV bằng nút Nguồn và TV ngắt Wi-Fi khi ngủ, ADB sẽ không thể đánh thức lại mà cần bấm nút nguồn vật lý.",
          helpTestTag = "help_remote_button",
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
              text = "Bạn cần kết nối IP:5555 ở mục Kết nối trước khi bấm các phím điều khiển.",
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
            Spacer(modifier = Modifier.height(12.dp))
            GlassActionButton(
              onClick = onGoToConnect,
              accent = true,
              modifier = Modifier.fillMaxWidth().testTag("remote_goto_connect_button"),
            ) {
              Text("Đi tới màn hình Kết nối", color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
          }
        }
      }

      // Hàng phím trên cùng: Nguồn, Cài đặt, Nguồn vào, Tắt tiếng
      item {
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            RemoteSmallKey(
              icon = Icons.Rounded.PowerSettingsNew,
              label = "Nguồn",
              tint = StatusError,
              enabled = isConnected,
              testTag = "key_power",
              onClick = { triggerKey(RemoteKeyEvent.POWER) },
            )
            RemoteSmallKey(
              icon = Icons.Rounded.Input,
              label = "HDMI",
              tint = AccentCyan,
              enabled = isConnected,
              testTag = "key_input",
              onClick = { triggerKey(RemoteKeyEvent.TV_INPUT) },
            )
            RemoteSmallKey(
              icon = Icons.Rounded.Settings,
              label = "Cài đặt",
              tint = TextPrimary,
              enabled = isConnected,
              testTag = "key_settings",
              onClick = { triggerKey(RemoteKeyEvent.SETTINGS) },
            )
            RemoteSmallKey(
              icon = Icons.AutoMirrored.Rounded.VolumeOff,
              label = "Tắt tiếng",
              tint = StatusWarning,
              enabled = isConnected,
              testTag = "key_mute",
              onClick = { triggerKey(RemoteKeyEvent.MUTE) },
            )
          }
        }
      }

      // Cụm D-Pad 5 hướng Liquid Glass
      item {
        GlassCard(
          modifier = Modifier.fillMaxWidth(),
          highlighted = isConnected,
          contentPadding = PaddingValues(vertical = 20.dp, horizontal = 16.dp),
        ) {
          Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .size(236.dp)
                  .shadow(14.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.5f))
                  .clip(CircleShape)
                  .background(
                    Brush.radialGradient(
                      colors = listOf(GlassFillElevated, GlassFillBase, Color(0x14000000))
                    )
                  )
                  .border(1.dp, GlassBorderLight, CircleShape),
              contentAlignment = Alignment.Center,
            ) {
              // Nút Lên
              DpadDirectionButton(
                icon = Icons.Rounded.KeyboardArrowUp,
                description = "Điều hướng Lên",
                enabled = isConnected,
                testTag = "key_dpad_up",
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                onClick = { triggerKey(RemoteKeyEvent.DPAD_UP) },
              )
              // Nút Xuống
              DpadDirectionButton(
                icon = Icons.Rounded.KeyboardArrowDown,
                description = "Điều hướng Xuống",
                enabled = isConnected,
                testTag = "key_dpad_down",
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                onClick = { triggerKey(RemoteKeyEvent.DPAD_DOWN) },
              )
              // Nút Trái
              DpadDirectionButton(
                icon = Icons.Rounded.KeyboardArrowLeft,
                description = "Điều hướng Trái",
                enabled = isConnected,
                testTag = "key_dpad_left",
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp),
                onClick = { triggerKey(RemoteKeyEvent.DPAD_LEFT) },
              )
              // Nút Phải
              DpadDirectionButton(
                icon = Icons.Rounded.KeyboardArrowRight,
                description = "Điều hướng Phải",
                enabled = isConnected,
                testTag = "key_dpad_right",
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                onClick = { triggerKey(RemoteKeyEvent.DPAD_RIGHT) },
              )

              // Nút OK trung tâm
              Surface(
                onClick = { triggerKey(RemoteKeyEvent.DPAD_CENTER) },
                enabled = isConnected,
                shape = CircleShape,
                color = if (isConnected) AccentCyan.copy(alpha = 0.25f) else GlassFillBase,
                border =
                  BorderStroke(
                    width = 1.dp,
                    color = if (isConnected) AccentCyan.copy(alpha = 0.8f) else GlassBorderSoft,
                  ),
                modifier = Modifier.size(84.dp).testTag("key_dpad_ok"),
              ) {
                Box(contentAlignment = Alignment.Center) {
                  Text(
                    text = "OK",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (isConnected) TextPrimary else TextMuted,
                  )
                }
              }
            }
          }

          Spacer(modifier = Modifier.height(18.dp))

          // Quay lại, Trang chủ, Menu, Đa nhiệm
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            RemoteSmallKey(
              icon = Icons.AutoMirrored.Rounded.ArrowBack,
              label = "Quay lại",
              tint = TextPrimary,
              enabled = isConnected,
              testTag = "key_back",
              onClick = { triggerKey(RemoteKeyEvent.BACK) },
            )
            RemoteSmallKey(
              icon = Icons.Rounded.Home,
              label = "Trang chủ",
              tint = AccentCyan,
              enabled = isConnected,
              testTag = "key_home",
              onClick = { triggerKey(RemoteKeyEvent.HOME) },
            )
            RemoteSmallKey(
              icon = Icons.Rounded.Menu,
              label = "Menu",
              tint = TextPrimary,
              enabled = isConnected,
              testTag = "key_menu",
              onClick = { triggerKey(RemoteKeyEvent.MENU) },
            )
            RemoteSmallKey(
              icon = Icons.Rounded.Apps,
              label = "Đa nhiệm",
              tint = AccentIndigo,
              enabled = isConnected,
              testTag = "key_recents",
              onClick = { triggerKey(RemoteKeyEvent.APP_SWITCH) },
            )
          }
        }
      }

      // Cụm Âm lượng & Kênh + Media
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          // Âm lượng
          GlassCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
            Text(
              text = "Âm lượng",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
              modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              GlassActionButton(
                onClick = { triggerKey(RemoteKeyEvent.VOLUME_DOWN) },
                enabled = isConnected,
                shape = CircleShape,
                modifier = Modifier.size(52.dp).testTag("key_vol_down"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.VolumeDown,
                  contentDescription = "Giảm âm lượng",
                  tint = TextPrimary,
                )
              }
              GlassActionButton(
                onClick = { triggerKey(RemoteKeyEvent.VOLUME_UP) },
                enabled = isConnected,
                accent = true,
                shape = CircleShape,
                modifier = Modifier.size(52.dp).testTag("key_vol_up"),
              ) {
                Icon(
                  imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                  contentDescription = "Tăng âm lượng",
                  tint = AccentCyan,
                )
              }
            }
          }

          // Kênh
          GlassCard(modifier = Modifier.weight(1f), contentPadding = PaddingValues(14.dp)) {
            Text(
              text = "Chuyển kênh",
              style = MaterialTheme.typography.labelMedium,
              color = TextSecondary,
              modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
              GlassActionButton(
                onClick = { triggerKey(RemoteKeyEvent.CHANNEL_DOWN) },
                enabled = isConnected,
                shape = CircleShape,
                modifier = Modifier.size(52.dp).testTag("key_ch_down"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Remove,
                  contentDescription = "Kênh trước",
                  tint = TextPrimary,
                )
              }
              GlassActionButton(
                onClick = { triggerKey(RemoteKeyEvent.CHANNEL_UP) },
                enabled = isConnected,
                accent = true,
                shape = CircleShape,
                modifier = Modifier.size(52.dp).testTag("key_ch_up"),
              ) {
                Icon(
                  imageVector = Icons.Rounded.Add,
                  contentDescription = "Kênh tiếp",
                  tint = AccentCyan,
                )
              }
            }
          }
        }
      }

      // Điều khiển Media
      item {
        GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(14.dp)) {
          Text(
            text = "Phát nội dung (Media)",
            style = MaterialTheme.typography.labelMedium,
            color = TextSecondary,
            modifier = Modifier.align(Alignment.CenterHorizontally),
          )
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
          ) {
            GlassActionButton(
              onClick = { triggerKey(RemoteKeyEvent.MEDIA_REWIND) },
              enabled = isConnected,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.weight(1f).padding(end = 6.dp).testTag("key_rewind"),
            ) {
              Icon(
                imageVector = Icons.Rounded.FastRewind,
                contentDescription = "Tua lùi",
                tint = TextPrimary,
              )
            }
            GlassActionButton(
              onClick = { triggerKey(RemoteKeyEvent.MEDIA_PLAY_PAUSE) },
              enabled = isConnected,
              accent = true,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.weight(1.3f).padding(horizontal = 4.dp).testTag("key_play_pause"),
            ) {
              Icon(
                imageVector = Icons.Rounded.PlayArrow,
                contentDescription = "Phát hoặc tạm dừng",
                tint = AccentCyan,
              )
            }
            GlassActionButton(
              onClick = { triggerKey(RemoteKeyEvent.MEDIA_FAST_FORWARD) },
              enabled = isConnected,
              shape = RoundedCornerShape(16.dp),
              modifier = Modifier.weight(1f).padding(start = 6.dp).testTag("key_fast_forward"),
            ) {
              Icon(
                imageVector = Icons.Rounded.FastForward,
                contentDescription = "Tua tới",
                tint = TextPrimary,
              )
            }
          }
        }
      }

      // Gửi văn bản lên TV
      item {
        GlassCard(modifier = Modifier.fillMaxWidth()) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text = "Nhập chữ nhanh lên TV",
              style = MaterialTheme.typography.titleMedium,
            )
            HelpQuestionButton(
              title = "Gửi văn bản từ điện thoại lên TV",
              steps =
                listOf(
                  "Trên TV, di chuyển con trỏ vào ô tìm kiếm (ví dụ YouTube, CH Play hoặc trình duyệt).",
                  "Nhập nội dung vào ô bên dưới trên điện thoại rồi bấm Gửi. Hệ thống sẽ đẩy chuỗi chữ sang TV và tự bấm Enter.",
                ),
              safetyNote =
                "Lưu ý: Giao thức ADB input text hỗ trợ tốt nhất chữ không dấu và ký tự ASCII. Một số bàn phím TV có thể bỏ qua dấu tiếng Việt.",
              testTag = "help_remote_text_button",
            )
          }
          Spacer(modifier = Modifier.height(10.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            OutlinedTextField(
              value = tvTextInput,
              onValueChange = { tvTextInput = it },
              placeholder = { Text("Nhập tên phim, bài hát...", color = TextMuted) },
              singleLine = true,
              enabled = isConnected,
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
              keyboardActions =
                KeyboardActions(
                  onSend = {
                    focusManager.clearFocus()
                    onSendText(tvTextInput, true)
                    tvTextInput = ""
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
              modifier = Modifier.weight(1f).testTag("remote_text_input"),
            )
            GlassActionButton(
              onClick = {
                focusManager.clearFocus()
                onSendText(tvTextInput, true)
                tvTextInput = ""
              },
              enabled = isConnected && tvTextInput.isNotBlank(),
              accent = true,
              modifier = Modifier.height(54.dp).testTag("remote_send_text_button"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.Send,
                contentDescription = "Gửi chữ lên TV",
                tint = AccentCyan,
              )
            }
          }
        }
      }

      item {
        CollapsibleGuideCard(
          title = "Mẹo điều khiển nhanh & An toàn",
          summary = "Cách xử lý khi nút âm lượng hoặc tìm kiếm không phản hồi",
          steps =
            listOf(
              "Nếu bấm Tăng/Giảm âm lượng mà TV không đổi tiếng, hãy kiểm tra TV có đang xuất âm thanh qua HDMI ARC/Loa ngoài (CEC) hay không.",
              "Giữ TV và điện thoại cách router không quá xa để độ trễ phím bấm luôn dưới 50ms.",
            ),
          safetyNote =
            "Không bấm liên tục nút Nguồn nhiều lần để tránh TV bật/tắt đột ngột làm ngắt phiên ADB.",
        )
      }

      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun DpadDirectionButton(
  icon: ImageVector,
  description: String,
  enabled: Boolean,
  testTag: String,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = CircleShape,
    color = Color.Transparent,
    modifier = modifier.minimumInteractiveComponentSize().size(52.dp).testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = description,
        tint = if (enabled) TextPrimary else TextMuted,
        modifier = Modifier.size(34.dp),
      )
    }
  }
}

@Composable
private fun RemoteSmallKey(
  icon: ImageVector,
  label: String,
  tint: Color,
  enabled: Boolean,
  testTag: String,
  onClick: () -> Unit,
) {
  Column(
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(18.dp),
      color = GlassFillElevated,
      border = BorderStroke(1.dp, GlassBorderLight),
      modifier = Modifier.size(56.dp).testTag(testTag),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (enabled) tint else TextMuted,
          modifier = Modifier.size(24.dp),
        )
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelMedium,
      color = if (enabled) TextSecondary else TextMuted,
    )
  }
}
