package com.hepai.mobile.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelTimingTest {
  @Test
  fun defaultPolicyIsValidAndAcceptsConfiguredLimits() {
    assertTrue(AlignmentTimingPolicy.Default.isValid())
    assertTrue(AlignmentTimingPolicy(minRate = 0.5, maxRate = 1.5, maxRateChange = 0.25).isValid())
    assertFalse(AlignmentTimingPolicy.Default.copy(minRate = 1.01).isValid())
    assertFalse(AlignmentTimingPolicy.Default.copy(maxRate = 0.99).isValid())
    assertFalse(AlignmentTimingPolicy.Default.copy(maxRateChange = 0.0).isValid())
  }

  @Test
  fun preciseModeRestoresTheRawMappingFromAnAppliedResult() {
    val raw = rawResult()
    val smooth = raw.copy(
      mappingReferenceSeconds = listOf(0.0, 1.0),
      mappingPracticeSeconds = listOf(0.0, 0.75),
      timingMode = AlignmentTimingMode.Smooth,
      timing = ModelAlignmentTiming(
        averageRate = 0.75,
        minSpeed = 0.75,
        maxSpeed = 0.75,
        maxOffsetSeconds = 0.2,
        fallback = true,
        issues = emptyList(),
      ),
    )
    val policy = AlignmentTimingPolicy(minRate = 0.6, maxRate = 1.4, maxRateChange = 0.3)
    val result = AlignmentTiming.apply(smooth, AlignmentTimingMode.Precise, policy)

    assertEquals(AlignmentTimingMode.Precise, result.timingMode)
    assertEquals(policy, result.timingPolicy)
    assertNull(result.timing)
    assertEquals(raw.rawMappingReferenceSeconds, result.mappingReferenceSeconds)
    assertEquals(raw.rawMappingPracticeSeconds, result.mappingPracticeSeconds)
  }

  private fun rawResult() =
    ModelAlignmentResult(
      mirrored = false,
      mirrorMode = "no",
      cost = 1.0,
      mirrorRatio = 1.0,
      fps = 10,
      referenceQuality = ModelAlignmentQuality(1.0, 1.0, 2),
      practiceQuality = ModelAlignmentQuality(1.0, 1.0, 2),
      rawMappingReferenceSeconds = listOf(0.0, 1.0),
      rawMappingPracticeSeconds = listOf(0.0, 1.0),
      mappingReferenceSeconds = listOf(0.0, 1.0),
      mappingPracticeSeconds = listOf(0.0, 1.0),
      timingMode = AlignmentTimingMode.Precise,
      timingPolicy = AlignmentTimingPolicy.Default,
      timing = null,
      warnings = emptyList(),
      elapsedMs = 100,
      referenceFrames = 2,
      practiceFrames = 2,
      referenceStartMs = 0,
      referenceEndMs = 1_000,
      practiceStartMs = 0,
      practiceEndMs = 1_000,
      referenceDurationMs = 1_000,
      practiceDurationMs = 1_000,
    )
}
