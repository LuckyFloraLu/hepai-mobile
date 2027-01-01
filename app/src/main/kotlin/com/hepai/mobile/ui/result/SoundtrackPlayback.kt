package com.hepai.mobile.ui.result

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import com.hepai.mobile.ResultAudioSettings
import com.hepai.mobile.ResultAudioSource
import com.hepai.mobile.resultAudioPositionMs
import kotlin.math.abs

/** An independent 1x soundtrack. Seek only on explicit placement changes or a new run. */
internal class SoundtrackPlayback(
  private val player: Player,
  private val reference: Uri,
  private val practice: Uri,
  private val referenceMs: Long,
  private val practiceMs: Long,
) {
  private var loaded: Uri? = null
  private var origin = 0L
  private var source = ResultAudioSource.Mute

  fun sync(settings: ResultAudioSettings, time: Long, play: Boolean) {
    val position = if (play) resultAudioPositionMs(settings, time, referenceMs, practiceMs) else null
    if (position == null) {
      if (player.playWhenReady) player.pause()
      return
    }
    val uri = if (settings.source == ResultAudioSource.Reference) reference else practice
    val nextOrigin = settings.offsetMs - settings.sourceStartMs
    val shifted = origin != nextOrigin || source != settings.source
    origin = nextOrigin
    source = settings.source
    if (loaded != uri) {
      loaded = uri
      player.setMediaItem(MediaItem.fromUri(uri), position)
      player.prepare()
    } else if (shifted || !player.playWhenReady) {
      if (abs(player.currentPosition - position) > 2L) player.seekTo(position)
      if (player.playbackState == Player.STATE_IDLE) player.prepare()
    }
    if (!player.playWhenReady) player.play()
  }

  /** When silent, outside the clip or missing an audio stream, let video drive the clock. */
  fun clockMs(): Long? {
    if (!player.playWhenReady || player.playerError != null) return null
    return when (player.playbackState) {
      Player.STATE_READY, Player.STATE_BUFFERING -> origin + player.currentPosition
      else -> null
    }
  }
}
