package com.hepai.mobile.ui.align

import android.view.LayoutInflater
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.hepai.mobile.R
import com.hepai.mobile.ui.components.HepaiTextButton
import com.hepai.mobile.ui.lumo.components.progressindicators.CircularProgressIndicator as LumoCircularProgressIndicator
import com.hepai.mobile.ui.theme.HepaiColors
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Preview with one large video and one draggable small window on top.
 * Tapping the small window swaps which source is large; the roles (reference / practice) do not
 * change, only the display order does.
 */
@Composable
internal fun AlignPreview(
  practicePlayer: Player,
  referencePlayer: Player,
  practiceAspect: Float,
  referenceAspect: Float,
  practiceReady: Boolean,
  referenceReady: Boolean,
  playbackError: Boolean,
  isPlaying: Boolean,
  onTogglePlay: () -> Unit,
  onChangeMedia: () -> Unit,
  practiceLabel: String? = null,
  referenceLabel: String? = null,
  compare: Boolean = false,
  blankPractice: Boolean = false,
  blankReference: Boolean = false,
  onHoldStart: (() -> Unit)? = null,
  onHoldEnd: (() -> Unit)? = null,
  modifier: Modifier = Modifier,
) {
  val resolvedPracticeLabel = practiceLabel ?: stringResource(R.string.align_preview_practice)
  val resolvedReferenceLabel = referenceLabel ?: stringResource(R.string.align_preview_reference)
  if (compare) {
    CompareVideoStage(
      practicePlayer = practicePlayer,
      referencePlayer = referencePlayer,
      practiceReady = practiceReady,
      referenceReady = referenceReady,
      playbackError = playbackError,
      isPlaying = isPlaying,
      onTogglePlay = onTogglePlay,
      onChangeMedia = onChangeMedia,
      practiceLabel = resolvedPracticeLabel,
      referenceLabel = resolvedReferenceLabel,
      blankPractice = blankPractice,
      blankReference = blankReference,
      onHoldStart = onHoldStart,
      onHoldEnd = onHoldEnd,
      modifier = modifier,
    )
    return
  }
  var smallIsReference by rememberSaveable { mutableStateOf(true) }
  var pipWidthFraction by rememberSaveable { mutableStateOf(0.28f) }
  var pipXFraction by rememberSaveable { mutableStateOf(1f) }
  var pipYFraction by rememberSaveable { mutableStateOf(0f) }
  val previewAction =
    stringResource(
      if (isPlaying) R.string.align_pause_preview else R.string.align_play_preview
    )
  val pipActions = stringResource(R.string.align_pip_actions)
  val swapAction = stringResource(R.string.align_swap_preview)
  val latestHoldStart by rememberUpdatedState(onHoldStart)
  val latestHoldEnd by rememberUpdatedState(onHoldEnd)

  BoxWithConstraints(modifier = modifier.background(HepaiColors.VideoBackground)) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val margin = 10.dp
    val smallAspect = (if (smallIsReference) referenceAspect else practiceAspect).coerceAtLeast(0.01f)
    val maxPipWidth = minOf(maxWidth * .8f, (maxHeight - margin * 2).coerceAtLeast(0.dp) * smallAspect)
    val minPipWidth = minOf(maxWidth * .2f, maxPipWidth)
    val pipWidth = (maxWidth * pipWidthFraction).coerceIn(minPipWidth, maxPipWidth)
    val pipHeight = pipWidth / smallAspect
    val availableWidth = (maxWidth - pipWidth - margin * 2).coerceAtLeast(0.dp)
    val availableHeight = (maxHeight - pipHeight - margin * 2).coerceAtLeast(0.dp)
    val pipX = margin + availableWidth * pipXFraction
    val pipY = margin + availableHeight * pipYFraction
    val latestBounds by rememberUpdatedState(with(density) {
      Rect(pipX.toPx(), pipY.toPx(), (pipX + pipWidth).toPx(), (pipY + pipHeight).toPx())
    })
    val latestTogglePlay by rememberUpdatedState(onTogglePlay)
    val resetLabel = stringResource(R.string.align_pip_reset)
    val enlargeLabel = stringResource(R.string.align_pip_enlarge)
    val shrinkLabel = stringResource(R.string.align_pip_shrink)
    val resetWindow = {
      pipWidthFraction = .28f
      pipXFraction = 1f
      pipYFraction = 0f
    }

    val practiceIsSmall = !smallIsReference
    val pipModifier =
      Modifier.offset(x = pipX, y = pipY)
        .size(width = pipWidth, height = pipHeight)
        .clip(RoundedCornerShape(16.dp))
        .background(HepaiColors.VideoBackground)
        .border(1.dp, HepaiColors.VideoLine, RoundedCornerShape(16.dp))
        .zIndex(1f)
    val mainModifier = Modifier.fillMaxSize().zIndex(0f)

    Box(modifier = if (practiceIsSmall) pipModifier else mainModifier) {
      TextureVideoPlayer(player = practicePlayer, modifier = Modifier.fillMaxSize())
      if (blankPractice) {
        Box(Modifier.fillMaxSize().background(HepaiColors.VideoBackground))
      }
    }
    Box(modifier = if (practiceIsSmall) mainModifier else pipModifier) {
      TextureVideoPlayer(player = referencePlayer, modifier = Modifier.fillMaxSize())
      if (blankReference) Box(Modifier.fillMaxSize().background(HepaiColors.VideoBackground))
    }

    Box(
      modifier =
        Modifier.matchParentSize()
          .zIndex(2f)
          .semantics {
            contentDescription = "$previewAction；$pipActions"
            customActions =
              listOf(
                CustomAccessibilityAction(previewAction) {
                  latestTogglePlay()
                  true
                },
                CustomAccessibilityAction(swapAction) {
                  smallIsReference = !smallIsReference
                  true
                },
                CustomAccessibilityAction(enlargeLabel) {
                  pipWidthFraction = (pipWidth.value / maxWidth.value + .08f).coerceAtMost(.8f)
                  true
                },
                CustomAccessibilityAction(shrinkLabel) {
                  pipWidthFraction = (pipWidth.value / maxWidth.value - .08f).coerceAtLeast(.2f)
                  true
                },
                CustomAccessibilityAction(resetLabel) {
                  resetWindow()
                  true
                },
              )
          }
          .pointerInput(smallAspect) {
            coroutineScope {
              var pendingTap: Job? = null
              var lastTap = Offset.Unspecified
              val tapTimeout = viewConfiguration.doubleTapTimeoutMillis
              awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                val bounds = latestBounds
                val inside = bounds.contains(down.position)
                val corner = inside && down.position.x < bounds.left + 42.dp.toPx() &&
                  down.position.y > bounds.bottom - 42.dp.toPx()
                var width = bounds.width
                var left = bounds.left
                var top = bounds.top
                var last = down.position
                var moved = false
                var pinching = false
                var holding = false
                val holdJob =
                  if (!inside && latestHoldStart != null) {
                    launch {
                      delay(viewConfiguration.longPressTimeoutMillis)
                      holding = true
                      latestHoldStart?.invoke()
                    }
                  } else null
                val marginPx = margin.toPx()
                val maxWidth = minOf(size.width * .8f, (size.height - 2 * marginPx).coerceAtLeast(0f) * smallAspect)
                val minWidth = minOf(size.width * .2f, maxWidth)
                do {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == down.id }
                  val current = change?.position ?: last
                  val twoFingers = event.changes.count { it.pressed } > 1
                  if (inside && twoFingers) pinching = true
                  val wasMoving = moved
                  moved = moved || pinching || (current - down.position).getDistance() > viewConfiguration.touchSlop
                  if (moved) {
                    holdJob?.cancel()
                    if (holding) {
                      holding = false
                      latestHoldEnd?.invoke()
                    }
                  }
                  if (inside && moved) {
                    pendingTap?.cancel()
                    val delta = current - (if (wasMoving) last else down.position)
                    if (twoFingers || corner && !pinching) {
                      val oldWidth = width
                      val resizeDelta = if (abs(delta.x) > abs(delta.y * smallAspect)) -delta.x else delta.y * smallAspect
                      width = (if (twoFingers) width * event.calculateZoom() else width + resizeDelta)
                        .coerceIn(minWidth, maxWidth)
                      left += oldWidth - width
                    } else if (!pinching) {
                      left += delta.x
                      top += delta.y
                    }
                    val travelX = (size.width - width - 2 * marginPx).coerceAtLeast(0f)
                    val travelY = (size.height - width / smallAspect - 2 * marginPx).coerceAtLeast(0f)
                    left = left.coerceIn(marginPx, marginPx + travelX)
                    top = top.coerceIn(marginPx, marginPx + travelY)
                    if (size.width > 0) pipWidthFraction = width / size.width
                    if (travelX > 0f) pipXFraction = (left - marginPx) / travelX
                    if (travelY > 0f) pipYFraction = (top - marginPx) / travelY
                    event.changes.forEach { it.consume() }
                  }
                  last = current
                } while (event.changes.any { it.pressed })
                holdJob?.cancel()
                val wasHolding = holding
                if (holding) {
                  holding = false
                  latestHoldEnd?.invoke()
                }
                if (!moved && inside) {
                  if (pendingTap?.isActive == true && (down.position - lastTap).getDistance() < 32.dp.toPx()) {
                    pendingTap?.cancel()
                    resetWindow()
                  } else {
                    pendingTap?.cancel()
                    lastTap = down.position
                    pendingTap = launch {
                      delay(tapTimeout)
                      smallIsReference = !smallIsReference
                    }
                  }
                } else if (!moved && !wasHolding) {
                  latestTogglePlay()
                }
              }
            }
          }
    )

    // Swap is also available as an accessibility action on the preview.
    if (pipWidth >= 70.dp && pipHeight >= 80.dp) Box(
      modifier =
        Modifier.offset(x = pipX + pipWidth - 48.dp, y = pipY)
          .size(48.dp)
          .clip(CircleShape)
          .clickable { smallIsReference = !smallIsReference }
          .semantics {
            role = Role.Button
            contentDescription = swapAction
          }
          .zIndex(2.5f),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.size(26.dp)
            .clip(CircleShape)
            .background(HepaiColors.VideoScrim)
            .border(1.dp, HepaiColors.VideoLineSubtle, CircleShape)
            .padding(6.dp),
      ) {
        SwapGlyph(Modifier.fillMaxSize())
      }
    }

    VideoRoleLabel(
      text = if (smallIsReference) resolvedPracticeLabel else resolvedReferenceLabel,
      modifier = Modifier.offset(12.dp, 12.dp).zIndex(.6f),
    )
    if (pipWidth >= 76.dp && pipHeight >= 60.dp) {
      Box(
        Modifier.offset(pipX, pipY).size(pipWidth, pipHeight).padding(5.dp).zIndex(2.25f),
        contentAlignment = Alignment.BottomEnd,
      ) {
        VideoRoleLabel(text = if (smallIsReference) resolvedReferenceLabel else resolvedPracticeLabel)
      }
    }

    if (pipWidth >= 38.dp && pipHeight >= 38.dp) {
      Box(
        modifier = Modifier.offset(x = pipX + 4.dp, y = pipY + pipHeight - 30.dp)
          .size(26.dp)
          .background(HepaiColors.VideoScrim, CircleShape)
          .border(1.dp, HepaiColors.VideoLineSubtle, CircleShape)
          .padding(6.dp)
          .zIndex(2.25f),
      ) {
        Canvas(Modifier.fillMaxSize()) {
          val stroke = 1.4.dp.toPx()
          val start = Offset(size.width * .17f, size.height * .83f)
          val end = Offset(size.width * .83f, size.height * .17f)
          val arm = size.width * .31f
          drawLine(HepaiColors.VideoInk, start, end, stroke, StrokeCap.Round)
          drawLine(HepaiColors.VideoInk, start, start + Offset(0f, -arm), stroke, StrokeCap.Round)
          drawLine(HepaiColors.VideoInk, start, start + Offset(arm, 0f), stroke, StrokeCap.Round)
          drawLine(HepaiColors.VideoInk, end, end + Offset(-arm, 0f), stroke, StrokeCap.Round)
          drawLine(HepaiColors.VideoInk, end, end + Offset(0f, arm), stroke, StrokeCap.Round)
        }
      }
    }

    when {
      playbackError ->
        PlaybackErrorBadge(
          onChangeMedia = onChangeMedia,
          modifier = Modifier.align(Alignment.Center).padding(24.dp).zIndex(3f),
        )
      !practiceReady || !referenceReady ->
        LumoCircularProgressIndicator(
          modifier = Modifier.align(Alignment.Center).size(30.dp).zIndex(3f),
          color = HepaiColors.Accent,
          trackColor = HepaiColors.Line,
          strokeWidth = 2.5.dp,
        )
    }
  }
}

@Composable
private fun CompareVideoStage(
  practicePlayer: Player,
  referencePlayer: Player,
  practiceReady: Boolean,
  referenceReady: Boolean,
  playbackError: Boolean,
  isPlaying: Boolean,
  onTogglePlay: () -> Unit,
  onChangeMedia: () -> Unit,
  practiceLabel: String,
  referenceLabel: String,
  blankPractice: Boolean,
  blankReference: Boolean,
  onHoldStart: (() -> Unit)?,
  onHoldEnd: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val previewAction =
    stringResource(if (isPlaying) R.string.align_pause_preview else R.string.align_play_preview)
  val latestTogglePlay by rememberUpdatedState(onTogglePlay)
  val latestHoldStart by rememberUpdatedState(onHoldStart)
  val latestHoldEnd by rememberUpdatedState(onHoldEnd)

  Box(modifier.background(HepaiColors.VideoBackground)) {
    Row(Modifier.fillMaxSize()) {
      Box(Modifier.weight(1f).fillMaxHeight()) {
        TextureVideoPlayer(player = referencePlayer, modifier = Modifier.fillMaxSize())
        if (blankReference) Box(Modifier.fillMaxSize().background(HepaiColors.VideoBackground))
      }
      Box(Modifier.weight(1f).fillMaxHeight()) {
        TextureVideoPlayer(player = practicePlayer, modifier = Modifier.fillMaxSize())
        if (blankPractice) {
          Box(Modifier.fillMaxSize().background(HepaiColors.VideoBackground))
        }
      }
    }
    Row(Modifier.fillMaxWidth().padding(12.dp).zIndex(.6f)) {
      Box(Modifier.weight(1f)) { VideoRoleLabel(referenceLabel) }
      Box(Modifier.weight(1f)) { VideoRoleLabel(practiceLabel) }
    }
    Box(
      modifier =
        Modifier.matchParentSize()
          .zIndex(2f)
          .semantics { contentDescription = previewAction }
          .pointerInput(Unit) {
            coroutineScope {
              awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                var moved = false
                var holding = false
                val holdJob =
                  if (latestHoldStart != null) {
                    launch {
                      delay(viewConfiguration.longPressTimeoutMillis)
                      if (!moved) {
                        holding = true
                        latestHoldStart?.invoke()
                      }
                    }
                  } else null
                do {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == down.id }
                  if (change != null) {
                    moved =
                      moved ||
                        (change.position - down.position).getDistance() >
                          viewConfiguration.touchSlop
                    if (moved) {
                      holdJob?.cancel()
                      if (holding) {
                        holding = false
                        latestHoldEnd?.invoke()
                      }
                      event.changes.forEach { it.consume() }
                    }
                  }
                } while (event.changes.any { it.pressed })
                holdJob?.cancel()
                val wasHolding = holding
                if (holding) {
                  holding = false
                  latestHoldEnd?.invoke()
                }
                if (!moved && !wasHolding) latestTogglePlay()
              }
            }
          }
    )

    when {
      playbackError ->
        PlaybackErrorBadge(
          onChangeMedia = onChangeMedia,
          modifier = Modifier.align(Alignment.Center).padding(24.dp).zIndex(3f),
        )
      !practiceReady || !referenceReady ->
        LumoCircularProgressIndicator(
          modifier = Modifier.align(Alignment.Center).size(30.dp).zIndex(3f),
          color = HepaiColors.Accent,
          trackColor = HepaiColors.Line,
          strokeWidth = 2.5.dp,
        )
    }
  }
}

@Composable
private fun VideoRoleLabel(text: String, modifier: Modifier = Modifier) {
  Text(
    text = text,
    modifier = modifier.background(HepaiColors.VideoScrim, RoundedCornerShape(7.dp))
      .padding(horizontal = 7.dp, vertical = 4.dp),
    color = HepaiColors.VideoInk,
    fontSize = 12.sp,
    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
  )
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun TextureVideoPlayer(
  player: Player,
  modifier: Modifier = Modifier,
) {
  AndroidView(
    factory = { context ->
      (LayoutInflater.from(context).inflate(R.layout.view_texture_player, null) as PlayerView)
        .apply { setKeepContentOnPlayerReset(true) }
    },
    update = { view -> view.player = player },
    onRelease = { view -> view.player = null },
    modifier = modifier,
  )
}

@Composable
private fun SwapGlyph(modifier: Modifier = Modifier) {
  Canvas(modifier) {
    val stroke = 1.4.dp.toPx()
    val w = size.width
    val h = size.height
    drawLine(
      HepaiColors.VideoInk,
      Offset(w * 0.2f, h * 0.34f),
      Offset(w * 0.8f, h * 0.34f),
      stroke,
      StrokeCap.Round,
    )
    drawLine(HepaiColors.VideoInk, Offset(w * 0.8f, h * 0.34f), Offset(w * 0.62f, h * 0.16f), stroke, StrokeCap.Round)
    drawLine(HepaiColors.VideoInk, Offset(w * 0.8f, h * 0.34f), Offset(w * 0.62f, h * 0.52f), stroke, StrokeCap.Round)
    drawLine(
      HepaiColors.VideoInk,
      Offset(w * 0.8f, h * 0.66f),
      Offset(w * 0.2f, h * 0.66f),
      stroke,
      StrokeCap.Round,
    )
    drawLine(HepaiColors.VideoInk, Offset(w * 0.2f, h * 0.66f), Offset(w * 0.38f, h * 0.48f), stroke, StrokeCap.Round)
    drawLine(HepaiColors.VideoInk, Offset(w * 0.2f, h * 0.66f), Offset(w * 0.38f, h * 0.84f), stroke, StrokeCap.Round)
  }
}

@Composable
private fun PlaybackErrorBadge(
  onChangeMedia: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = HepaiColors.VideoScrimStrong,
    border = androidx.compose.foundation.BorderStroke(1.dp, HepaiColors.VideoLineSubtle),
  ) {
    Column(
      modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 6.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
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
          fontSize = 13.sp,
        )
      }
      HepaiTextButton(
        text = stringResource(R.string.align_change_media),
        onClick = onChangeMedia,
      )
    }
  }
}
