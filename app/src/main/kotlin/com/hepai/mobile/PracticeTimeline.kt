package com.hepai.mobile

import com.hepai.mobile.engine.LinearAlignment
import com.hepai.mobile.engine.ModelAlignmentResult
import kotlin.math.roundToLong

/** Source and result timestamps, in microseconds. Every section owns both endpoints. */
data class TimeKnot(val source: Long, val output: Long)

data class PracticeSection(val knots: List<TimeKnot>, val referenceStart: Long? = null) {
  val start = knots.first().source
  val end = knots.last().source
  val length = knots.last().output

  fun outputAt(source: Long): Long = interpolate(source, true)
  fun sourceAt(output: Long): Long = interpolate(output, false)

  private fun interpolate(time: Long, bySource: Boolean): Long {
    fun key(p: TimeKnot) = if (bySource) p.source else p.output
    fun value(p: TimeKnot) = if (bySource) p.output else p.source
    val index = knots.binarySearchBy(time) { key(it) }
    if (index >= 0) return value(knots[index])
    val right = -index - 1
    if (right == 0) return value(knots.first())
    if (right == knots.size) return value(knots.last())
    val a = knots[right - 1]
    val b = knots[right]
    return value(a) + ((time - key(a)).toDouble() / (key(b) - key(a)) * (value(b) - value(a))).roundToLong()
  }

  fun slice(from: Long, to: Long): PracticeSection {
    val origin = outputAt(from)
    val points = buildList {
      add(TimeKnot(from, 0))
      knots.filter { it.source > from && it.source < to }.forEach { add(it.copy(output = it.output - origin)) }
      add(TimeKnot(to, outputAt(to) - origin))
    }
    return PracticeSection(points, referenceStart?.plus(origin))
  }
}

class PracticeTimeline private constructor(val sections: List<PracticeSection>) {
  val alignedSections = sections.filter { it.referenceStart != null }
  val durationUs = sections.sumOf { it.length }
  val durationMs = (durationUs / 1000).coerceAtLeast(1)
  val knots = buildList {
    var cursor = 0L
    for (section in sections) {
      section.knots.drop(if (isEmpty()) 0 else 1).forEach { add(it.copy(output = cursor + it.output)) }
      cursor += section.length
    }
  }
  private val full = PracticeSection(knots)
  fun sourceMs(output: Long) = full.sourceAt(output * 1000) / 1000
  fun outputMs(source: Long) = full.outputAt(source * 1000) / 1000
  fun referenceMs(output: Long): Long? {
    var remaining = output * 1000
    for (section in sections) {
      if (remaining < section.length) return section.referenceStart?.plus(remaining)?.div(1000)
      remaining -= section.length
    }
    return null
  }
  fun speedAtSource(timeUs: Long): Float {
    val k = segmentAt(timeUs)
    val a = knots[k]
    val b = knots[k + 1]
    return (b.source - a.source).toFloat() / (b.output - a.output)
  }
  fun nextSpeedChange(timeUs: Long): Long? = knots.getOrNull(segmentAt(timeUs) + 1)?.source?.takeIf { it < full.end }

  private fun segmentAt(timeUs: Long): Int {
    val i = knots.binarySearchBy(timeUs) { it.source }
    return (if (i >= 0) i else -i - 2).coerceIn(0, knots.size - 2)
  }

  fun replace(result: ModelAlignmentResult): PracticeTimeline {
    val from = result.practiceStartMs * 1000
    val to = result.practiceEndMs * 1000
    val origin = result.referenceStartMs * 1000
    val length = result.referenceEndMs * 1000 - origin
    require(from >= 0 && to <= full.end && from < to && length > 0)
    val points = mutableListOf(TimeKnot(from, 0))
    // Encoders need a strictly increasing clock. Join repeated DTW samples to
    // the next advancing point, keeping the exact user-selected endpoints.
    result.mappingPracticeSeconds.zip(result.mappingReferenceSeconds).forEach { (p, r) ->
      if (p.isFinite() && r.isFinite()) {
        val source = (p * 1e6).roundToLong()
        val output = (r * 1e6).roundToLong() - origin
        if (source > points.last().source && source < to && output > points.last().output && output < length) {
          points.add(TimeKnot(source, output))
        }
      }
    }
    points.add(TimeKnot(to, length))
    return replaceSection(PracticeSection(points, origin))
  }

  private fun replaceSection(section: PracticeSection): PracticeTimeline {
    val from = section.start
    val to = section.end
    val next = buildList {
      for (old in sections) {
        if (old.end <= from || old.start >= to) add(old)
        else {
          if (old.start < from) add(old.slice(old.start, from))
          if (old.end > to) add(old.slice(to, old.end))
        }
      }
      add(section)
    }.sortedBy { it.start }
    return PracticeTimeline(next)
  }

  companion object {
    internal fun fromSections(sections: List<PracticeSection>): PracticeTimeline {
      require(sections.isNotEmpty()) { "时间线为空" }
      return PracticeTimeline(sections)
    }

    /** Rebuild a provisional edit from source on every trim, so discarded
     * parts of the initial full-length stretch return to normal speed. */
    internal fun linear(durationMs: Long, mapping: LinearAlignment): PracticeTimeline {
      val section = PracticeSection(
        listOf(TimeKnot(mapping.practiceStartMs * 1000, 0),
          TimeKnot(mapping.practiceEndMs * 1000, mapping.durationMs * 1000)),
        mapping.referenceStartMs * 1000,
      )
      require(section.start >= 0 && section.end <= durationMs * 1000)
      return original(durationMs).replaceSection(section)
    }

    fun original(durationMs: Long): PracticeTimeline {
      val end = durationMs.coerceAtLeast(1) * 1000
      return PracticeTimeline(listOf(PracticeSection(listOf(TimeKnot(0, 0), TimeKnot(end, end)))))
    }
  }
}
