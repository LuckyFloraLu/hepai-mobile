package com.hepai.mobile.media

import java.util.Locale

/** 00:20 这样的时长文本；读不到时长时用占位符，不假装成 0 秒。 */
fun formatDuration(durationMs: Long): String {
  if (durationMs <= 0L) return "--:--"
  val totalSeconds = durationMs / 1000L
  val minutes = totalSeconds / 60L
  val seconds = totalSeconds % 60L
  return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
}

/** 00:00.0 这样的时间文本，用于区间编辑。传入 0 时返回 00:00.0。 */
fun formatPreciseTime(timeMs: Long): String {
  val totalTenths = timeMs.coerceAtLeast(0L) / 100L
  val minutes = totalTenths / 600L
  val seconds = (totalTenths / 10L) % 60L
  val tenths = totalTenths % 10L
  return String.format(Locale.ROOT, "%02d:%02d.%d", minutes, seconds, tenths)
}

fun formatSeconds(durationMs: Long): String =
  String.format(Locale.ROOT, "%.1f", durationMs.coerceAtLeast(0L) / 1000.0)

/** Player clock with one decimal: 0:06.2, 12:03.4. Used on top of the video overlays. */
fun formatPlaybackTime(timeMs: Long): String {
  val totalTenths = timeMs.coerceAtLeast(0L) / 100L
  val minutes = totalTenths / 600L
  val seconds = (totalTenths / 10L) % 60L
  val tenths = totalTenths % 10L
  return String.format(Locale.ROOT, "%d:%02d.%d", minutes, seconds, tenths)
}

fun formatResolution(width: Int, height: Int): String? =
  if (width > 0 && height > 0) "${width}×${height}" else null

/** 素材槽位、对齐设置等地方共用的单行摘要。 */
fun VideoAsset.metaSummary(): String = buildList {
  add(formatDuration(durationMs))
  formatResolution(width, height)?.let(::add)
}.joinToString(" · ")
