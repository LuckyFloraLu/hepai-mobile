package com.hepai.mobile

import com.hepai.mobile.engine.LinearAlignment
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.ui.align.*
import org.junit.Assert.*
import org.junit.Test

class LinearAlignmentTest {
  @Test fun provisionalEditIsLinearAndLeavesOutsideFramesUntouched() {
    for (length in listOf(2000L, 6000L, 12001L)) {
      val mapping = LinearAlignment(500, 4500, 1500, 1500 + length)
      val plan = PracticeTimeline.linear(20000, mapping)
      assertEquals(24000 - length, plan.durationMs)
      assertEquals(1499L, plan.sourceMs(1499))
      assertEquals(500L, plan.referenceMs(1500))
      assertEquals(1500 + length / 2, plan.sourceMs(3500))
      assertEquals(1500 + length, plan.sourceMs(5500))
      assertEquals(1501 + length, plan.sourceMs(5501))
      assertEquals(20000L, plan.sourceMs(plan.durationMs))
      assertEquals(1f, plan.speedAtSource(0), 0f)
      assertEquals(mapping.rate.toFloat(), plan.speedAtSource(1500000), .00001f)
    }
  }

  @Test fun differentDurationsPreserveBothExactEndpointsOnEntry() {
    val ranges = AlignRanges.full(10001, 10000)
    val editor = TimelineEditor(10001, 10000, ranges, 0L)
    assertEquals(ranges, editor.ranges)
    assertTrue(editor.linearPreview)
    assertFalse(editor.looping)
    assertEquals(0L, editor.center)
    assertTrue(editor.viewportCenter - editor.span / 2 < 0f)
    assertTrue(editor.viewportCenter + editor.span / 2 > 10001f)
    editor.center = 10001
    assertEquals(10000L, editor.practiceTime)
  }

  @Test fun sharedGridUsesGuideTimeAndSeeksTheEntireLongerTake() {
    val linear = LinearAlignment(3000, 11000, 2000, 14000)
    val reference = linear.samples(10, false)
    val practice = linear.samples(10, true)
    assertEquals(80, practice.size)
    assertEquals(reference.map { it.clockMs }, practice.map { it.clockMs })
    assertEquals(2000L, practice.first().seekMs)
    assertEquals(8000L, practice[40].seekMs)
    assertEquals(13850L, practice.last().seekMs)
    assertEquals(14000L, linear.practiceMs(11000))
    assertEquals(7000L, linear.referenceMs(8000))
    assertEquals(11000L, linear.referenceMs(14200))
    assertEquals(3000L, linear.referenceMs(1990))
    assertEquals(8.075, linear.practiceSeconds(7.05), 1e-9)
  }

  @Test fun slowerTakeUsesDistinctModelTimesEvenWithRepeatedSourceFrames() {
    val linear = LinearAlignment(750, 100750, 1000, 1500)
    val practice = linear.samples(15, true)
    assertTrue(practice.zipWithNext().all { (a, b) -> a.clockMs < b.clockMs && a.seekMs <= b.seekMs })
    assertTrue(practice.all { it.seekMs in 1000 until 1500 })
    assertEquals(1250L, linear.practiceMs(50750))
    assertEquals(5, LinearAlignment(100, 600, 200, 950).samples(5, true).size)
  }

  @Test fun independentHandlesUseLocalBoundsAndSurviveMovementUndoAndRedo() {
    val editor = TimelineEditor(8000, 12000, AlignRanges(ClipRange(1000, 8000), ClipRange(0, 7000)), 1000)
    val before = editor.snapshot()
    editor.setSeparate(true)
    editor.checkpoint(before)
    assertEquals(AlignRanges.full(8000, 12000), editor.ranges)
    editor.restore(false)
    assertFalse(editor.separate)
    editor.restore(true)
    editor.trim(true, 3000)
    editor.trim(false, 12500)
    editor.lane = MediaRole.Reference
    editor.trim(false, 6000)
    val ranges = AlignRanges(ClipRange(0, 6000), ClipRange(2000, 11500))
    assertEquals(ranges, editor.ranges)
    editor.slide(editor.snapshot(), 2500, false)
    assertEquals(ranges, editor.ranges)
    editor.lane = MediaRole.Practice
    assertEquals(ClipRange(500, 10000), editor.activeRange)
    val previous = editor.snapshot()
    editor.trim(false, -5000)
    editor.checkpoint(previous)
    assertEquals(500L, editor.ranges.practice.durationMs)
    editor.restore(false)
    assertEquals(ranges, editor.ranges)
    editor.setSeparate(false)
    assertFalse(editor.separate)
    assertEquals(editor.ranges.reference.durationMs, editor.ranges.practice.durationMs)
  }

  @Test fun noOverlapCanStillPreviewTwoSourceSelections() {
    val placement = VideoPlacement(-5000, 6000)
    val editor = TimelineEditor(8000, 12000, placement.project(8000, 12000, null), placement.relativeMs)
    assertFalse(editor.canAlign)
    editor.setSeparate(true)
    assertTrue(editor.canAlign)
    editor.looping = true
    editor.center = 4000
    assertEquals(6000L, editor.practiceTime)
    editor.looping = false
    editor.setSeparate(false)
    assertFalse(editor.canAlign)
  }

  @Test fun aTooShortTakeDisablesBothActions() {
    val editor = TimelineEditor(8000, 490, AlignRanges.full(490, 490), 0)
    editor.setSeparate(true)
    assertFalse(editor.canAlign)
    assertNull(editor.linear)
  }
}
