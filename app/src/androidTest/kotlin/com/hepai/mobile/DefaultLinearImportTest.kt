package com.hepai.mobile

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.ui.align.AlignRanges
import com.hepai.mobile.ui.align.ClipRange
import java.io.File
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DefaultLinearImportTest {
  @Test fun differentDurationsOpenWithAFullLinearEditAndRetainManualChanges() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app = instrumentation.targetContext.applicationContext as Application
    lateinit var vm: HepaiViewModel
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    fun awaitImport() {
      val deadline = SystemClock.elapsedRealtime() + 15000
      while (SystemClock.elapsedRealtime() < deadline) {
        var loaded = false
        main { loaded = !vm.importDraft.isBusy }
        if (loaded) return
        SystemClock.sleep(50)
      }
      fail("Import timed out")
    }
    fun fixture(name: String, demo: Boolean): Uri {
      val assets = if (demo) app.assets else instrumentation.context.assets
      val file = File(app.cacheDir, "default-${name.substringAfterLast('/')}")
      assets.open(name).use { input -> file.outputStream().use { input.copyTo(it) } }
      return Uri.fromFile(file)
    }
    val guide = fixture("engine/reference.mp4", false)
    val take = fixture("demo/practice-20s.mp4", true)
    val full = AlignRanges.full(3000, 20000)
    val trimmed = AlignRanges(ClipRange(500, 2500), ClipRange(1000, 4000))
    main {
      ProjectStore.clear(app)
      vm = HepaiViewModel(app)
      vm.openNewProject()
      vm.onVideoPicked(MediaRole.Reference, guide)
      vm.onVideoPicked(MediaRole.Practice, take)
    }
    awaitImport()
    main {
      vm.confirmImport()
      assertEquals(AppScreen.Align, vm.screen)
      val editor = vm.editorForProject()
      assertTrue(editor.separate)
      assertFalse(editor.moving)
      assertEquals(full, vm.alignRanges)
      assertEquals(0L, editor.center)
      assertEquals(0L, editor.practiceTime)
      assertEquals(ModelAlignmentState.Idle, vm.modelAlignmentState)
      assertNull(vm.lastAlignmentResult)
      assertEquals(3000L, vm.timeline!!.durationMs)
      assertEquals(10000L, vm.timeline!!.sourceMs(1500))
      assertEquals(20000L, vm.timeline!!.sourceMs(3000))
      vm.viewLastAlignmentResult()
      assertEquals(AppScreen.Result, vm.screen)
      assertEquals(3000L, vm.exportRange.durationMs)
      vm.back()
      for (role in listOf(MediaRole.Practice, MediaRole.Reference)) {
        editor.lane = role
        editor.trim(true, trimmed.range(role).startMs)
        editor.trim(false, trimmed.range(role).endMs)
        vm.commitEditor()
      }
      assertEquals(trimmed, vm.alignRanges)
      val plan = requireNotNull(vm.timeline)
      assertEquals(19000L, plan.durationMs)
      assertEquals(500L, plan.sourceMs(500))
      assertEquals(2500L, plan.sourceMs(2000))
      assertEquals(11000L, plan.sourceMs(10000))
      vm.backToHome()
      vm.continueProject()
      assertEquals(trimmed, vm.editorForProject().ranges)
      vm.viewLastAlignmentResult()
      assertEquals(500L, vm.resultReferenceStartMs)
      vm.returnToAlign()
      assertEquals(trimmed, vm.editorForProject().ranges)
      vm.editorForProject().setSeparate(false)
      vm.commitEditor()
      vm.backToHome()
      vm.continueProject()
      assertFalse(vm.editorForProject().separate)
      assertEquals(20000L, vm.timeline!!.durationMs)
      vm.resetRanges()
      assertEquals(full, vm.alignRanges)
      assertTrue(vm.editorForProject().separate)
      vm.changeMedia()
      vm.swapImportVideos()
      vm.confirmImport()
      assertEquals(AppScreen.Align, vm.screen)
      assertTrue(vm.editorForProject().separate)
      assertEquals(AlignRanges.full(20000, 3000), vm.alignRanges)
      assertEquals(1500L, vm.timeline!!.sourceMs(10000))
      vm.changeMedia()
      vm.onVideoPicked(MediaRole.Practice, take)
    }
    awaitImport()
    main {
      vm.confirmImport()
      assertEquals(AppScreen.Result, vm.screen)
      assertFalse(vm.editorForProject().separate)
      assertTrue(vm.timeline!!.alignedSections.isEmpty())
    }
  }
}
