package com.hepai.mobile.ui.align

import com.hepai.mobile.media.MediaRole
import org.junit.Assert.assertEquals
import org.junit.Test

class AlignRangesTest {
  @Test
  fun fullUsesClipDurations() {
    val ranges = AlignRanges.full(20_000L, 18_000L)

    assertEquals(ClipRange(0L, 20_000L), ranges.reference)
    assertEquals(ClipRange(0L, 18_000L), ranges.practice)
  }

  @Test
  fun clampKeepsInputInsideClip() {
    assertEquals(ClipRange(2_000L, 8_000L), clampRange(2_000L, 8_000L, 10_000L))
    assertEquals(ClipRange(0L, 10_000L), clampRange(-500L, 12_000L, 10_000L))
  }

  @Test
  fun clampKeepsAtLeastHalfSecond() {
    assertEquals(ClipRange(9_500L, 10_000L), clampRange(9_900L, 10_000L, 10_000L))
    assertEquals(ClipRange(2_000L, 2_500L), clampRange(2_000L, 2_100L, 10_000L))
  }

  @Test
  fun clampHandlesVeryShortClip() {
    assertEquals(ClipRange(0L, 300L), clampRange(0L, 300L, 300L))
    assertEquals(ClipRange(0L, 0L), clampRange(0L, 0L, 0L))
  }

  @Test
  fun repeatKeepsDemonstrationRangeAndResetsPractice() {
    val previous = AlignRanges(ClipRange(2_000L, 9_000L), ClipRange(1_000L, 5_000L))
    val next = repeatedPracticeRanges(previous, true, 10_000L, 8_000L)

    assertEquals(ClipRange(2_000L, 9_000L), next.reference)
    assertEquals(ClipRange(0L, 8_000L), next.practice)
  }

  @Test
  fun repeatResetsBothRangesWhenDemonstrationChanges() {
    val previous = AlignRanges(ClipRange(2_000L, 9_000L), ClipRange(1_000L, 5_000L))
    val next = repeatedPracticeRanges(previous, false, 10_000L, 8_000L)

    assertEquals(ClipRange(0L, 10_000L), next.reference)
    assertEquals(ClipRange(0L, 8_000L), next.practice)
  }

  @Test
  fun repeatClampsOldReferenceRangeToNewDuration() {
    val previous = AlignRanges(ClipRange(7_000L, 9_000L), ClipRange(0L, 1_000L))
    val next = repeatedPracticeRanges(previous, true, 8_000L, 2_000L)

    assertEquals(ClipRange(7_000L, 8_000L), next.reference)
  }

  @Test
  fun withRangeOnlyReplacesOneRole() {
    val ranges = AlignRanges.full(20_000L, 18_000L)
    val updated = ranges.withRange(MediaRole.Practice, ClipRange(1_000L, 5_000L))

    assertEquals(ClipRange(0L, 20_000L), updated.reference)
    assertEquals(ClipRange(1_000L, 5_000L), updated.practice)
    assertEquals(ClipRange(1_000L, 5_000L), updated.range(MediaRole.Practice))
  }
}
