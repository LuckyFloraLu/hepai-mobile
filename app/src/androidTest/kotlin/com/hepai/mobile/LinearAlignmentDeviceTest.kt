package com.hepai.mobile

import android.app.Application
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.ui.align.AlignRanges
import com.hepai.mobile.ui.align.ClipRange
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LinearAlignmentDeviceTest {
  @Test fun normalizeMatchReapplyAndExport() = runAlignment(slow = false)

  @Test fun slowDownAShorterTake() = runAlignment(slow = true)

  private fun runAlignment(slow: Boolean) {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app = instrumentation.targetContext.applicationContext as Application
    lateinit var vm: HepaiViewModel
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    fun await(screen: AppScreen) {
      val deadline = SystemClock.elapsedRealtime() + 180_000
      while (SystemClock.elapsedRealtime() < deadline) {
        var ready = false
        main {
          assertNull(vm.exportError)
          val state = vm.modelAlignmentState
          assertFalse(state.toString(), state is ModelAlignmentState.Failed)
          ready = vm.screen == screen
        }
        if (ready) return
        SystemClock.sleep(100)
      }
      fail("Timeout waiting for $screen")
    }
    val ranges = AlignRanges(ClipRange(2000, 5000), ClipRange(1000, if (slow) 2500 else 5500))
    main { vm = HepaiViewModel(app); vm.openDemo() }
    await(AppScreen.Result)
    main {
      vm.returnToAlign()
      val editor = vm.editorForProject()
      editor.setSeparate(true)
      for (role in listOf(MediaRole.Reference, MediaRole.Practice)) {
        editor.lane = role
        editor.trim(true, ranges.range(role).startMs)
        editor.trim(false, ranges.range(role).endMs)
      }
      vm.commitEditor()
      assertEquals(ranges, vm.alignRanges)
      vm.startModelAlignment()
    }
    await(AppScreen.Result)
    main {
      val result = requireNotNull(vm.lastAlignmentResult)
      assertEquals(30, result.referenceFrames)
      assertEquals(30, result.practiceFrames)
      assertEquals(if (slow) 0.5 else 1.5, requireNotNull(result.timing).averageRate, .00001)
      assertEquals(1.0, result.rawMappingPracticeSeconds.first(), .00001)
      assertEquals(ranges.practice.endMs / 1000.0, result.rawMappingPracticeSeconds.last(), .00001)
      assertEquals(-1000L, vm.resultReferenceStartMs)
      assertEquals(-1000L, vm.resultAudioSettings.offsetMs)
      assertEquals(ranges.practice.endMs, vm.timeline!!.sourceMs(4000))
      vm.returnToAlign()
      assertEquals(ranges, vm.editorForProject().ranges)
      vm.updateAlignmentSettings(vm.alignmentSettings.withTimingMode(AlignmentTimingMode.Precise))
      vm.startModelAlignment()
    }
    await(AppScreen.Result)
    main {
      assertEquals(AlignmentTimingMode.Precise, vm.lastAlignmentResult!!.timingMode)
      assertEquals(3, vm.timeline!!.sections.size)
      assertEquals(vm.draft.practice.asset!!.durationMs + ranges.reference.durationMs - ranges.practice.durationMs, vm.timeline!!.durationMs)
      vm.updateExportRange(500, 4500)
      vm.updateExportQuality(ExportQuality.HD720)
      vm.startExport()
    }
    await(AppScreen.Done)
    val uri = vm.lastExport!!.uri
    val reader = MediaMetadataRetriever()
    try {
      reader.setDataSource(app, uri)
      assertEquals(4000.0, reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble(), 120.0)
      assertEquals("yes", reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
    } finally {
      reader.release()
      app.contentResolver.delete(uri, null, null)
    }
  }
}
