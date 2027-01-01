package com.hepai.mobile

import com.hepai.mobile.media.AudioWaveformLoader
import com.hepai.mobile.ui.components.waveLevel
import com.hepai.mobile.ui.result.*
import org.junit.Assert.*
import org.junit.Test

class ResultTimelineTest {
  private val range = ExportRange(2000, 6000)

  @Test fun browseNeverEditsAndRulerAlwaysSeeks() {
    for (lane in ResultLane.entries) {
      assertEquals(ResultDrag.Seek, resultDragAt(ResultMode.Browse, lane, true, 2000, range, 250))
    }
    for (mode in ResultMode.entries) {
      assertEquals(ResultDrag.Seek, resultDragAt(mode, ResultLane.Ruler, true, 6000, range, 250))
    }
  }

  @Test fun onlyUnlockedLanesMove() {
    fun hit(lane: ResultLane, audio: Boolean = true) =
      resultDragAt(ResultMode.Move, lane, audio, 2000, range, 250)
    assertEquals(ResultDrag.Reference, hit(ResultLane.Reference))
    assertEquals(ResultDrag.Video, hit(ResultLane.Video))
    assertEquals(ResultDrag.Audio, hit(ResultLane.Audio))
    assertEquals(ResultDrag.Seek, hit(ResultLane.Audio, false))
  }

  @Test fun exportHandlesStayInsideTheMovieAndCannotCross() {
    fun hit(t: Long) = resultDragAt(ResultMode.Select, ResultLane.Video, true, t, range, 250)
    assertEquals(ResultDrag.Start, hit(2200))
    assertEquals(ResultDrag.End, hit(5900))
    assertEquals(ResultDrag.Seek, hit(3100))
    assertEquals(ExportRange(5999, 6000), range.withBoundary(true, 7000, 9000))
    assertEquals(ExportRange(2000, 9000), range.withBoundary(false, 12000, 9000))
  }

  @Test fun waveformRetainsShortTransientsAndCapsMemory() {
    assertEquals(10000, AudioWaveformLoader.bucketCountFor(20_000))
    assertEquals(360000, AudioWaveformLoader.bucketCountFor(7_200_000))
    val sample = floatArrayOf(0f, 0f, 1f, 0f)
    assertTrue(waveLevel(sample, 0f, 1f) > .4f)
    assertEquals(0f, waveLevel(sample, 0f, .5f), .001f)
    assertEquals(1f, waveLevel(sample, .5f, .51f), .001f)
  }

  @Test fun negativeLeadInAndGuideTailAreReachableWithoutChangingTheExport() {
    val outputEnd = computeCommonResultDurationMs(20000, -2000, ResultAudioSettings(offsetMs = -3000), 20000, 20000)
    assertEquals(18000L, outputEnd)
    val bounds = previewBounds(-1000, 20000, -2000, -3000, outputEnd)
    assertEquals(-3000L, bounds.start)
    assertEquals(19000L, bounds.end)
    assertEquals(-1200L, bounds.clamp(-1200))
    assertEquals(ExportRange(0, 18000), clampExportRange(-3000, null, outputEnd))
  }

  @Test fun movingReferenceUsesItsOwnClockAndBlanksOutsideTheTrack() {
    assertEquals(1750L, guideTime(0, -1750, 20000))
    assertEquals(0L, guideTime(-1750, -1750, 20000))
    assertNull(guideTime(0, 350, 20000))
    assertNull(guideTime(19000, -1750, 20000))
  }
}
