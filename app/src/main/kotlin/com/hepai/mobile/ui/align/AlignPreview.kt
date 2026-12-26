package com.hepai.mobile.ui.align

import android.view.LayoutInflater
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import com.hepai.mobile.R
import com.hepai.mobile.ui.lumo.components.progressindicators.CircularProgressIndicator as LumoCircularProgressIndicator
import com.hepai.mobile.ui.theme.HepaiColors
import kotlin.math.abs
import kotlin.math.min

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
  modifier: Modifier = Modifier,
) {
  var smallIsReference by rememberSaveable { mutableStateOf(true) }
  var pipXFraction by rememberSaveable { mutableStateOf(1f) }
  var pipYFraction by rememberSaveable { mutableStateOf(0f) }
  val previewAction =
    stringResource(
      if (isPlaying) R.string.align_pause_preview else R.string.align_play_preview
    )
  val pipActions = stringResource(R.string.align_pip_actions)

  BoxWithConstraints(modifier = modifier.background(Color.Black)) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val margin = 12.dp
    val smallAspect = if (smallIsReference) referenceAspect else practiceAspect
    val maxPipWidth = 92.dp
    val maxPipHeight = 164.dp
    val maxAvailableWidth = (maxWidth - margin * 2).coerceAtLeast(0.dp)
    val maxAvailableHeight = (maxHeight - margin * 2).coerceAtLeast(0.dp)

    var pipWidth =
      if (smallAspect >= 1f) maxPipWidth else maxPipHeight * smallAspect
    var pipHeight =
      if (smallAspect >= 1f) maxPipWidth / smallAspect else maxPipHeight
    if (maxAvailableWidth > 0.dp && maxAvailableHeight > 0.dp) {
      val scale =
        min(
          1f,
          min(
            if (pipWidth.value > 0f) maxAvailableWidth.value / pipWidth.value else 1f,
            if (pipHeight.value > 0f) maxAvailableHeight.value / pipHeight.value else 1f,
          ),
        )
      pipWidth = (pipWidth.value * scale).dp
      pipHeight = (pipHeight.value * scale).dp
    }

    val availableWidth = (maxWidth - pipWidth - margin * 2).coerceAtLeast(0.dp)
    val availableHeight = (maxHeight - pipHeight - margin * 2).coerceAtLeast(0.dp)
    val pipX = margin + availableWidth * pipXFraction
    val pipY = margin + availableHeight * pipYFraction
    val availableWidthPx = with(density) { availableWidth.toPx() }
    val availableHeightPx = with(density) { availableHeight.toPx() }
    val pipLeftPx = with(density) { pipX.toPx() }
    val pipTopPx = with(density) { pipY.toPx() }
    val pipWidthPx = with(density) { pipWidth.toPx() }
    val pipHeightPx = with(density) { pipHeight.toPx() }

    val latestPipLeftPx by rememberUpdatedState(pipLeftPx)
    val latestPipTopPx by rememberUpdatedState(pipTopPx)
    val latestPipWidthPx by rememberUpdatedState(pipWidthPx)
    val latestPipHeightPx by rememberUpdatedState(pipHeightPx)
    val latestAvailableWidthPx by rememberUpdatedState(availableWidthPx)
    val latestAvailableHeightPx by rememberUpdatedState(availableHeightPx)
    val latestPipXFraction by rememberUpdatedState(pipXFraction)
    val latestPipYFraction by rememberUpdatedState(pipYFraction)
    val latestTogglePlay by rememberUpdatedState(onTogglePlay)

    val practiceIsSmall = !smallIsReference
    val pipModifier =
      Modifier.offset(x = pipX, y = pipY)
        .size(width = pipWidth, height = pipHeight)
        .clip(RoundedCornerShape(16.dp))
        .background(Color.Black)
        .border(1.dp, Color.White.copy(alpha = 0.24f), RoundedCornerShape(16.dp))
        .zIndex(1f)
    val mainModifier = Modifier.fillMaxSize().zIndex(0f)

    TextureVideoPlayer(
      player = practicePlayer,
      modifier = if (practiceIsSmall) pipModifier else mainModifier,
    )
    TextureVideoPlayer(
      player = referencePlayer,
      modifier = if (practiceIsSmall) mainModifier else pipModifier,
    )

    Box(
      modifier =
        Modifier.matchParentSize()
          .zIndex(2f)
          .semantics { contentDescription = "$previewAction；$pipActions" }
          .pointerInput(Unit) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              down.consume()
              val insidePip =
                down.position.x >= latestPipLeftPx &&
                  down.position.x <= latestPipLeftPx + latestPipWidthPx &&
                  down.position.y >= latestPipTopPx &&
                  down.position.y <= latestPipTopPx + latestPipHeightPx
              var dragging = false
              var aborted = false
              var baseX = 0f
              var baseY = 0f
              var totalDx = 0f
              var totalDy = 0f
              var lastX = down.position.x
              var lastY = down.position.y
              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                totalDx += change.position.x - lastX
                totalDy += change.position.y - lastY
                lastX = change.position.x
                lastY = change.position.y
                if (!dragging && insidePip &&
                  (abs(totalDx) > viewConfiguration.touchSlop ||
                    abs(totalDy) > viewConfiguration.touchSlop)
                ) {
                  dragging = true
                  baseX = latestPipXFraction
                  baseY = latestPipYFraction
                }
                if (!dragging && !insidePip &&
                  (abs(totalDx) > viewConfiguration.touchSlop ||
                    abs(totalDy) > viewConfiguration.touchSlop)
                ) {
                  aborted = true
                }
                if (dragging) {
                  if (latestAvailableWidthPx > 0f) {
                    pipXFraction =
                      (baseX + totalDx / latestAvailableWidthPx).coerceIn(0f, 1f)
                  }
                  if (latestAvailableHeightPx > 0f) {
                    pipYFraction =
                      (baseY + totalDy / latestAvailableHeightPx).coerceIn(0f, 1f)
                  }
                  change.consume()
                }
                if (!change.pressed) break
              }
              if (!dragging && !aborted) {
                if (insidePip) {
                  smallIsReference = !smallIsReference
                } else {
                  latestTogglePlay()
                }
              }
            }
          }
    )

    // A small visual cue on the floating window: tapping the window swaps the two videos.
    Box(
      modifier =
        Modifier.offset(x = pipX + pipWidth - 28.dp, y = pipY + 6.dp)
          .size(22.dp)
          .clip(CircleShape)
          .background(Color.Black.copy(alpha = 0.55f))
          .border(1.dp, Color.White.copy(alpha = 0.16f), CircleShape)
          .zIndex(2.5f)
          .padding(5.dp),
    ) {
      SwapGlyph(Modifier.fillMaxSize())
    }

    when {
      playbackError ->
        PlaybackErrorBadge(
          modifier = Modifier.align(Alignment.Center).padding(24.dp).zIndex(3f)
        )
      !practiceReady || !referenceReady ->
        LumoCircularProgressIndicator(
          modifier = Modifier.align(Alignment.Center).size(30.dp).zIndex(3f),
          color = HepaiColors.Accent,
          trackColor = HepaiColors.Line,
          strokeWidth = 2.5.dp,
        )
      !isPlaying ->
        CenterPlayBadge(modifier = Modifier.align(Alignment.Center).zIndex(3f))
    }
  }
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
      Color.White,
      Offset(w * 0.2f, h * 0.34f),
      Offset(w * 0.8f, h * 0.34f),
      stroke,
      StrokeCap.Round,
    )
    drawLine(Color.White, Offset(w * 0.8f, h * 0.34f), Offset(w * 0.62f, h * 0.16f), stroke, StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.8f, h * 0.34f), Offset(w * 0.62f, h * 0.52f), stroke, StrokeCap.Round)
    drawLine(
      Color.White,
      Offset(w * 0.8f, h * 0.66f),
      Offset(w * 0.2f, h * 0.66f),
      stroke,
      StrokeCap.Round,
    )
    drawLine(Color.White, Offset(w * 0.2f, h * 0.66f), Offset(w * 0.38f, h * 0.48f), stroke, StrokeCap.Round)
    drawLine(Color.White, Offset(w * 0.2f, h * 0.66f), Offset(w * 0.38f, h * 0.84f), stroke, StrokeCap.Round)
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
private fun PlaybackErrorBadge(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = Color.Black.copy(alpha = 0.72f),
    border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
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
