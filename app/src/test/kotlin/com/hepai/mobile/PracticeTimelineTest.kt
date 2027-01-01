package com.hepai.mobile

import com.hepai.mobile.ui.align.ClipRange
import com.hepai.mobile.ui.align.commonRanges
import com.hepai.mobile.ui.align.commonTimeline
import org.junit.Assert.*
import org.junit.Test

class PracticeTimelineTest {
  private fun segment(start: Long, end: Long, ref: Long) = sampleAlignmentResult().copy(
    practiceStartMs = start, practiceEndMs = end,
    referenceStartMs = ref, referenceEndMs = ref + end - start,
    mappingPracticeSeconds = listOf((start + (end - start) * .25) / 1000),
    mappingReferenceSeconds = listOf((ref + (end - start) * .5) / 1000),
  )

  @Test fun repeatedEditsKeepOuterFootageAndUnaffectedPartsOfEarlierEdits() {
    val first = PracticeTimeline.original(12_000).replace(segment(2000, 6000, 4000))
    assertEquals(3000L, first.sourceMs(4000))
    assertEquals(6000L, first.referenceMs(4000))
    val disjoint = first.replace(segment(8000, 10000, 0))
    val overlap = disjoint.replace(segment(3500, 5000, 1000))
    assertEquals(4, overlap.alignedSections.size)
    for (source in listOf(500L, 2500L, 5400L, 7000L, 8500L, 11800L)) {
      val before = disjoint.outputMs(source)
      val after = overlap.outputMs(source)
      assertEquals(disjoint.referenceMs(before)?.toDouble() ?: -1.0, overlap.referenceMs(after)?.toDouble() ?: -1.0, 2.0)
      assertEquals(source.toDouble(), overlap.sourceMs(after).toDouble(), 2.0)
    }
    assertEquals(12_000L, overlap.sourceMs(overlap.durationMs))
    assertTrue(overlap.knots.zipWithNext().all { (a,b) -> b.source > a.source && b.output > a.output })
  }

  @Test fun oneSelectionProjectsToBothSourcesAtEitherOffset() {
    for (offset in listOf(-1500L, 2000L)) {
      val axis = commonTimeline(offset, 9000, 12000)
      val ranges = commonRanges(axis, offset, ClipRange(3500, 5500))
      assertEquals(ClipRange(3500-offset, 5500-offset), ranges.practice)
      val clamped = commonRanges(axis, offset, ClipRange(20000, 20500))
      assertEquals(axis.playEndMs, clamped.reference.endMs)
      assertEquals(500, clamped.practice.durationMs)
    }
  }
}
