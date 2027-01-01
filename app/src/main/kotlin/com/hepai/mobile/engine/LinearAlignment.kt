package com.hepai.mobile.engine

import kotlin.math.ceil
import kotlin.math.roundToLong

/** Both decoders sample the same instants on the guide clock. Only file seeks
 * and the final source mapping use the original practice clock. */
internal data class LinearAlignment(
  val referenceStartMs: Long,
  val referenceEndMs: Long,
  val practiceStartMs: Long,
  val practiceEndMs: Long,
) {
  val durationMs = referenceEndMs - referenceStartMs
  val rate = (practiceEndMs - practiceStartMs).toDouble() / durationMs

  init {
    require(durationMs > 0 && practiceEndMs > practiceStartMs)
  }

  fun practiceMs(referenceMs: Long): Long =
    practiceStartMs + ((referenceMs - referenceStartMs).coerceIn(0, durationMs) * rate).roundToLong()

  fun referenceMs(practiceMs: Long): Long =
    referenceStartMs + ((practiceMs - practiceStartMs).coerceIn(0, practiceEndMs - practiceStartMs) / rate).roundToLong()

  fun practiceSeconds(referenceSeconds: Double): Double =
    practiceStartMs / 1000.0 + (referenceSeconds - referenceStartMs / 1000.0)
      .coerceIn(0.0, durationMs / 1000.0) * rate

  // The native matcher needs at least five usable poses per track.
  fun sampleCount(fps: Int) = maxOf(5, ceil(durationMs * fps / 1000.0).toInt())

  fun samples(fps: Int, practice: Boolean): List<PoseSample> {
    val count = sampleCount(fps)
    return List(count) { index ->
      val time = referenceStartMs + index * durationMs / count
      val seek = if (practice) practiceMs(time).coerceAtMost(practiceEndMs - 1) else time
      PoseSample(seek, time)
    }
  }
}

internal data class PoseSample(val seekMs: Long, val clockMs: Long)
