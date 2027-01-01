package com.hepai.mobile.ui.align

import android.content.Context
import android.os.SystemClock
import androidx.compose.runtime.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.PreviewSeek
import com.hepai.mobile.media.VideoAsset
import kotlinx.coroutines.delay

@Stable
internal class EditorPlayback(
  val editor: TimelineEditor,
  context: Context,
) {
  val reference = ExoPlayer.Builder(context).build()
  val practice = ExoPlayer.Builder(context).build()
  private val refSeek = PreviewSeek(reference)
  private val takeSeek = PreviewSeek(practice)
  var playing by mutableStateOf(false)
    private set
  var muted by mutableStateOf(true)
  var failed by mutableStateOf(false)
    private set
  var refReady by mutableStateOf(false)
    private set
  var takeReady by mutableStateOf(false)
    private set
  val enabled get() = refReady && takeReady && !failed

  private fun prepare(player: ExoPlayer, asset: VideoAsset, ready: () -> Unit) {
    player.addListener(object : Player.Listener {
      override fun onPlaybackStateChanged(playbackState: Int) {
        if (playbackState == Player.STATE_READY || playbackState == Player.STATE_ENDED) ready()
      }
      override fun onPlayerError(error: PlaybackException) {
        failed = true
        pause()
      }
    })
    player.setMediaItem(MediaItem.fromUri(asset.uri))
    player.prepare()
  }

  fun start(ref: VideoAsset, take: VideoAsset) {
    audio()
    prepare(reference, ref) { refReady = true }
    prepare(practice, take) { takeReady = true }
    show(false)
  }

  private val referenceAudio get() = editor.moving && editor.lane == MediaRole.Reference
  private var routed: ExoPlayer? = null

  fun audio() {
    // Keep the selected decoder warm when toggling mute. Never decode both soundtracks.
    val chosen = if (muted) routed else if (referenceAudio) reference else practice
    fun route(player: ExoPlayer) {
      val selected = chosen === player
      player.volume = if (selected && !muted) 1f else 0f
      player.setAudioAttributes(AudioAttributes.DEFAULT, selected && !muted)
      if (chosen !== routed || routed == null) {
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
          .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, !selected).build()
      }
    }
    route(reference)
    route(practice)
    routed = chosen
  }

  var disposed = false
    private set

  fun release() {
    pause()
    disposed = true
    refSeek.endPreview()
    takeSeek.endPreview()
    reference.release()
    practice.release()
  }

  fun pause(keepPosition: Boolean = false) {
    playing = false
    editor.singlePass = keepPosition && editor.linearPreview
    editor.looping = false
    reference.pause()
    practice.pause()
  }

  fun show(scrubbing: Boolean) {
    if (disposed) return
    val time = editor.previewTime
    val ref = time.coerceIn(0, editor.referenceMs)
    val take = editor.practiceTime.coerceIn(0, editor.practiceMs)
    if (scrubbing) {
      refSeek.preview(ref)
      takeSeek.preview(take)
    } else {
      refSeek.settle(ref)
      takeSeek.settle(take)
    }
  }

  fun toggle(loop: Boolean = false) {
    if (playing && (!loop || editor.looping)) return pause(keepPosition = true)
    if (!enabled || (loop && !editor.canAlign)) return
    editor.looping = loop
    editor.singlePass = !loop && editor.separate && !editor.moving && editor.canAlign
    if (loop || (editor.singlePass && editor.center !in editor.selection.startMs until editor.selection.endMs - 16)) {
      editor.center = editor.selection.startMs
    } else if (!editor.singlePass && editor.center >= editor.axis.endMs - 16) {
      editor.center = editor.axis.startMs
    }
    preparePlayback()
    playing = true
    follow()
  }

  private fun preparePlayback() {
    if (editor.linearPreview) {
      // The two decoders can take very different times to seek. Starting one
      // while the other buffers can lose most of a short selection.
      reference.pause()
      practice.pause()
      practice.setPlaybackSpeed(requireNotNull(editor.linear).rate.toFloat())
    }
    show(false)
  }

  private fun practiceIsClock(t: Long): Boolean {
    // Audio can start later than silent video. Keep the audible decoder as
    // the clock, even when its file timestamps run at a different rate.
    if (editor.linearPreview) return !muted && !referenceAudio
    return t - editor.offset in 0 until editor.practiceMs &&
      (t !in 0 until editor.referenceMs || (!muted && !referenceAudio))
  }

  private fun follow() {
    if (editor.linearPreview &&
      (reference.playbackState == Player.STATE_BUFFERING || practice.playbackState == Player.STATE_BUFFERING)
    ) {
      if (reference.playWhenReady) reference.pause()
      if (practice.playWhenReady) practice.pause()
      return
    }
    val t = editor.center
    val usePractice = practiceIsClock(t)
    if (t in 0 until editor.referenceMs) refSeek.follow(t, isClock = !usePractice) else reference.pause()
    val local = editor.practiceTime
    val speed = if (editor.linearPreview) requireNotNull(editor.linear).rate.toFloat() else 1f
    if (local in 0 until editor.practiceMs) takeSeek.follow(local, speed, isClock = usePractice)
    else practice.pause()
  }

  // Let a decoder clock advance the viewport, including single-track heads and tails.
  suspend fun runClock() {
    var last = SystemClock.elapsedRealtime()
    while (playing) {
      delay(33)
      if (!playing) break
      val now = SystemClock.elapsedRealtime()
      val refActive = editor.center in 0 until editor.referenceMs
      val time = when {
        practiceIsClock(editor.center) -> {
          val local = if (practice.playbackState == Player.STATE_ENDED) editor.practiceMs else practice.currentPosition
          if (editor.linearPreview) requireNotNull(editor.linear).referenceMs(local)
          else editor.offset + local
        }
        refActive -> if (reference.playbackState == Player.STATE_ENDED)
          editor.referenceMs else reference.currentPosition
        else -> editor.center + (now - last)
      }
      last = now
      val limit = if (editor.looping || editor.singlePass) editor.selection.endMs else editor.axis.endMs
      if (time >= limit) {
        if (!editor.looping) {
          editor.center = limit
          pause(keepPosition = true)
          show(false)
          break
        }
        editor.center = editor.selection.startMs
        preparePlayback()
      } else {
        editor.center = maxOf(editor.center, time)
      }
      follow()
    }
  }
}

@Composable
internal fun rememberEditorPlayback(editor: TimelineEditor, ref: VideoAsset, take: VideoAsset): EditorPlayback {
  val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
  val owner = LocalLifecycleOwner.current
  val playback = remember(editor, ref.uri, take.uri) { EditorPlayback(editor, context) }
  DisposableEffect(playback) {
    playback.start(ref, take)
    onDispose {
      playback.release()
    }
  }
  DisposableEffect(owner, playback) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_STOP) playback.pause()
    }
    owner.lifecycle.addObserver(observer)
    onDispose { owner.lifecycle.removeObserver(observer) }
  }
  LaunchedEffect(playback, playback.muted, editor.moving, editor.lane) { playback.audio() }
  LaunchedEffect(playback, playback.playing) { playback.runClock() }
  return playback
}
