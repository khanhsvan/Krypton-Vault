package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.model.AppThemeMode

private val ObsidianDarkColorScheme =
  darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = ObsidianCanvas,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = EmeraldBright,
    secondary = CyanTelemetry,
    onSecondary = ObsidianCanvas,
    secondaryContainer = CyanContainerDark,
    onSecondaryContainer = TextPrimaryDark,
    tertiary = AmberWarningDark,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    background = ObsidianCanvas,
    onBackground = TextPrimaryDark,
    surface = ObsidianSurface,
    onSurface = TextPrimaryDark,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = TextSecondaryDark,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceElevated,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutlineBright,
    outlineVariant = ObsidianOutline,
    error = CrimsonAlertDark,
    onError = TextPrimaryDark,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = CrimsonOnContainerDark,
  )

private val TitaniumLightColorScheme =
  lightColorScheme(
    primary = EmeraldDeep,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = CyanDeep,
    onSecondary = Color.White,
    secondaryContainer = CyanContainerLight,
    onSecondaryContainer = TextPrimaryLight,
    tertiary = AmberWarningLight,
    onTertiary = Color.White,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = AmberOnContainerLight,
    background = TitaniumCanvas,
    onBackground = TextPrimaryLight,
    surface = TitaniumSurface,
    onSurface = TextPrimaryLight,
    surfaceVariant = TitaniumSurfaceElevated,
    onSurfaceVariant = TextSecondaryLight,
    surfaceContainerLowest = TitaniumSurface,
    surfaceContainerLow = TitaniumSurface,
    surfaceContainer = TitaniumSurfaceElevated,
    surfaceContainerHigh = TitaniumSurfaceHighest,
    surfaceContainerHighest = TitaniumSurfaceHighest,
    outline = TitaniumOutlineBright,
    outlineVariant = TitaniumOutline,
    error = CrimsonAlertLight,
    onError = Color.White,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = CrimsonOnContainerLight,
  )

val VaultShapes =
  Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
  )

@Composable
fun KryptonVaultTheme(
  themeMode: AppThemeMode = AppThemeMode.SYSTEM,
  content: @Composable () -> Unit,
) {
  val isDark =
    when (themeMode) {
      AppThemeMode.SYSTEM -> isSystemInDarkTheme()
      AppThemeMode.DARK -> true
      AppThemeMode.LIGHT -> false
    }

  val colorScheme = if (isDark) ObsidianDarkColorScheme else TitaniumLightColorScheme

  MaterialTheme(
    colorScheme = colorScheme,
    typography = Typography,
    shapes = VaultShapes,
    content = content,
  )
}
