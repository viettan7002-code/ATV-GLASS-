package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R

val BeVietnamProFontFamily = FontFamily(
  Font(R.font.be_vietnam_pro, FontWeight.Normal),
  Font(R.font.be_vietnam_pro, FontWeight.Medium),
  Font(R.font.be_vietnam_pro, FontWeight.SemiBold),
  Font(R.font.be_vietnam_pro, FontWeight.Bold),
)

val JetBrainsMonoFontFamily = FontFamily(
  Font(R.font.jetbrains_mono, FontWeight.Normal),
  Font(R.font.jetbrains_mono, FontWeight.Medium),
)

val AppTypography = Typography(
  displaySmall = TextStyle(
    fontFamily = BeVietnamProFontFamily,
    fontWeight = FontWeight.Bold,
    fontSize = 28.sp,
    lineHeight = 36.sp,
    letterSpacing = (-0.5).sp,
    color = TextPrimary,
  ),
  headlineMedium = TextStyle(
    fontFamily = BeVietnamProFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 22.sp,
    lineHeight = 28.sp,
    color = TextPrimary,
  ),
  titleLarge = TextStyle(
    fontFamily = BeVietnamProFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 18.sp,
    lineHeight = 26.sp,
    color = TextPrimary,
  ),
  titleMedium = TextStyle(
    fontFamily = BeVietnamProFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    color = TextPrimary,
  ),
  bodyLarge = TextStyle(
    fontFamily = BeVietnamProFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
    color = TextPrimary,
  ),
  bodyMedium = TextStyle(
    fontFamily = BeVietnamProFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 13.sp,
    lineHeight = 19.sp,
    color = TextSecondary,
  ),
  labelLarge = TextStyle(
    fontFamily = BeVietnamProFontFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    color = TextPrimary,
  ),
  labelMedium = TextStyle(
    fontFamily = BeVietnamProFontFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    color = TextSecondary,
  ),
  labelSmall = TextStyle(
    fontFamily = JetBrainsMonoFontFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 11.sp,
    lineHeight = 16.sp,
    color = TextMuted,
  ),
)
