package com.hepai.mobile

import android.net.Uri
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.ui.result.SoundtrackPlayback
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@androidx.annotation.OptIn(UnstableApi::class)
class SoundtrackPlaybackTest {
  @Test fun stalledVideoDoesNotForceAudioSeeksOrReloads() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    fun main(action: () -> Unit) = instrumentation.runOnMainSync(action)
    lateinit var player: ExoPlayer
    lateinit var soundtrack: SoundtrackPlayback
    val settings = ResultAudioSettings(sourceStartMs = 500, offsetMs = -250)
    var seeks = 0
    var loads = 0
    var underruns = 0
    main {
      player = ExoPlayer.Builder(instrumentation.targetContext).build()
      player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
        .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true).build()
      player.addListener(object : Player.Listener {
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) { loads++ }
        override fun onPositionDiscontinuity(oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int) {
          if (reason == Player.DISCONTINUITY_REASON_SEEK) seeks++
        }
      })
      player.addAnalyticsListener(object : AnalyticsListener {
        override fun onAudioUnderrun(eventTime: AnalyticsListener.EventTime, bufferSize: Int,
          bufferSizeMs: Long, elapsedSinceLastFeedMs: Long) { underruns++ }
      })
      soundtrack = SoundtrackPlayback(player, Uri.parse("asset:///demo/reference-20s.mp4"),
        Uri.parse("asset:///demo/practice-20s.mp4"), 20000, 20000)
    }
    try {
      main { soundtrack.sync(settings, 2000, true) }
      val deadline = SystemClock.elapsedRealtime() + 12000
      var clock = 0L
      while (clock < 4000 && SystemClock.elapsedRealtime() < deadline) {
        SystemClock.sleep(33)
        main {
          soundtrack.sync(settings, 2000, true)
          assertNull(player.playerError)
          clock = soundtrack.clockMs() ?: 0
        }
      }
      main {
        assertTrue("Audio clock stopped at $clock", clock >= 4000)
        assertNotNull(player.audioFormat)
        assertEquals(0, seeks)
        assertEquals(0, underruns)
        repeat(60) { soundtrack.sync(settings, 5000L + it * 20, false) }
        assertNull(soundtrack.clockMs())
        assertEquals(0, seeks)
        soundtrack.sync(settings, 6500, true)
        assertEquals(7250L, player.currentPosition)
        assertEquals(1, seeks)
        soundtrack.sync(settings.copy(offsetMs = 500), 6500, true)
        assertEquals(2, seeks)
        assertEquals(1, loads)
        soundtrack.sync(settings.copy(source = ResultAudioSource.Practice), 6500, true)
        assertEquals(2, loads)
      }
    } finally {
      main { player.release() }
    }
  }
}
