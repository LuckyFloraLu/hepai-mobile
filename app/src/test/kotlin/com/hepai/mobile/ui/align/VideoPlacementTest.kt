package com.hepai.mobile.ui.align

import com.hepai.mobile.media.MediaRole
import org.junit.Assert.*
import org.junit.Test

class VideoPlacementTest {
  private fun editor(p: VideoPlacement) =
    TimelineEditor(20000, 18000, p.project(20000, 18000, null), p.relativeMs, p.reference)

  @Test fun eitherTrackCanLeadAndBothProjectToTheSameTime() {
    for (p in listOf(VideoPlacement(-1100, 700), VideoPlacement(400, -950), VideoPlacement(-600, -600))) {
      val ranges = p.project(20000, 18000, ClipRange(400, 3400))
      assertEquals(p.reference + ranges.reference.startMs, p.practice + ranges.practice.startMs)
      assertEquals(p.reference + ranges.reference.endMs, p.practice + ranges.practice.endMs)
      assertEquals(3000L, ranges.practice.durationMs)
      assertTrue(ranges.practice.startMs >= 0 && ranges.reference.startMs >= 0)
    }
  }

  @Test fun undoAndRedoRestoreBothSignedOrigins() {
    val e = editor(VideoPlacement(-1100, 700))
    fun move(lane: MediaRole, delta: Long) {
      e.lane = lane
      val base = e.snapshot()
      e.slide(base, delta, false)
      e.checkpoint(base)
    }
    fun assertStarts(ref: Long, take: Long) {
      assertEquals(ref, e.referenceStartMs)
      assertEquals(take, e.practiceStartMs)
      assertEquals(take - ref, e.offset)
    }
    move(MediaRole.Reference, 1500)
    assertStarts(400, 700)
    move(MediaRole.Practice, -1650)
    assertStarts(400, -950)
    e.restore(false)
    assertStarts(400, 700)
    e.restore(false)
    assertStarts(-1100, 700)
    e.restore(true)
    assertStarts(400, 700)
  }

  @Test fun disjointTracksRetainTheirPositionsUntilMovedBackIntoOverlap() {
    for (sign in listOf(-1L, 1L)) {
      val e = editor(VideoPlacement(0, sign * 25000))
      assertFalse(e.canAlign)
      assertTrue(e.moving)
      e.slide(e.snapshot(), -sign * 50, false)
      assertEquals(sign * 24950, e.practiceStartMs)
      assertFalse(e.canAlign)
      e.slide(e.snapshot(), -sign * 9000, false)
      assertTrue(e.canAlign)
      assertEquals(e.axis.playDurationMs, e.selection.durationMs)
    }
  }
}
