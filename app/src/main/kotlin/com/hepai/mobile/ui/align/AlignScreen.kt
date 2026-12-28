package com.hepai.mobile.ui.align

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.hepai.mobile.ui.lumo.components.Slider as LumoSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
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
import androidx.media3.exoplayer.ExoPlayer
import com.hepai.mobile.AlignmentSettings
import com.hepai.mobile.R
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.formatDuration
import com.hepai.mobile.media.formatPreciseTime
import com.hepai.mobile.ui.components.HepaiConfirmDialog
import com.hepai.mobile.ui.components.HepaiPillAction
import com.hepai.mobile.ui.components.HepaiSheetActions
import com.hepai.mobile.ui.components.HepaiCompactTextButton
import com.hepai.mobile.ui.components.HepaiSheetHeader
import com.hepai.mobile.ui.components.HepaiSheetHandle
import com.hepai.mobile.ui.components.HepaiTextButton
import com.hepai.mobile.ui.lumo.HepaiLumoTheme
import com.hepai.mobile.ui.lumo.components.IconButton as LumoIconButton
import com.hepai.mobile.ui.lumo.components.IconButtonVariant as LumoIconButtonVariant
import com.hepai.mobile.ui.theme.HepaiColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import java.util.Locale

/**
 * 对齐工作台：共同时间线上的独立视频区间 + 音频辅助轴 + 模型对齐入口。
 * 参考与原片并排校准；预览是一个大画面和一个可拖动小窗，点击小窗交换显示顺序。
 */
@Composable
fun AlignScreen(
  reference: VideoAsset,
  practice: VideoAsset,
  ranges: AlignRanges,
  referenceFrames: List<Bitmap>,
  practiceFrames: List<Bitmap>,
  audioWaveforms: Map<MediaRole, AudioWaveform?>,
  audioOffsetMs: Long,
  modelAlignmentState: ModelAlignmentState,
  hasLastResult: Boolean,
  resultInvalidated: Boolean,
  alignmentSettings: AlignmentSettings,
  isImportSheetOpen: Boolean,
  onRangeChange: (MediaRole, Long, Long) -> Unit,
  onAudioOffsetChange: (Double, Boolean) -> Unit,
  onResetAudioOffset: () -> Unit,
  onResetRanges: () -> Unit,
  onBack: () -> Unit,
  onChangeMedia: () -> Unit,
  onStartModelAlignment: () -> Unit,
  onCancelModelAlignment: () -> Unit,
  onDismissModelAlignment: () -> Unit,
  onRetryModelAlignment: () -> Unit,
  onViewLastResult: () -> Unit,
  onSettingsChange: (AlignmentSettings) -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val practicePlayer = remember(practice.uri) { createPlayer(context, audible = true) }
  val referencePlayer = remember(reference.uri) { createPlayer(context, audible = false) }

  var practiceReady by remember(practicePlayer) { mutableStateOf(false) }
  var referenceReady by remember(referencePlayer) { mutableStateOf(false) }
  var playbackError by remember(practicePlayer, referencePlayer) { mutableStateOf(false) }
  val isPlaying = remember(practicePlayer, referencePlayer) { mutableStateOf(false) }
  val playheadMs = remember(practicePlayer, referencePlayer) { mutableStateOf(0L) }
  var resumeAfterScrub by remember { mutableStateOf(false) }
  var trackControls by rememberSaveable { mutableStateOf(false) }
  var muted by rememberSaveable { mutableStateOf(true) }
  LaunchedEffect(practicePlayer, muted) { practicePlayer.volume = if (muted) 0f else 1f }
  var showAlignmentParams by rememberSaveable { mutableStateOf(false) }
  var showResetConfirm by rememberSaveable { mutableStateOf(false) }

  val timeline = commonTimeline(audioOffsetMs, reference.durationMs, practice.durationMs)
  val playbackEnabled =
    practiceReady &&
      referenceReady &&
      !playbackError &&
      timeline.playDurationMs > 0L

  val referenceWaveform = audioWaveforms[MediaRole.Reference]
  val practiceWaveform = audioWaveforms[MediaRole.Practice]
  val audioLoading = audioWaveforms.isEmpty()
  val audioAvailable = referenceWaveform != null && practiceWaveform != null
  val referenceAspect =
    if (reference.height > 0) reference.width.toFloat() / reference.height else 9f / 16f
  val practiceAspect =
    if (practice.height > 0) practice.width.toFloat() / practice.height else 9f / 16f

  val pauseBoth: () -> Unit = {
    isPlaying.value = false
    practicePlayer.pause()
    referencePlayer.pause()
  }
  val seekCommon: (Long) -> Unit = { requested ->
    if (timeline.playDurationMs > 0L) {
      val safe = requested.coerceIn(timeline.playStartMs, timeline.playEndMs)
      playheadMs.value = safe
      referencePlayer.seekTo(safe)
      practicePlayer.seekTo((safe - audioOffsetMs).coerceAtLeast(0L))
    }
  }
  val resumeFromCurrent: () -> Unit = {
    if (playbackEnabled) {
      val target = playheadMs.value.coerceIn(timeline.playStartMs, timeline.playEndMs)
      if (target < timeline.playEndMs - 16L) {
        seekCommon(target)
        practicePlayer.play()
        referencePlayer.play()
        isPlaying.value = true
      }
    }
  }
  val togglePlay: () -> Unit = {
    if (isPlaying.value) {
      pauseBoth()
    } else if (playbackEnabled) {
      val target =
        if (playheadMs.value >= timeline.playEndMs - 16L) {
          timeline.playStartMs
        } else {
          playheadMs.value.coerceIn(timeline.playStartMs, timeline.playEndMs)
        }
      seekCommon(target)
      practicePlayer.play()
      referencePlayer.play()
      isPlaying.value = true
    }
  }
  val beginScrub: () -> Unit = {
    resumeAfterScrub = isPlaying.value
    if (isPlaying.value) pauseBoth()
  }
  val endScrub: () -> Unit = {
    if (resumeAfterScrub) {
      resumeAfterScrub = false
      resumeFromCurrent()
    }
  }
  val beginAudioEdit: () -> Unit = {
    if (isPlaying.value) pauseBoth()
  }
  val endAudioEdit: () -> Unit = {}
  val resetPlaybackPosition: () -> Unit = {
    playheadMs.value = 0L
    referencePlayer.seekTo(0L)
    practicePlayer.seekTo(0L)
  }
  val resetAudio: () -> Unit = {
    if (isPlaying.value) pauseBoth()
    onResetAudioOffset()
  }
  val startAlignment: () -> Unit = {
    if (isPlaying.value) pauseBoth()
    showAlignmentParams = false
    onStartModelAlignment()
  }
  val performReset: () -> Unit = {
    if (isPlaying.value) pauseBoth()
    onResetRanges()
    resetPlaybackPosition()
    showResetConfirm = false
  }
  val fullRanges = AlignRanges.full(reference.durationMs, practice.durationMs)
  val resetHasChanges = ranges != fullRanges || audioOffsetMs != 0L

  val alignmentRunning = modelAlignmentState is ModelAlignmentState.Running
  val isRealign = hasLastResult || resultInvalidated

  LaunchedEffect(practicePlayer, referencePlayer) {
    practicePlayer.setMediaItem(MediaItem.fromUri(practice.uri))
    practicePlayer.repeatMode = Player.REPEAT_MODE_OFF
    practicePlayer.prepare()
    referencePlayer.setMediaItem(MediaItem.fromUri(reference.uri))
    referencePlayer.repeatMode = Player.REPEAT_MODE_OFF
    referencePlayer.prepare()
  }

  DisposableEffect(lifecycleOwner, practicePlayer, referencePlayer) {
    val practiceListener =
      object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_READY) practiceReady = true
        }

        override fun onPlayerError(error: PlaybackException) {
          playbackError = true
          isPlaying.value = false
          practicePlayer.pause()
          referencePlayer.pause()
        }
      }
    val referenceListener =
      object : Player.Listener {
        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_READY) referenceReady = true
        }

        override fun onPlayerError(error: PlaybackException) {
          playbackError = true
          isPlaying.value = false
          practicePlayer.pause()
          referencePlayer.pause()
        }
      }
    val lifecycleObserver =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP) {
          isPlaying.value = false
          practicePlayer.pause()
          referencePlayer.pause()
        }
      }

    practicePlayer.addListener(practiceListener)
    referencePlayer.addListener(referenceListener)
    lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

    onDispose {
      lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      practicePlayer.removeListener(practiceListener)
      referencePlayer.removeListener(referenceListener)
      practicePlayer.release()
      referencePlayer.release()
    }
  }

  // The common playhead is an absolute reference time. When the audio offset changes while the
  // playhead remains inside the overlap, only the practice picture moves; reference stays put.
  LaunchedEffect(practicePlayer, referencePlayer, audioOffsetMs) {
    if (timeline.playDurationMs > 0L) {
      val target = playheadMs.value.coerceIn(timeline.playStartMs, timeline.playEndMs)
      val referenceMoved = target != playheadMs.value
      playheadMs.value = target
      if (referenceMoved) {
        referencePlayer.seekTo(target)
      }
      practicePlayer.seekTo((target - audioOffsetMs).coerceAtLeast(0L))
    }
  }

  // Reference time is the master clock; the practice picture follows the offset.
  LaunchedEffect(
    practicePlayer,
    referencePlayer,
    audioOffsetMs,
    timeline.playStartMs,
    timeline.playEndMs,
  ) {
    while (isActive) {
      if (isPlaying.value && timeline.playDurationMs > 0L) {
        val common = referencePlayer.currentPosition
        if (common >= timeline.playEndMs - 16L) {
          playheadMs.value = timeline.playEndMs
          pauseBoth()
        } else {
          playheadMs.value = common.coerceIn(timeline.playStartMs, timeline.playEndMs)
          val expectedPractice = (common - audioOffsetMs).coerceAtLeast(0L)
          if (abs(practicePlayer.currentPosition - expectedPractice) > 120L) {
            practicePlayer.seekTo(expectedPractice)
          }
        }
      }
      delay(40L)
    }
  }

  // 选片抽屉盖在工作台上时暂停预览；关闭后再由用户决定是否继续播放。
  LaunchedEffect(isImportSheetOpen, practicePlayer, referencePlayer) {
    if (isImportSheetOpen && isPlaying.value) pauseBoth()
  }

  val editorState = rememberSaveableStateHolder()
  if (modelAlignmentState is ModelAlignmentState.Running) {
    AlignmentProgressScreen(
      state = modelAlignmentState,
      onCancelConfirmed = onCancelModelAlignment,
      modifier = modifier,
    )
  } else editorState.SaveableStateProvider("editor") {
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(HepaiColors.VideoBackground)) {
      val trackHeight = (maxHeight * .30f).coerceIn(125.dp, 360.dp)
      Column(Modifier.fillMaxSize()) {
        AlignTopBar(
          onBack = onBack,
          onChangeMedia = onChangeMedia,
          onToggleTrackControls = { trackControls = !trackControls },
        )

        AlignPreview(
          practicePlayer = practicePlayer,
          referencePlayer = referencePlayer,
          practiceAspect = practiceAspect,
          referenceAspect = referenceAspect,
          practiceReady = practiceReady,
          referenceReady = referenceReady,
          playbackError = playbackError,
          isPlaying = isPlaying.value,
          onTogglePlay = togglePlay,
          onChangeMedia = onChangeMedia,
          modifier = Modifier.weight(1f).fillMaxWidth(),
        )

        AlignDock(
          ranges = ranges,
          trackHeight = trackHeight,
          reference = reference,
          practice = practice,
          referenceFrames = referenceFrames,
          practiceFrames = practiceFrames,
          audioOffsetMs = audioOffsetMs,
          timeline = timeline,
          playheadMs = playheadMs,
          isPlaying = isPlaying.value,
          playbackEnabled = playbackEnabled,
          audioLoading = audioLoading,
          audioAvailable = audioAvailable,
          referenceWaveform = referenceWaveform,
          practiceWaveform = practiceWaveform,
          onTogglePlay = togglePlay,
          onSeekCommon = seekCommon,
          onScrubStart = beginScrub,
          onScrubEnd = endScrub,
          onAudioOffsetChange = onAudioOffsetChange,
          onAudioEditStart = beginAudioEdit,
          onAudioEditEnd = endAudioEdit,
          onAudioReset = resetAudio,
          onRangeChange = onRangeChange,
          showTrackControls = trackControls,
          muted = muted,
          onToggleMute = { muted = !muted },
          onReset = {
            if (resetHasChanges) showResetConfirm = true else performReset()
          },
          alignmentRunning = alignmentRunning,
          hasLastResult = hasLastResult,
          resultInvalidated = resultInvalidated,
          isRealign = isRealign,
          onOpenAlignmentParams = { showAlignmentParams = true },
          onStartAlignment = startAlignment,
          onViewLastResult = onViewLastResult,
        )
      }
    }
  }

  LaunchedEffect(modelAlignmentState) {
    if (modelAlignmentState !is ModelAlignmentState.Idle) {
      showAlignmentParams = false
    }
  }

  if (showAlignmentParams && modelAlignmentState is ModelAlignmentState.Idle) {
    AlignmentParameterSheet(
      initialSettings = alignmentSettings,
      onSettingsChange = onSettingsChange,
      onDismiss = { showAlignmentParams = false },
    )
  }

  ModelAlignmentSheet(
    state = modelAlignmentState,
    onDismiss = onDismissModelAlignment,
    onRetry = onRetryModelAlignment,
  )

  if (showResetConfirm) {
    HepaiConfirmDialog(
      title = stringResource(R.string.align_reset_confirm_title),
      body = stringResource(R.string.align_reset_confirm_body),
      confirmLabel = stringResource(R.string.align_reset_confirm_action),
      onConfirm = performReset,
      onDismiss = { showResetConfirm = false },
      destructive = true,
    )
  }
}

@Composable
private fun AlignTopBar(
  onBack: () -> Unit,
  onChangeMedia: () -> Unit,
  onToggleTrackControls: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier = Modifier.fillMaxWidth().background(colors.background)
      .statusBarsPadding().heightIn(min = 52.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = stringResource(R.string.align_title),
      color = colors.onBackground,
      fontSize = 17.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.semantics { heading() },
    )
    Row(Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) {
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
      LumoIconButton(
        variant = LumoIconButtonVariant.Ghost,
        shape = CircleShape,
        onClick = onToggleTrackControls,
      ) {
        Icon(
          painterResource(R.drawable.ic_tune),
          stringResource(R.string.align_track_controls),
          modifier = Modifier.size(17.dp),
          tint = HepaiColors.Muted,
        )
      }
    }
    HepaiTextButton(
      text = stringResource(R.string.align_change_media),
      onClick = onChangeMedia,
      contentColor = HepaiColors.Accent,
      modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlignDock(
  ranges: AlignRanges,
  trackHeight: androidx.compose.ui.unit.Dp,
  reference: VideoAsset,
  practice: VideoAsset,
  referenceFrames: List<Bitmap>,
  practiceFrames: List<Bitmap>,
  audioOffsetMs: Long,
  timeline: CommonTimeline,
  playheadMs: State<Long>,
  isPlaying: Boolean,
  playbackEnabled: Boolean,
  audioLoading: Boolean,
  audioAvailable: Boolean,
  referenceWaveform: AudioWaveform?,
  practiceWaveform: AudioWaveform?,
  onTogglePlay: () -> Unit,
  onSeekCommon: (Long) -> Unit,
  onScrubStart: () -> Unit,
  onScrubEnd: () -> Unit,
  onAudioOffsetChange: (Double, Boolean) -> Unit,
  onAudioEditStart: () -> Unit,
  onAudioEditEnd: () -> Unit,
  onAudioReset: () -> Unit,
  onRangeChange: (MediaRole, Long, Long) -> Unit,
  showTrackControls: Boolean,
  muted: Boolean,
  onToggleMute: () -> Unit,
  onReset: () -> Unit,
  alignmentRunning: Boolean,
  hasLastResult: Boolean,
  resultInvalidated: Boolean,
  isRealign: Boolean,
  onOpenAlignmentParams: () -> Unit,
  onStartAlignment: () -> Unit,
  onViewLastResult: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val timelineScroll = rememberScrollState()
  val audioSheetAxis = remember(reference.durationMs) { audioSheetTimeline(reference.durationMs) }
  var showAudio by rememberSaveable { mutableStateOf(false) }
  var timelineZoom by rememberSaveable { mutableStateOf(DEFAULT_TIMELINE_ZOOM) }

  Surface(modifier = Modifier.fillMaxWidth(), color = colors.background) {
    Column(modifier = Modifier.navigationBarsPadding()) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SharedPlayButton(isPlaying, playbackEnabled, onClick = onTogglePlay)
        PreviewSeekBar(timeline, playheadMs, playbackEnabled, onSeekCommon, Modifier.weight(1f))
        LumoIconButton(
          variant = LumoIconButtonVariant.Ghost,
          shape = CircleShape,
          onClick = onToggleMute,
        ) {
          Icon(
            painter = painterResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on),
            contentDescription = stringResource(if (muted) R.string.align_video_unmute else R.string.align_video_mute),
            modifier = Modifier.size(19.dp),
          )
        }
      }
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = trackHeight)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 18.dp)
              .padding(top = 2.dp, bottom = 12.dp),
        ) {
          BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val viewportWidthPx = with(density) { maxWidth.toPx() }
            val spanMs = timeline.spanMs
            val contentWidthPx = viewportWidthPx * timelineZoom

            LaunchedEffect(isPlaying, timelineZoom, timeline.startMs, spanMs, viewportWidthPx) {
              if (!isPlaying || timelineZoom <= 1.001f) return@LaunchedEffect
              snapshotFlow { playheadMs.value }.collect { ms ->
                val contentX =
                  ((ms - timeline.startMs).toFloat() / spanMs.toFloat()) * contentWidthPx
                val viewportX = contentX - timelineScroll.value
                val leftEdge = viewportWidthPx * 0.15f
                val rightEdge = viewportWidthPx * 0.85f
                if (viewportX < leftEdge || viewportX > rightEdge) {
                  val maxScroll = (contentWidthPx - viewportWidthPx).coerceAtLeast(0f)
                  val target =
                    (contentX - viewportWidthPx * 0.35f).coerceIn(0f, maxScroll)
                  timelineScroll.scrollTo(target.roundToInt())
                }
              }
            }

            // Keep the current playhead visible when the timeline scale changes.
            LaunchedEffect(timelineZoom, viewportWidthPx, timeline.startMs, spanMs) {
              val maxScroll = (contentWidthPx - viewportWidthPx).coerceAtLeast(0f)
              val expectedMax = maxScroll.roundToInt()
              if (timelineScroll.maxValue + 2 < expectedMax) {
                snapshotFlow { timelineScroll.maxValue }.first { it + 2 >= expectedMax }
              }
              val contentX =
                ((playheadMs.value - timeline.startMs).toFloat() / spanMs.toFloat()) *
                  contentWidthPx
              val target =
                (contentX - viewportWidthPx * 0.35f).coerceIn(0f, maxScroll)
              timelineScroll.scrollTo(target.roundToInt())
            }

            Column(modifier = Modifier.fillMaxWidth()) {
              if (showTrackControls) {
                TimelineZoomRow(
                  zoom = timelineZoom,
                  onZoomChange = { timelineZoom = it.coerceIn(1f, 4f) },
                )
                Spacer(Modifier.height(2.dp))
                TimelineRuler(
                  timeline = timeline,
                  scrollState = timelineScroll,
                  zoom = timelineZoom,
                  playheadMs = playheadMs,
                  onSeekCommon = onSeekCommon,
                  onScrubStart = onScrubStart,
                  onScrubEnd = onScrubEnd,
                )
                Spacer(Modifier.height(2.dp))
              }
              RangeEditor(
                role = MediaRole.Reference,
                title = stringResource(R.string.align_range_reference),
                range = ranges.reference,
                clipOffsetMs = 0L,
                clipDurationMs = reference.durationMs,
                frames = referenceFrames,
                playheadMs = playheadMs,
                timeline = timeline,
                timelineZoom = timelineZoom,
                scrollState = timelineScroll,
                onRangeChange = { startMs, endMs ->
                  onRangeChange(MediaRole.Reference, startMs, endMs)
                },
              )
              Spacer(Modifier.height(6.dp))
              RangeEditor(
                role = MediaRole.Practice,
                title = stringResource(R.string.align_range_practice),
                range = ranges.practice,
                clipOffsetMs = audioOffsetMs,
                clipDurationMs = practice.durationMs,
                frames = practiceFrames,
                playheadMs = playheadMs,
                timeline = timeline,
                timelineZoom = timelineZoom,
                scrollState = timelineScroll,
                onRangeChange = { startMs, endMs ->
                  onRangeChange(MediaRole.Practice, startMs, endMs)
                },
              )
              if (showTrackControls) {
                HepaiCompactTextButton(stringResource(R.string.align_reset), onReset)
              }
            }
          }
        }

      if (hasLastResult || resultInvalidated) {
        Box(Modifier.padding(horizontal = 18.dp, vertical = 4.dp)) {
          ResultStatusBar(
            hasLastResult = hasLastResult,
            resultInvalidated = resultInvalidated,
            onViewLastResult = onViewLastResult,
          )
        }
      }
      HepaiSheetActions(horizontalPadding = 18.dp) {
        DockTool(
          icon = R.drawable.ic_waveform,
          text = stringResource(R.string.align_audio_title),
          enabled = !alignmentRunning,
          onClick = {
            onAudioEditStart()
            showAudio = true
          },
          modifier = Modifier.weight(1f),
        )
        DockTool(
          icon = R.drawable.ic_tune,
          text = stringResource(R.string.align_params),
          enabled = !alignmentRunning,
          onClick = onOpenAlignmentParams,
          modifier = Modifier.weight(1f),
        )
        HepaiPillAction(
          text = stringResource(
            when {
              alignmentRunning -> R.string.align_running_title
              isRealign -> R.string.align_restart
              else -> R.string.align_start
            }
          ),
          onClick = onStartAlignment,
          enabled = !alignmentRunning,
          leadingIcon = {
            if (!alignmentRunning) {
              Icon(
                painterResource(R.drawable.ic_spark), null, Modifier.size(18.dp),
                tint = HepaiColors.AccentInk,
              )
            }
          },
        )
      }
    }
  }
  if (showAudio) {
    val sheetState = rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
    val overlap = audioOverlap(audioOffsetMs, reference.durationMs, practice.durationMs)
    ModalBottomSheet(
      onDismissRequest = { showAudio = false },
      sheetState = sheetState,
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      containerColor = HepaiColors.Panel,
      tonalElevation = 0.dp,
      scrimColor = HepaiColors.Scrim,
      dragHandle = { HepaiSheetHandle() },
    ) {
      Column(Modifier.fillMaxWidth()) {
        HepaiSheetHeader(
          title = stringResource(R.string.align_audio_title),
          onClose = { showAudio = false },
        )
        Column(
          Modifier.weight(1f, fill = false).fillMaxWidth()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 6.dp),
        ) {
          AudioAxis(
            loading = audioLoading,
            available = audioAvailable,
            offsetMs = audioOffsetMs,
            referenceWaveform = referenceWaveform,
            practiceWaveform = practiceWaveform,
            referenceDurationMs = reference.durationMs,
            practiceDurationMs = practice.durationMs,
            timeline = audioSheetAxis,
            timelineZoom = 1f,
            scrollState = rememberScrollState(),
            onOffsetChange = onAudioOffsetChange,
            onEditStart = onAudioEditStart,
            onEditEnd = onAudioEditEnd,
          )
          if (audioAvailable && overlap != null) {
            Text(
              text =
                stringResource(
                  R.string.align_audio_overlap_length,
                  String.format(Locale.US, "%.2f", overlap.durationMs / 1000.0),
                ),
              color = HepaiColors.Muted,
              fontSize = 14.sp,
              lineHeight = 22.sp,
            )
            Text(
              text = stringResource(R.string.align_audio_apply_hint),
              color = HepaiColors.Muted,
              fontSize = 14.sp,
              lineHeight = 22.sp,
            )
          }
          Spacer(Modifier.height(18.dp))
        }
        if (audioAvailable && overlap != null) {
          HepaiSheetActions {
            HepaiTextButton(
              text = stringResource(R.string.align_audio_reset),
              onClick = onAudioReset,
              leadingIcon = {
                Icon(
                  painter = painterResource(R.drawable.ic_reset),
                  contentDescription = null,
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(16.dp),
                )
              },
              contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
            )
            Spacer(Modifier.weight(1f))
            HepaiPillAction(
              text = stringResource(R.string.align_audio_apply_overlap),
              onClick = {
                onRangeChange(MediaRole.Reference, overlap.referenceStartMs, overlap.referenceEndMs)
                onRangeChange(MediaRole.Practice, overlap.practiceStartMs, overlap.practiceEndMs)
                showAudio = false
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ResultStatusBar(
  hasLastResult: Boolean,
  resultInvalidated: Boolean,
  onViewLastResult: () -> Unit,
) {
  val valid = hasLastResult && !resultInvalidated
  val description =
    if (valid) stringResource(R.string.align_view_last_result)
    else stringResource(R.string.align_dock_result_stale)
  val modifier =
    Modifier.fillMaxWidth()
      .heightIn(min = 48.dp)
      .clip(RoundedCornerShape(12.dp))
      .then(
        if (valid) {
          Modifier.clickable(onClick = onViewLastResult).semantics {
            role = Role.Button
            contentDescription = description
          }
        } else {
          Modifier.semantics { contentDescription = description }
        }
      )
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(12.dp),
    color = HepaiColors.Slot,
    border = BorderStroke(1.dp, if (valid) HepaiColors.Line else HepaiColors.Practice.copy(alpha = 0.35f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        painter = painterResource(if (valid) R.drawable.ic_check else R.drawable.ic_warning),
        contentDescription = null,
        tint = if (valid) HepaiColors.Accent else HepaiColors.Practice,
        modifier = Modifier.size(16.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(
        text =
          stringResource(
            if (valid) R.string.align_dock_result_ready else R.string.align_dock_result_stale
          ),
        color = if (valid) MaterialTheme.colorScheme.onBackground else HepaiColors.Practice,
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.weight(1f),
      )
      if (valid) {
        Spacer(Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.align_dock_result_view),
          color = HepaiColors.Accent,
          fontSize = 13.sp,
          fontWeight = FontWeight.Medium,
        )
      }
    }
  }
}

@Composable
private fun DockTool(
  icon: Int,
  text: String,
  enabled: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(10.dp))
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else HepaiColors.Muted
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(17.dp), tint = color)
    Spacer(Modifier.width(5.dp))
    Text(text, fontSize = 13.sp, color = color)
  }
}

@Composable
private fun SharedPlayButton(
  isPlaying: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val description =
    stringResource(
      if (isPlaying) R.string.align_pause_preview else R.string.align_play_preview
    )
  Box(
    modifier =
      Modifier.size(48.dp)
        .clip(CircleShape)
        .clickable(enabled = enabled, onClick = onClick)
        .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
      contentDescription = null,
      tint = if (enabled) MaterialTheme.colorScheme.onBackground else HepaiColors.Faint,
      modifier = Modifier.size(20.dp),
    )
  }
}

@Composable
private fun PreviewSeekBar(
  timeline: CommonTimeline,
  playheadMs: State<Long>,
  enabled: Boolean,
  onSeek: (Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  val duration = timeline.playDurationMs
  val elapsed = (playheadMs.value - timeline.playStartMs).coerceIn(0L, duration)
  val seekDescription = stringResource(R.string.align_playback_seek)
  Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Text(if (elapsed == 0L) "00:00" else formatDuration(elapsed.coerceAtLeast(1L)), fontSize = 11.sp, color = colors.onBackground)
    LumoSlider(
      value = if (duration > 0) elapsed.toFloat() / duration else 0f,
      onValueChange = { onSeek(timeline.playStartMs + (it * duration).toLong()) },
      enabled = enabled,
      modifier = Modifier.weight(1f).padding(horizontal = 8.dp).semantics {
        contentDescription = seekDescription
      },
    )
    Text(formatDuration(duration), fontSize = 11.sp, color = HepaiColors.Muted)
  }
}

private const val DEFAULT_TIMELINE_ZOOM = 1f

private fun createPlayer(
  context: Context,
  audible: Boolean,
): ExoPlayer =
  ExoPlayer.Builder(context).build().apply {
    setAudioAttributes(
      AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build(),
      audible,
    )
    volume = if (audible) 1f else 0f
  }
