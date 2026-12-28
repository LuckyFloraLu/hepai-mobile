package com.hepai.mobile.ui.result

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.style.TextAlign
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
import androidx.media3.exoplayer.ExoPlayer
import com.hepai.mobile.ExportQuality
import com.hepai.mobile.R
import com.hepai.mobile.ResultAudioSettings
import com.hepai.mobile.ResultAudioSource
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.formatDuration
import com.hepai.mobile.ui.align.AlignPreview
import com.hepai.mobile.ui.components.HepaiPillAction
import com.hepai.mobile.ui.lumo.components.IconButton as LumoIconButton
import com.hepai.mobile.ui.lumo.components.IconButtonVariant as LumoIconButtonVariant
import com.hepai.mobile.ui.lumo.components.Slider as LumoSlider
import com.hepai.mobile.ui.theme.HepaiColors
import kotlin.math.abs
import kotlin.math.roundToLong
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
  result: ModelAlignmentResult,
  audioSettings: ResultAudioSettings,
  exportQuality: ExportQuality,
  onBack: () -> Unit,
  onHome: () -> Unit,
  onAdjust: () -> Unit,
  onAudioSettingsChange: (ResultAudioSettings) -> Unit,
  onExportQualityChange: (ExportQuality) -> Unit,
  onStartExport: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val referencePlayer = remember(reference.uri) { createResultPlayer(context) }
  val practicePlayer = remember(practice.uri) { createResultPlayer(context) }
  val previewMap = remember(result) { AlignmentPreviewMap.from(result) }
  val durationMs = (result.referenceEndMs - result.referenceStartMs).coerceAtLeast(1L)

  var referenceReady by remember(referencePlayer) { mutableStateOf(false) }
  var practiceReady by remember(practicePlayer) { mutableStateOf(false) }
  var playbackError by remember(referencePlayer, practicePlayer) { mutableStateOf(false) }
  var isPlaying by remember { mutableStateOf(false) }
  var elapsedMs by remember { mutableStateOf(0L) }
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
  var scrubbing by remember { mutableStateOf(false) }
  var resumeAfterScrub by remember { mutableStateOf(false) }

  val activeAudio = musicDraft ?: audioSettings
  val effectiveOriginal = showOriginal || holdRaw
  val playbackEnabled =
    referenceReady && practiceReady && !playbackError && durationMs > 0L
  val practiceAspect =
    if (practice.height > 0) practice.width.toFloat() / practice.height else 9f / 16f
  val referenceAspect =
    if (reference.height > 0) reference.width.toFloat() / reference.height else 9f / 16f

  val pauseAll: () -> Unit = {
    isPlaying = false
    referencePlayer.pause()
    practicePlayer.pause()
  }
  val seekToElapsed: (Long) -> Unit = { requested ->
    val safe = requested.coerceIn(0L, durationMs)
    elapsedMs = safe
    referencePlayer.seekTo(result.referenceStartMs + safe)
    practicePlayer.seekTo(practiceTargetMs(result, previewMap, safe, effectiveOriginal))
    practicePlayer.setPlaybackSpeed(
      practiceSpeed(result, previewMap, safe, effectiveOriginal)
    )
  }
  val playAll: () -> Unit = {
    if (playbackEnabled && !isPlaying) {
      if (elapsedMs >= durationMs - 24L) seekToElapsed(0L)
      referencePlayer.play()
      practicePlayer.setPlaybackSpeed(
        practiceSpeed(result, previewMap, elapsedMs, effectiveOriginal)
      )
      practicePlayer.play()
      isPlaying = true
    }
  }
  val togglePlay: () -> Unit = { if (isPlaying) pauseAll() else playAll() }

  val openMusicSheet: () -> Unit = {
    pauseAll()
    mutedBeforeMusic = muted
    musicDraft = audioSettings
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

  DisposableEffect(lifecycleOwner, referencePlayer, practicePlayer) {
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
        }
      }
    val lifecycleObserver =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP) {
          isPlaying = false
          referencePlayer.pause()
          practicePlayer.pause()
        }
      }
    referencePlayer.addListener(referenceListener)
    practicePlayer.addListener(practiceListener)
    lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
    onDispose {
      lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      referencePlayer.removeListener(referenceListener)
      practicePlayer.removeListener(practiceListener)
      referencePlayer.release()
      practicePlayer.release()
    }
  }

  LaunchedEffect(activeAudio, muted) {
    referencePlayer.volume =
      if (!muted && activeAudio.source == ResultAudioSource.Reference) {
        activeAudio.volume
      } else {
        0f
      }
    practicePlayer.volume =
      if (!muted && activeAudio.source == ResultAudioSource.Practice) {
        activeAudio.volume
      } else {
        0f
      }
  }

  // 第一次两份媒体都就绪时自动播放，和原型的结果页一致。
  LaunchedEffect(practiceReady, referenceReady, previewMap) {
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
      seekToElapsed(0L)
      referencePlayer.play()
      practicePlayer.play()
      isPlaying = true
    }
  }

  // 切到原片、并排或长按回到对齐后时，原片播放器要立刻落在对应的源时间。
  LaunchedEffect(effectiveOriginal, playbackEnabled) {
    if (!playbackEnabled) return@LaunchedEffect
    practicePlayer.seekTo(practiceTargetMs(result, previewMap, elapsedMs, effectiveOriginal))
    practicePlayer.setPlaybackSpeed(
      practiceSpeed(result, previewMap, elapsedMs, effectiveOriginal)
    )
    if (isPlaying) practicePlayer.play()
  }

  // 示范视频是结果时间线的母钟；原片播放器跟着映射变速，并定期纠正漂移。
  LaunchedEffect(isPlaying, effectiveOriginal, playbackEnabled, previewMap) {
    if (!isPlaying) return@LaunchedEffect
    while (isActive) {
      val referencePosition = referencePlayer.currentPosition
      val elapsed = (referencePosition - result.referenceStartMs).coerceIn(0L, durationMs)
      elapsedMs = elapsed
      if (referencePosition >= result.referenceEndMs - 16L || elapsed >= durationMs - 16L) {
        elapsedMs = durationMs
        referencePlayer.pause()
        practicePlayer.pause()
        isPlaying = false
        break
      }
      val target = practiceTargetMs(result, previewMap, elapsed, effectiveOriginal)
      if (abs(practicePlayer.currentPosition - target) > 140L) {
        practicePlayer.seekTo(target)
      }
      val speed = practiceSpeed(result, previewMap, elapsed, effectiveOriginal)
      if (abs(practicePlayer.playbackParameters.speed - speed) > 0.02f) {
        practicePlayer.setPlaybackSpeed(speed)
      }
      delay(33L)
    }
  }

  BackHandler(enabled = !(showMusic || showDetails || showExport)) { onBack() }

  Column(modifier = modifier.fillMaxSize().background(HepaiColors.VideoBackground)) {
    ResultTopBar(onBack = onBack, onHome = onHome)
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
      practiceLabel = stringResource(
        if (effectiveOriginal) R.string.result_original else R.string.result_aligned
      ),
      referenceLabel = stringResource(R.string.align_preview_reference),
      compare = compare,
      onHoldStart = { holdRaw = true },
      onHoldEnd = { holdRaw = false },
      modifier = Modifier.weight(1f).fillMaxWidth(),
    )

    ResultPlayerBar(
      isPlaying = isPlaying,
      enabled = playbackEnabled,
      elapsedMs = elapsedMs,
      durationMs = durationMs,
      muted = muted || activeAudio.source == ResultAudioSource.Mute,
      onTogglePlay = togglePlay,
      onSeek = { fraction ->
        if (!scrubbing) {
          scrubbing = true
          resumeAfterScrub = isPlaying
          if (isPlaying) pauseAll()
        }
        seekToElapsed((fraction * durationMs).roundToLong())
      },
      onSeekFinished = {
        scrubbing = false
        if (resumeAfterScrub) {
          resumeAfterScrub = false
          playAll()
        }
      },
      onToggleMute = {
        if (activeAudio.source == ResultAudioSource.Mute) {
          openMusicSheet()
        } else {
          muted = !muted
        }
      },
    )
    ResultModeTabs(
      original = showOriginal,
      onOriginal = { showOriginal = true },
      onAligned = { showOriginal = false },
    )
    ResultBottomDock(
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
      settings = musicDraft ?: audioSettings,
      isPlaying = isPlaying,
      onSettingsChange = {
        musicDraft = it
        if (isPlaying) muted = it.source == ResultAudioSource.Mute
      },
      onTogglePlay = toggleMusicPreview,
      onApply = {
        val applied = musicDraft ?: audioSettings
        pauseAll()
        onAudioSettingsChange(applied)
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

  if (showDetails) {
    ResultDetailsSheet(result = result, onDismiss = { showDetails = false })
  }

  if (showExport) {
    ExportSpecSheet(
      practice = practice,
      durationMs = durationMs,
      quality = exportQuality,
      audioSource = activeAudio.source,
      onQualityChange = onExportQualityChange,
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

private fun practiceTargetMs(
  result: ModelAlignmentResult,
  map: AlignmentPreviewMap?,
  elapsedMs: Long,
  original: Boolean,
): Long {
  val practiceMs =
    if (!original && map != null) {
      map.practiceAt((result.referenceStartMs + elapsedMs).toDouble())
    } else {
      (result.practiceStartMs + elapsedMs).toDouble()
    }
  val lower = result.practiceStartMs.coerceAtLeast(0L)
  val upper = result.practiceEndMs.coerceIn(lower, result.practiceDurationMs)
  return practiceMs.roundToLong().coerceIn(lower, upper)
}

private fun practiceSpeed(
  result: ModelAlignmentResult,
  map: AlignmentPreviewMap?,
  elapsedMs: Long,
  original: Boolean,
): Float {
  if (original || map == null) return 1f
  return map
    .speedAt((result.referenceStartMs + elapsedMs).toDouble())
    .coerceIn(AlignmentPreviewMap.MIN_PREVIEW_SPEED, AlignmentPreviewMap.MAX_PREVIEW_SPEED)
}

@Composable
private fun ResultTopBar(onBack: () -> Unit, onHome: () -> Unit) {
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
    Box(Modifier.align(Alignment.CenterEnd).padding(end = 6.dp)) {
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
private fun ResultPlayerBar(
  isPlaying: Boolean,
  enabled: Boolean,
  elapsedMs: Long,
  durationMs: Long,
  muted: Boolean,
  onTogglePlay: () -> Unit,
  onSeek: (Float) -> Unit,
  onSeekFinished: () -> Unit,
  onToggleMute: () -> Unit,
) {
  val playDescription =
    stringResource(if (isPlaying) R.string.result_pause else R.string.result_play)
  val seekDescription = stringResource(R.string.result_seek)
  val muteDescription =
    stringResource(if (muted) R.string.result_unmute else R.string.result_mute)
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(51.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(48.dp)
          .clip(CircleShape)
          .clickable(enabled = enabled, role = Role.Button, onClick = onTogglePlay)
          .semantics { contentDescription = playDescription },
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
        contentDescription = null,
        tint = if (enabled) Color.White else HepaiColors.Faint,
        modifier = Modifier.size(18.dp),
      )
    }
    Text(
      text = if (elapsedMs == 0L) "00:00" else formatDuration(elapsedMs.coerceAtLeast(1L)),
      color = HepaiColors.VideoInk,
      fontSize = 12.sp,
      modifier = Modifier.width(38.dp),
      textAlign = TextAlign.Center,
    )
    LumoSlider(
      value = if (durationMs > 0) elapsedMs.toFloat() / durationMs else 0f,
      onValueChange = onSeek,
      onValueChangeFinished = onSeekFinished,
      enabled = enabled,
      modifier = Modifier.weight(1f).padding(horizontal = 4.dp).semantics {
        contentDescription = seekDescription
      },
    )
    Text(
      text = formatDuration(durationMs),
      color = HepaiColors.Muted,
      fontSize = 12.sp,
      modifier = Modifier.width(38.dp),
      textAlign = TextAlign.Center,
    )
    Box(
      modifier =
        Modifier.size(48.dp)
          .clip(CircleShape)
          .clickable(role = Role.Button, onClick = onToggleMute)
          .semantics { contentDescription = muteDescription },
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        painter = painterResource(
          if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on
        ),
        contentDescription = null,
        tint = Color.White,
        modifier = Modifier.size(19.dp),
      )
    }
  }
}

@Composable
private fun ResultModeTabs(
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
          text = stringResource(R.string.result_aligned),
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
        ResultTool(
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

private fun createResultPlayer(context: android.content.Context): ExoPlayer =
  ExoPlayer.Builder(context).build().apply {
    setAudioAttributes(
      AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build(),
      false,
    )
    volume = 0f
  }
