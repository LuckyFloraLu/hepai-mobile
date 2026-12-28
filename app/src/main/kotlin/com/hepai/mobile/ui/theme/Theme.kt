package com.hepai.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.hepai.mobile.ui.lumo.HepaiLumoTheme

/** 原型里重复出现的品牌色与面板色，供 Compose 页面直接取用。 */
object HepaiColors {
  val Accent = Color(0xFFCEFA56)
  val ProgressTrack = Color(0xFF282B2D)
  val ReferenceWave = Color(0xFF8FDCFF)
  val PracticeWave = Color(0xFFFFD48A)
  val AccentInk = Color(0xFF0B1008)
  val Cyan = Color(0xFFBBA8FF)
  val Practice = Color(0xFFCEFA56)
  val Error = Color(0xFFFF6B7D)
  val Muted = Color(0xFFA5A6AE)
  val Subtle = Color(0xFF7C8797)
  // Faint 对比度不足，只允许用于禁用态和装饰，不能承载信息。
  val Faint = Color(0xFF606A78)
  val Panel = Color(0xFF15161A)
  val Card = Color(0xFF1A1B20)
  val Slot = Color(0xFF202126)
  val SlotThumb = Color(0xFF292A2F)
  val Line = Color(0x17FFFFFF)
  val Handle = Color(0xFF3A414C)
  val Scrim = Color(0xAD000000)
  val VideoBackground = Color(0xFF000000)
  val VideoScrimStrong = Color(0xB8000000)
  val VideoScrim = Color(0x8C000000)
  val VideoScrimSoft = Color(0x4D000000)
  val VideoLine = Color(0x47FFFFFF)
  val VideoLineSubtle = Color(0x29FFFFFF)
  val VideoLineFaint = Color(0x0FFFFFFF)
  val VideoInk = Color(0xFFFFFFFF)
  val TimelineMask = Color(0x9E000000)
  val TimelinePlaceholder = Color(0xFF161A20)
  val TimelinePlaceholderNeighbor = Color(0xFF20252D)
}

private val HepaiDarkColorScheme =
  darkColorScheme(
    primary = HepaiColors.Accent,
    onPrimary = HepaiColors.AccentInk,
    primaryContainer = Color(0xFF263112),
    onPrimaryContainer = Color(0xFFE8FAB5),
    secondary = HepaiColors.Cyan,
    onSecondary = Color(0xFF003345),
    tertiary = HepaiColors.Practice,
    onTertiary = Color(0xFF3D2A00),
    background = Color(0xFF0B0C0F),
    onBackground = Color(0xFFF3F5F7),
    surface = Color(0xFF0D0F13),
    onSurface = Color(0xFFF3F5F7),
    surfaceVariant = HepaiColors.Card,
    onSurfaceVariant = Color(0xFFC7CDD6),
    surfaceContainerLowest = Color(0xFF0B0C0F),
    surfaceContainerLow = Color(0xFF0D0F13),
    surfaceContainer = HepaiColors.Card,
    surfaceContainerHigh = Color(0xFF202126),
    surfaceContainerHighest = Color(0xFF1A1F26),
    surfaceDim = Color(0xFF0B0C0F),
    surfaceBright = Color(0xFF1B2028),
    outline = Color(0xFF2B323C),
    outlineVariant = Color(0xFF1A1F26),
    error = Color(0xFFFF6B7D),
    onError = Color(0xFF2B0005),
  )

@Composable
fun HepaiTheme(content: @Composable () -> Unit) {
  // Lumo UI supplies the component theme (colors, typography, ripple); Material 3 stays for
  // interop/compose primitives that haven't been migrated yet. Both share the Hepai palette.
  HepaiLumoTheme(isDarkTheme = true) {
    MaterialTheme(colorScheme = HepaiDarkColorScheme, content = content)
  }
}
