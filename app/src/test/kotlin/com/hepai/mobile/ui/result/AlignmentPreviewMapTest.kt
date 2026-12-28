package com.hepai.mobile.ui.result

import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import com.hepai.mobile.engine.ModelAlignmentQuality
import com.hepai.mobile.engine.ModelAlignmentResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlignmentPreviewMapTest {
  @Test
  fun interpolationAndSpeedUseMilliseconds() {
    val map = mapOf(0.0 to 0.0, 1.0 to 0.8, 2.0 to 2.0)
    assertEquals(400.0, map.practiceAt(500.0), 0.5)
    assertEquals(1_400.0, map.practiceAt(1500.0), 0.5)
    assertEquals(0.8f, map.speedAt(500.0), 0.001f)
    assertEquals(1.2f, map.speedAt(1500.0), 0.001f)
  }

  @Test
  fun outsideMappingIsClampedToEndpoints() {
    val map = mapOf(1.0 to 0.5, 2.0 to 1.5)
    assertEquals(500.0, map.practiceAt(0.0), 0.01)
    assertEquals(1500.0, map.practiceAt(3_000.0), 0.01)
    assertEquals(1.0f, map.speedAt(0.0), 0.001f)
    assertEquals(1.0f, map.speedAt(3_000.0), 0.001f)
  }

  @Test
  fun emptyOrSinglePointMappingIsRejected() {
    assertNull(AlignmentPreviewMap.from(result(reference = listOf(0.0), practice = listOf(0.0))))
    assertNull(AlignmentPreviewMap.from(result(reference = emptyList(), practice = emptyList())))
  }

  @Test
  fun duplicateReferenceTimesCollapseInsteadOfCreatingInfiniteSpeed() {
    val map = AlignmentPreviewMap.from(
      result(
        reference = listOf(0.0, 1.0, 1.0, 2.0),
        practice = listOf(0.0, 0.8, 0.9, 2.0),
      )
    )
    assertEquals(1_450.0, map!!.practiceAt(1500.0), 0.01)
    assertEquals(1.1f, map.speedAt(1500.0), 0.001f)
  }

  private fun mapOf(vararg points: Pair<Double, Double>): AlignmentPreviewMap =
    AlignmentPreviewMap.from(
      result(
        reference = points.map { it.first },
        practice = points.map { it.second },
      )
    )!!

  private fun result(
    reference: List<Double>,
    practice: List<Double>,
  ): ModelAlignmentResult =
    ModelAlignmentResult(
      mirrored = false,
      mirrorMode = "auto",
      cost = 0.0,
      mirrorRatio = Double.NaN,
      fps = 10,
      referenceQuality = ModelAlignmentQuality(Double.NaN, Double.NaN, 0),
      practiceQuality = ModelAlignmentQuality(Double.NaN, Double.NaN, 0),
      rawMappingReferenceSeconds = reference,
      rawMappingPracticeSeconds = practice,
      mappingReferenceSeconds = reference,
      mappingPracticeSeconds = practice,
      timingMode = AlignmentTimingMode.Precise,
      timingPolicy = AlignmentTimingPolicy.Default,
      timing = null,
      warnings = emptyList(),
      elapsedMs = 0L,
      referenceFrames = 0,
      practiceFrames = 0,
      referenceStartMs = 0L,
      referenceEndMs = 2_000L,
      practiceStartMs = 0L,
      practiceEndMs = 2_000L,
      referenceDurationMs = 2_000L,
      practiceDurationMs = 2_000L,
    )
}
