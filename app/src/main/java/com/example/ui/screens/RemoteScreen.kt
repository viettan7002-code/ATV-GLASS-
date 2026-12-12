package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.RemoteKeyEvent
import com.example.data.TvConnectionState
import com.example.ui.components.CollapsibleGuideCard
import com.example.ui.components.GlassActionButton
import com.example.ui.components.GlassCard
import com.example.ui.components.HelpQuestionButton
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.BgObsidianTop
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassBorderSoft
import com.example.ui.theme.GlassFillBase
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun RemoteScreen(
  connectionState: TvConnectionState,
  tvScreenBitmap: Bitmap?,
  isMirroringLive: Boolean,
  isCapturingFrame: Boolean,
  mirrorError: String?,
  onToggleLiveMirroring: () -> Unit,
  onStopMirroring: () -> Unit,
  onCaptureSingleFrame: () -> Unit,
  onSendScreenTap: (normalizedX: Float, normalizedY: Float) -> Unit,
  onSendKey: (RemoteKeyEvent) -> Unit,
  onSendText: (text: String, pressEnter: Boolean) -> Unit,
  onGoToConnect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isConnected = connectionState is TvConnectionState.Connected
  val haptic = LocalHapticFeedback.current
  val focusManager = LocalFocusManager.current
  var tvTextInput by rememberSaveable { mutableStateOf("") }
  var showFullscreenMirror by rememberSaveable { mutableStateOf(false) }

  DisposableEffect(Unit) {
    onDispose { onStopMirroring() }
  }

  fun triggerKey(key: RemoteKeyEvent) {
    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    onSendKey(key)
  }

  val voiceLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
      if (result.resultCode == Activity.RESULT_OK) {
        val spoken =
          result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?.trim()
        if (!spoken.isNullOrBlank()) {
          onSendText(spoken, true)
        }
      }
    }

  fun launchPhoneVoiceInput() {
    val intent =
      Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
        putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        putExtra(RecognizerIntent.EXTRA_LANGUAGE, "vi-VN")
        putExtra(RecognizerIntent.EXTRA_PROMPT, "Nói nội dung để gửi lên TV...")
      }
    runCatching { voiceLauncher.launch(intent) }.onFailure {
      triggerKey(RemoteKeyEvent.VOICE_ASSIST)
    }
  }

  if (showFullscreenMirror && tvScreenBitmap != null) {
    Dialog(
      onDismissRequest = { showFullscreenMirror = false },
      properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
      Box(
        modifier = Modifier.fillMaxSize().background(BgObsidianTop),
        contentAlignment = Alignment.Center,
      ) {
        InteractiveTvScreenImage(
          bitmap = tvScreenBitmap,
          onTap = { nx, ny ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSendScreenTap(nx, ny)
          },
          modifier = Modifier.fillMaxSize(),
        )
        Row(
          modifier =
            Modifier
              .align(Alignment.TopEnd)
              .padding(16.dp)
              .clip(RoundedCornerShape(50))
              .background(GlassFillDark.copy(alpha = 0.85f))
              .border(1.dp, GlassBorderLight, RoundedCornerShape(50))
              .padding(horizontal = 6.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          IconButton(onClick = onToggleLiveMirroring) {
            Icon(
              imageVector = if (isMirroringLive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
              contentDescription = if (isMirroringLive) "Tạm dừng" else "Phát trực tiếp",
              tint = AccentCyan,
            )
          }
          IconButton(onClick = { showFullscreenMirror = false }) {
            Icon(
              imageVector = Icons.Rounded.Close,
              contentDescription = "Thu nhỏ màn hình TV",
              tint = TextPrimary,
            )
          }
        }
      }
    }
  }

  Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
    LazyColumn(
      modifier = Modifier.fillMaxSize().widthIn(max = 640.dp),
      contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
      verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
      // Màn hình TV trực tiếp ngay đầu trang Remote
      item {
        GlassCard(
          highlighted = isMirroringLive,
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
                imageVector = Icons.Rounded.LiveTv,
                contentDescription = null,
                tint = if (isMirroringLive) StatusConnected else AccentCyan,
              )
              Column {
                Text(
                  text = "Màn hình TV trực tiếp",
                  style = MaterialTheme.typography.titleMedium,
                )
                Text(
                  text =
                    if (isMirroringLive) "Đang cập nhật trực tiếp • Chạm lên màn hình để bấm"
                    else "Xem và chạm trực tiếp lên màn hình TV",
                  style = MaterialTheme.typography.labelMedium,
                  color = if (isMirroringLive) StatusConnected else TextMuted,
                )
              }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
              if (tvScreenBitmap != null) {
                IconButton(
                  onClick = { showFullscreenMirror = true },
                  modifier = Modifier.testTag("fullscreen_tv_screen_button"),
                ) {
                  Icon(
                    imageVector = Icons.Rounded.Fullscreen,
                    contentDescription = "Phóng to màn hình TV",
                    tint = TextPrimary,
                  )
                }
              }
              HelpQuestionButton(
                title = "Mở màn hình TV trực tiếp",
                steps =
                  listOf(
                    "Nhấn 'Mở màn hình TV' để liên tục truyền khung hình màn hình Android TV về điện thoại qua Wi-Fi.",
                    "Bạn có thể chạm trực tiếp vào bất kỳ nút hoặc ứng dụng nào trên hình ảnh TV để nhấn (input tap) ngay lập tức.",
                    "Nhấn nút Phóng to ở góc trên để xem toàn màn hình, hoặc nhấn 'Chụp ảnh' để lấy 1 khung hình tiết kiệm băng thông.",
                  ),
                safetyNote =
                  "Một số ứng dụng bản quyền (như Netflix, K+, DRM) có thể bảo mật hiển thị màn hình đen khi chụp qua ADB.",
                testTag = "help_live_tv_screen_button",
              )
            }
          }

          Spacer(modifier = Modifier.height(10.dp))

          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(18.dp))
                .background(GlassFillDark)
                .border(1.dp, GlassBorderLight, RoundedCornerShape(18.dp)),
            contentAlignment = Alignment.Center,
          ) {
            if (tvScreenBitmap != null) {
              InteractiveTvScreenImage(
                bitmap = tvScreenBitmap,
                onTap = { nx, ny ->
                  haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                  onSendScreenTap(nx, ny)
                },
                modifier = Modifier.fillMaxSize().testTag("tv_live_screen_canvas"),
              )
            } else {
              Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(16.dp),
              ) {
                if (isCapturingFrame) {
                  CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    color = AccentCyan,
                    strokeWidth = 2.5.dp,
                  )
                  Text(
                    text = "Đang tải khung hình từ TV...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                  )
                } else {
                  Icon(
                    imageVector = Icons.Rounded.LiveTv,
                    contentDescription = null,
                    tint = TextMuted,
                    modifier = Modifier.size(34.dp),
                  )
                  Text(
                    text = mirrorError ?: "Nhấn 'Mở màn hình TV' để xem trực tiếp tại đây",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (mirrorError != null) StatusError else TextMuted,
                  )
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
              onClick = onToggleLiveMirroring,
              enabled = isConnected,
              accent = !isMirroringLive,
              danger = isMirroringLive,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              modifier = Modifier.weight(1.4f).testTag("toggle_live_tv_screen_button"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = if (isMirroringLive) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                  contentDescription = null,
                  tint = if (isMirroringLive) StatusError else AccentCyan,
                  modifier = Modifier.size(18.dp),
                )
                Text(
                  text = if (isMirroringLive) "Dừng trực tiếp" else "Mở màn hình TV",
                  style = MaterialTheme.typography.labelLarge,
                  color = TextPrimary,
                )
              }
            }
            GlassActionButton(
              onClick = onCaptureSingleFrame,
              enabled = isConnected && !isCapturingFrame,
              contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
              modifier = Modifier.weight(1f).testTag("capture_tv_frame_button"),
            ) {
              Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Icon(
                  imageVector = Icons.Rounded.CameraAlt,
                  contentDescription = null,
                  tint = TextPrimary,
                  modifier = Modifier.size(16.dp),
                )
                Text(
                  text = "Chụp 1 ảnh",
                  style = MaterialTheme.typography.labelMedium,
                  color = TextPrimary,
                )
              }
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
          contentPadding = PaddingValues(vertical = 18.dp, horizontal = 16.dp),
        ) {
          Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier
                  .size(230.dp)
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
              DpadDirectionButton(
                icon = Icons.Rounded.KeyboardArrowUp,
                description = "Điều hướng Lên",
                enabled = isConnected,
                testTag = "key_dpad_up",
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                onClick = { triggerKey(RemoteKeyEvent.DPAD_UP) },
              )
              DpadDirectionButton(
                icon = Icons.Rounded.KeyboardArrowDown,
                description = "Điều hướng Xuống",
                enabled = isConnected,
                testTag = "key_dpad_down",
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp),
                onClick = { triggerKey(RemoteKeyEvent.DPAD_DOWN) },
              )
              DpadDirectionButton(
                icon = Icons.Rounded.KeyboardArrowLeft,
                description = "Điều hướng Trái",
                enabled = isConnected,
                testTag = "key_dpad_left",
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp),
                onClick = { triggerKey(RemoteKeyEvent.DPAD_LEFT) },
              )
              DpadDirectionButton(
                icon = Icons.Rounded.KeyboardArrowRight,
                description = "Điều hướng Phải",
                enabled = isConnected,
                testTag = "key_dpad_right",
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp),
                onClick = { triggerKey(RemoteKeyEvent.DPAD_RIGHT) },
              )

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
                modifier = Modifier.size(82.dp).testTag("key_dpad_ok"),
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

          Spacer(modifier = Modifier.height(16.dp))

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
              icon = Icons.Rounded.Mic,
              label = "Mic",
              tint = AccentCyan,
              enabled = isConnected,
              testTag = "key_mic",
              onClick = { triggerKey(RemoteKeyEvent.VOICE_ASSIST) },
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

      // Cụm Âm lượng & Kênh
      item {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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
                "Lưu ý: Giao thức ADB input text hỗ trợ tốt nhất chữ không dấu và ký tự ASCII.",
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
              onClick = { launchPhoneVoiceInput() },
              enabled = isConnected,
              accent = true,
              modifier = Modifier.height(54.dp).testTag("remote_voice_input_button"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Mic,
                contentDescription = "Nói bằng micro điện thoại để gửi lên TV",
                tint = AccentCyan,
              )
            }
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
          title = "Hướng dẫn dùng Remote & Màn hình TV",
          summary = "Cách điều khiển nút bấm và chạm trực tiếp lên ảnh màn hình TV",
          steps =
            listOf(
              "Dùng 'Mở màn hình TV' ở trên cùng để quan sát giao diện TV theo thời gian thực và chạm trực tiếp vào vị trí bất kỳ trên ảnh.",
              "Dùng cụm D-Pad 5 hướng, phím Âm lượng, Kênh và Media để điều khiển như remote gốc.",
            ),
          safetyNote =
            "Nếu bấm Nguồn tắt hẳn TV khiến Wi-Fi bị ngắt, bạn sẽ cần bật lại TV bằng remote vật lý.",
        )
      }

      item { Spacer(modifier = Modifier.height(12.dp)) }
    }
  }
}

@Composable
private fun InteractiveTvScreenImage(
  bitmap: Bitmap,
  onTap: (normalizedX: Float, normalizedY: Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
  Image(
    bitmap = imageBitmap,
    contentDescription = "Màn hình Android TV trực tiếp, chạm để điều khiển",
    contentScale = ContentScale.Fit,
    modifier =
      modifier.pointerInput(bitmap) {
        detectTapGestures { offset ->
          val w = size.width.toFloat().coerceAtLeast(1f)
          val h = size.height.toFloat().coerceAtLeast(1f)
          onTap(offset.x / w, offset.y / h)
        }
      },
  )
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
      modifier = Modifier.size(50.dp).testTag(testTag),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = label,
          tint = if (enabled) tint else TextMuted,
          modifier = Modifier.size(23.dp),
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
