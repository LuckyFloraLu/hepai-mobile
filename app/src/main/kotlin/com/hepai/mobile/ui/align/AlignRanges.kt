package com.hepai.mobile.ui.align

import com.hepai.mobile.engine.LinearAlignment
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
  internal val canAlign get() = minOf(reference.durationMs, practice.durationMs) >= MIN_RANGE_MS
  internal fun linearAlignment() = if (canAlign) {
    LinearAlignment(reference.startMs, reference.endMs, practice.startMs, practice.endMs)
  } else null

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

/**
 * “再练一次”的选区规则：示范没换就保留示范选区，只把我的视频重置为整段；
 * 换了示范则两边都从整段开始。对齐设置由调用方另行保留。
 */
fun repeatedPracticeRanges(
  previous: AlignRanges?,
  referenceUnchanged: Boolean,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): AlignRanges {
  val reference =
    if (referenceUnchanged && previous != null) {
      clampRange(previous.reference.startMs, previous.reference.endMs, referenceDurationMs)
    } else {
      ClipRange(0L, referenceDurationMs.coerceAtLeast(0L))
    }
  return AlignRanges(
    reference = reference,
    practice = ClipRange(0L, practiceDurationMs.coerceAtLeast(0L)),
  )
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

/** One selection on the common clock, projected into the two source files. */
fun commonRanges(timeline: CommonTimeline, offset: Long, requested: ClipRange? = null): AlignRanges {
  val lower = timeline.playStartMs
  val upper = timeline.playEndMs
  val minLength = MIN_RANGE_MS.coerceAtMost(upper - lower)
  val start = (requested?.startMs ?: lower).coerceIn(lower, upper - minLength)
  val end = (requested?.endMs ?: upper).coerceIn(start + minLength, upper)
  return AlignRanges(ClipRange(start, end), ClipRange(start - offset, end - offset))
}

/** Project times are signed. Only the matching engine uses reference-local coordinates. */
internal data class VideoPlacement(val reference: Long = 0, val practice: Long = 0) {
  val relativeMs get() = practice - reference

  fun project(referenceMs: Long, practiceMs: Long, requested: ClipRange?): AlignRanges {
    val axis = commonTimeline(relativeMs, referenceMs, practiceMs)
    if (axis.playDurationMs == 0L) {
      val ref = axis.playStartMs
      val take = (ref - relativeMs).coerceIn(0L, practiceMs)
      return AlignRanges(ClipRange(ref, ref), ClipRange(take, take))
    }
    val range = requested?.let {
      val length = minOf(it.durationMs, axis.playDurationMs)
      val start = it.startMs.coerceIn(axis.playStartMs, axis.playEndMs - length)
      ClipRange(start, start + length)
    }
    return commonRanges(axis, relativeMs, range)
  }
}
