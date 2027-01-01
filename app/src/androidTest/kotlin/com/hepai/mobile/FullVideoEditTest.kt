package com.hepai.mobile

import android.app.Application
import android.media.MediaMetadataRetriever
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.ui.result.guideTime
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FullVideoEditTest {
  @Test fun alignAnInteriorSelectionAndSaveTheWholeMovie() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app = instrumentation.targetContext.applicationContext as Application
    lateinit var vm: HepaiViewModel
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    fun await(description: String, check: () -> Boolean) {
      val deadline = SystemClock.elapsedRealtime() + 180_000
      while (SystemClock.elapsedRealtime() < deadline) {
        var ready = false
        main { ready = check() }
        if (ready) return
        SystemClock.sleep(100)
      }
      fail(description)
    }
    main { vm = HepaiViewModel(app); vm.openDemo() }
    await("Demo import did not reach comparison") { vm.screen == AppScreen.Result }
    main {
      assertNull(vm.lastAlignmentResult)
      vm.updateResultReferenceStart(-1100)
      assertEquals(-1100L, vm.resultAudioSettings.offsetMs)
      assertEquals(1100L, resultAudioPositionMs(vm.resultAudioSettings, 0, 20000, 20000))
      vm.returnToAlign()
      val linked = vm.editorForProject()
      linked.lane = MediaRole.Reference
      linked.slide(linked.snapshot(), 1500, false)
      vm.commitEditor()
      vm.back()
      assertEquals(400L, vm.resultAudioSettings.offsetMs)
      assertEquals(400L, audioClipPlacement(vm.resultAudioSettings, 0, 10000, 20000, 20000)?.gapMs)
      val audio = ResultAudioSettings(offsetMs = -250)
      vm.updateResultAudioSettings(audio)
      vm.updateExportRange(500, 12000)
      vm.updateResultReferenceStart(-1100)
      vm.updateResultClipStart(700)
      vm.returnToAlign()
      val editor = vm.editorForProject()
      assertEquals(1800L, editor.offset)
      assertEquals(-1100L, editor.referenceStartMs)
      editor.lane = MediaRole.Reference
      editor.slide(editor.snapshot(), 600, false)
      editor.lane = MediaRole.Practice
      editor.slide(editor.snapshot(), -700, false)
      vm.commitEditor()
      vm.back()
      assertEquals(-500L, vm.resultReferenceStartMs)
      assertEquals(0L, vm.resultClipStartMs)
      assertEquals(audio, vm.resultAudioSettings)
      assertEquals(ExportRange(500, 12000), vm.exportRange)
      vm.updateExportRange(0, vm.resultCommonDurationMs)
      vm.updateResultReferenceStart(350)
      vm.returnToAlign()
      assertEquals(-350L, vm.editorForProject().offset)
      vm.back()
      vm.updateResultReferenceStart(-500)
      assertEquals(AppScreen.Result, vm.screen)
      vm.returnToAlign()
      assertEquals(500L, vm.editorForProject().offset)
      vm.updateRange(MediaRole.Reference, 2000, 5000)
      assertEquals(1500L, vm.alignRanges!!.practice.startMs)
      assertEquals(4500L, vm.alignRanges!!.practice.endMs)
      vm.startModelAlignment()
    }
    await("Model did not finish") {
      assertFalse(vm.modelAlignmentState.toString(), vm.modelAlignmentState is ModelAlignmentState.Failed)
      vm.screen == AppScreen.Result
    }
    main {
      assertEquals(3, vm.timeline!!.sections.size)
      assertEquals(-500L, vm.resultReferenceStartMs)
      assertEquals(0L, vm.resultClipStartMs)
      assertEquals(2000L, guideTime(1500, vm.resultReferenceStartMs, 20000))
      vm.back()
      assertEquals(AppScreen.Align, vm.screen)
      vm.updateRange(MediaRole.Reference, 7000, 9000)
      vm.viewLastAlignmentResult()
      vm.updateExportQuality(ExportQuality.HD720)
      vm.updateResultAudioSettings(ResultAudioSettings(ResultAudioSource.Reference, .8f))
      assertEquals(-500L, vm.resultAudioSettings.offsetMs)
      assertEquals(500L, audioClipPlacement(vm.resultAudioSettings, 0, 10000, 20000, 20000)?.sourceStartMs)
      vm.startExport()
    }
    await("Encoder did not finish") { assertNull(vm.exportError); vm.screen == AppScreen.Done }
    val summary = vm.lastExport!!
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(app, summary.uri)
      val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
      assertEquals(vm.draft.practice.asset!!.durationMs.toDouble(), duration.toDouble(), 120.0)
      assertEquals("yes", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
      assertEquals(720, minOf(
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt(),
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()))
      val original = MediaMetadataRetriever()
      try {
        original.setDataSource(app, vm.draft.practice.asset!!.uri)
        for (ms in listOf(500L, duration - 750L)) {
          fun pixels(r: MediaMetadataRetriever): IntArray {
            val frame = requireNotNull(r.getScaledFrameAtTime(ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST, 32, 32))
            return IntArray(frame.width * frame.height).also {
              frame.getPixels(it, 0, frame.width, 0, 0, frame.width, frame.height)
              frame.recycle()
            }
          }
          val a = pixels(original)
          val b = pixels(retriever)
          assertEquals(a.size, b.size)
          val error = a.indices.map { kotlin.math.abs(android.graphics.Color.green(a[it]) - android.graphics.Color.green(b[it])) }.average()
          assertTrue("Unselected frame at ${ms}ms differs by $error", error < 16)
        }
      } finally { original.release() }
    } finally {
      retriever.release()
      app.contentResolver.delete(summary.uri, null, null)
    }
  }
}
