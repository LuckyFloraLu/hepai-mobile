package com.hepai.mobile

import android.os.SystemClock
import android.util.Log
import android.view.TextureView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.media.PreviewSeek
import java.util.concurrent.ConcurrentLinkedQueue
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
@androidx.annotation.OptIn(UnstableApi::class)
class PreviewFrameTest {
  @Test fun aLateClockNeverReplaysFramesButManualRewindStillWorks() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    val frames = ConcurrentLinkedQueue<Long>()
    val seeks = mutableListOf<Pair<Long, Long>>()
    lateinit var player: ExoPlayer
    lateinit var preview: PreviewSeek
    ActivityScenario.launch(MainActivity::class.java).use { scenario ->
      scenario.onActivity { activity ->
        val view = TextureView(activity)
        activity.setContentView(view)
        player = ExoPlayer.Builder(activity).build()
        player.setVideoTextureView(view)
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
          .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true).build()
        player.setVideoFrameMetadataListener { pts, _, _, _ -> frames.add(pts) }
        player.addListener(object : Player.Listener {
          override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo, reason: Int) {
            if (reason == Player.DISCONTINUITY_REASON_SEEK) seeks.add(oldPosition.positionMs to newPosition.positionMs)
          }
        })
        player.setMediaItem(MediaItem.fromUri("asset:///demo/practice-20s.mp4"))
        player.prepare()
        preview = PreviewSeek(player)
        preview.follow(0)
      }
      try {
        val deadline = SystemClock.elapsedRealtime() + 12000
        var start = 0L
        var base = 0L
        var worstDrift = 0L
        var elapsed = 0L
        while (SystemClock.elapsedRealtime() < deadline) {
          main {
            assertNull(player.playerError)
            if (start == 0L && player.currentPosition >= 1000 && frames.size >= 5) {
              // A new audio master comes online 240 ms behind the video decoder.
              start = SystemClock.elapsedRealtime()
              base = player.currentPosition - 240
            }
            if (start != 0L) {
              elapsed = SystemClock.elapsedRealtime() - start
              // Normal playback, then one slow and one fast section of equal duration.
              val target = base + when {
                elapsed < 2400 -> elapsed
                elapsed < 3600 -> 2400 + (elapsed - 2400) * 4 / 5
                else -> 3360 + (elapsed - 3600) * 6 / 5
              }
              val rate = when {
                elapsed < 2400 -> 1f
                elapsed < 3600 -> .8f
                else -> 1.2f
              }
              preview.sync(target, play = true, dragging = false, speed = rate)
              if (elapsed >= 2400) worstDrift = maxOf(worstDrift, abs(player.currentPosition - target))
            }
          }
          if (elapsed >= 4800) break
          SystemClock.sleep(33)
        }
        main {
          val backwards = frames.toList().zipWithNext().filter { (a, b) -> b < a }
          Log.i("PreviewFrame", "frames=${frames.size} backwards=$backwards seeks=$seeks worstDrift=$worstDrift")
          assertTrue("No video output", elapsed >= 4800 && frames.size > 15)
          assertTrue("Replayed frames $backwards, seeks $seeks", backwards.isEmpty())
          assertTrue("Unexpected playback seeks $seeks", seeks.isEmpty())
          assertTrue("Video failed to converge, worstDrift=$worstDrift", worstDrift < 90)
          // Resuming with a stale UI position must not rewind the decoder.
          player.pause()
          val pausedAt = player.currentPosition
          preview.follow(pausedAt - 90)
          assertTrue("Resume jumped back: $seeks", seeks.isEmpty())
          preview.settle(player.duration - 300)
          preview.follow(player.duration - 300)
        }
        var ended = false
        val endDeadline = SystemClock.elapsedRealtime() + 5000
        while (!ended && SystemClock.elapsedRealtime() < endDeadline) {
          SystemClock.sleep(33)
          main { ended = player.playbackState == Player.STATE_ENDED }
        }
        main {
          assertTrue("Video did not reach the last frame", ended)
          val count = seeks.size
          preview.follow(player.duration - 200)
          assertEquals("Replayed tail while waiting for the clock", count, seeks.size)
          preview.sync(300, play = false, dragging = false)
          assertEquals(300L, player.currentPosition)
        }
      } finally {
        main { preview.endPreview(); player.release() }
      }
    }
  }
}
