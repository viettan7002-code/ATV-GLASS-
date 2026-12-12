package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape

private val LiquidGlassColorScheme = darkColorScheme(
  primary = AccentCyan,
  onPrimary = BgObsidianTop,
  primaryContainer = GlassHighlight,
  onPrimaryContainer = TextPrimary,
  secondary = AccentIndigo,
  onSecondary = BgObsidianTop,
  secondaryContainer = GlassFillElevated,
  onSecondaryContainer = TextPrimary,
  tertiary = StatusConnected,
  onTertiary = BgObsidianTop,
  background = BgObsidianTop,
  onBackground = TextPrimary,
  surface = BgMidnightMid,
  onSurface = TextPrimary,
  surfaceVariant = GlassFillBase,
  onSurfaceVariant = TextSecondary,
  outline = GlassBorderLight,
  outlineVariant = GlassBorderSoft,
  error = StatusError,
  onError = BgObsidianTop,
)

private val LiquidGlassShapes = Shapes(
  small = RoundedCornerShape(14.dp),
  medium = RoundedCornerShape(20.dp),
  large = RoundedCornerShape(24.dp),
  extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun TvRemoteTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = LiquidGlassColorScheme,
    typography = AppTypography,
    shapes = LiquidGlassShapes,
    content = content,
  )
}
