package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration

private val ObsidianColorScheme =
  darkColorScheme(
    primary = CineAmber,
    onPrimary = ObsidianBg,
    primaryContainer = CineAmberDark,
    onPrimaryContainer = CineAmber,
    secondary = CyanTelemetry,
    onSecondary = ObsidianBg,
    secondaryContainer = ObsidianSurfaceHigh,
    onSecondaryContainer = BoneWhite,
    tertiary = SignalEmerald,
    onTertiary = ObsidianBg,
    tertiaryContainer = SignalEmeraldContainer,
    onTertiaryContainer = SignalEmerald,
    error = SafetyCrimson,
    onError = BoneWhite,
    errorContainer = SafetyCrimsonContainer,
    onErrorContainer = SafetyCrimson,
    background = ObsidianBg,
    onBackground = BoneWhite,
    surface = ObsidianSurface,
    onSurface = BoneWhite,
    surfaceVariant = ObsidianSurfaceElevated,
    onSurfaceVariant = MutedSlate,
    outline = ObsidianOutline,
  )

@Composable
fun MyApplicationTheme(content: @Composable () -> Unit) {
  val configuration = LocalConfiguration.current
  val isJa = remember(configuration) {
    val locales = configuration.locales
    if (!locales.isEmpty) locales[0].language == "ja" else true
  }
  val typography = remember(isJa) { buildAppTypography(isJapaneseLocale = isJa) }

  MaterialTheme(
    colorScheme = ObsidianColorScheme,
    typography = typography,
    content = content,
  )
}
