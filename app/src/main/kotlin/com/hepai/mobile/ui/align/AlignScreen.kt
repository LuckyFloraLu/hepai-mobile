package com.hepai.mobile.ui.align

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.hepai.mobile.R
import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.formatPreciseTime
import com.hepai.mobile.ui.components.HepaiPrimaryButton
import com.hepai.mobile.ui.lumo.HepaiLumoTheme
import com.hepai.mobile.ui.lumo.components.Button as LumoButton
import com.hepai.mobile.ui.lumo.components.ButtonVariant as LumoButtonVariant
import com.hepai.mobile.ui.lumo.components.IconButton as LumoIconButton
import com.hepai.mobile.ui.lumo.components.IconButtonVariant as LumoIconButtonVariant
import com.hepai.mobile.ui.theme.HepaiColors
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive

/**
 * 对齐面板：共同时间线上的独立视频区间 + 音频辅助轴 + 模型对齐入口。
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
  onRangeChange: (MediaRole, Long, Long) -> Unit,
  onAudioOffsetChange: (Double) -> Unit,
  onResetAudioOffset: () -> Unit,
  onResetRanges: () -> Unit,
  onBack: () -> Unit,
  onChangeMedia: () -> Unit,
  onStartModelAlignment:
    (Int, String, AlignmentTimingMode, AlignmentTimingPolicy) -> Unit,
  onCancelModelAlignment: () -> Unit,
  onDismissModelAlignment: () -> Unit,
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
  var dockCollapsed by rememberSaveable { mutableStateOf(false) }
  var showAlignmentParams by rememberSaveable { mutableStateOf(false) }
  var alignFps by rememberSaveable { mutableStateOf(DEFAULT_ALIGN_FPS) }
  var alignMirror by rememberSaveable { mutableStateOf(DEFAULT_ALIGN_MIRROR) }
  var alignTimingMode by rememberSaveable { mutableStateOf(AlignmentTimingMode.Smooth) }
  var alignMinRate by rememberSaveable { mutableStateOf(AlignmentTimingPolicy.DEFAULT_MIN_RATE.toFloat()) }
  var alignMaxRate by rememberSaveable { mutableStateOf(AlignmentTimingPolicy.DEFAULT_MAX_RATE.toFloat()) }
  var alignMaxRateChange by rememberSaveable {
    mutableStateOf(AlignmentTimingPolicy.DEFAULT_MAX_RATE_CHANGE.toFloat())
  }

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
  val resetAll: () -> Unit = {
    if (isPlaying.value) pauseBoth()
    onResetRanges()
    playheadMs.value = 0L
    referencePlayer.seekTo(0L)
    practicePlayer.seekTo(0L)
  }
  val resetAudio: () -> Unit = {
    if (isPlaying.value) pauseBoth()
    onResetAudioOffset()
  }
  val timingPolicy =
    AlignmentTimingPolicy(
      minRate = (alignMinRate * 100f).roundToInt() / 100.0,
      maxRate = (alignMaxRate * 100f).roundToInt() / 100.0,
      maxRateChange = (alignMaxRateChange * 100f).roundToInt() / 100.0,
    )
  val startAlignment: () -> Unit = {
    if (isPlaying.value) pauseBoth()
    showAlignmentParams = false
    onStartModelAlignment(alignFps, alignMirror, alignTimingMode, timingPolicy)
  }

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

  val mirrorLabel =
    stringResource(
      when (alignMirror) {
        "yes" -> R.string.align_params_mirror_yes
        "no" -> R.string.align_params_mirror_no
        else -> R.string.align_params_mirror_auto
      }
    )
  val timingModeLabel =
    stringResource(
      if (alignTimingMode == AlignmentTimingMode.Smooth) R.string.align_timing_smooth
      else R.string.align_timing_precise
    )
  val alignmentCaption =
    stringResource(R.string.align_start_caption, timingModeLabel, alignFps, mirrorLabel)
  val alignmentRunning = modelAlignmentState is ModelAlignmentState.Running

  Column(modifier = modifier.fillMaxSize().background(Color.Black)) {
    AlignTopBar(onBack = onBack, onChangeMedia = onChangeMedia)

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
      modifier = Modifier.weight(1f).fillMaxWidth(),
    )

    AlignDock(
      ranges = ranges,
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
      collapsed = dockCollapsed,
      onToggleCollapsed = { dockCollapsed = !dockCollapsed },
      onReset = resetAll,
      alignmentCaption = alignmentCaption,
      alignmentRunning = alignmentRunning,
      onOpenAlignmentParams = { showAlignmentParams = true },
      onStartAlignment = startAlignment,
    )
  }

  LaunchedEffect(modelAlignmentState) {
    if (modelAlignmentState !is ModelAlignmentState.Idle) {
      showAlignmentParams = false
    }
  }

  if (showAlignmentParams && modelAlignmentState is ModelAlignmentState.Idle) {
    AlignmentParameterSheet(
      fps = alignFps,
      mirror = alignMirror,
      timingMode = alignTimingMode,
      timingPolicy = timingPolicy,
      ranges = ranges,
      onFpsChange = { alignFps = it },
      onMirrorChange = { alignMirror = it },
      onTimingModeChange = { alignTimingMode = it },
      onTimingPolicyChange = { policy ->
        alignMinRate = policy.minRate.toFloat()
        alignMaxRate = policy.maxRate.toFloat()
        alignMaxRateChange = policy.maxRateChange.toFloat()
      },
      onDismiss = { showAlignmentParams = false },
      onStart = startAlignment,
    )
  }

  ModelAlignmentSheet(
    state = modelAlignmentState,
    onCancel = onCancelModelAlignment,
    onDismiss = onDismissModelAlignment,
  )
}

private const val DEFAULT_ALIGN_FPS = 10
private const val DEFAULT_TIMELINE_ZOOM = 2f
private const val DEFAULT_ALIGN_MIRROR = "auto"

@Composable
private fun AlignTopBar(
  onBack: () -> Unit,
  onChangeMedia: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .background(colors.background)
        .statusBarsPadding()
        .height(64.dp)
        .padding(horizontal = 4.dp),
  ) {
    Column(
      modifier = Modifier.align(Alignment.Center).padding(horizontal = 84.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = stringResource(R.string.align_title),
        color = colors.onBackground,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = stringResource(R.string.align_subtitle),
        color = HepaiColors.Muted,
        fontSize = 10.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    LumoIconButton(
      variant = LumoIconButtonVariant.Ghost,
      shape = CircleShape,
      onClick = onBack,
      modifier = Modifier.align(Alignment.CenterStart),
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_chevron_left),
        contentDescription = stringResource(R.string.back),
        tint = HepaiLumoTheme.colors.onBackground,
        modifier = Modifier.size(24.dp),
      )
    }
    LumoButton(
      text = stringResource(R.string.align_change_media),
      variant = LumoButtonVariant.PrimaryGhost,
      onClick = onChangeMedia,
      modifier = Modifier.align(Alignment.CenterEnd),
    )
  }
}

@Composable
private fun AlignDock(
  ranges: AlignRanges,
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
  onAudioOffsetChange: (Double) -> Unit,
  onAudioEditStart: () -> Unit,
  onAudioEditEnd: () -> Unit,
  onAudioReset: () -> Unit,
  onRangeChange: (MediaRole, Long, Long) -> Unit,
  collapsed: Boolean,
  onToggleCollapsed: () -> Unit,
  onReset: () -> Unit,
  alignmentCaption: String,
  alignmentRunning: Boolean,
  onOpenAlignmentParams: () -> Unit,
  onStartAlignment: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val timelineScroll = rememberScrollState()
  var timelineZoom by rememberSaveable { mutableStateOf(DEFAULT_TIMELINE_ZOOM) }

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    color = colors.surface,
    border = BorderStroke(1.dp, HepaiColors.Line),
  ) {
    Column(modifier = Modifier.navigationBarsPadding()) {
      DockHandle()
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        SharedPlayButton(
          isPlaying = isPlaying,
          enabled = playbackEnabled,
          onClick = onTogglePlay,
        )
        Spacer(Modifier.width(8.dp))
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = stringResource(R.string.align_dock_title),
            color = HepaiColors.Muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
          )
          Spacer(Modifier.width(8.dp))
          CommonPreviewTime(
            playheadMs = playheadMs,
            playStartMs = timeline.playStartMs,
            playEndMs = timeline.playEndMs,
          )
        }
        DockTextAction(
          text = stringResource(R.string.align_reset),
          onClick = onReset,
        )
        DockTextAction(
          text = stringResource(if (collapsed) R.string.align_expand else R.string.align_collapse),
          onClick = onToggleCollapsed,
          trailingIcon = {
            Icon(
              painter = painterResource(R.drawable.ic_chevron_down),
              contentDescription = null,
              tint = colors.onSurfaceVariant,
              modifier = Modifier.size(16.dp).rotate(if (collapsed) 180f else 0f),
            )
          },
        )
      }

      if (!collapsed) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(max = 360.dp)
              .verticalScroll(rememberScrollState())
              .padding(horizontal = 24.dp)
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
            Spacer(Modifier.height(4.dp))
            AudioAxis(
              loading = audioLoading,
              available = audioAvailable,
              offsetMs = audioOffsetMs,
              referenceWaveform = referenceWaveform,
              practiceWaveform = practiceWaveform,
              referenceDurationMs = reference.durationMs,
              practiceDurationMs = practice.durationMs,
              timeline = timeline,
              playheadMs = playheadMs,
              timelineZoom = timelineZoom,
              scrollState = timelineScroll,
              onOffsetChange = onAudioOffsetChange,
              onEditStart = onAudioEditStart,
              onEditEnd = onAudioEditEnd,
              onReset = onAudioReset,
            )
            }
          }
        }
      }

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(top = 2.dp, bottom = 10.dp),
      ) {
        if (!collapsed) {
          Text(
            text = alignmentCaption,
            color = HepaiColors.Muted,
            fontSize = 10.sp,
            letterSpacing = 0.2.sp,
          )
          Spacer(Modifier.height(4.dp))
        }
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          LumoButton(
            text = stringResource(R.string.align_params),
            variant = LumoButtonVariant.PrimaryOutlined,
            onClick = onOpenAlignmentParams,
          )
          Spacer(Modifier.width(6.dp))
          HepaiPrimaryButton(
            text =
              stringResource(
                if (alignmentRunning) R.string.align_running_title else R.string.align_start
              ),
            onClick = onStartAlignment,
            enabled = !alignmentRunning,
            modifier = Modifier.weight(1f),
          )
        }
      }
    }
  }
}

@Composable
private fun SharedPlayButton(
  isPlaying: Boolean,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  Box(
    modifier =
      Modifier.size(30.dp)
        .clip(CircleShape)
        .background(HepaiColors.Accent.copy(alpha = if (enabled) 0.14f else 0.05f))
        .clickable(enabled = enabled, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
      contentDescription =
        stringResource(
          if (isPlaying) R.string.align_pause_preview else R.string.align_play_preview
        ),
      tint = if (enabled) HepaiColors.Accent else HepaiColors.Faint,
      modifier =
        Modifier.size(14.dp).padding(start = if (isPlaying) 0.dp else 1.5.dp),
    )
  }
}

@Composable
private fun CommonPreviewTime(
  playheadMs: State<Long>,
  playStartMs: Long,
  playEndMs: Long,
) {
  val duration = (playEndMs - playStartMs).coerceAtLeast(0L)
  val position = (playheadMs.value - playStartMs).coerceIn(0L, duration)
  Text(
    text =
      stringResource(
        R.string.align_common_preview,
        formatPreciseTime(position),
        formatPreciseTime(duration),
      ),
    color = HepaiColors.Muted,
    fontSize = 10.5.sp,
    fontFamily = FontFamily.Monospace,
    maxLines = 1,
    overflow = TextOverflow.Ellipsis,
  )
}

@Composable
private fun DockHandle() {
  Box(
    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 6.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.size(width = 38.dp, height = 4.dp).background(Color(0xFF3A414C), CircleShape)
    )
  }
}

@Composable
private fun DockTextAction(
  text: String,
  onClick: () -> Unit,
  trailingIcon: (@Composable () -> Unit)? = null,
) {
  Row(
    modifier =
      Modifier.clip(RoundedCornerShape(10.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = text,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize = 12.sp,
    )
    if (trailingIcon != null) {
      Spacer(Modifier.width(4.dp))
      trailingIcon()
    }
  }
}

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
