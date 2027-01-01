package com.hepai.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ResultExportTest {
  @Test
  fun defaultSoundtrackUsesReferenceAudio() {
    assertEquals(ResultAudioSource.Reference, ResultAudioSettings().source)
  }

  @Test
  fun normalizeSnapsAndClampsAudioControls() {
    val raw = ResultAudioSettings(
      source = ResultAudioSource.Reference,
      volume = 1.7f,
      sourceStartMs = 19_999L,
      offsetMs = -200L,
    )

    val normalized = normalizeResultAudio(raw, referenceDurationMs = 20_000L, practiceDurationMs = 15_000L)

    assertEquals(1f, normalized.volume)
    assertEquals(19_999L, normalized.sourceStartMs)
    assertEquals(-200L, normalized.offsetMs)

    val stepped = normalizeResultAudio(
      raw.copy(sourceStartMs = 1_260L, offsetMs = 2_270L),
      referenceDurationMs = 20_000L,
      practiceDurationMs = 15_000L,
    )
    assertEquals(1_250L, stepped.sourceStartMs)
    assertEquals(2_250L, stepped.offsetMs)
  }

  @Test
  fun referencePositionStartsOnlyAtItsOffsetAndStopsAtTheSourceEnd() {
    val settings = ResultAudioSettings(
      source = ResultAudioSource.Reference,
      sourceStartMs = 1_000L,
      offsetMs = 2_000L,
    )

    assertNull(resultAudioPositionMs(settings, 1_999L, referenceDurationMs = 8_000L, practiceDurationMs = 8_000L))
    assertEquals(1_000L, resultAudioPositionMs(settings, 2_000L, referenceDurationMs = 8_000L, practiceDurationMs = 8_000L))
    assertEquals(1_500L, resultAudioPositionMs(settings, 2_500L, referenceDurationMs = 8_000L, practiceDurationMs = 8_000L))
    assertNull(resultAudioPositionMs(settings, 9_000L, referenceDurationMs = 8_000L, practiceDurationMs = 8_000L))
    val practice = settings.copy(source = ResultAudioSource.Practice, sourceStartMs = 500L)
    assertEquals(
      1_500L,
      resultAudioPositionMs(
        practice,
        3_000L,
        referenceDurationMs = 2_000L,
        practiceDurationMs = 4_000L,
      ),
    )
    assertNull(
      resultAudioPositionMs(
        practice,
        7_500L,
        referenceDurationMs = 2_000L,
        practiceDurationMs = 4_000L,
      )
    )
  }

  @Test
  fun exportPlacementAddsLeadingSilenceWhenAudioStartsInsideTheWindow() {
    val settings = ResultAudioSettings(offsetMs = 1_000L, sourceStartMs = 200L)

    val placement = audioClipPlacement(
      settings,
      exportStartMs = 0L,
      exportEndMs = 10_000L,
      referenceDurationMs = 5_000L,
      practiceDurationMs = 5_000L,
    )

    assertEquals(1_000L, placement?.gapMs)
    assertEquals(200L, placement?.sourceStartMs)
    assertEquals(4_800L, placement?.playMs)
  }

  @Test
  fun exportPlacementSkipsAudioAlreadyPlayedBeforeTheWindow() {
    val settings = ResultAudioSettings(offsetMs = 1_000L, sourceStartMs = 200L)

    val placement = audioClipPlacement(
      settings,
      exportStartMs = 3_000L,
      exportEndMs = 7_000L,
      referenceDurationMs = 6_000L,
      practiceDurationMs = 6_000L,
    )

    assertEquals(0L, placement?.gapMs)
    assertEquals(2_200L, placement?.sourceStartMs)
    assertEquals(3_800L, placement?.playMs)
  }

  @Test
  fun exportPlacementIsAbsentWhenAudioStartsAfterTheWindow() {
    val settings = ResultAudioSettings(offsetMs = 2_000L)

    assertNull(
      audioClipPlacement(
        settings,
        exportStartMs = 0L,
        exportEndMs = 1_500L,
        referenceDurationMs = 8_000L,
        practiceDurationMs = 8_000L,
      )
    )
  }

  @Test
  fun practiceAudioUsesItsOwnSourceDuration() {
    val placement =
      audioClipPlacement(
        ResultAudioSettings(source = ResultAudioSource.Practice, sourceStartMs = 1_000L),
        exportStartMs = 4_000L,
        exportEndMs = 6_000L,
        referenceDurationMs = 20_000L,
        practiceDurationMs = 8_000L,
      )

    assertEquals(0L, placement?.gapMs)
    assertEquals(5_000L, placement?.sourceStartMs)
    assertEquals(2_000L, placement?.playMs)
  }

  @Test
  fun exportRangeKeepsAtLeastOneMillisecondAndDefaultsToTheEnd() {
    assertEquals(ExportRange(0L, 20_000L), clampExportRange(0L, null, 20_000L))
    assertEquals(ExportRange(19_999L, 20_000L), clampExportRange(25_000L, null, 20_000L))
    assertEquals(ExportRange(2_500L, 5_000L), clampExportRange(2_500L, 5_000L, 20_000L))
    assertEquals(ExportRange(0L, 1L), clampExportRange(0L, 0L, 20_000L))
  }
  @Test
  fun commonDurationIncludesShiftedResultAndAudioTail() {
    val audio = ResultAudioSettings(
      source = ResultAudioSource.Reference,
      sourceStartMs = 5_000L,
      offsetMs = 20_000L,
    )

    assertEquals(
      35_000L,
      computeCommonResultDurationMs(
        planDurationMs = 20_000L,
        clipStartMs = 5_000L,
        settings = audio,
        referenceDurationMs = 20_000L,
        practiceDurationMs = 20_000L,
      ),
    )
    assertEquals(
      25_000L,
      computeCommonResultDurationMs(
        planDurationMs = 20_000L,
        clipStartMs = 5_000L,
        settings = ResultAudioSettings(source = ResultAudioSource.Mute),
        referenceDurationMs = 20_000L,
        practiceDurationMs = 20_000L,
      ),
    )
  }

  @Test
  fun resultClipStartSnapsToFiftyMilliseconds() {
    assertEquals(-200L, snapResultClipStartMs(-200L))
    assertEquals(-1300L, snapResultClipStartMs(-1275L))
    assertEquals(1_250L, snapResultClipStartMs(1_260L))
    assertEquals(1_300L, snapResultClipStartMs(1_280L))
  }


  @Test fun negativeAudioUsesSameSourcePositionInPreviewAndExport() {
    val settings = normalizeResultAudio(ResultAudioSettings(sourceStartMs = 500, offsetMs = -1260), 8000, 5000)
    assertEquals(-1250L, settings.offsetMs)
    assertEquals(1750L, resultAudioPositionMs(settings, 0, 8000, 5000))
    assertEquals(750L, resultAudioPositionMs(settings, -1000, 8000, 5000))
    assertEquals(AudioClipPlacement(0, 2750, 5250), audioClipPlacement(settings, 1000, 7000, 8000, 5000))
    assertNull(audioClipPlacement(settings, 6500, 8000, 8000, 5000))
  }
}
