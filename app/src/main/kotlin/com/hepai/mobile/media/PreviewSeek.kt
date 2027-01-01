package com.hepai.mobile.media

import android.os.Handler
import android.os.SystemClock
import androidx.annotation.OptIn
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import kotlin.math.abs

/** Runs on the player looper. Coalesce fast drag events, then land exactly on release. */
@OptIn(UnstableApi::class)
internal class PreviewSeek(private val player: ExoPlayer) {
  private var lastPreview = 0L
  private var lateSince = 0L
  private var scrubTarget: Long? = null

  private val handler = Handler(player.applicationLooper)
  private var pending: Long? = null
  private val deliver = Runnable { sendLatest() }

  fun preview(target: Long) {
    if (pending != null) {
      pending = target
      return
    }
    if (target == scrubTarget || (scrubTarget == null && target == player.currentPosition)) return
    pending = target
    sendLatest()
  }

  private fun sendLatest() {
    val target = pending ?: return
    val now = SystemClock.elapsedRealtime()
    val wait = 83L - (now - lastPreview)
    if (wait > 0 || (scrubTarget != null && player.playbackState == Player.STATE_BUFFERING)) {
      handler.postDelayed(deliver, maxOf(16L, wait))
      return
    }
    pending = null
    if (target == scrubTarget) return
    if (scrubTarget == null) player.setScrubbingModeEnabled(true)
    lastPreview = now
    scrubTarget = target
    player.seekTo(target)
  }

  fun settle(target: Long) {
    val dragged = scrubTarget != null
    endPreview()
    if (dragged || abs(player.currentPosition - target) > 1L) player.seekTo(target)
    lateSince = 0L
  }

  fun endPreview() {
    if (pending != null) handler.removeCallbacks(deliver)
    pending = null
    if (scrubTarget != null) player.setScrubbingModeEnabled(false)
    scrubTarget = null
    lastPreview = 0
  }

  fun sync(target: Long?, play: Boolean, dragging: Boolean, speed: Float = 1f, isClock: Boolean = false) {
    if (target == null) {
      endPreview()
      if (player.playWhenReady) player.pause()
    } else if (play) {
      if (scrubTarget != null || pending != null) settle(target)
      follow(target, speed, isClock)
    } else {
      if (player.playWhenReady) player.pause()
      if (dragging) preview(target) else settle(target)
    }
  }

  /** A running decoder must never replay frames to wait for a slower clock. */
  fun follow(target: Long, speed: Float = 1f, isClock: Boolean = false) {
    val drift = target - player.currentPosition
    if (!player.playWhenReady) {
      // New run or entry into a shifted clip. Explicit seeks and loop resets use settle().
      lateSince = 0L
      // A stale position behind the decoder must not rewind already shown frames.
      if (drift > 40L) settle(target)
      setSpeed(speed)
      player.play()
      return
    }
    if (isClock || player.playbackState != Player.STATE_READY) {
      // An early end must hold the final frame until the common clock reaches the cut.
      lateSince = 0L
      setSpeed(speed)
      return
    }

    // Compare in playback milliseconds, even in a retimed section.
    val errorMs = drift / speed
    if (errorMs > 500f) {
      val now = SystemClock.elapsedRealtime()
      if (lateSince == 0L) lateSince = now
      if (now - lateSince >= 300L) {
        // Only a sustained, large deficit warrants flushing a decoder, and only forwards.
        setSpeed(speed)
        settle(target)
        return
      }
    } else {
      lateSince = 0L
    }
    val correction = if (abs(errorMs) <= 32f) 0f else (errorMs / 1000f).coerceIn(-.2f, .2f)
    setSpeed(speed * (1f + correction))
  }

  private fun setSpeed(speed: Float) {
    if (abs(player.playbackParameters.speed - speed) > .01f) player.setPlaybackSpeed(speed)
  }
}
