package com.hepai.mobile

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import com.hepai.mobile.engine.ModelAlignmentQuality
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.engine.ModelAlignmentTiming
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.ui.align.AlignRanges
import com.hepai.mobile.ui.align.ClipRange
import com.hepai.mobile.ui.align.VideoPlacement
import java.io.File
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProjectDraftTest {
  private val instrumentation = InstrumentationRegistry.getInstrumentation()
  private val app = instrumentation.targetContext.applicationContext as Application

  @Before fun clearBefore() { ProjectStore.clear(app) }
  @After fun clearAfter() { ProjectStore.clear(app) }

  @Test fun storedProjectRoundTripsAllEditableState() {
    val result = sampleResult()
    val timeline = PracticeTimeline.original(2000).replace(result)
    val project = SavedProject(
      reference = asset("reference", 2000),
      practice = asset("practice", 2000),
      ranges = AlignRanges(ClipRange(250, 1750), ClipRange(500, 2000)),
      separate = true,
      placement = VideoPlacement(300, -450),
      settings = AlignmentSettings(
        fps = 15,
        mirror = "yes",
        timingMode = AlignmentTimingMode.Smooth,
        timingPolicy = AlignmentTimingPolicy(0.7, 1.3, 0.35),
      ),
      timeline = timeline,
      resultState = AlignmentResultState(result),
      audioSettings = ResultAudioSettings(ResultAudioSource.Practice, 0.6f, 100, 250),
      audioLinked = false,
      exportQuality = ExportQuality.UHD4K,
      exportStartMs = 100,
      exportEndMs = 1500,
      pendingLinearAnchor = true,
    )

    assertTrue(ProjectStore.save(app, project))
    val loaded = requireNotNull(ProjectStore.load(app))
    assertEquals(project.reference, loaded.reference)
    assertEquals(project.practice, loaded.practice)
    assertEquals(project.ranges, loaded.ranges)
    assertEquals(project.separate, loaded.separate)
    assertEquals(project.placement, loaded.placement)
    assertEquals(project.settings, loaded.settings)
    assertEquals(project.timeline.sections, loaded.timeline.sections)
    assertEquals(project.resultState, loaded.resultState)
    assertEquals(project.audioSettings, loaded.audioSettings)
    assertEquals(project.audioLinked, loaded.audioLinked)
    assertEquals(project.exportQuality, loaded.exportQuality)
    assertEquals(project.exportStartMs, loaded.exportStartMs)
    assertEquals(project.exportEndMs, loaded.exportEndMs)
    assertEquals(project.pendingLinearAnchor, loaded.pendingLinearAnchor)
  }

  @Test fun leavingAndExitingOfferSaveAndCanRestoreTheProject() {
    lateinit var vm: HepaiViewModel
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    fun await(description: String, check: () -> Boolean) {
      val deadline = SystemClock.elapsedRealtime() + 30_000
      while (SystemClock.elapsedRealtime() < deadline) {
        var ready = false
        main { ready = check() }
        if (ready) return
        SystemClock.sleep(50)
      }
      fail(description)
    }

    main { vm = HepaiViewModel(app); vm.openDemo() }
    await("Demo did not load") { vm.screen == AppScreen.Result && vm.draft.ready != null }
    main {
      assertTrue(vm.hasUnsavedProject)
      vm.back()
      assertEquals(ProjectSavePrompt.LeaveProject, vm.savePrompt)
      assertEquals(AppScreen.Result, vm.screen)
      vm.saveAndContinue()
      assertEquals(AppScreen.Home, vm.screen)
      assertFalse(vm.hasUnsavedProject)
      assertNotNull(ProjectStore.load(app))
    }
    main {
      vm = HepaiViewModel(app)
      assertTrue(vm.hasResumableProject)
      assertFalse(vm.hasUnsavedProject)
      vm.continueProject()
      assertEquals(AppScreen.Result, vm.screen)
      vm.updateExportQuality(ExportQuality.HD720)
      assertTrue(vm.hasUnsavedProject)
      vm.requestExitApp()
      assertEquals(ProjectSavePrompt.ExitApp, vm.savePrompt)
      vm.saveAndContinue()
      assertTrue(vm.exitRequested)
    }
  }

  @Test fun backgroundSaveProtectsTheDraftButExplicitSkipDoesNot() {
    lateinit var vm: HepaiViewModel
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    fun await(description: String, check: () -> Boolean) {
      val deadline = SystemClock.elapsedRealtime() + 30_000
      while (SystemClock.elapsedRealtime() < deadline) {
        var ready = false
        main { ready = check() }
        if (ready) return
        SystemClock.sleep(50)
      }
      fail(description)
    }

    main { vm = HepaiViewModel(app); vm.openDemo() }
    await("Demo did not load") { vm.screen == AppScreen.Result && vm.draft.ready != null }
    main {
      vm.saveOnBackground()
      assertFalse(vm.hasUnsavedProject)
      assertNotNull(ProjectStore.load(app))
      vm.updateExportQuality(ExportQuality.HD720)
      assertTrue(vm.hasUnsavedProject)
      vm.requestExitApp()
      vm.skipSaveAndContinue()
      assertTrue(vm.exitRequested)
      vm.saveOnBackground()
      assertEquals(ExportQuality.FHD1080, requireNotNull(ProjectStore.load(app)).exportQuality)
    }
  }

  @Test fun deleteProjectRemovesDraftButNotSourceVideos() {
    lateinit var vm: HepaiViewModel
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    fun await(description: String, check: () -> Boolean) {
      val deadline = SystemClock.elapsedRealtime() + 30_000
      while (SystemClock.elapsedRealtime() < deadline) {
        var ready = false
        main { ready = check() }
        if (ready) return
        SystemClock.sleep(50)
      }
      fail(description)
    }

    main { vm = HepaiViewModel(app); vm.openDemo() }
    await("Demo did not load") { vm.screen == AppScreen.Result && vm.draft.ready != null }
    var practiceUri: Uri? = null
    main {
      practiceUri = requireNotNull(vm.draft.practice.asset).uri
      vm.saveOnBackground()
      assertNotNull(ProjectStore.load(app))
      assertFalse(vm.hasUnsavedProject)
      vm.requestDeleteProject()
      assertTrue(vm.deletePrompt)
      vm.confirmDeleteProject()
      assertEquals(AppScreen.Home, vm.screen)
      assertFalse(vm.hasProjectDraft)
      assertFalse(vm.hasResumableProject)
      assertFalse(vm.deletePrompt)
      assertNull(ProjectStore.load(app))
      assertEquals(AlignmentSettings(), vm.alignmentSettings)
      assertTrue(File(requireNotNull(practiceUri).path!!).exists())
    }
  }

  @Test fun adjustmentBackDoesNotBounceBetweenAlignAndResult() {
    lateinit var vm: HepaiViewModel
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    fun await(description: String, check: () -> Boolean) {
      val deadline = SystemClock.elapsedRealtime() + 30_000
      while (SystemClock.elapsedRealtime() < deadline) {
        var ready = false
        main { ready = check() }
        if (ready) return
        SystemClock.sleep(50)
      }
      fail(description)
    }

    main { vm = HepaiViewModel(app); vm.openDemo() }
    await("Demo did not load") { vm.screen == AppScreen.Result && vm.draft.ready != null }
    main {
      vm.returnToAlign()
      assertEquals(AppScreen.Align, vm.screen)
      vm.back()
      assertEquals(AppScreen.Result, vm.screen)
      vm.back()
      // The stale Align page was removed, so this Back reaches the app exit guard.
      assertEquals(ProjectSavePrompt.LeaveProject, vm.savePrompt)
      assertEquals(AppScreen.Result, vm.screen)
    }
  }

  @Test fun modelResultSurvivesSaveAndRestart() {
    lateinit var vm: HepaiViewModel
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    fun await(description: String, check: () -> Boolean) {
      val deadline = SystemClock.elapsedRealtime() + 120_000
      while (SystemClock.elapsedRealtime() < deadline) {
        var ready = false
        main { ready = check() }
        if (ready) return
        SystemClock.sleep(100)
      }
      fail(description)
    }

    main { vm = HepaiViewModel(app); vm.openDemo() }
    await("Demo did not load") { vm.screen == AppScreen.Result && vm.draft.ready != null }
    main {
      vm.returnToAlign()
      vm.updateRange(MediaRole.Reference, 0, 1000)
      vm.updateRange(MediaRole.Practice, 0, 1000)
      vm.startModelAlignment()
    }
    await("Model did not finish") {
      assertFalse(vm.modelAlignmentState.toString(), vm.modelAlignmentState is ModelAlignmentState.Failed)
      vm.screen == AppScreen.Result
    }
    var result: ModelAlignmentResult? = null
    var sections = emptyList<PracticeSection>()
    main {
      result = requireNotNull(vm.lastAlignmentResult)
      sections = vm.timeline!!.sections
      vm.requestLeaveProject()
      assertEquals(ProjectSavePrompt.LeaveProject, vm.savePrompt)
      vm.saveAndContinue()
      assertEquals(AppScreen.Home, vm.screen)
      vm = HepaiViewModel(app)
      assertTrue(vm.hasResumableProject)
      assertTrue(vm.hasValidResult)
      assertEquals(result, vm.lastAlignmentResult)
      assertEquals(sections, vm.timeline!!.sections)
      assertTrue(vm.canUndoAlignment)
      assertFalse(vm.hasUnsavedProject)
      vm.continueProject()
      assertEquals(AppScreen.Result, vm.screen)
      vm.undoAlignment()
      assertEquals(AppScreen.Align, vm.screen)
      assertFalse(vm.hasValidResult)
      assertTrue(vm.timeline!!.alignedSections.isEmpty())
    }
  }

  @Test fun undoAlignmentRestoresThePreAlignmentPlan() {
    lateinit var vm: HepaiViewModel
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    fun await(description: String, check: () -> Boolean) {
      val deadline = SystemClock.elapsedRealtime() + 120_000
      while (SystemClock.elapsedRealtime() < deadline) {
        var ready = false
        main { ready = check() }
        if (ready) return
        SystemClock.sleep(100)
      }
      fail(description)
    }

    main { vm = HepaiViewModel(app); vm.openDemo() }
    await("Demo did not load") { vm.screen == AppScreen.Result && vm.draft.ready != null }
    main {
      vm.returnToAlign()
      vm.updateRange(MediaRole.Reference, 0, 1000)
      vm.updateRange(MediaRole.Practice, 0, 1000)
      vm.startModelAlignment()
    }
    await("Model did not finish") {
      assertFalse(vm.modelAlignmentState.toString(), vm.modelAlignmentState is ModelAlignmentState.Failed)
      vm.screen == AppScreen.Result
    }
    main {
      assertTrue(vm.canUndoAlignment)
      val beforePlanDuration = vm.timeline!!.durationMs
      vm.undoAlignment()
      assertEquals(AppScreen.Align, vm.screen)
      assertFalse(vm.canUndoAlignment)
      assertFalse(vm.hasValidResult)
      assertNull(vm.lastAlignmentResult)
      assertEquals(beforePlanDuration, vm.timeline!!.durationMs)
      assertTrue(vm.timeline!!.alignedSections.isEmpty())
      assertEquals(ClipRange(0, 1000), vm.alignRanges!!.reference)
    }
  }

  private fun asset(name: String, durationMs: Long) =
    VideoAsset(
      uri = Uri.fromFile(File(app.cacheDir, "$name.mp4")),
      displayName = name,
      durationMs = durationMs,
      width = 360,
      height = 640,
    )

  private fun sampleResult() =
    ModelAlignmentResult(
      mirrored = false,
      mirrorMode = "yes",
      cost = 1.25,
      mirrorRatio = 1.25,
      fps = 10,
      referenceQuality = ModelAlignmentQuality(0.9, 0.95, 2),
      practiceQuality = ModelAlignmentQuality(0.8, 0.85, 2),
      rawMappingReferenceSeconds = listOf(0.0, 2.0),
      rawMappingPracticeSeconds = listOf(0.0, 2.0),
      mappingReferenceSeconds = listOf(0.0, 2.0),
      mappingPracticeSeconds = listOf(0.0, 2.0),
      timingMode = AlignmentTimingMode.Smooth,
      timingPolicy = AlignmentTimingPolicy(0.7, 1.3, 0.35),
      timing = ModelAlignmentTiming(1.0, 0.9, 1.1, 0.2, false, emptyList()),
      warnings = listOf("w1"),
      elapsedMs = 123,
      referenceFrames = 2,
      practiceFrames = 2,
      referenceStartMs = 0,
      referenceEndMs = 2000,
      practiceStartMs = 0,
      practiceEndMs = 2000,
      referenceDurationMs = 2000,
      practiceDurationMs = 2000,
    )
}
