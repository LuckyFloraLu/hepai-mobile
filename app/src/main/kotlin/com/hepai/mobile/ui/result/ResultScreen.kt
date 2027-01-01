package com.hepai.mobile.ui.result

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import com.hepai.mobile.media.PreviewSeek
import com.hepai.mobile.ui.components.PreviewMute
import androidx.media3.exoplayer.ExoPlayer
import com.hepai.mobile.PracticeTimeline
import com.hepai.mobile.ExportQuality
import com.hepai.mobile.ExportRange
import com.hepai.mobile.R
import com.hepai.mobile.ResultAudioSettings
import com.hepai.mobile.audioSourceDurationMs
import com.hepai.mobile.normalizeResultAudio
import com.hepai.mobile.ResultAudioSource
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.ui.align.AlignPreview
import com.hepai.mobile.ui.components.HepaiCompactTextButton
import com.hepai.mobile.ui.components.HepaiPillAction
import com.hepai.mobile.ui.lumo.components.IconButton as LumoIconButton
import com.hepai.mobile.ui.lumo.components.IconButtonVariant as LumoIconButtonVariant
import com.hepai.mobile.ui.theme.HepaiColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * 原型第 5 页：合拍效果。主画面默认播放按模型映射实时变速的“对齐后”，
 * 小窗是示范；“原片 / 对齐后”切换、并排对比、长按看原片、配乐、
 * 调整、详情和保存都在这里收口。
 */
@Composable
fun ResultScreen(
  reference: VideoAsset,
  practice: VideoAsset,
  result: ModelAlignmentResult?,
  plan: PracticeTimeline,
  referenceFrames: List<Bitmap>,
  practiceFrames: List<Bitmap>,
  referenceWaveform: AudioWaveform?,
  practiceWaveform: AudioWaveform?,
  resultReferenceStartMs: Long,
  resultClipStartMs: Long,
  commonDurationMs: Long,
  audioSettings: ResultAudioSettings,
  exportQuality: ExportQuality,
  exportRange: ExportRange,
  onBack: () -> Unit,
  onHome: () -> Unit,
  onAdjust: () -> Unit,
  onDeleteProject: () -> Unit,
  onUndoAlignment: (() -> Unit)?,
  onAudioSettingsChange: (ResultAudioSettings, Boolean) -> Unit,
  onReferenceStartChange: (Long) -> Unit,
  onResultClipStartChange: (Long) -> Unit,
  onExportQualityChange: (ExportQuality) -> Unit,
  onExportRangeChange: (Long, Long) -> Unit,
  onStartExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val referencePlayer = remember(reference.uri) { createResultPlayer(context) }
  val practicePlayer = remember(practice.uri) { createResultPlayer(context) }
  val resultAudioPlayer = remember { createResultAudioPlayer(context) }
  val referenceSeek = remember(referencePlayer) { PreviewSeek(referencePlayer) }
  val practiceSeek = remember(practicePlayer) { PreviewSeek(practicePlayer) }
  val soundtrack = remember(resultAudioPlayer, reference.uri, practice.uri) {
    SoundtrackPlayback(resultAudioPlayer, reference.uri, practice.uri, reference.durationMs, practice.durationMs)
  }
  val durationMs = commonDurationMs
  val hasEdits = plan.alignedSections.isNotEmpty()
  val alignedLabel = stringResource(if (result == null) R.string.result_linear else R.string.result_aligned)
  val referenceDurationMs = reference.durationMs
  val practiceDurationMs = practice.durationMs

  var referenceReady by remember(referencePlayer) { mutableStateOf(false) }
  var practiceReady by remember(practicePlayer) { mutableStateOf(false) }
  var playbackError by remember(referencePlayer, practicePlayer) { mutableStateOf(false) }
  var isPlaying by remember { mutableStateOf(false) }
  val elapsed = remember { mutableLongStateOf(0L) }
  var elapsedMs by elapsed
  var autoStarted by remember { mutableStateOf(false) }
  var muted by rememberSaveable { mutableStateOf(true) }
  var compare by rememberSaveable { mutableStateOf(false) }
  var showOriginal by rememberSaveable { mutableStateOf(false) }
  var holdRaw by remember { mutableStateOf(false) }
  var showMusic by rememberSaveable { mutableStateOf(false) }
  var showDetails by rememberSaveable { mutableStateOf(false) }
  var showExport by rememberSaveable { mutableStateOf(false) }
  var musicDraft by remember { mutableStateOf<ResultAudioSettings?>(null) }
  var mutedBeforeMusic by remember { mutableStateOf(true) }
  var looping by remember { mutableStateOf(false) }
  var inspected by remember { mutableStateOf<Long?>(null) }
  var scrubbing by remember { mutableStateOf(false) }
  var resumeAfterScrub by remember { mutableStateOf(false) }

  val activeAudio =
    normalizeResultAudio(musicDraft ?: audioSettings, referenceDurationMs, practiceDurationMs)
  // During a live music preview, combine slider changes into one reposition after the drag.
  var audition by remember { mutableStateOf(activeAudio) }
  LaunchedEffect(showMusic, isPlaying, activeAudio.source, activeAudio.sourceStartMs, activeAudio.offsetMs) {
    if (showMusic && isPlaying && audition.source == activeAudio.source) delay(100L)
    audition = activeAudio
  }
  val playbackAudio = if (showMusic && isPlaying && audition.source == activeAudio.source) audition else activeAudio
  val effectiveOriginal = !hasEdits || showOriginal || holdRaw
  val playbackEnabled =
    referenceReady && practiceReady && !playbackError && durationMs > 0L
  val practiceAspect =
    if (practice.height > 0) practice.width.toFloat() / practice.height else 9f / 16f
  val referenceAspect =
    if (reference.height > 0) reference.width.toFloat() / reference.height else 9f / 16f
  // Comparing the original may reveal a longer tail. Keep export handles on
  // the committed movie clock, independent of the visible track.
  val visibleDurationMs = if (effectiveOriginal) practiceDurationMs else plan.durationMs
  val resultClipEndMs = resultClipStartMs + visibleDurationMs
  val bounds = previewBounds(
    resultReferenceStartMs, referenceDurationMs, resultClipStartMs,
    activeAudio.offsetMs.takeUnless { activeAudio.source == ResultAudioSource.Mute }, maxOf(durationMs, resultClipEndMs),
  )
  val referenceActive by remember(resultReferenceStartMs, referenceDurationMs) {
    derivedStateOf { (inspected ?: elapsedMs) - resultReferenceStartMs in 0L..referenceDurationMs }
  }
  val resultClipActive by remember(resultClipStartMs, resultClipEndMs) {
    derivedStateOf { (inspected ?: elapsedMs) in resultClipStartMs..resultClipEndMs }
  }
  val selectedAudioDurationMs =
    audioSourceDurationMs(activeAudio.source, referenceDurationMs, practiceDurationMs)
  val selectedWaveform =
    when (activeAudio.source) {
      ResultAudioSource.Reference -> referenceWaveform
      ResultAudioSource.Practice -> practiceWaveform
      ResultAudioSource.Mute -> null
    }

  val pauseAll: () -> Unit = {
    looping = false
    isPlaying = false
    referencePlayer.pause()
    practicePlayer.pause()
    resultAudioPlayer.pause()
  }

  val syncPlayers: (Long, Boolean) -> Unit = { requested, shouldPlay ->
    val common = bounds.clamp(requested)
    soundtrack.sync(playbackAudio, common, shouldPlay && !muted && !scrubbing)
    val local = common - resultClipStartMs
    val clipActive = local in 0L until visibleDurationMs || (!shouldPlay && local == visibleDurationMs)
    if (clipActive) {
      val sourceMs = if (effectiveOriginal) local else plan.sourceMs(local)
      val safeSource = sourceMs.coerceIn(0L, practiceDurationMs)
      val speed = if (effectiveOriginal) 1f else plan.speedAtSource(safeSource * 1000L)
      practiceSeek.sync(safeSource, shouldPlay, scrubbing, speed, isClock = soundtrack.clockMs() == null)
    } else {
      practiceSeek.sync(null, false, scrubbing)
    }

    val referenceSource = guideTime(common, resultReferenceStartMs, referenceDurationMs)
    referenceSeek.sync(referenceSource, shouldPlay && referenceSource != null && referenceSource < referenceDurationMs, scrubbing)
  }

  val seekToElapsed: (Long) -> Unit = { requested ->
    val safe = bounds.clamp(requested)
    elapsedMs = safe
    syncPlayers(safe, false)
  }
  val playAll: () -> Unit = {
    if (playbackEnabled && !isPlaying) {
      if (elapsedMs >= bounds.end - 24L) {
        elapsedMs = 0L
        syncPlayers(0L, false)
      }
      isPlaying = true
      syncPlayers(elapsedMs, true)
    }
  }
  val togglePlay: () -> Unit = { if (isPlaying) pauseAll() else playAll() }

  val openMusicSheet: () -> Unit = {
    pauseAll()
    mutedBeforeMusic = muted
    musicDraft = activeAudio
    showMusic = true
  }
  val toggleMusicPreview: () -> Unit = {
    val source = (musicDraft ?: audioSettings).source
    if (!isPlaying && source != ResultAudioSource.Mute) {
      muted = false
    }
    togglePlay()
  }
  val openDetails: () -> Unit = {
    pauseAll()
    showDetails = true
  }
  val openExportSheet: () -> Unit = {
    pauseAll()
    showExport = true
  }

  LaunchedEffect(referencePlayer, practicePlayer) {
    referencePlayer.setMediaItem(MediaItem.fromUri(reference.uri))
    referencePlayer.repeatMode = Player.REPEAT_MODE_OFF
    referencePlayer.prepare()
    practicePlayer.setMediaItem(MediaItem.fromUri(practice.uri))
    practicePlayer.repeatMode = Player.REPEAT_MODE_OFF
    practicePlayer.prepare()
  }

  DisposableEffect(lifecycleOwner, referencePlayer, practicePlayer, resultAudioPlayer) {
    val referenceListener =
      object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_READY) referenceReady = true
        }

        override fun onPlayerError(error: PlaybackException) {
          playbackError = true
          isPlaying = false
          referencePlayer.pause()
          practicePlayer.pause()
          resultAudioPlayer.pause()
        }
      }
    val practiceListener =
      object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_READY) practiceReady = true
        }

        override fun onPlayerError(error: PlaybackException) {
          playbackError = true
          isPlaying = false
          referencePlayer.pause()
          practicePlayer.pause()
          resultAudioPlayer.pause()
        }
      }
    val lifecycleObserver =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP) {
          isPlaying = false
          referencePlayer.pause()
          practicePlayer.pause()
          resultAudioPlayer.pause()
        }
      }
    referencePlayer.addListener(referenceListener)
    practicePlayer.addListener(practiceListener)
    lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      referencePlayer.removeListener(referenceListener)
      practicePlayer.removeListener(practiceListener)
      practiceSeek.endPreview()
      referenceSeek.endPreview()
      referencePlayer.release()
      practicePlayer.release()
      resultAudioPlayer.release()
    }
  }

  LaunchedEffect(activeAudio.source, activeAudio.volume, muted, resultAudioPlayer) {
    val gain =
      if (muted || activeAudio.source == ResultAudioSource.Mute) 0f else activeAudio.volume
    referencePlayer.volume = 0f
    practicePlayer.volume = 0f
    resultAudioPlayer.volume = gain
  }

  // Switching between original and aligned intentionally changes the source mapping.
  var displayedOriginal by remember(practicePlayer) { mutableStateOf(effectiveOriginal) }
  // Audio advances continuously. Only silent sections need the video or wall clock.
  LaunchedEffect(
    isPlaying,
    scrubbing,
    looping,
    playbackEnabled,
    durationMs,
    bounds,
    resultReferenceStartMs,
    resultClipStartMs,
    effectiveOriginal,
    plan,
    playbackAudio.source,
    playbackAudio.sourceStartMs,
    playbackAudio.offsetMs,
    muted,
    referenceDurationMs,
    practiceDurationMs,
  ) {
    elapsedMs = bounds.clamp(elapsedMs)
    if (displayedOriginal != effectiveOriginal) {
      displayedOriginal = effectiveOriginal
      val local = elapsedMs - resultClipStartMs
      if (isPlaying && local in 0L until visibleDurationMs) {
        practiceSeek.settle(if (effectiveOriginal) local else plan.sourceMs(local))
      }
    }
    if (!isPlaying) {
      syncPlayers(inspected ?: elapsedMs, false)
      return@LaunchedEffect
    }
    if (!playbackEnabled) {
      pauseAll()
      return@LaunchedEffect
    }
    syncPlayers(elapsedMs, true)
    var last = SystemClock.elapsedRealtime()
    while (isActive) {
      val now = SystemClock.elapsedRealtime()
      val delta = (now - last).coerceAtLeast(0L)
      last = now
      val audioTime = soundtrack.clockMs()
      val next = when {
        audioTime != null -> maxOf(elapsedMs, audioTime)
        elapsedMs !in resultClipStartMs until resultClipEndMs -> elapsedMs + delta
        practicePlayer.playbackState == Player.STATE_ENDED -> resultClipEndMs
        else -> {
          val pos = practicePlayer.currentPosition
          val local = if (effectiveOriginal) pos else plan.outputMs(pos)
          maxOf(elapsedMs, resultClipStartMs + local)
        }
      }.coerceIn(bounds.start, bounds.end)
      if (looping && next >= exportRange.endMs) {
        elapsedMs = exportRange.startMs
        syncPlayers(elapsedMs, false)
        syncPlayers(elapsedMs, true)
        delay(33L)
        continue
      }
      elapsedMs = next
      syncPlayers(next, true)
      if (next >= bounds.end - 16L) {
        pauseAll()
        elapsedMs = bounds.end
        break
      }
      delay(33L)
    }
  }

  // 第一次两份媒体都就绪时自动播放，和原型的结果页一致。
  LaunchedEffect(practiceReady, referenceReady, plan) {
    if (
      practiceReady &&
        referenceReady &&
        !autoStarted &&
        !playbackError &&
        !showMusic &&
        !showDetails &&
        !showExport
    ) {
      autoStarted = true
      elapsedMs = 0L
      isPlaying = true
      syncPlayers(0L, true)
    }
  }

  BackHandler(enabled = !(showMusic || showDetails || showExport)) {
    pauseAll()
    onBack()
  }

  Column(modifier = modifier.fillMaxSize().background(HepaiColors.VideoBackground)) {
    ResultTopBar(
      onBack = {
        pauseAll()
        onBack()
      },
      onHome = {
        pauseAll()
        onHome()
      },
      onDeleteProject = {
        pauseAll()
        onDeleteProject()
      },
    )
    Box(Modifier.weight(1f).fillMaxWidth()) {
      AlignPreview(
        practicePlayer = practicePlayer,
        referencePlayer = referencePlayer,
        practiceAspect = practiceAspect,
        referenceAspect = referenceAspect,
        practiceReady = practiceReady,
        referenceReady = referenceReady,
        playbackError = playbackError,
        isPlaying = isPlaying,
        onTogglePlay = togglePlay,
        onChangeMedia = onAdjust,
        practiceLabel = if (effectiveOriginal) stringResource(R.string.result_original) else alignedLabel,
        referenceLabel = stringResource(R.string.align_preview_reference),
        compare = compare,
        blankPractice = !resultClipActive,
        blankReference = !referenceActive,
        onHoldStart = { holdRaw = true },
        onHoldEnd = { holdRaw = false },
        modifier = Modifier.fillMaxSize(),
      )
      val silent = muted || activeAudio.source == ResultAudioSource.Mute
      PreviewMute(silent, stringResource(if (silent) R.string.result_unmute else R.string.result_mute)) {
        if (activeAudio.source == ResultAudioSource.Mute) openMusicSheet() else muted = !muted
      }
    }
    if (hasEdits) {
      Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        ResultModeTabs(
          alignedLabel = alignedLabel,
          original = showOriginal,
          onOriginal = { showOriginal = true },
          onAligned = { showOriginal = false },
        )
        if (onUndoAlignment != null) {
          HepaiCompactTextButton(
            text = stringResource(R.string.result_undo_alignment),
            onClick = {
              pauseAll()
              onUndoAlignment()
            },
            modifier = Modifier.align(Alignment.CenterEnd).padding(end = 8.dp),
          )
        }
      }
    }
    ResultPlaybackOverlay(
      isPlaying = isPlaying,
      enabled = playbackEnabled,
      elapsed = elapsed,
      durationMs = durationMs,
      original = effectiveOriginal,
      plan = plan,
      referenceFrames = referenceFrames,
      practiceFrames = practiceFrames,
      referenceDurationMs = referenceDurationMs,
      practiceDurationMs = practiceDurationMs,
      bounds = bounds,
      referenceStartMs = resultReferenceStartMs,
      resultClipStartMs = resultClipStartMs,
      audioSettings = activeAudio,
      audioSourceDurationMs = selectedAudioDurationMs,
      audioWaveform = selectedWaveform,
      exportRange = exportRange,
      onTogglePlay = togglePlay,
      looping = looping,
      onLoop = {
        if (looping) pauseAll() else {
          pauseAll()
          seekToElapsed(exportRange.startMs)
          looping = true
          isPlaying = true
        }
      },
      onInspect = { target ->
        inspected = target
        scrubbing = target != null
        syncPlayers(target ?: elapsedMs, false)
      },
      onScrub = { time ->
        if (!scrubbing) {
          scrubbing = true
          resumeAfterScrub = isPlaying
          if (isPlaying) pauseAll()
        }
        seekToElapsed(time)
      },
      onScrubFinished = {
        scrubbing = false
        syncPlayers(elapsedMs, false)
        if (resumeAfterScrub) {
          resumeAfterScrub = false
          playAll()
        }
      },
      onPause = pauseAll,
      onMove = { scrubbing = it },
      onReferenceStartChange = onReferenceStartChange,
      onResultClipStartChange = onResultClipStartChange,
      onAudioOffsetChange = { offsetMs ->
        onAudioSettingsChange(activeAudio.copy(offsetMs = offsetMs), true)
      },
      onExportRangeChange = onExportRangeChange,
    )
    ResultBottomDock(
      hasEdits = result != null,
      compare = compare,
      onCompare = { compare = !compare },
      onMusic = { openMusicSheet() },
      onAdjust = {
        pauseAll()
        onAdjust()
      },
      onDetails = { openDetails() },
      onSave = { openExportSheet() },
    )
  }

  if (showMusic) {
    ResultMusicSheet(
      settings = activeAudio,
      isPlaying = isPlaying,
      referenceDurationMs = referenceDurationMs,
      practiceDurationMs = practiceDurationMs,
      referencePlayheadMs = guideTime(elapsedMs, resultReferenceStartMs, referenceDurationMs) ?: 0L,
      practicePlayheadMs = if (resultClipActive) {
        val local = elapsedMs - resultClipStartMs
        if (effectiveOriginal) local else plan.sourceMs(local)
      } else 0L,
      resultClipEndMs = resultClipEndMs,
      playheadMs = elapsedMs,
      onSettingsChange = {
        val normalized = normalizeResultAudio(it, referenceDurationMs, practiceDurationMs)
        musicDraft = normalized
        if (isPlaying) muted = normalized.source == ResultAudioSource.Mute
      },
      onTogglePlay = toggleMusicPreview,
      onApply = {
        val applied =
          normalizeResultAudio(
            musicDraft ?: audioSettings,
            referenceDurationMs,
            practiceDurationMs,
          )
        pauseAll()
        onAudioSettingsChange(applied, applied.offsetMs != audioSettings.offsetMs)
        muted = applied.source == ResultAudioSource.Mute
        showMusic = false
        musicDraft = null
      },
      onDismiss = {
        pauseAll()
        showMusic = false
        musicDraft = null
        muted = mutedBeforeMusic
      },
    )
  }

  if (showDetails && result != null) {
    ResultDetailsSheet(result = result, onDismiss = { showDetails = false })
  }

  if (showExport) {
    ExportSpecSheet(
      practice = practice,
      commonDurationMs = durationMs,
      quality = exportQuality,
      audioSource = activeAudio.source,
      exportRange = exportRange,
      onQualityChange = onExportQualityChange,
      onExportRangeChange = onExportRangeChange,
      onDismiss = {
        pauseAll()
        showExport = false
      },
      onStart = {
        pauseAll()
        showExport = false
        onStartExport()
      },
    )
  }
}

@Composable
private fun ResultTopBar(
  onBack: () -> Unit,
  onHome: () -> Unit,
  onDeleteProject: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .background(colors.background)
        .statusBarsPadding()
        .heightIn(min = 52.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = stringResource(R.string.result_title),
      color = colors.onBackground,
      fontSize = 17.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.semantics { heading() },
    )
    Box(Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) {
      LumoIconButton(
        variant = LumoIconButtonVariant.Ghost,
        shape = CircleShape,
        onClick = onBack,
      ) {
        Icon(
          painterResource(R.drawable.ic_chevron_left),
          stringResource(R.string.back),
          modifier = Modifier.size(22.dp),
        )
      }
    }
    Row(
      modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      LumoIconButton(
        variant = LumoIconButtonVariant.Ghost,
        shape = CircleShape,
        onClick = onDeleteProject,
      ) {
        Icon(
          painterResource(R.drawable.ic_delete),
          stringResource(R.string.project_delete_action),
          tint = HepaiColors.Muted,
          modifier = Modifier.size(20.dp),
        )
      }
      LumoIconButton(
        variant = LumoIconButtonVariant.Ghost,
        shape = CircleShape,
        onClick = onHome,
      ) {
        Icon(
          painterResource(R.drawable.ic_home),
          stringResource(R.string.done_home),
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun ResultModeTabs(
  alignedLabel: String,
  original: Boolean,
  onOriginal: () -> Unit,
  onAligned: () -> Unit,
) {
  Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
    Surface(
      shape = CircleShape,
      color = Color(0xFF23242A),
      modifier = Modifier.padding(vertical = 4.dp),
    ) {
      Row(Modifier.padding(3.dp)) {
        ResultTab(
          text = stringResource(R.string.result_original),
          selected = original,
          onClick = onOriginal,
        )
        ResultTab(
          text = alignedLabel,
          selected = !original,
          onClick = onAligned,
        )
      }
    }
  }
}

@Composable
private fun ResultTab(text: String, selected: Boolean, onClick: () -> Unit) {
  Box(
    modifier =
      Modifier.height(36.dp)
        .width(86.dp)
        .clip(CircleShape)
        .background(if (selected) Color(0xFF414246) else Color.Transparent)
        .clickable(role = Role.Tab, onClick = onClick)
        .semantics { this.selected = selected },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = text,
      color = if (selected) Color.White else Color(0xFFB6B7BD),
      fontSize = 13.sp,
      fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
    )
  }
}

@Composable
private fun ResultBottomDock(
  hasEdits: Boolean,
  compare: Boolean,
  onCompare: () -> Unit,
  onMusic: () -> Unit,
  onAdjust: () -> Unit,
  onDetails: () -> Unit,
  onSave: () -> Unit,
) {
  Surface(color = MaterialTheme.colorScheme.background) {
    Column(Modifier.navigationBarsPadding()) {
      HorizontalDivider(color = HepaiColors.Line)
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        ResultTool(
          icon = R.drawable.ic_compare,
          text = stringResource(
            if (compare) R.string.result_compare_pip else R.string.result_compare
          ),
          selected = compare,
          onClick = onCompare,
          modifier = Modifier.weight(1f),
        )
        ResultTool(
          icon = R.drawable.ic_music,
          text = stringResource(R.string.result_music),
          onClick = onMusic,
          modifier = Modifier.weight(1f),
        )
        ResultTool(
          icon = R.drawable.ic_tune,
          text = stringResource(R.string.result_adjust),
          onClick = onAdjust,
          modifier = Modifier.weight(1f),
        )
        if (hasEdits) ResultTool(
          icon = R.drawable.ic_info,
          text = stringResource(R.string.result_details),
          onClick = onDetails,
          modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(4.dp))
        HepaiPillAction(
          text = stringResource(R.string.result_save),
          onClick = onSave,
          leadingIcon = {
            Icon(
              painterResource(R.drawable.ic_save),
              null,
              Modifier.size(17.dp),
              tint = HepaiColors.AccentInk,
            )
          },
        )
      }
    }
  }
}

@Composable
private fun ResultTool(
  icon: Int,
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  selected: Boolean = false,
) {
  val color = if (selected) HepaiColors.Accent else Color(0xFFDEDFE3)
  Column(
    modifier =
      modifier.heightIn(min = 58.dp)
        .clickable(role = Role.Button, onClick = onClick)
        .padding(vertical = 6.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      painterResource(icon),
      contentDescription = null,
      tint = color,
      modifier = Modifier.size(19.dp),
    )
    Spacer(Modifier.height(3.dp))
    Text(text, color = color, fontSize = 12.sp)
  }
}

private fun createResultPlayer(context: android.content.Context, audioOnly: Boolean = false): ExoPlayer =
  ExoPlayer.Builder(context).build().apply {
    setAudioAttributes(
      AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build(),
      false,
    )
    trackSelectionParameters = trackSelectionParameters.buildUpon()
      .setTrackTypeDisabled(if (audioOnly) C.TRACK_TYPE_VIDEO else C.TRACK_TYPE_AUDIO, true)
      .build()
    volume = 0f
  }

private fun createResultAudioPlayer(context: android.content.Context): ExoPlayer =
  createResultPlayer(context, audioOnly = true)
