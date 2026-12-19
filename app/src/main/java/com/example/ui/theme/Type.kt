package com.example.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.Locale as ComposeLocale
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.sp
import com.example.R
import java.util.Locale

val NotoSansJpFontFamily = FontFamily(Font(R.font.noto_sans_jp, FontWeight.Normal))
val JetBrainsMonoFontFamily = FontFamily(Font(R.font.jetbrains_mono, FontWeight.Normal))

fun buildAppTypography(isJapaneseLocale: Boolean = Locale.getDefault().language == "ja"): Typography {
  // Always use Noto Sans JP for UI text containing Japanese kanji so glyphs never fall back to Chinese fonts
  val primaryFamily = NotoSansJpFontFamily
  val telemetryFamily = if (isJapaneseLocale) NotoSansJpFontFamily else JetBrainsMonoFontFamily
  val localeList =
    if (isJapaneseLocale) LocaleList("ja-JP")
    else LocaleList(ComposeLocale("ja-JP"), ComposeLocale("en-US"))

  return Typography(
    headlineSmall =
      TextStyle(
        fontFamily = primaryFamily,
        fontWeight = FontWeight.Bold,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        letterSpacing = (-0.2).sp,
        localeList = localeList,
      ),
    titleMedium =
      TextStyle(
        fontFamily = primaryFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 15.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
        localeList = localeList,
      ),
    titleSmall =
      TextStyle(
        fontFamily = primaryFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        letterSpacing = 0.2.sp,
        localeList = localeList,
      ),
    bodyMedium =
      TextStyle(
        fontFamily = primaryFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp,
        localeList = localeList,
      ),
    bodySmall =
      TextStyle(
        fontFamily = primaryFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 11.sp,
        lineHeight = 15.sp,
        localeList = localeList,
      ),
    labelMedium =
      TextStyle(
        fontFamily = telemetryFamily,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
        localeList = localeList,
      ),
    labelSmall =
      TextStyle(
        fontFamily = telemetryFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 10.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp,
        fontFeatureSettings = "tnum",
        localeList = localeList,
      ),
  )
}

val Typography: Typography = buildAppTypography()
