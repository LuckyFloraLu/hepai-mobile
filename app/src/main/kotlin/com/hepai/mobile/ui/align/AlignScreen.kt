package com.hepai.mobile.ui.align

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.hepai.mobile.R
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.formatPreciseTime
import com.hepai.mobile.media.formatSeconds
import com.hepai.mobile.ui.components.accentColor
import com.hepai.mobile.ui.components.fullLabelRes
import com.hepai.mobile.ui.components.shortLabelRes
import com.hepai.mobile.ui.theme.HepaiColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * 对齐面板的第一版：两路独立播放、区间选择。
 * 动作对齐任务本身还没有接入，底部抽屉先完成选区编辑与摘要。
 */
@Composable
fun AlignScreen(
  reference: VideoAsset,
  practice: VideoAsset,
  ranges: AlignRanges,
  referenceFrames: List<Bitmap>,
  practiceFrames: List<Bitmap>,
  onRangeChange: (MediaRole, Long, Long) -> Unit,
  onResetRanges: () -> Unit,
  onBack: () -> Unit,
  onChangeMedia: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val practicePlayer = remember(practice.uri) { createPlayer(context, audible = true) }
  val referencePlayer = remember(reference.uri) { createPlayer(context, audible = false) }

  var practiceIsPlaying by remember { mutableStateOf(false) }
  var referenceIsPlaying by remember { mutableStateOf(false) }
  var practiceReady by remember { mutableStateOf(false) }
  var referenceReady by remember { mutableStateOf(false) }
  var playbackError by remember { mutableStateOf(false) }
  var dockCollapsed by rememberSaveable { mutableStateOf(false) }

  // 用 State 对象传递播放头，避免拖动/播放时重组成整页。
  val practicePosition: MutableState<Long> = remember { mutableStateOf(0L) }
  val referencePosition: MutableState<Long> = remember { mutableStateOf(0L) }

  LaunchedEffect(practicePlayer) {
    practicePlayer.setMediaItem(MediaItem.fromUri(practice.uri))
    practicePlayer.repeatMode = Player.REPEAT_MODE_ONE
    practicePlayer.prepare()
  }
  LaunchedEffect(referencePlayer) {
    referencePlayer.setMediaItem(MediaItem.fromUri(reference.uri))
    referencePlayer.repeatMode = Player.REPEAT_MODE_ONE
    referencePlayer.prepare()
  }

  DisposableEffect(lifecycleOwner, practicePlayer, referencePlayer) {
    val practiceListener =
      object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
          practiceIsPlaying = isPlaying
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_READY) practiceReady = true
        }

        override fun onPlayerError(error: PlaybackException) {
          playbackError = true
          practicePlayer.pause()
          referencePlayer.pause()
        }
      }
    val referenceListener =
      object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
          referenceIsPlaying = isPlaying
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_READY) referenceReady = true
        }

        override fun onPlayerError(error: PlaybackException) {
          playbackError = true
          practicePlayer.pause()
          referencePlayer.pause()
        }
      }
    val lifecycleObserver =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP) {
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

  LaunchedEffect(practicePlayer) {
    while (isActive) {
      practicePosition.value = practicePlayer.currentPosition
      delay(40L)
    }
  }
  LaunchedEffect(referencePlayer) {
    while (isActive) {
      referencePosition.value = referencePlayer.currentPosition
      delay(40L)
    }
  }

  val practiceLabel = stringResource(MediaRole.Practice.fullLabelRes)
  val referenceLabel = stringResource(MediaRole.Reference.fullLabelRes)

  val togglePractice = {
    if (!playbackError) {
      if (practicePlayer.isPlaying) practicePlayer.pause() else practicePlayer.play()
    }
  }
  val toggleReference = {
    if (!playbackError) {
      if (referencePlayer.isPlaying) referencePlayer.pause() else referencePlayer.play()
    }
  }
  val seekPractice = { timeMs: Long ->
    practicePosition.value = timeMs.coerceAtLeast(0L)
    practicePlayer.seekTo(timeMs.coerceAtLeast(0L))
  }
  val seekReference = { timeMs: Long ->
    referencePosition.value = timeMs.coerceAtLeast(0L)
    referencePlayer.seekTo(timeMs.coerceAtLeast(0L))
  }

  Column(
    modifier = modifier.fillMaxSize().background(Color.Black),
  ) {
    AlignTopBar(onBack = onBack, onChangeMedia = onChangeMedia)

    Box(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .background(Color.Black)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClickLabel =
              stringResource(
                if (practiceIsPlaying) R.string.align_pause_role else R.string.align_play_role,
                practiceLabel,
              ),
          ) {
            togglePractice()
          },
    ) {
      VideoPlayer(player = practicePlayer, modifier = Modifier.fillMaxSize())

      VideoTag(
        text = stringResource(R.string.label_practice),
        color = HepaiColors.Practice,
        modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
      )

      Box(
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(top = 12.dp, end = 12.dp)
            .width(84.dp)
            .aspectRatio(84f / 149f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(16.dp))
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClickLabel =
                stringResource(
                  if (referenceIsPlaying) R.string.align_pause_role else R.string.align_play_role,
                  referenceLabel,
                ),
            ) {
              toggleReference()
            },
      ) {
        VideoPlayer(player = referencePlayer, modifier = Modifier.fillMaxSize())
        VideoTag(
          text = stringResource(R.string.label_reference),
          color = HepaiColors.Cyan,
          modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        )
        when {
          playbackError -> Unit
          !referenceReady ->
            CircularProgressIndicator(
              modifier = Modifier.align(Alignment.Center).size(16.dp),
              color = HepaiColors.Cyan,
              strokeWidth = 1.5.dp,
            )
          !referenceIsPlaying ->
            PiPPlayBadge(modifier = Modifier.align(Alignment.Center))
        }
      }

      when {
        playbackError ->
          PlaybackErrorBadge(modifier = Modifier.align(Alignment.Center).padding(24.dp))
        !practiceReady ->
          CircularProgressIndicator(
            modifier = Modifier.align(Alignment.Center).size(30.dp),
            color = HepaiColors.Accent,
            strokeWidth = 2.5.dp,
          )
        !practiceIsPlaying -> CenterPlayBadge(modifier = Modifier.align(Alignment.Center))
      }
    }

    AlignDock(
      ranges = ranges,
      practice = practice,
      reference = reference,
      practiceFrames = practiceFrames,
      referenceFrames = referenceFrames,
      practicePosition = practicePosition,
      referencePosition = referencePosition,
      practiceIsPlaying = practiceIsPlaying,
      referenceIsPlaying = referenceIsPlaying,
      collapsed = dockCollapsed,
      onToggleCollapsed = { dockCollapsed = !dockCollapsed },
      onTogglePractice = { togglePractice() },
      onToggleReference = { toggleReference() },
      onSeekPractice = seekPractice,
      onSeekReference = seekReference,
      onRangeChange = onRangeChange,
      onResetRanges = onResetRanges,
    )
  }
}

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
    IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
      Icon(
        painter = painterResource(R.drawable.ic_chevron_left),
        contentDescription = stringResource(R.string.back),
        tint = colors.onBackground,
        modifier = Modifier.size(24.dp),
      )
    }
    TextButton(onClick = onChangeMedia, modifier = Modifier.align(Alignment.CenterEnd)) {
      Text(
        text = stringResource(R.string.align_change_media),
        color = HepaiColors.Accent,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}

@Composable
private fun AlignDock(
  ranges: AlignRanges,
  practice: VideoAsset,
  reference: VideoAsset,
  practiceFrames: List<Bitmap>,
  referenceFrames: List<Bitmap>,
  practicePosition: State<Long>,
  referencePosition: State<Long>,
  practiceIsPlaying: Boolean,
  referenceIsPlaying: Boolean,
  collapsed: Boolean,
  onToggleCollapsed: () -> Unit,
  onTogglePractice: () -> Unit,
  onToggleReference: () -> Unit,
  onSeekPractice: (Long) -> Unit,
  onSeekReference: (Long) -> Unit,
  onRangeChange: (MediaRole, Long, Long) -> Unit,
  onResetRanges: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    color = colors.surface,
    border = BorderStroke(1.dp, HepaiColors.Line),
  ) {
    Column(modifier = Modifier.navigationBarsPadding()) {
      DockHandle()
      Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.align_dock_title),
          color = HepaiColors.Muted,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.weight(1f))
        DockTextAction(
          text = stringResource(R.string.align_reset),
          onClick = onResetRanges,
        )
        DockTextAction(
          text =
            stringResource(
              if (collapsed) R.string.align_expand else R.string.align_collapse
            ),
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
              .padding(top = 4.dp, bottom = 14.dp),
        ) {
          RangeEditor(
            role = MediaRole.Reference,
            title = stringResource(R.string.align_range_reference),
            range = ranges.reference,
            durationMs = reference.durationMs,
            frames = referenceFrames,
            playhead = referencePosition,
            isPlaying = referenceIsPlaying,
            onTogglePlay = onToggleReference,
            onRangeChange = { startMs, endMs ->
              onRangeChange(MediaRole.Reference, startMs, endMs)
            },
            onSeek = onSeekReference,
          )
          Spacer(Modifier.height(14.dp))
          RangeEditor(
            role = MediaRole.Practice,
            title = stringResource(R.string.align_range_practice),
            range = ranges.practice,
            durationMs = practice.durationMs,
            frames = practiceFrames,
            playhead = practicePosition,
            isPlaying = practiceIsPlaying,
            onTogglePlay = onTogglePractice,
            onRangeChange = { startMs, endMs ->
              onRangeChange(MediaRole.Practice, startMs, endMs)
            },
            onSeek = onSeekPractice,
          )
          Spacer(Modifier.height(14.dp))
          RangeSummary(ranges = ranges)
        }
      }
    }
  }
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

@Composable
private fun RangeEditor(
  role: MediaRole,
  title: String,
  range: ClipRange,
  durationMs: Long,
  frames: List<Bitmap>,
  playhead: State<Long>,
  isPlaying: Boolean,
  onTogglePlay: () -> Unit,
  onRangeChange: (Long, Long) -> Unit,
  onSeek: (Long) -> Unit,
) {
  val accent = role.accentColor
  val roleLabel = stringResource(role.fullLabelRes)
  val timeText =
    stringResource(
      R.string.align_time_range,
      formatPreciseTime(range.startMs),
      formatPreciseTime(range.endMs),
    )

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = title,
        color = accent,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.weight(1f))
      Text(
        text = timeText,
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 11.5.sp,
        fontFamily = FontFamily.Monospace,
      )
      Spacer(Modifier.width(8.dp))
      Box(
        modifier =
          Modifier.size(30.dp)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.12f))
            .clickable(onClick = onTogglePlay),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
          contentDescription =
            stringResource(
              if (isPlaying) R.string.align_pause_role else R.string.align_play_role,
              roleLabel,
            ),
          tint = accent,
          modifier =
            Modifier.size(14.dp).padding(start = if (isPlaying) 0.dp else 1.5.dp),
        )
      }
    }
    Spacer(Modifier.height(8.dp))
    RangeTrack(
      role = role,
      range = range,
      durationMs = durationMs,
      frames = frames,
      playhead = playhead,
      onRangeChange = onRangeChange,
      onSeek = onSeek,
    )
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
      MiniActionButton(
        text = stringResource(R.string.align_take_start),
        onClick = { onRangeChange(playhead.value, range.endMs) },
      )
      Spacer(Modifier.width(6.dp))
      MiniActionButton(
        text = stringResource(R.string.align_take_end),
        onClick = { onRangeChange(range.startMs, playhead.value) },
      )
      Spacer(Modifier.weight(1f))
      Text(
        text = stringResource(R.string.align_range_length, formatSeconds(range.durationMs) + "s"),
        color = HepaiColors.Muted,
        fontSize = 11.sp,
      )
    }
  }
}

@Composable
private fun RangeTrack(
  role: MediaRole,
  range: ClipRange,
  durationMs: Long,
  frames: List<Bitmap>,
  playhead: State<Long>,
  onRangeChange: (Long, Long) -> Unit,
  onSeek: (Long) -> Unit,
) {
  val accent = role.accentColor
  val roleLabel = stringResource(role.fullLabelRes)
  val safeDuration = durationMs.coerceAtLeast(1L)
  val startFraction = (range.startMs.toFloat() / safeDuration).coerceIn(0f, 1f)
  val endFraction = (range.endMs.toFloat() / safeDuration).coerceIn(0f, 1f)
  val latestRange by rememberUpdatedState(range)
  val latestOnRangeChange by rememberUpdatedState(onRangeChange)
  val latestOnSeek by rememberUpdatedState(onSeek)
  val density = LocalDensity.current
  val shape = RoundedCornerShape(10.dp)

  BoxWithConstraints(
    modifier = Modifier.fillMaxWidth().height(64.dp),
  ) {
    val width = maxWidth
    val widthPx = with(density) { width.toPx() }

    Box(
      modifier =
        Modifier.fillMaxSize()
          .clip(shape)
          .background(HepaiColors.SlotThumb)
          .border(1.dp, HepaiColors.Line, shape),
    ) {
      if (frames.isNotEmpty()) {
        Row(Modifier.fillMaxSize()) {
          frames.forEach { frame ->
            Image(
              bitmap = remember(frame) { frame.asImageBitmap() },
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.weight(1f).fillMaxHeight(),
            )
          }
        }
      } else {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .background(
                Brush.horizontalGradient(
                  listOf(Color(0xFF161A20), Color(0xFF20252D), Color(0xFF161A20))
                )
              )
        )
      }

      if (startFraction > 0f) {
        Box(
          modifier =
            Modifier.align(Alignment.TopStart)
              .width(width * startFraction)
              .fillMaxHeight()
              .background(Color.Black.copy(alpha = 0.62f))
        )
      }
      if (endFraction < 1f) {
        Box(
          modifier =
            Modifier.align(Alignment.TopEnd)
              .width(width * (1f - endFraction))
              .fillMaxHeight()
              .background(Color.Black.copy(alpha = 0.62f))
        )
      }

      Box(
        modifier =
          Modifier.offset(x = width * startFraction)
            .width(width * (endFraction - startFraction))
            .fillMaxHeight()
            .border(1.5.dp, accent.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
      )
    }

    Box(
      modifier =
        Modifier.matchParentSize().pointerInput(widthPx, safeDuration) {
          detectTapGestures { offset ->
            if (widthPx > 0f) {
              latestOnSeek((offset.x / widthPx * safeDuration).toLong().coerceIn(0L, safeDuration))
            }
          }
        }
    )

    PlayheadOverlay(
      playhead = playhead,
      durationMs = safeDuration,
      trackWidth = width,
      modifier = Modifier.matchParentSize(),
    )

    val startHandleModifier =
      Modifier.align(Alignment.CenterStart)
        .offset(x = (width * startFraction - 14.dp).coerceIn(0.dp, (width - 28.dp).coerceAtLeast(0.dp)))
        .size(width = 28.dp, height = 64.dp)
        .pointerInput(widthPx, safeDuration) {
          var baseRange: ClipRange? = null
          var accumulatedPx = 0f
          detectHorizontalDragGestures(
            onDragStart = {
              baseRange = latestRange
              accumulatedPx = 0f
            },
            onHorizontalDrag = { change, dragAmount ->
              change.consume()
              accumulatedPx += dragAmount
              baseRange?.let { base ->
                val deltaMs = (accumulatedPx / widthPx * safeDuration).toLong()
                latestOnRangeChange(base.startMs + deltaMs, base.endMs)
              }
            },
          )
        }
    RangeHandle(
      modifier = startHandleModifier,
      description = stringResource(R.string.align_handle_start, roleLabel),
      color = Color.White,
    )

    val endHandleModifier =
      Modifier.align(Alignment.CenterStart)
        .offset(x = (width * endFraction - 14.dp).coerceIn(0.dp, (width - 28.dp).coerceAtLeast(0.dp)))
        .size(width = 28.dp, height = 64.dp)
        .pointerInput(widthPx, safeDuration) {
          var baseRange: ClipRange? = null
          var accumulatedPx = 0f
          detectHorizontalDragGestures(
            onDragStart = {
              baseRange = latestRange
              accumulatedPx = 0f
            },
            onHorizontalDrag = { change, dragAmount ->
              change.consume()
              accumulatedPx += dragAmount
              baseRange?.let { base ->
                val deltaMs = (accumulatedPx / widthPx * safeDuration).toLong()
                latestOnRangeChange(base.startMs, base.endMs + deltaMs)
              }
            },
          )
        }
    RangeHandle(
      modifier = endHandleModifier,
      description = stringResource(R.string.align_handle_end, roleLabel),
      color = Color.White,
    )
  }
}

@Composable
private fun PlayheadOverlay(
  playhead: State<Long>,
  durationMs: Long,
  trackWidth: Dp,
  modifier: Modifier = Modifier,
) {
  val positionMs = playhead.value
  val fraction = (positionMs.toFloat() / durationMs.coerceAtLeast(1L)).coerceIn(0f, 1f)
  Box(modifier = modifier) {
    Box(
      modifier =
        Modifier.offset(x = trackWidth * fraction - 1.dp)
          .width(2.dp)
          .fillMaxHeight()
          .background(Color.White.copy(alpha = 0.9f))
    )
  }
}

@Composable
private fun RangeHandle(
  modifier: Modifier,
  description: String,
  color: Color,
) {
  Box(
    modifier = modifier.semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.width(4.dp)
          .height(30.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(color)
    )
  }
}

@Composable
private fun RangeSummary(ranges: AlignRanges) {
  Row(modifier = Modifier.fillMaxWidth()) {
    RangeSummaryPill(role = MediaRole.Reference, range = ranges.reference)
    Spacer(Modifier.width(8.dp))
    RangeSummaryPill(role = MediaRole.Practice, range = ranges.practice)
  }
}

@Composable
private fun RangeSummaryPill(
  role: MediaRole,
  range: ClipRange,
) {
  val time =
    stringResource(
      R.string.align_time_range,
      formatPreciseTime(range.startMs),
      formatPreciseTime(range.endMs),
    )
  val label = stringResource(role.shortLabelRes)
  Surface(
    shape = CircleShape,
    color = HepaiColors.SlotThumb,
    border = BorderStroke(1.dp, HepaiColors.Line),
  ) {
    Text(
      text = stringResource(R.string.align_summary_pill, label, time),
      color = HepaiColors.Muted,
      fontSize = 11.sp,
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun MiniActionButton(
  text: String,
  onClick: () -> Unit,
) {
  Box(
    modifier =
      Modifier.clip(RoundedCornerShape(9.dp))
        .background(HepaiColors.SlotThumb)
        .border(1.dp, HepaiColors.Line, RoundedCornerShape(9.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 10.dp, vertical = 6.dp),
  ) {
    Text(
      text = text,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize = 11.5.sp,
    )
  }
}

@Composable
private fun VideoTag(
  text: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = Color.Black.copy(alpha = 0.66f),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
  ) {
    Text(
      text = text,
      color = color,
      fontSize = 10.sp,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun CenterPlayBadge(modifier: Modifier = Modifier) {
  Box(
    modifier =
      modifier
        .size(64.dp)
        .clip(CircleShape)
        .background(Color.Black.copy(alpha = 0.55f))
        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_play),
      contentDescription = null,
      tint = Color.White,
      modifier = Modifier.size(28.dp).padding(start = 3.dp),
    )
  }
}

@Composable
private fun PiPPlayBadge(modifier: Modifier = Modifier) {
  Box(
    modifier =
      modifier
        .size(30.dp)
        .clip(CircleShape)
        .background(Color.Black.copy(alpha = 0.5f))
        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_play),
      contentDescription = null,
      tint = Color.White,
      modifier = Modifier.size(14.dp).padding(start = 2.dp),
    )
  }
}

@Composable
private fun PlaybackErrorBadge(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = Color.Black.copy(alpha = 0.72f),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_warning),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(
        text = stringResource(R.string.video_playback_error),
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 12.5.sp,
      )
    }
  }
}

@Composable
private fun VideoPlayer(
  player: Player,
  modifier: Modifier = Modifier,
) {
  AndroidView(
    factory = { context ->
      PlayerView(context).apply {
        useController = false
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        setShutterBackgroundColor(android.graphics.Color.BLACK)
        setKeepContentOnPlayerReset(true)
      }
    },
    update = { view -> view.player = player },
    onRelease = { view -> view.player = null },
    modifier = modifier,
  )
}

private fun createPlayer(
  context: Context,
  audible: Boolean,
): ExoPlayer =
  ExoPlayer.Builder(context).build().apply {
    setAudioAttributes(
      AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
        .build(),
      audible,
    )
    volume = if (audible) 1f else 0f
  }
