package com.hepai.mobile.ui.align

import com.hepai.mobile.media.MediaRole

/** 区间最短 0.5 秒，与原型保持一致。 */
const val MIN_RANGE_MS = 500L

data class ClipRange(
  val startMs: Long,
  val endMs: Long,
) {
  val durationMs: Long
    get() = (endMs - startMs).coerceAtLeast(0L)
}

data class AlignRanges(
  val reference: ClipRange,
  val practice: ClipRange,
) {
  fun range(role: MediaRole): ClipRange =
    when (role) {
      MediaRole.Reference -> reference
      MediaRole.Practice -> practice
    }

  fun withRange(role: MediaRole, range: ClipRange): AlignRanges =
    when (role) {
      MediaRole.Reference -> copy(reference = range)
      MediaRole.Practice -> copy(practice = range)
    }

  companion object {
    fun full(referenceDurationMs: Long, practiceDurationMs: Long): AlignRanges =
      AlignRanges(
        reference = ClipRange(0L, referenceDurationMs.coerceAtLeast(0L)),
        practice = ClipRange(0L, practiceDurationMs.coerceAtLeast(0L)),
      )
  }
}

/** 把任意输入夹到 [0, duration]，并保证选区不短于 0.5 秒。 */
fun clampRange(startMs: Long, endMs: Long, durationMs: Long): ClipRange {
  val duration = durationMs.coerceAtLeast(0L)
  if (duration == 0L) return ClipRange(0L, 0L)
  val minRange = MIN_RANGE_MS.coerceAtMost(duration)
  val safeStart = startMs.coerceIn(0L, duration - minRange)
  val safeEnd = endMs.coerceIn(safeStart + minRange, duration)
  return ClipRange(safeStart, safeEnd)
}
