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

fun formatResolution(width: Int, height: Int): String? =
  if (width > 0 && height > 0) "${width}×${height}" else null

/** 素材槽位和预览页共用的单行摘要。 */
fun VideoAsset.metaSummary(): String = buildList {
  add(formatDuration(durationMs))
  formatResolution(width, height)?.let(::add)
}.joinToString(" · ")
