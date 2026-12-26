package com.hepai.mobile.ui.align

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.formatPreciseTime
import com.hepai.mobile.ui.components.accentColor
import com.hepai.mobile.ui.components.fullLabelRes
import com.hepai.mobile.ui.theme.HepaiColors
import kotlin.math.abs

@Composable
internal fun RangeEditor(
  role: MediaRole,
  title: String,
  range: ClipRange,
  clipOffsetMs: Long,
  clipDurationMs: Long,
  frames: List<Bitmap>,
  playheadMs: State<Long>,
  timeline: CommonTimeline,
  onSeekCommon: (Long) -> Unit,
  onScrubStart: () -> Unit,
  onScrubEnd: () -> Unit,
  onRangeChange: (Long, Long) -> Unit,
) {
  val accent = role.accentColor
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
        fontSize = 11.5.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.weight(1f))
      Text(
        text = timeText,
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 10.5.sp,
        fontFamily = FontFamily.Monospace,
      )
    }
    Spacer(Modifier.height(4.dp))
    RangeTrack(
      role = role,
      range = range,
      clipOffsetMs = clipOffsetMs,
      clipDurationMs = clipDurationMs,
      frames = frames,
      playheadMs = playheadMs,
      timeline = timeline,
      onSeekCommon = onSeekCommon,
      onScrubStart = onScrubStart,
      onScrubEnd = onScrubEnd,
      onRangeChange = onRangeChange,
    )
  }
}

@Composable
private fun RangeTrack(
  role: MediaRole,
  range: ClipRange,
  clipOffsetMs: Long,
  clipDurationMs: Long,
  frames: List<Bitmap>,
  playheadMs: State<Long>,
  timeline: CommonTimeline,
  onSeekCommon: (Long) -> Unit,
  onScrubStart: () -> Unit,
  onScrubEnd: () -> Unit,
  onRangeChange: (Long, Long) -> Unit,
) {
  val accent = role.accentColor
  val roleLabel = stringResource(role.fullLabelRes)
  val trackSeek = stringResource(R.string.align_track_seek)
  val safeClipDuration = clipDurationMs.coerceAtLeast(1L)
  val span = timeline.spanMs.toFloat()
  val clipStartFraction =
    ((clipOffsetMs - timeline.startMs).toFloat() / span).coerceIn(0f, 1f)
  val clipWidthFraction =
    (safeClipDuration.toFloat() / span).coerceIn(0f, 1f - clipStartFraction).coerceAtLeast(0f)
  val startFraction = (range.startMs.toFloat() / safeClipDuration).coerceIn(0f, 1f)
  val endFraction = (range.endMs.toFloat() / safeClipDuration).coerceIn(0f, 1f)
  val startHandleRootFraction = clipStartFraction + startFraction * clipWidthFraction
  val endHandleRootFraction = clipStartFraction + endFraction * clipWidthFraction

  val latestRange by rememberUpdatedState(range)
  val latestTimeline by rememberUpdatedState(timeline)
  val latestStartHandleFraction by rememberUpdatedState(startHandleRootFraction)
  val latestEndHandleFraction by rememberUpdatedState(endHandleRootFraction)
  val latestOnRangeChange by rememberUpdatedState(onRangeChange)
  val latestOnSeekCommon by rememberUpdatedState(onSeekCommon)
  val latestOnScrubStart by rememberUpdatedState(onScrubStart)
  val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)
  val density = LocalDensity.current
  val shape = RoundedCornerShape(10.dp)

  BoxWithConstraints(modifier = Modifier.fillMaxWidth().height(40.dp)) {
    val width = maxWidth
    val widthPx = with(density) { width.toPx() }
    val clipWidthDp = width * clipWidthFraction
    val clipWidthPx = with(density) { clipWidthDp.toPx() }
    val clipStartDp = width * clipStartFraction

    Box(
      modifier =
        Modifier.fillMaxSize()
          .clip(shape)
          .background(HepaiColors.SlotThumb)
          .border(1.dp, HepaiColors.Line, shape),
    ) {
      Box(
        modifier =
          Modifier.offset(x = clipStartDp)
            .width(clipWidthDp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(10.dp))
            .background(HepaiColors.SlotThumb)
            .border(1.dp, HepaiColors.Line, RoundedCornerShape(10.dp)),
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
                .width(clipWidthDp * startFraction)
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.62f))
          )
        }
        if (endFraction < 1f) {
          Box(
            modifier =
              Modifier.align(Alignment.TopEnd)
                .width(clipWidthDp * (1f - endFraction))
                .fillMaxHeight()
                .background(Color.Black.copy(alpha = 0.62f))
          )
        }

        Box(
          modifier =
            Modifier.offset(x = clipWidthDp * startFraction)
              .width(clipWidthDp * (endFraction - startFraction))
              .fillMaxHeight()
              .border(1.5.dp, accent.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
        )
      }
    }

    Box(
      modifier =
        Modifier.matchParentSize()
          .semantics { contentDescription = "$roleLabel $trackSeek" }
          .pointerInput(widthPx) {
            val handleHalfPx = with(density) { 22.dp.toPx() }
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              val startHandleX = latestStartHandleFraction * widthPx
              val endHandleX = latestEndHandleFraction * widthPx
              if (abs(down.position.x - startHandleX) <= handleHalfPx ||
                abs(down.position.x - endHandleX) <= handleHalfPx
              ) {
                return@awaitEachGesture
              }
              fun commonFor(x: Float): Long {
                val fraction = (x / widthPx).coerceIn(0f, 1f)
                return latestTimeline.startMs + (fraction * latestTimeline.spanMs).toLong()
              }
              var dragging = false
              var aborted = false
              var lastX = down.position.x
              var lastY = down.position.y
              var totalDx = 0f
              var totalDy = 0f
              try {
                while (true) {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == down.id } ?: break
                  totalDx += change.position.x - lastX
                  totalDy += change.position.y - lastY
                  lastX = change.position.x
                  lastY = change.position.y
                  if (!dragging &&
                    abs(totalDx) > viewConfiguration.touchSlop &&
                    abs(totalDx) > abs(totalDy)
                  ) {
                    dragging = true
                    latestOnScrubStart()
                  }
                  if (dragging) {
                    latestOnSeekCommon(commonFor(change.position.x))
                    change.consume()
                  } else if (abs(totalDy) > viewConfiguration.touchSlop &&
                    abs(totalDy) > abs(totalDx)
                  ) {
                    aborted = true
                    break
                  }
                  if (!change.pressed) break
                }
                if (!dragging && !aborted) {
                  latestOnSeekCommon(commonFor(lastX))
                }
              } finally {
                if (dragging) latestOnScrubEnd()
              }
            }
          }
    )

    PlayheadOverlay(
      playheadMs = playheadMs,
      timeline = timeline,
      trackWidth = width,
      modifier = Modifier.matchParentSize(),
    )

    val startHandleModifier =
      Modifier.align(Alignment.CenterStart)
        .offset(
          x =
            (width * startHandleRootFraction - 14.dp)
              .coerceIn(0.dp, (width - 28.dp).coerceAtLeast(0.dp))
        )
        .size(width = 28.dp, height = 40.dp)
        .pointerInput(widthPx, clipWidthPx, safeClipDuration) {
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
              if (clipWidthPx > 0f) {
                baseRange?.let { base ->
                  val deltaMs = (accumulatedPx / clipWidthPx * safeClipDuration).toLong()
                  latestOnRangeChange(base.startMs + deltaMs, base.endMs)
                }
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
        .offset(
          x =
            (width * endHandleRootFraction - 14.dp)
              .coerceIn(0.dp, (width - 28.dp).coerceAtLeast(0.dp))
        )
        .size(width = 28.dp, height = 40.dp)
        .pointerInput(widthPx, clipWidthPx, safeClipDuration) {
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
              if (clipWidthPx > 0f) {
                baseRange?.let { base ->
                  val deltaMs = (accumulatedPx / clipWidthPx * safeClipDuration).toLong()
                  latestOnRangeChange(base.startMs, base.endMs + deltaMs)
                }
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
  playheadMs: State<Long>,
  timeline: CommonTimeline,
  trackWidth: androidx.compose.ui.unit.Dp,
  modifier: Modifier = Modifier,
) {
  val position = playheadMs.value
  val fraction =
    ((position - timeline.startMs).toFloat() / timeline.spanMs.toFloat()).coerceIn(0f, 1f)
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
          .height(24.dp)
          .clip(RoundedCornerShape(2.dp))
          .background(color)
    )
  }
}
