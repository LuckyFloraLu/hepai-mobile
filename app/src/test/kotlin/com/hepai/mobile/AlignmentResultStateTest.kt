package com.hepai.mobile

import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import com.hepai.mobile.engine.ModelAlignmentQuality
import com.hepai.mobile.engine.ModelAlignmentResult
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AlignmentResultStateTest {
  @Test
  fun closingTheSheetKeepsTheResultAndInputChangesInvalidateIt() {
    val result = sampleAlignmentResult()
    val shown = AlignmentResultState().completed(result)

    assertTrue(shown.hasValidResult)
    assertTrue(shown.lastResult == result)

    val stale = shown.onInputChanged(hadVisibleResult = true)
    assertNull(stale.lastResult)
    assertTrue(stale.invalidated)
    assertFalse(stale.hasValidResult)

    val stillStale = stale.onInputChanged(hadVisibleResult = false)
    assertTrue(stillStale.invalidated)
  }

  @Test
  fun changingInputsBeforeAnyResultDoesNotClaimAResultWasInvalidated() {
    val state = AlignmentResultState().onInputChanged(hadVisibleResult = false)

    assertFalse(state.invalidated)
    assertFalse(state.hasValidResult)
  }

  @Test
  fun aNewCompletedResultClearsTheStaleFlag() {
    val result = sampleAlignmentResult()
    val state = AlignmentResultState().completed(result).onInputChanged(true).completed(result)

    assertTrue(state.hasValidResult)
    assertFalse(state.invalidated)
  }

}

internal fun sampleAlignmentResult() =
    ModelAlignmentResult(
      mirrored = false,
      mirrorMode = "auto",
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
