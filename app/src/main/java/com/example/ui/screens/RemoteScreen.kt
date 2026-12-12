package com.example.ui.screens

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.speech.RecognizerIntent
import android.view.Surface
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Input
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VolumeDown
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LiveMirrorMode
import com.example.data.RemoteKeyEvent
import com.example.data.TvConnectionState
import com.example.ui.components.CollapsibleGuideCard
import com.example.ui.components.FullscreenTvMirrorDialog
import com.example.ui.components.GlassActionButton
import com.example.ui.components.GlassCard
import com.example.ui.components.LiveTvMirrorCard
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassBorderSoft
import com.example.ui.theme.GlassFillBase
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow

@Composable
fun RemoteScreen(
  connectionState: TvConnectionState,
  tvScreenBitmap: Bitmap?,
  isMirroringLive: Boolean,
  liveMirrorMode: LiveMirrorMode,
  hasRenderedVideoFrame: Boolean,
  videoAspectRatio: Float,
  isCapturingFrame: Boolean,
  mirrorError: String?,
  openKeyboardEvents: SharedFlow<String>,
  onRequestOpenSyncedKeyboard: () -> Unit,
  onSyncLiveText: (String) -> Unit,
  onCommitTvText: (text: String, pressEnter: Boolean) -> Unit,
  onKeyboardClosed: () -> Unit,
  onToggleLiveMirroring: () -> Unit,
  onStopMirroring: () -> Unit,
  onCaptureSingleFrame: () -> Unit,
  onSendScreenTap: (normalizedX: Float, normalizedY: Float) -> Unit,
  onAttachMirrorSurface: (Surface) -> Unit,
  onDetachMirrorSurface: (Surface) -> Unit,
  onSendKey: (RemoteKeyEvent) -> Unit,
  onClearBackgroundApps: () -> Unit,
  onGoToConnect: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isConnected = connectionState is TvConnectionState.Connected
  val haptic = LocalHapticFeedback.current
  val focusManager = LocalFocusManager.current
  val keyboardController = LocalSoftwareKeyboardController.current
  val searchFocusRequester = remember { FocusRequester() }

  var tvTextInput by remember { mutableStateOf(TextFieldValue("")) }
  var showQuickKeyboardBar by remember { mutableStateOf(false) }
  var showFullscreenMirror by remember { mutableStateOf(false) }
  var showFullscreenKeyboard by remember { mutableStateOf(false) }

  DisposableEffect(Unit) {
    onDispose {
      onKeyboardClosed()
      onStopMirroring()
    }
  }

  fun closePhoneKeyboard() {
    showQuickKeyboardBar = false
    showFullscreenKeyboard = false
    focusManager.clearFocus()
    keyboardController?.hide()
    onKeyboardClosed()
  }

  BackHandler(enabled = showQuickKeyboardBar) {
    closePhoneKeyboard()
  }

  fun submitCurrentTvText() {
    val current = tvTextInput.text
    onCommitTvText(current, true)
    tvTextInput = TextFieldValue("")
    showQuickKeyboardBar = false
    showFullscreenKeyboard = false
    focusManager.clearFocus()
    keyboardController?.hide()
  }

  LaunchedEffect(showQuickKeyboardBar) {
    if (showQuickKeyboardBar) {
      delay(60)
      runCatching { searchFocusRequester.requestFocus() }
      keyboardController?.show()
    }
  }

  LaunchedEffect(openKeyboardEvents) {
    openKeyboardEvents.collect { syncedTvText ->
      tvTextInput =
        TextFieldValue(
          text = syncedTvText,
          selection = TextRange(syncedTvText.length),
        )
      if (showFullscreenMirror) {
        showFullscreenKeyboard = true
      } else {
        val wasOpen = showQuickKeyboardBar
        showQuickKeyboardBar = true
        if (wasOpen) {
          delay(40)
          runCatching { searchFocusRequester.requestFocus() }
          keyboardController?.show()
        }
      }
    }
  }

  LaunchedEffect(tvTextInput.text, showQuickKeyboardBar, showFullscreenKeyboard) {
    if (!showQuickKeyboardBar && !showFullscreenKeyboard) return@LaunchedEffect
    delay(150)
    onSyncLiveText(tvTextInput.text)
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
          tvTextInput = TextFieldValue(spoken, TextRange(spoken.length))
          onCommitTvText(spoken, true)
          tvTextInput = TextFieldValue("")
          showQuickKeyboardBar = false
          showFullscreenKeyboard = false
          focusManager.clearFocus()
          keyboardController?.hide()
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

  val canOpenFullscreen =
    (liveMirrorMode == LiveMirrorMode.VIDEO_H264 && hasRenderedVideoFrame) || tvScreenBitmap != null

  if (showFullscreenMirror && canOpenFullscreen) {
    FullscreenTvMirrorDialog(
      tvScreenBitmap = tvScreenBitmap,
      isMirroringLive = isMirroringLive,
      liveMirrorMode = liveMirrorMode,
      hasRenderedVideoFrame = hasRenderedVideoFrame,
      videoAspectRatio = videoAspectRatio,
      showKeyboardInput = showFullscreenKeyboard,
      textValue = tvTextInput,
      onTextValueChange = { tvTextInput = it },
      onToggleKeyboard = {
        if (showFullscreenKeyboard) {
          showFullscreenKeyboard = false
          keyboardController?.hide()
          onKeyboardClosed()
        } else {
          onRequestOpenSyncedKeyboard()
        }
      },
      onCommitText = { submitCurrentTvText() },
      onToggleLiveMirroring = onToggleLiveMirroring,
      onSendScreenTap = onSendScreenTap,
      onAttachSurface = onAttachMirrorSurface,
      onDetachSurface = onDetachMirrorSurface,
      onDismiss = {
        showFullscreenKeyboard = false
        showFullscreenMirror = false
        onKeyboardClosed()
      },
    )
  }

  BoxWithConstraints(
    modifier = modifier.fillMaxSize().imePadding(),
    contentAlignment = Alignment.TopCenter,
  ) {
    val isLandscapeSplit = maxWidth >= 680.dp

    if (isLandscapeSplit) {
      Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        Box(modifier = Modifier.weight(1.1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
          LiveTvMirrorCard(
            isConnected = isConnected,
            tvScreenBitmap = tvScreenBitmap,
            isMirroringLive = isMirroringLive,
            liveMirrorMode = liveMirrorMode,
            hasRenderedVideoFrame = hasRenderedVideoFrame,
            videoAspectRatio = videoAspectRatio,
            isCapturingFrame = isCapturingFrame,
            mirrorError = mirrorError,
            isFullscreenOpen = showFullscreenMirror,
            maxPreviewHeight = 320.dp,
            onOpenFullscreen = { showFullscreenMirror = true },
            onToggleLiveMirroring = onToggleLiveMirroring,
            onCaptureSingleFrame = onCaptureSingleFrame,
            onOpenKeyboard = onRequestOpenSyncedKeyboard,
            onSendScreenTap = onSendScreenTap,
            onAttachSurface = onAttachMirrorSurface,
            onDetachSurface = onDetachMirrorSurface,
          )
        }
        CompactControlsList(
          isConnected = isConnected,
          onTriggerKey = ::triggerKey,
          onClearBackgroundApps = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClearBackgroundApps()
          },
          modifier = Modifier.weight(1f).fillMaxHeight(),
        )
      }
    } else {
      Column(
        modifier = Modifier.fillMaxSize().widthIn(max = 600.dp).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Luôn ghim ô màn hình TV trực tiếp ở trên cùng để không bị che hoặc cuộn mất
        LiveTvMirrorCard(
          isConnected = isConnected,
          tvScreenBitmap = tvScreenBitmap,
          isMirroringLive = isMirroringLive,
          liveMirrorMode = liveMirrorMode,
          hasRenderedVideoFrame = hasRenderedVideoFrame,
          videoAspectRatio = videoAspectRatio,
          isCapturingFrame = isCapturingFrame,
          mirrorError = mirrorError,
          isFullscreenOpen = showFullscreenMirror,
          maxPreviewHeight = 180.dp,
          onOpenFullscreen = { showFullscreenMirror = true },
          onToggleLiveMirroring = onToggleLiveMirroring,
          onCaptureSingleFrame = onCaptureSingleFrame,
          onOpenKeyboard = onRequestOpenSyncedKeyboard,
          onSendScreenTap = onSendScreenTap,
          onAttachSurface = onAttachMirrorSurface,
          onDetachSurface = onDetachMirrorSurface,
        )

        CompactControlsList(
          isConnected = isConnected,
          onTriggerKey = ::triggerKey,
          onClearBackgroundApps = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClearBackgroundApps()
          },
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )
      }
    }

    // Thanh gõ bàn phím nổi chỉ bật lên khi chạm ô tìm kiếm trên TV hoặc nhấn biểu tượng Bàn phím
    AnimatedVisibility(
      visible = showQuickKeyboardBar && !showFullscreenMirror,
      enter = slideInVertically { it } + fadeIn(),
      exit = slideOutVertically { it } + fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
      Row(
        modifier =
          Modifier
            .fillMaxWidth()
            .widthIn(max = 600.dp)
            .shadow(16.dp, RoundedCornerShape(22.dp), ambientColor = Color.Black.copy(alpha = 0.6f))
            .clip(RoundedCornerShape(22.dp))
            .background(GlassFillDark.copy(alpha = 0.94f))
            .border(1.dp, AccentCyan.copy(alpha = 0.65f), RoundedCornerShape(22.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        OutlinedTextField(
          value = tvTextInput,
          onValueChange = { tvTextInput = it },
          placeholder = { Text("Gõ chữ đồng bộ trực tiếp lên TV...", color = TextMuted, maxLines = 1) },
          singleLine = true,
          enabled = isConnected,
          keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
          keyboardActions =
            KeyboardActions(
              onSend = { submitCurrentTvText() }
            ),
          shape = RoundedCornerShape(14.dp),
          colors =
            OutlinedTextFieldDefaults.colors(
              focusedBorderColor = AccentCyan,
              unfocusedBorderColor = GlassBorderLight,
              focusedContainerColor = GlassFillBase,
              unfocusedContainerColor = GlassFillBase,
              focusedTextColor = TextPrimary,
              unfocusedTextColor = TextPrimary,
            ),
          modifier =
            Modifier
              .weight(1f)
              .focusRequester(searchFocusRequester)
              .testTag("remote_text_input"),
        )
        GlassActionButton(
          onClick = ::launchPhoneVoiceInput,
          enabled = isConnected,
          accent = true,
          contentPadding = PaddingValues(0.dp),
          modifier = Modifier.size(48.dp).testTag("remote_voice_input_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Mic,
            contentDescription = "Nói bằng micro điện thoại",
            tint = AccentCyan,
          )
        }
        GlassActionButton(
          onClick = { submitCurrentTvText() },
          enabled = isConnected && tvTextInput.text.isNotBlank(),
          accent = true,
          contentPadding = PaddingValues(0.dp),
          modifier = Modifier.size(48.dp).testTag("remote_send_text_button"),
        ) {
          Icon(
            imageVector = Icons.AutoMirrored.Rounded.Send,
            contentDescription = "Gửi chữ lên TV",
            tint = AccentCyan,
          )
        }
        IconButton(
          onClick = { closePhoneKeyboard() },
          modifier = Modifier.size(42.dp).testTag("close_quick_keyboard_button"),
        ) {
          Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "Đóng bàn phím",
            tint = TextSecondary,
          )
        }
      }
    }
  }
}

@Composable
private fun CompactControlsList(
  isConnected: Boolean,
  onTriggerKey: (RemoteKeyEvent) -> Unit,
  onClearBackgroundApps: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LazyColumn(
    modifier = modifier,
    contentPadding = PaddingValues(bottom = 12.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    // 1. Khung nút nguồn + nút Xóa đa nhiệm nền
    item {
      GlassCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          RemoteCompactKey(
            icon = Icons.Rounded.PowerSettingsNew,
            label = "Nguồn",
            tint = StatusError,
            enabled = isConnected,
            testTag = "key_power",
            modifier = Modifier.weight(1f),
            onClick = { onTriggerKey(RemoteKeyEvent.POWER) },
          )
          RemoteCompactKey(
            icon = Icons.Rounded.Input,
            label = "HDMI",
            tint = AccentCyan,
            enabled = isConnected,
            testTag = "key_input",
            modifier = Modifier.weight(1f),
            onClick = { onTriggerKey(RemoteKeyEvent.TV_INPUT) },
          )
          RemoteCompactKey(
            icon = Icons.Rounded.Settings,
            label = "Cài đặt",
            tint = TextPrimary,
            enabled = isConnected,
            testTag = "key_settings",
            modifier = Modifier.weight(1f),
            onClick = { onTriggerKey(RemoteKeyEvent.SETTINGS) },
          )
          RemoteCompactKey(
            icon = Icons.AutoMirrored.Rounded.VolumeOff,
            label = "Tắt tiếng",
            tint = StatusWarning,
            enabled = isConnected,
            testTag = "key_mute",
            modifier = Modifier.weight(1f),
            onClick = { onTriggerKey(RemoteKeyEvent.MUTE) },
          )
          RemoteCompactKey(
            icon = Icons.Rounded.CleaningServices,
            label = "Xóa nền",
            contentDesc = "Xóa đa nhiệm và giải phóng RAM nền trên TV",
            tint = AccentCyan,
            enabled = isConnected,
            testTag = "key_clear_recents",
            modifier = Modifier.weight(1f),
            onClick = onClearBackgroundApps,
          )
        }
      }
    }

    // 2. Cụm điều hướng gọn: Âm lượng (Trái) + D-Pad (Giữa) + Kênh (Phải) + 4 nút chính
    item {
      GlassCard(
        modifier = Modifier.fillMaxWidth(),
        highlighted = isConnected,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          // Cột Âm lượng bên trái
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            GlassActionButton(
              onClick = { onTriggerKey(RemoteKeyEvent.VOLUME_UP) },
              enabled = isConnected,
              accent = true,
              shape = CircleShape,
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(48.dp).testTag("key_vol_up"),
            ) {
              Icon(
                imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                contentDescription = "Tăng âm lượng",
                tint = AccentCyan,
                modifier = Modifier.size(20.dp),
              )
            }
            Text(
              text = "Âm",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
            GlassActionButton(
              onClick = { onTriggerKey(RemoteKeyEvent.VOLUME_DOWN) },
              enabled = isConnected,
              shape = CircleShape,
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(48.dp).testTag("key_vol_down"),
            ) {
              Icon(
                imageVector = Icons.Rounded.VolumeDown,
                contentDescription = "Giảm âm lượng",
                tint = TextPrimary,
                modifier = Modifier.size(20.dp),
              )
            }
          }

          // D-Pad 5 hướng gọn ở giữa
          Box(
            modifier =
              Modifier
                .size(164.dp)
                .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = 0.45f))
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
              modifier = Modifier.align(Alignment.TopCenter).padding(top = 4.dp),
              onClick = { onTriggerKey(RemoteKeyEvent.DPAD_UP) },
            )
            DpadDirectionButton(
              icon = Icons.Rounded.KeyboardArrowDown,
              description = "Điều hướng Xuống",
              enabled = isConnected,
              testTag = "key_dpad_down",
              modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
              onClick = { onTriggerKey(RemoteKeyEvent.DPAD_DOWN) },
            )
            DpadDirectionButton(
              icon = Icons.Rounded.KeyboardArrowLeft,
              description = "Điều hướng Trái",
              enabled = isConnected,
              testTag = "key_dpad_left",
              modifier = Modifier.align(Alignment.CenterStart).padding(start = 4.dp),
              onClick = { onTriggerKey(RemoteKeyEvent.DPAD_LEFT) },
            )
            DpadDirectionButton(
              icon = Icons.Rounded.KeyboardArrowRight,
              description = "Điều hướng Phải",
              enabled = isConnected,
              testTag = "key_dpad_right",
              modifier = Modifier.align(Alignment.CenterEnd).padding(end = 4.dp),
              onClick = { onTriggerKey(RemoteKeyEvent.DPAD_RIGHT) },
            )

            Surface(
              onClick = { onTriggerKey(RemoteKeyEvent.DPAD_CENTER) },
              enabled = isConnected,
              shape = CircleShape,
              color = if (isConnected) AccentCyan.copy(alpha = 0.25f) else GlassFillBase,
              border =
                BorderStroke(
                  width = 1.dp,
                  color = if (isConnected) AccentCyan.copy(alpha = 0.8f) else GlassBorderSoft,
                ),
              modifier = Modifier.size(58.dp).testTag("key_dpad_ok"),
            ) {
              Box(contentAlignment = Alignment.Center) {
                Text(
                  text = "OK",
                  style = MaterialTheme.typography.titleMedium,
                  fontWeight = FontWeight.Bold,
                  color = if (isConnected) TextPrimary else TextMuted,
                )
              }
            }
          }

          // Cột Chuyển kênh bên phải
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            GlassActionButton(
              onClick = { onTriggerKey(RemoteKeyEvent.CHANNEL_UP) },
              enabled = isConnected,
              accent = true,
              shape = CircleShape,
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(48.dp).testTag("key_ch_up"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Kênh tiếp",
                tint = AccentCyan,
                modifier = Modifier.size(20.dp),
              )
            }
            Text(
              text = "Kênh",
              style = MaterialTheme.typography.labelSmall,
              color = TextSecondary,
            )
            GlassActionButton(
              onClick = { onTriggerKey(RemoteKeyEvent.CHANNEL_DOWN) },
              enabled = isConnected,
              shape = CircleShape,
              contentPadding = PaddingValues(0.dp),
              modifier = Modifier.size(48.dp).testTag("key_ch_down"),
            ) {
              Icon(
                imageVector = Icons.Rounded.Remove,
                contentDescription = "Kênh trước",
                tint = TextPrimary,
                modifier = Modifier.size(20.dp),
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
          RemoteCompactKey(
            icon = Icons.AutoMirrored.Rounded.ArrowBack,
            label = "Quay lại",
            tint = TextPrimary,
            enabled = isConnected,
            testTag = "key_back",
            modifier = Modifier.weight(1f),
            onClick = { onTriggerKey(RemoteKeyEvent.BACK) },
          )
          RemoteCompactKey(
            icon = Icons.Rounded.Home,
            label = "Trang chủ",
            tint = AccentCyan,
            enabled = isConnected,
            testTag = "key_home",
            modifier = Modifier.weight(1f),
            onClick = { onTriggerKey(RemoteKeyEvent.HOME) },
          )
          RemoteCompactKey(
            icon = Icons.Rounded.Mic,
            label = "Mic",
            tint = AccentCyan,
            enabled = isConnected,
            testTag = "key_mic",
            modifier = Modifier.weight(1f),
            onClick = { onTriggerKey(RemoteKeyEvent.VOICE_ASSIST) },
          )
          RemoteCompactKey(
            icon = Icons.Rounded.Menu,
            label = "Menu",
            tint = TextPrimary,
            enabled = isConnected,
            testTag = "key_menu",
            modifier = Modifier.weight(1f),
            onClick = { onTriggerKey(RemoteKeyEvent.MENU) },
          )
        }
      }
    }

    // 3. Thanh Media gọn
    item {
      GlassCard(modifier = Modifier.fillMaxWidth(), contentPadding = PaddingValues(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
          GlassActionButton(
            onClick = { onTriggerKey(RemoteKeyEvent.MEDIA_REWIND) },
            enabled = isConnected,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = Modifier.weight(1f).testTag("key_rewind"),
          ) {
            Icon(
              imageVector = Icons.Rounded.FastRewind,
              contentDescription = "Tua lùi",
              tint = TextPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
          GlassActionButton(
            onClick = { onTriggerKey(RemoteKeyEvent.MEDIA_PLAY_PAUSE) },
            enabled = isConnected,
            accent = true,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = Modifier.weight(1.3f).testTag("key_play_pause"),
          ) {
            Icon(
              imageVector = Icons.Rounded.PlayArrow,
              contentDescription = "Phát hoặc tạm dừng",
              tint = AccentCyan,
              modifier = Modifier.size(22.dp),
            )
          }
          GlassActionButton(
            onClick = { onTriggerKey(RemoteKeyEvent.MEDIA_FAST_FORWARD) },
            enabled = isConnected,
            shape = RoundedCornerShape(14.dp),
            contentPadding = PaddingValues(vertical = 8.dp),
            modifier = Modifier.weight(1f).testTag("key_fast_forward"),
          ) {
            Icon(
              imageVector = Icons.Rounded.FastForward,
              contentDescription = "Tua tới",
              tint = TextPrimary,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }

    item {
      CollapsibleGuideCard(
        title = "Hướng dẫn dùng Remote & Màn hình TV",
        summary = "Mẹo xóa đa nhiệm và bật bàn phím nhanh",
        steps =
          listOf(
            "Nhấn 'Xóa nền' ở khung nút nguồn để đóng các ứng dụng chạy ngầm và giải phóng RAM cho TV.",
            "Chạm trúng ô tìm kiếm trên màn hình TV (hoặc nhấn biểu tượng bàn phím góc trên) để bật thẳng bàn phím điện thoại lên gõ.",
          ),
        safetyNote =
          "Nếu bấm Nguồn tắt hẳn TV khiến Wi-Fi bị ngắt, bạn sẽ cần bật lại TV bằng remote vật lý.",
      )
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
    modifier = modifier.minimumInteractiveComponentSize().size(48.dp).testTag(testTag),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        imageVector = icon,
        contentDescription = description,
        tint = if (enabled) TextPrimary else TextMuted,
        modifier = Modifier.size(28.dp),
      )
    }
  }
}

@Composable
private fun RemoteCompactKey(
  icon: ImageVector,
  label: String,
  tint: Color,
  enabled: Boolean,
  testTag: String,
  modifier: Modifier = Modifier,
  contentDesc: String = label,
  onClick: () -> Unit,
) {
  Column(
    modifier = modifier,
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(3.dp),
  ) {
    Surface(
      onClick = onClick,
      enabled = enabled,
      shape = RoundedCornerShape(14.dp),
      color = GlassFillElevated,
      border = BorderStroke(1.dp, GlassBorderLight),
      modifier = Modifier.size(46.dp).minimumInteractiveComponentSize().testTag(testTag),
    ) {
      Box(contentAlignment = Alignment.Center) {
        Icon(
          imageVector = icon,
          contentDescription = contentDesc,
          tint = if (enabled) tint else TextMuted,
          modifier = Modifier.size(20.dp),
        )
      }
    }
    Text(
      text = label,
      style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
      color = if (enabled) TextSecondary else TextMuted,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      textAlign = TextAlign.Center,
    )
  }
}
