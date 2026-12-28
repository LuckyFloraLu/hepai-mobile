package com.hepai.mobile

import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlignmentSettingsTest {
  @Test
  fun defaultsAreValidAndPreserveTheExistingProductDefaults() {
    val settings = AlignmentSettings()

    assertTrue(settings.isValid)
    assertTrue(settings.fps == 10)
    assertTrue(settings.mirror == "auto")
    assertTrue(settings.timingMode == AlignmentTimingMode.Smooth)
    assertTrue(settings.timingPolicy == AlignmentTimingPolicy.Default)
  }

  @Test
  fun onlyFpsAndMirrorRequireRawPoseExtractionAgain() {
    val base = AlignmentSettings()

    assertFalse(base.rawAnalysisInputsChanged(base))
    assertTrue(base.rawAnalysisInputsChanged(base.withFps(15)))
    assertTrue(base.rawAnalysisInputsChanged(base.withMirror("yes")))

    val timingOnly =
      base
        .withTimingMode(AlignmentTimingMode.Precise)
        .withTimingPolicy(AlignmentTimingPolicy(minRate = 0.7, maxRate = 1.3, maxRateChange = 0.3))
    assertFalse(base.rawAnalysisInputsChanged(timingOnly))
    assertTrue(base.timingInputsChanged(timingOnly))
  }

  @Test
  fun invalidParametersAreRejectedBeforeStartingAJob() {
    assertFalse(AlignmentSettings(fps = 12).isValid)
    assertFalse(AlignmentSettings(mirror = "flip").isValid)
    assertFalse(
      AlignmentSettings(
        timingPolicy = AlignmentTimingPolicy.Default.copy(minRate = 1.1)
      ).isValid
    )
  }
}
