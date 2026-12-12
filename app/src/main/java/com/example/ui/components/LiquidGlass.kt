package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AccentCyan
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.BgDeepIndigoBottom
import com.example.ui.theme.BgMidnightMid
import com.example.ui.theme.BgObsidianTop
import com.example.ui.theme.GlassBorderLight
import com.example.ui.theme.GlassBorderSoft
import com.example.ui.theme.GlassFillBase
import com.example.ui.theme.GlassFillDark
import com.example.ui.theme.GlassFillElevated
import com.example.ui.theme.GlassHighlight
import com.example.ui.theme.GlowCyan
import com.example.ui.theme.GlowIndigo
import com.example.ui.theme.GlowViolet
import com.example.ui.theme.StatusConnected
import com.example.ui.theme.StatusError
import com.example.ui.theme.StatusWarning
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Nền tối chuyển sắc (Dark Gradient) kết hợp các quầng sáng dịu tạo chiều sâu cho Liquid Glass.
 */
@Composable
fun LiquidGlassBackground(
  modifier: Modifier = Modifier,
  content: @Composable BoxScope.() -> Unit,
) {
  Box(
    modifier =
      modifier
        .fillMaxSize()
        .background(
          Brush.verticalGradient(
            colors = listOf(BgObsidianTop, BgMidnightMid, BgDeepIndigoBottom)
          )
        )
        .drawBehind {
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(GlowCyan.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(size.width * 0.14f, size.height * 0.10f),
                radius = size.minDimension * 0.72f,
              ),
            radius = size.minDimension * 0.72f,
            center = Offset(size.width * 0.14f, size.height * 0.10f),
          )
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(GlowIndigo.copy(alpha = 0.20f), Color.Transparent),
                center = Offset(size.width * 0.88f, size.height * 0.36f),
                radius = size.minDimension * 0.78f,
              ),
            radius = size.minDimension * 0.78f,
            center = Offset(size.width * 0.88f, size.height * 0.36f),
          )
          drawCircle(
            brush =
              Brush.radialGradient(
                colors = listOf(GlowViolet.copy(alpha = 0.12f), Color.Transparent),
                center = Offset(size.width * 0.32f, size.height * 0.88f),
                radius = size.minDimension * 0.65f,
              ),
            radius = size.minDimension * 0.65f,
            center = Offset(size.width * 0.32f, size.height * 0.88f),
          )
        },
    content = content,
  )
}

/**
 * Thẻ hiệu ứng kính mờ (Liquid Glass Card): nền bán trong suốt, viền sáng mảnh 1.dp, bo góc 24.dp, đổ bóng nhẹ.
 */
@Composable
fun GlassCard(
  modifier: Modifier = Modifier,
  cornerRadius: Dp = 24.dp,
  highlighted: Boolean = false,
  darkGlass: Boolean = false,
  contentPadding: PaddingValues = PaddingValues(18.dp),
  onClick: (() -> Unit)? = null,
  content: @Composable ColumnScope.() -> Unit,
) {
  val shape = RoundedCornerShape(cornerRadius)
  val fillBrush =
    when {
      darkGlass ->
        Brush.verticalGradient(
          colors = listOf(GlassFillDark.copy(alpha = 0.72f), GlassFillDark.copy(alpha = 0.90f))
        )
      highlighted ->
        Brush.linearGradient(
          colors = listOf(GlassHighlight, GlassFillElevated, GlassFillBase)
        )
      else ->
        Brush.linearGradient(
          colors = listOf(GlassFillElevated, GlassFillBase, Color(0x0DFFFFFF))
        )
    }

  val borderBrush =
    Brush.linearGradient(
      colors =
        if (highlighted) {
          listOf(AccentCyan.copy(alpha = 0.65f), GlassBorderSoft)
        } else {
          listOf(GlassBorderLight, GlassBorderSoft)
        }
    )

  val clickModifier =
    if (onClick != null) {
      Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
      Modifier
    }

  Box(
    modifier =
      modifier
        .shadow(
          elevation = 10.dp,
          shape = shape,
          ambientColor = Color.Black.copy(alpha = 0.45f),
          spotColor = AccentCyan.copy(alpha = if (highlighted) 0.22f else 0.08f),
        )
        .clip(shape)
        .background(fillBrush)
        .border(width = 1.dp, brush = borderBrush, shape = shape)
        .then(clickModifier)
  ) {
    Column(modifier = Modifier.padding(contentPadding), content = content)
  }
}

/**
 * Nút kính mờ đa năng có phản hồi chạm (ripple) và viền sáng mảnh 1.dp.
 */
@Composable
fun GlassActionButton(
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  accent: Boolean = false,
  danger: Boolean = false,
  shape: Shape = RoundedCornerShape(18.dp),
  contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
  content: @Composable () -> Unit,
) {
  val bgColor =
    when {
      !enabled -> Color(0x10FFFFFF)
      danger -> StatusError.copy(alpha = 0.22f)
      accent -> AccentCyan.copy(alpha = 0.24f)
      else -> GlassFillElevated
    }
  val borderColor =
    when {
      !enabled -> GlassBorderSoft
      danger -> StatusError.copy(alpha = 0.55f)
      accent -> AccentCyan.copy(alpha = 0.65f)
      else -> GlassBorderLight
    }

  Surface(
    onClick = onClick,
    enabled = enabled,
    shape = shape,
    color = bgColor,
    border = BorderStroke(1.dp, borderColor),
    modifier = modifier.minimumInteractiveComponentSize(),
  ) {
    Box(
      modifier = Modifier.padding(contentPadding),
      contentAlignment = Alignment.Center,
    ) {
      content()
    }
  }
}

/**
 * Biểu tượng dấu hỏi (?) mở hộp thoại hướng dẫn chi tiết bằng tiếng Việt tự nhiên.
 */
@Composable
fun HelpQuestionButton(
  title: String,
  steps: List<String>,
  safetyNote: String,
  modifier: Modifier = Modifier,
  testTag: String = "help_question_button",
) {
  var showDialog by rememberSaveable { mutableStateOf(false) }

  IconButton(
    onClick = { showDialog = true },
    modifier =
      modifier
        .testTag(testTag)
        .minimumInteractiveComponentSize()
        .size(40.dp)
        .clip(CircleShape)
        .background(GlassFillElevated)
        .border(1.dp, GlassBorderLight, CircleShape),
  ) {
    Icon(
      imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
      contentDescription = "Hướng dẫn: $title",
      tint = AccentCyan,
      modifier = Modifier.size(20.dp),
    )
  }

  if (showDialog) {
    AlertDialog(
      onDismissRequest = { showDialog = false },
      containerColor = Color(0xFF0E1833),
      titleContentColor = TextPrimary,
      textContentColor = TextSecondary,
      icon = {
        Icon(
          imageVector = Icons.Rounded.Info,
          contentDescription = null,
          tint = AccentCyan,
          modifier = Modifier.size(28.dp),
        )
      },
      title = {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
        )
      },
      text = {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
          steps.forEachIndexed { index, step ->
            Row(
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Box(
                modifier =
                  Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(AccentCyan.copy(alpha = 0.20f))
                    .border(1.dp, AccentCyan.copy(alpha = 0.5f), CircleShape),
                contentAlignment = Alignment.Center,
              ) {
                Text(
                  text = "${index + 1}",
                  style = MaterialTheme.typography.labelMedium,
                  color = AccentCyan,
                )
              }
              Text(
                text = step,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.weight(1f),
              )
            }
          }

          Spacer(modifier = Modifier.height(4.dp))
          Box(
            modifier =
              Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(StatusWarning.copy(alpha = 0.14f))
                .border(1.dp, StatusWarning.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                .padding(12.dp),
          ) {
            Row(
              horizontalArrangement = Arrangement.spacedBy(8.dp),
              verticalAlignment = Alignment.Top,
            ) {
              Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = "Lưu ý an toàn",
                tint = StatusWarning,
                modifier = Modifier.size(18.dp),
              )
              Text(
                text = safetyNote,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary,
              )
            }
          }
        }
      },
      confirmButton = {
        Button(
          onClick = { showDialog = false },
          colors =
            ButtonDefaults.buttonColors(
              containerColor = AccentCyan,
              contentColor = BgObsidianTop,
            ),
        ) {
          Text("Đã hiểu", fontWeight = FontWeight.SemiBold)
        }
      },
    )
  }
}

/**
 * Thẻ hướng dẫn thu gọn (Collapsible Guide Card) dành cho người mới sử dụng ngay trên từng màn hình.
 */
@Composable
fun CollapsibleGuideCard(
  title: String,
  summary: String,
  steps: List<String>,
  safetyNote: String,
  modifier: Modifier = Modifier,
  initiallyExpanded: Boolean = false,
  icon: ImageVector = Icons.Rounded.Info,
) {
  var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }

  GlassCard(
    modifier = modifier.fillMaxWidth(),
    cornerRadius = 24.dp,
    contentPadding = PaddingValues(16.dp),
    onClick = { expanded = !expanded },
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        modifier = Modifier.weight(1f),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        Box(
          modifier =
            Modifier
              .size(34.dp)
              .clip(CircleShape)
              .background(AccentIndigo.copy(alpha = 0.22f))
              .border(1.dp, AccentIndigo.copy(alpha = 0.5f), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            imageVector = icon,
            contentDescription = null,
            tint = AccentCyan,
            modifier = Modifier.size(18.dp),
          )
        }
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
          )
          Text(
            text = summary,
            style = MaterialTheme.typography.bodyMedium,
            color = TextMuted,
            maxLines = if (expanded) 3 else 1,
            overflow = TextOverflow.Ellipsis,
          )
        }
      }
      Icon(
        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
        contentDescription = if (expanded) "Thu gọn hướng dẫn" else "Mở rộng hướng dẫn",
        tint = TextSecondary,
      )
    }

    AnimatedVisibility(
      visible = expanded,
      enter = expandVertically() + fadeIn(),
      exit = shrinkVertically() + fadeOut(),
    ) {
      Column(
        modifier = Modifier.padding(top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        steps.forEachIndexed { index, step ->
          Text(
            text = "${index + 1}. $step",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
          )
        }
        Box(
          modifier =
            Modifier
              .fillMaxWidth()
              .clip(RoundedCornerShape(14.dp))
              .background(StatusWarning.copy(alpha = 0.14f))
              .border(1.dp, StatusWarning.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
              .padding(10.dp),
        ) {
          Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Top,
          ) {
            Icon(
              imageVector = Icons.Rounded.WarningAmber,
              contentDescription = "Cảnh báo an toàn",
              tint = StatusWarning,
              modifier = Modifier.size(16.dp),
            )
            Text(
              text = safetyNote,
              style = MaterialTheme.typography.bodyMedium,
              color = TextPrimary,
            )
          }
        }
      }
    }
  }
}

/**
 * Thanh trạng thái kết nối TV nhỏ gọn ở đầu màn hình.
 */
@Composable
fun ConnectionStatusPill(
  isConnected: Boolean,
  isBusy: Boolean,
  statusLabel: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val dotColor =
    when {
      isConnected -> StatusConnected
      isBusy -> StatusWarning
      else -> StatusError
    }

  Surface(
    onClick = onClick,
    shape = RoundedCornerShape(50),
    color = GlassFillElevated,
    border =
      BorderStroke(
        width = 1.dp,
        color = if (isConnected) StatusConnected.copy(alpha = 0.55f) else GlassBorderLight,
      ),
    modifier = modifier.testTag("connection_status_pill"),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Box(
        modifier =
          Modifier
            .size(9.dp)
            .clip(CircleShape)
            .background(dotColor),
      )
      Icon(
        imageVector = Icons.Rounded.Tv,
        contentDescription = null,
        tint = if (isConnected) AccentCyan else TextMuted,
        modifier = Modifier.size(16.dp),
      )
      Text(
        text = statusLabel,
        style = MaterialTheme.typography.labelMedium,
        color = TextPrimary,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
  }
}

/**
 * Tiêu đề từng khu vực chức năng kèm nút (?) hướng dẫn ngay bên cạnh.
 */
@Composable
fun SectionHeaderWithHelp(
  title: String,
  subtitle: String,
  helpTitle: String,
  helpSteps: List<String>,
  helpSafetyNote: String,
  modifier: Modifier = Modifier,
  helpTestTag: String = "section_help_button",
) {
  Row(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineMedium,
        color = TextPrimary,
      )
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = subtitle,
        style = MaterialTheme.typography.bodyMedium,
        color = TextSecondary,
      )
    }
    Spacer(modifier = Modifier.width(12.dp))
    HelpQuestionButton(
      title = helpTitle,
      steps = helpSteps,
      safetyNote = helpSafetyNote,
      testTag = helpTestTag,
    )
  }
}

@Composable
fun ConfirmDangerDialog(
  title: String,
  message: String,
  confirmLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = Color(0xFF0E1833),
    titleContentColor = TextPrimary,
    textContentColor = TextSecondary,
    icon = {
      Icon(
        imageVector = Icons.Rounded.WarningAmber,
        contentDescription = null,
        tint = StatusWarning,
        modifier = Modifier.size(28.dp),
      )
    },
    title = { Text(text = title, style = MaterialTheme.typography.titleLarge) },
    text = { Text(text = message, style = MaterialTheme.typography.bodyMedium) },
    confirmButton = {
      Button(
        onClick = onConfirm,
        colors =
          ButtonDefaults.buttonColors(
            containerColor = StatusError,
            contentColor = Color.White,
          ),
      ) {
        Text(confirmLabel, fontWeight = FontWeight.SemiBold)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text("Hủy bỏ", color = TextSecondary)
      }
    },
  )
}
