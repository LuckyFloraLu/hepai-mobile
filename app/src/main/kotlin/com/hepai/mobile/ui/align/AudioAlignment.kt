package com.hepai.mobile.ui.align

import kotlin.math.abs
import kotlin.math.roundToLong

const val AUDIO_OFFSET_STEP_MS = 50L
const val AUDIO_SNAP_ZERO_MS = 80L

/** Where the reference and practice audio overlap on the reference timeline. */
data class AudioOverlap(
  val referenceStartMs: Long,
  val referenceEndMs: Long,
  val practiceStartMs: Long,
  val practiceEndMs: Long,
) {
  val durationMs: Long
    get() = (referenceEndMs - referenceStartMs).coerceAtLeast(0L)
}

/**
 * The offset is the common-time position of the practice audio's first sample. Keeping at least
 * 0.5s overlap gives a useful window in both directions.
 */
fun audioOffsetBounds(referenceDurationMs: Long, practiceDurationMs: Long): LongRange? {
  if (referenceDurationMs < MIN_RANGE_MS || practiceDurationMs < MIN_RANGE_MS) return null
  return -(practiceDurationMs - MIN_RANGE_MS)..(referenceDurationMs - MIN_RANGE_MS)
}

/**
 * Rounds to 0.05s steps and snaps values within 80ms of zero. The result always has a valid audio
 * overlap when both clips are long enough.
 */
fun snapAudioOffset(rawOffsetMs: Double, referenceDurationMs: Long, practiceDurationMs: Long): Long {
  val bounds = audioOffsetBounds(referenceDurationMs, practiceDurationMs) ?: return 0L
  val clamped = rawOffsetMs.coerceIn(bounds.first.toDouble(), bounds.last.toDouble())
  if (abs(clamped) < AUDIO_SNAP_ZERO_MS) return 0L
  val stepped =
    (clamped / AUDIO_OFFSET_STEP_MS).roundToLong() * AUDIO_OFFSET_STEP_MS
  return stepped.coerceIn(bounds.first, bounds.last)
}

/** Maps the practice clip placed at [offsetMs] on the reference timeline back to both sources. */
fun audioOverlap(
  offsetMs: Long,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): AudioOverlap? {
  if (referenceDurationMs < MIN_RANGE_MS || practiceDurationMs < MIN_RANGE_MS) return null
  val commonStart = offsetMs.coerceAtLeast(0L)
  val commonEnd = minOf(referenceDurationMs, offsetMs + practiceDurationMs)
  if (commonEnd - commonStart < MIN_RANGE_MS) return null
  return AudioOverlap(
    referenceStartMs = commonStart.coerceIn(0L, referenceDurationMs),
    referenceEndMs = commonEnd.coerceIn(0L, referenceDurationMs),
    practiceStartMs = (commonStart - offsetMs).coerceIn(0L, practiceDurationMs),
    practiceEndMs = (commonEnd - offsetMs).coerceIn(0L, practiceDurationMs),
  )
}

/**
 * Geometry for the common timeline. Reference is fixed at common time 0 and the practice clip is
 * placed at [offsetMs]. Both clips are fully visible in the union used for display; preview and
 * playback are limited to the overlap where both clips exist.
 */
data class CommonTimeline(
  val startMs: Long,
  val endMs: Long,
  val playStartMs: Long,
  val playEndMs: Long,
) {
  val spanMs: Long
    get() = (endMs - startMs).coerceAtLeast(1L)

  val playDurationMs: Long
    get() = (playEndMs - playStartMs).coerceAtLeast(0L)
}

fun commonTimeline(
  offsetMs: Long,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): CommonTimeline {
  val start = minOf(0L, offsetMs)
  val end = maxOf(referenceDurationMs, offsetMs + practiceDurationMs)
  val playStart = offsetMs.coerceAtLeast(0L).coerceAtMost(referenceDurationMs)
  val playEnd =
    (offsetMs + practiceDurationMs).coerceAtLeast(playStart).coerceAtMost(referenceDurationMs)
  return CommonTimeline(
    startMs = start,
    endMs = end,
    playStartMs = playStart,
    playEndMs = playEnd,
  )
}
