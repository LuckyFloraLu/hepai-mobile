package com.hepai.mobile.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.hepai.mobile.ui.lumo.HepaiLumoTheme

/** 原型里重复出现的品牌色与面板色，供 Compose 页面直接取用。 */
object HepaiColors {
  val Accent = Color(0xFFC9F36A)
  val AccentInk = Color(0xFF0B1008)
  val Cyan = Color(0xFF8FDCFF)
  val Practice = Color(0xFFFFD48A)
  val Muted = Color(0xFF8D96A4)
  val Faint = Color(0xFF606A78)
  val Panel = Color(0xFF111419)
  val Slot = Color(0xFF15181D)
  val SlotThumb = Color(0xFF1C2027)
  val Line = Color(0x14FFFFFF)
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
    background = Color(0xFF07080A),
    onBackground = Color(0xFFF3F5F7),
    surface = Color(0xFF0D0F13),
    onSurface = Color(0xFFF3F5F7),
    surfaceVariant = Color(0xFF11141A),
    onSurfaceVariant = Color(0xFFC7CDD6),
    surfaceContainerLowest = Color(0xFF07080A),
    surfaceContainerLow = Color(0xFF0D0F13),
    surfaceContainer = Color(0xFF11141A),
    surfaceContainerHigh = Color(0xFF15181D),
    surfaceContainerHighest = Color(0xFF1A1F26),
    surfaceDim = Color(0xFF07080A),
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
