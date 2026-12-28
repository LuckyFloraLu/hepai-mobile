package com.hepai.mobile.ui.align

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioAlignmentTest {
  @Test
  fun boundsKeepHalfSecondOverlap() {
    val equal = audioOffsetBounds(20_000L, 20_000L)
    assertEquals(-19_500L, equal?.first)
    assertEquals(19_500L, equal?.last)

    val unequal = audioOffsetBounds(10_000L, 6_000L)
    assertEquals(-5_500L, unequal?.first)
    assertEquals(9_500L, unequal?.last)

    assertNull(audioOffsetBounds(400L, 6_000L))
  }

  @Test
  fun offsetSnapsNearZeroAndUsesFiftyMillisecondSteps() {
    assertEquals(0L, snapAudioOffset(0.0, 20_000L, 20_000L))
    assertEquals(0L, snapAudioOffset(70.0, 20_000L, 20_000L))
    assertEquals(0L, snapAudioOffset(-70.0, 20_000L, 20_000L))
    assertEquals(100L, snapAudioOffset(80.0, 20_000L, 20_000L))
    assertEquals(100L, snapAudioOffset(120.0, 20_000L, 20_000L))
    assertEquals(150L, snapAudioOffset(126.0, 20_000L, 20_000L))
    assertEquals(-100L, snapAudioOffset(-120.0, 20_000L, 20_000L))
    assertEquals(9_500L, snapAudioOffset(999_999.0, 10_000L, 6_000L))
    assertEquals(-5_500L, snapAudioOffset(-999_999.0, 10_000L, 6_000L))
  }

  @Test
  fun explicitNudgesCanMoveByOneStepFromZero() {
    assertEquals(50L, snapAudioOffset(50.0, 20_000L, 20_000L, snapToZero = false))
    assertEquals(-50L, snapAudioOffset(-50.0, 20_000L, 20_000L, snapToZero = false))
    assertEquals(0L, snapAudioOffset(0.0, 20_000L, 20_000L, snapToZero = false))
  }

  @Test
  fun audioSheetWaveformsKeepTheirScaleWhenTheOffsetChanges() {
    val axis = audioSheetTimeline(20_000L)
    val center = audioAxisPlacement(0L, 20_000L, axis)
    val moved = audioAxisPlacement(5_000L, 20_000L, axis)
    val negative = audioAxisPlacement(-2_000L, 20_000L, axis)

    assertEquals(0f, center.startFraction, 0.0001f)
    assertEquals(1f, center.widthFraction, 0.0001f)
    assertEquals(0.25f, moved.startFraction, 0.0001f)
    assertEquals(1f, moved.widthFraction, 0.0001f)
    assertEquals(-0.1f, negative.startFraction, 0.0001f)
    assertEquals(1f, negative.widthFraction, 0.0001f)
  }

  @Test
  fun overlapMapsBothSourcesAtPositiveAndNegativeOffsets() {
    val centered = audioOverlap(0L, 10_000L, 6_000L)!!
    assertEquals(0L, centered.referenceStartMs)
    assertEquals(6_000L, centered.referenceEndMs)
    assertEquals(0L, centered.practiceStartMs)
    assertEquals(6_000L, centered.practiceEndMs)

    val practiceLater = audioOverlap(2_000L, 10_000L, 6_000L)!!
    assertEquals(2_000L, practiceLater.referenceStartMs)
    assertEquals(8_000L, practiceLater.referenceEndMs)
    assertEquals(0L, practiceLater.practiceStartMs)
    assertEquals(6_000L, practiceLater.practiceEndMs)

    val practiceEarlier = audioOverlap(-2_000L, 10_000L, 6_000L)!!
    assertEquals(0L, practiceEarlier.referenceStartMs)
    assertEquals(4_000L, practiceEarlier.referenceEndMs)
    assertEquals(2_000L, practiceEarlier.practiceStartMs)
    assertEquals(6_000L, practiceEarlier.practiceEndMs)

    assertNull(audioOverlap(9_800L, 10_000L, 6_000L))
  }

  @Test
  fun commonTimelinePlacesBothClipsAndLimitsPreviewToTheirOverlap() {
    val centered = commonTimeline(0L, 10_000L, 6_000L)
    assertEquals(0L, centered.startMs)
    assertEquals(10_000L, centered.endMs)
    assertEquals(0L, centered.playStartMs)
    assertEquals(6_000L, centered.playEndMs)
    assertEquals(6_000L, centered.playDurationMs)

    val practiceLater = commonTimeline(2_000L, 10_000L, 6_000L)
    assertEquals(0L, practiceLater.startMs)
    assertEquals(10_000L, practiceLater.endMs)
    assertEquals(2_000L, practiceLater.playStartMs)
    assertEquals(8_000L, practiceLater.playEndMs)
    assertEquals(6_000L, practiceLater.playDurationMs)

    val practiceEarlier = commonTimeline(-2_000L, 10_000L, 6_000L)
    assertEquals(-2_000L, practiceEarlier.startMs)
    assertEquals(10_000L, practiceEarlier.endMs)
    assertEquals(0L, practiceEarlier.playStartMs)
    assertEquals(4_000L, practiceEarlier.playEndMs)
    assertEquals(4_000L, practiceEarlier.playDurationMs)

    val practiceLong = commonTimeline(6_000L, 10_000L, 6_000L)
    assertEquals(0L, practiceLong.startMs)
    assertEquals(12_000L, practiceLong.endMs)
    assertEquals(6_000L, practiceLong.playStartMs)
    assertEquals(10_000L, practiceLong.playEndMs)
  }
}
