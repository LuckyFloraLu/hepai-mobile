package com.hepai.mobile

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.ui.align.AlignPreview
import com.hepai.mobile.ui.align.AlignRanges
import com.hepai.mobile.ui.align.EditorPlayback
import com.hepai.mobile.ui.align.TimelineEditor
import com.hepai.mobile.ui.align.rememberEditorPlayback
import com.hepai.mobile.ui.theme.HepaiTheme
import java.io.File
import kotlin.math.abs
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@androidx.annotation.OptIn(UnstableApi::class)
class TimelinePreviewTest {
  @Test fun dualPreviewSettlesAndLoopsAfterMovingEitherTrack() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app = instrumentation.targetContext
    fun sample(role: String): VideoAsset {
      val file = File(app.cacheDir, "preview-test-$role.mp4")
      app.assets.open("demo/$role-20s.mp4").use { stream ->
        file.outputStream().use { stream.copyTo(it) }
      }
      return VideoAsset(Uri.fromFile(file), role, 20000, 360, 640)
    }
    val reference = sample("reference")
    val practice = sample("practice")
    val editor = TimelineEditor(20000, 20000, AlignRanges.full(20000, 20000), 0)
    var controller: EditorPlayback? = null
    fun await(description: String, condition: (EditorPlayback) -> Boolean) {
      val deadline = SystemClock.elapsedRealtime() + 15000
      while (SystemClock.elapsedRealtime() < deadline) {
        var done = false
        instrumentation.runOnMainSync {
          controller?.let {
            assertFalse("Player failed", it.failed)
            done = condition(it)
          }
        }
        if (done) return
        SystemClock.sleep(50)
      }
      instrumentation.runOnMainSync {
        controller?.let {
          Log.e("TimelinePreview", "$description: guide=${editor.center}, target=${editor.practiceTime}, " +
            "practice=${it.practice.currentPosition}, states=${it.reference.playbackState}/${it.practice.playbackState}")
        }
      }
      fail(description)
    }
    fun main(action: (EditorPlayback) -> Unit) {
      instrumentation.runOnMainSync { action(requireNotNull(controller)) }
    }
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        activity.setContent {
          HepaiTheme {
            val playback = rememberEditorPlayback(editor, reference, practice)
            SideEffect { controller = playback }
            AlignPreview(
              playback.practice, playback.reference, 9f / 16f, 9f / 16f,
              playback.takeReady, playback.refReady, playback.failed, playback.playing,
              { playback.toggle() }, {}, modifier = Modifier.fillMaxSize(),
            )
          }
        }
      }
      await("Players did not prepare") { it.enabled }
      main { it.muted = false }
      await("Practice audio did not start") { it.practice.volume == 1f && it.reference.volume == 0f }
      main { it.toggle() }
      await("Playback did not advance") { editor.center > 13000 }
      main { preview ->
        assertNotNull(preview.practice.audioFormat)
        preview.pause()
        for (player in listOf(preview.reference, preview.practice)) {
          val counters = requireNotNull(player.videoDecoderCounters)
          counters.ensureUpdated()
          Log.i("TimelinePreview", "rendered=${counters.renderedOutputBufferCount} dropped=${counters.droppedBufferCount}")
          assertTrue(counters.renderedOutputBufferCount > 1)
        }
        assertTrue(abs(preview.reference.currentPosition - preview.practice.currentPosition) < 200)
        editor.moving = true
      }
      for (role in listOf(MediaRole.Practice, MediaRole.Reference)) {
        main { editor.lane = role }
        val base = editor.snapshot()
        repeat(30) { index ->
          main {
            editor.slide(base, index * 50L, true)
            it.show(true)
          }
          SystemClock.sleep(10)
        }
        main {
          editor.slide(base, 1500L, true)
          it.show(false)
        }
        await("Seek did not settle") {
          it.reference.playbackState == Player.STATE_READY && it.practice.playbackState == Player.STATE_READY
        }
        SystemClock.sleep(150)
        main {
          assertEquals(editor.center.toDouble(), it.reference.currentPosition.toDouble(), 2.0)
          assertEquals((editor.center - editor.offset).toDouble(), it.practice.currentPosition.toDouble(), 2.0)
        }
      }
      main {
        editor.trim(true, 2000)
        editor.trim(false, 3500)
        it.toggle(loop = true)
      }
      await("Loop did not play") { editor.center > 3000 }
      await("Loop did not return to start") { editor.center in 2000..2700 }
      main {
        it.pause()
        editor.setSeparate(true)
        editor.lane = MediaRole.Practice
        editor.trim(false, 8000)
        editor.trim(true, 5000)
        it.toggle(loop = true)
      }
      await("Linear preview did not track the guide at 2×") {
        editor.center in 2600..3200 && abs(it.practice.currentPosition - editor.practiceTime) < 250
      }
      await("Linear preview did not loop") { editor.center in 2000..2400 }
      main {
        it.pause()
        editor.center = 0L
        it.toggle()
        assertEquals(2f, it.practice.playbackParameters.speed, .01f)
      }
      await("Normal play did not use the selected linear speed") {
        !editor.looping && editor.center in 2600..3300 &&
          abs(it.reference.currentPosition - editor.center) < 250 &&
          abs(it.practice.currentPosition - editor.practiceTime) < 250
      }
      await("Normal play should stop at the end of the guide selection") { !it.playing }
      main {
        assertEquals(3500L, editor.center)
        assertEquals(8000L, editor.practiceTime)
      }
    }
  }
}
