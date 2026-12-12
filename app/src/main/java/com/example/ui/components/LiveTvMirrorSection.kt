package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.Surface
import android.view.TextureView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.LiveMirrorMode
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.BgObsidianTop
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun LiveTvMirrorCard(
  isConnected: Boolean,
  tvScreenBitmap: Bitmap?,
  isMirroringLive: Boolean,
  liveMirrorMode: LiveMirrorMode,
  hasRenderedVideoFrame: Boolean,
  videoAspectRatio: Float,
  isCapturingFrame: Boolean,
  mirrorError: String?,
  isFullscreenOpen: Boolean,
  onOpenFullscreen: () -> Unit,
  onToggleLiveMirroring: () -> Unit,
  onCaptureSingleFrame: () -> Unit,
  onSendScreenTap: (normalizedX: Float, normalizedY: Float) -> Unit,
  onAttachSurface: (Surface) -> Unit,
  onDetachSurface: (Surface) -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  val canFullscreen =
    (liveMirrorMode == LiveMirrorMode.VIDEO_H264 && hasRenderedVideoFrame) || tvScreenBitmap != null

  val statusSubtitle =
    when {
      isMirroringLive && liveMirrorMode == LiveMirrorMode.VIDEO_H264 && hasRenderedVideoFrame ->
        "Đang phát video trực tiếp mượt • Chạm để bấm"
      isMirroringLive && liveMirrorMode == LiveMirrorMode.VIDEO_H264 ->
        "Đang kết nối luồng video từ TV..."
      isMirroringLive && liveMirrorMode == LiveMirrorMode.FRAME_STREAM ->
        "Đang cập nhật trực tiếp (Khung hình nhanh) • Chạm để bấm"
      mirrorError != null -> mirrorError
      else -> "Xem và chạm trực tiếp lên màn hình TV"
    }

  GlassCard(
    highlighted = isMirroringLive,
    modifier = modifier.fillMaxWidth(),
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
        modifier = Modifier.weight(1f),
      ) {
        Icon(
          imageVector = Icons.Rounded.LiveTv,
          contentDescription = null,
          tint =
            when {
              isMirroringLive -> StatusConnected
              mirrorError != null -> StatusError
              else -> AccentCyan
            },
        )
        Column {
          Text(
            text = "Màn hình TV trực tiếp",
            style = MaterialTheme.typography.titleMedium,
          )
          Text(
            text = statusSubtitle,
            style = MaterialTheme.typography.labelMedium,
            color =
              when {
                isMirroringLive -> StatusConnected
                mirrorError != null -> StatusError
                else -> TextMuted
              },
          )
        }
      }
      Row(verticalAlignment = Alignment.CenterVertically) {
        if (canFullscreen) {
          IconButton(
            onClick = onOpenFullscreen,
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
              "Nhấn 'Mở màn hình TV' để truyền luồng hình ảnh chuyển động trực tiếp từ Android TV về điện thoại qua Wi-Fi.",
              "Bạn có thể chạm trực tiếp vào bất kỳ nút hoặc ứng dụng nào trên màn hình TV để nhấn (input tap) ngay lập tức.",
              "Nếu TV không hỗ trợ truyền video H.264, ứng dụng sẽ tự động chuyển sang chế độ khung hình liên tục.",
            ),
          safetyNote =
            "Một số ứng dụng bản quyền (như Netflix, K+, DRM) có thể bảo mật hiển thị màn hình đen khi truyền qua ADB.",
          testTag = "help_live_tv_screen_button",
        )
      }
    }

    Spacer(modifier = Modifier.height(10.dp))

    val safeAspect = videoAspectRatio.coerceIn(0.5f, 2.5f)
    Box(
      modifier =
        Modifier
          .fillMaxWidth()
          .aspectRatio(safeAspect)
          .clip(RoundedCornerShape(18.dp))
          .background(GlassFillDark)
          .border(1.dp, GlassBorderLight, RoundedCornerShape(18.dp)),
      contentAlignment = Alignment.Center,
    ) {
      if (isMirroringLive && liveMirrorMode == LiveMirrorMode.VIDEO_H264 && !isFullscreenOpen) {
        LiveTvTextureSurface(
          isVisible = hasRenderedVideoFrame,
          onAttachSurface = onAttachSurface,
          onDetachSurface = onDetachSurface,
          onTap = { nx, ny ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSendScreenTap(nx, ny)
          },
          modifier = Modifier.fillMaxSize().testTag("tv_live_video_surface"),
        )
      }
      if (tvScreenBitmap != null && (!isMirroringLive || liveMirrorMode != LiveMirrorMode.VIDEO_H264 || !hasRenderedVideoFrame)) {
        InteractiveTvScreenImage(
          bitmap = tvScreenBitmap,
          onTap = { nx, ny ->
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onSendScreenTap(nx, ny)
          },
          modifier = Modifier.fillMaxSize().testTag("tv_live_screen_canvas"),
        )
      }

      val showLoadingOverlay =
        (isCapturingFrame && tvScreenBitmap == null && !hasRenderedVideoFrame) ||
          (isMirroringLive && liveMirrorMode == LiveMirrorMode.VIDEO_H264 && !hasRenderedVideoFrame && tvScreenBitmap == null)

      if (showLoadingOverlay) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(16.dp),
        ) {
          CircularProgressIndicator(
            modifier = Modifier.size(28.dp),
            color = AccentCyan,
            strokeWidth = 2.5.dp,
          )
          Text(
            text = "Đang tải luồng trực tiếp từ TV...",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
      } else if (!isMirroringLive && tvScreenBitmap == null) {
        Column(
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(16.dp),
        ) {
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
        enabled = isConnected && !isCapturingFrame && !isMirroringLive,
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

@Composable
fun FullscreenTvMirrorDialog(
  tvScreenBitmap: Bitmap?,
  isMirroringLive: Boolean,
  liveMirrorMode: LiveMirrorMode,
  hasRenderedVideoFrame: Boolean,
  videoAspectRatio: Float,
  onToggleLiveMirroring: () -> Unit,
  onSendScreenTap: (normalizedX: Float, normalizedY: Float) -> Unit,
  onAttachSurface: (Surface) -> Unit,
  onDetachSurface: (Surface) -> Unit,
  onDismiss: () -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  val safeAspect = videoAspectRatio.coerceIn(0.5f, 2.5f)

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier = Modifier.fillMaxSize().background(BgObsidianTop),
      contentAlignment = Alignment.Center,
    ) {
      BoxWithConstraints(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
      ) {
        val containerRatio =
          if (maxHeight.value > 0f) maxWidth.value / maxHeight.value else safeAspect
        val frameModifier =
          if (containerRatio > safeAspect) {
            Modifier.height(maxHeight).width(maxHeight * safeAspect)
          } else {
            Modifier.width(maxWidth).height(maxWidth / safeAspect)
          }

        Box(modifier = frameModifier, contentAlignment = Alignment.Center) {
          if (isMirroringLive && liveMirrorMode == LiveMirrorMode.VIDEO_H264) {
            LiveTvTextureSurface(
              isVisible = hasRenderedVideoFrame,
              onAttachSurface = onAttachSurface,
              onDetachSurface = onDetachSurface,
              onTap = { nx, ny ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSendScreenTap(nx, ny)
              },
              modifier = Modifier.fillMaxSize(),
            )
          }
          if (tvScreenBitmap != null && (!isMirroringLive || liveMirrorMode != LiveMirrorMode.VIDEO_H264 || !hasRenderedVideoFrame)) {
            InteractiveTvScreenImage(
              bitmap = tvScreenBitmap,
              onTap = { nx, ny ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onSendScreenTap(nx, ny)
              },
              modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }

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
        IconButton(onClick = onDismiss) {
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

@Composable
private fun LiveTvTextureSurface(
  isVisible: Boolean,
  onAttachSurface: (Surface) -> Unit,
  onDetachSurface: (Surface) -> Unit,
  onTap: (normalizedX: Float, normalizedY: Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val latestAttach by rememberUpdatedState(onAttachSurface)
  val latestDetach by rememberUpdatedState(onDetachSurface)
  val latestTap by rememberUpdatedState(onTap)
  var heldSurface by remember { mutableStateOf<Surface?>(null) }

  DisposableEffect(Unit) {
    onDispose {
      heldSurface?.let { s ->
        latestDetach(s)
        runCatching { s.release() }
      }
      heldSurface = null
    }
  }

  AndroidView(
    factory = { context ->
      TextureView(context).apply {
        alpha = if (isVisible) 1f else 0f
        surfaceTextureListener =
          object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, width: Int, height: Int) {
              val s = Surface(st)
              heldSurface = s
              latestAttach(s)
            }

            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, width: Int, height: Int) = Unit

            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
              heldSurface?.let { s ->
                latestDetach(s)
                runCatching { s.release() }
              }
              heldSurface = null
              return true
            }

            override fun onSurfaceTextureUpdated(st: SurfaceTexture) = Unit
          }
      }
    },
    update = { view ->
      view.alpha = if (isVisible) 1f else 0f
    },
    modifier =
      modifier.pointerInput(Unit) {
        detectTapGestures { offset ->
          val w = size.width.toFloat().coerceAtLeast(1f)
          val h = size.height.toFloat().coerceAtLeast(1f)
          latestTap(offset.x / w, offset.y / h)
        }
      },
  )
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
