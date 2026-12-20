package com.example.castplayer.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp

private val BaseTypography = Typography()
private val DisplayFont = FontFamily.Monospace

val Typography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = DisplayFont),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = DisplayFont),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = DisplayFont),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = DisplayFont),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = DisplayFont),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = DisplayFont),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = DisplayFont),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = DisplayFont),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = DisplayFont),
    bodyLarge = BaseTypography.bodyLarge.copy(fontFamily = DisplayFont, letterSpacing = 0.3.sp),
    bodyMedium = BaseTypography.bodyMedium.copy(fontFamily = DisplayFont),
    bodySmall = BaseTypography.bodySmall.copy(fontFamily = DisplayFont),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = DisplayFont),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = DisplayFont),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = DisplayFont)
)
