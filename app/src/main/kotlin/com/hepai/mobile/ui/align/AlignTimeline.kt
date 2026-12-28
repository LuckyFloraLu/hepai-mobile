package com.hepai.mobile.ui.align

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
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
import com.hepai.mobile.ui.lumo.components.Slider as LumoSlider
import com.hepai.mobile.ui.theme.HepaiColors
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToLong

@OptIn(ExperimentalLayoutApi::class)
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
  timelineZoom: Float,
  scrollState: ScrollState,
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
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(accent, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
          text = title,
          color = MaterialTheme.colorScheme.onBackground,
          fontSize = 13.sp,
          fontWeight = FontWeight.SemiBold,
        )
      }
      Text(
        text = timeText,
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 12.sp,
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
      timelineZoom = timelineZoom,
      scrollState = scrollState,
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
  timelineZoom: Float,
  scrollState: ScrollState,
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
  val latestOnRangeChange by rememberUpdatedState(onRangeChange)
  val density = LocalDensity.current
  val shape = RoundedCornerShape(10.dp)

  BoxWithConstraints(
    modifier =
      Modifier.fillMaxWidth()
        .height(48.dp)
        .clip(shape)
        .background(HepaiColors.SlotThumb)
        .border(1.dp, HepaiColors.Line, shape)
        .semantics { contentDescription = "$roleLabel $trackSeek" }
  ) {
    val viewportWidth = maxWidth
    val contentWidth = viewportWidth * timelineZoom
    val contentWidthPx = with(density) { contentWidth.toPx() }
    val clipWidthPx = contentWidthPx * clipWidthFraction

    Box(modifier = Modifier.fillMaxSize().horizontalScroll(scrollState)) {
      Box(modifier = Modifier.width(contentWidth).fillMaxHeight()) {
        Box(
          modifier =
            Modifier.offset(x = contentWidth * clipStartFraction)
              .width(contentWidth * clipWidthFraction)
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
                      listOf(
                      HepaiColors.TimelinePlaceholder,
                      HepaiColors.TimelinePlaceholderNeighbor,
                      HepaiColors.TimelinePlaceholder,
                    )
                    )
                  )
            )
          }

          if (startFraction > 0f) {
            Box(
              modifier =
                Modifier.align(Alignment.TopStart)
                  .width(contentWidth * clipWidthFraction * startFraction)
                  .fillMaxHeight()
                  .background(HepaiColors.TimelineMask)
            )
          }
          if (endFraction < 1f) {
            Box(
              modifier =
                Modifier.align(Alignment.TopEnd)
                  .width(contentWidth * clipWidthFraction * (1f - endFraction))
                  .fillMaxHeight()
                  .background(HepaiColors.TimelineMask)
            )
          }

          Box(
            modifier =
              Modifier.offset(x = contentWidth * clipWidthFraction * startFraction)
                .width(contentWidth * clipWidthFraction * (endFraction - startFraction))
                .fillMaxHeight()
                .border(1.5.dp, accent.copy(alpha = 0.92f), RoundedCornerShape(8.dp))
          )
        }

        PlayheadOverlay(
          playheadMs = playheadMs,
          timeline = timeline,
          trackWidth = contentWidth,
          modifier = Modifier.matchParentSize(),
        )

        val startHandleModifier =
          Modifier.align(Alignment.CenterStart)
            .offset(
              x =
                (contentWidth * startHandleRootFraction - 24.dp)
                  .coerceIn(0.dp, (contentWidth - 48.dp).coerceAtLeast(0.dp))
            )
            .size(48.dp)
            .pointerInput(contentWidthPx, clipWidthPx, safeClipDuration) {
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
          increaseLabel = stringResource(R.string.align_handle_increase_start, roleLabel),
          decreaseLabel = stringResource(R.string.align_handle_decrease_start, roleLabel),
          onIncrease = { latestOnRangeChange(range.startMs + HANDLE_STEP_MS, range.endMs) },
          onDecrease = { latestOnRangeChange(range.startMs - HANDLE_STEP_MS, range.endMs) },
          color = accent,
        )

        val endHandleModifier =
          Modifier.align(Alignment.CenterStart)
            .offset(
              x =
                (contentWidth * endHandleRootFraction - 24.dp)
                  .coerceIn(0.dp, (contentWidth - 48.dp).coerceAtLeast(0.dp))
            )
            .size(48.dp)
            .pointerInput(contentWidthPx, clipWidthPx, safeClipDuration) {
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
          increaseLabel = stringResource(R.string.align_handle_increase_end, roleLabel),
          decreaseLabel = stringResource(R.string.align_handle_decrease_end, roleLabel),
          onIncrease = { latestOnRangeChange(range.startMs, range.endMs + HANDLE_STEP_MS) },
          onDecrease = { latestOnRangeChange(range.startMs, range.endMs - HANDLE_STEP_MS) },
          color = accent,
        )
      }
    }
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
          .background(HepaiColors.VideoInk.copy(alpha = 0.9f))
    )
  }
}

@Composable
private fun RangeHandle(
  modifier: Modifier,
  description: String,
  increaseLabel: String,
  decreaseLabel: String,
  onIncrease: () -> Unit,
  onDecrease: () -> Unit,
  color: Color,
) {
  Box(
    modifier =
      modifier.semantics {
        contentDescription = description
        customActions =
          listOf(
            CustomAccessibilityAction(increaseLabel) {
              onIncrease()
              true
            },
            CustomAccessibilityAction(decreaseLabel) {
              onDecrease()
              true
            },
          )
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.width(10.dp)
          .height(30.dp)
          .clip(RoundedCornerShape(5.dp))
          .background(color),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.width(2.dp)
            .height(15.dp)
            .clip(RoundedCornerShape(1.dp))
            .background(Color(0xFF131419))
      )
    }
  }
}

@Composable
internal fun TimelineZoomRow(
  zoom: Float,
  onZoomChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth().height(48.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = stringResource(R.string.align_timeline_zoom),
      color = HepaiColors.Muted,
      fontSize = 11.sp,
    )
    Spacer(Modifier.width(8.dp))
    LumoSlider(
      value = zoom,
      onValueChange = { onZoomChange(it.coerceIn(1f, 4f)) },
      valueRange = 1f..4f,
      modifier = Modifier.weight(1f),
    )
    Spacer(Modifier.width(8.dp))
    Text(
      text = String.format(Locale.US, "%.1f×", zoom),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize = 11.sp,
      fontFamily = FontFamily.Monospace,
    )
  }
}

@Composable
internal fun TimelineRuler(
  timeline: CommonTimeline,
  scrollState: ScrollState,
  zoom: Float,
  playheadMs: State<Long>,
  onSeekCommon: (Long) -> Unit,
  onScrubStart: () -> Unit,
  onScrubEnd: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val description = stringResource(R.string.align_ruler_description)
  val forwardLabel = stringResource(R.string.align_ruler_forward)
  val backwardLabel = stringResource(R.string.align_ruler_backward)
  val latestOnSeek by rememberUpdatedState(onSeekCommon)
  val latestOnScrubStart by rememberUpdatedState(onScrubStart)
  val latestOnScrubEnd by rememberUpdatedState(onScrubEnd)
  val labelPaint = remember {
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      textAlign = Paint.Align.CENTER
      typeface = Typeface.MONOSPACE
    }
  }

  BoxWithConstraints(
    modifier =
      modifier.fillMaxWidth()
        .height(48.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(HepaiColors.Slot.copy(alpha = 0.55f))
        .semantics {
          contentDescription = description
          customActions =
            listOf(
              CustomAccessibilityAction(forwardLabel) {
                latestOnSeek(playheadMs.value + RULER_STEP_MS)
                true
              },
              CustomAccessibilityAction(backwardLabel) {
                latestOnSeek(playheadMs.value - RULER_STEP_MS)
                true
              },
            )
        }
  ) {
    val viewportWidthPx = with(density) { maxWidth.toPx() }
    val contentWidthPx = viewportWidthPx * zoom
    val spanMs = timeline.spanMs
    val stepMs = rulerStepMs(spanMs, zoom)
    val tickColor = HepaiColors.Muted.copy(alpha = 0.45f)
    val labelColor = HepaiColors.Muted
    val playheadColor = HepaiColors.VideoInk.copy(alpha = 0.88f)

    androidx.compose.foundation.Canvas(
      modifier =
        Modifier.fillMaxSize()
          .pointerInput(spanMs, timeline.startMs, viewportWidthPx, contentWidthPx) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              fun seek(x: Float) {
                val fraction = ((scrollState.value + x) / contentWidthPx).coerceIn(0f, 1f)
                latestOnSeek(timeline.startMs + (fraction * spanMs).toLong())
              }
              latestOnScrubStart()
              var lastX = down.position.x
              seek(lastX)
              try {
                while (true) {
                  val event = awaitPointerEvent()
                  val change = event.changes.firstOrNull { it.id == down.id } ?: break
                  if (change.position.x != lastX) {
                    lastX = change.position.x
                    seek(lastX)
                  }
                  change.consume()
                  if (!change.pressed) break
                }
              } finally {
                latestOnScrubEnd()
              }
            }
          }
    ) {
      val scrollPx = scrollState.value.toFloat()
      val labelSize = 11.sp.toPx()
      labelPaint.textSize = labelSize
      labelPaint.color = labelColor.toArgb()

      val visibleStart = timeline.startMs + (scrollPx / contentWidthPx) * spanMs
      val visibleEnd =
        visibleStart + (viewportWidthPx / contentWidthPx) * spanMs
      val firstIndex = floor(visibleStart / stepMs).roundToLong()
      val lastIndex = ceil(visibleEnd / stepMs).roundToLong()
      var index = firstIndex
      while (index <= lastIndex) {
        val tickMs = index * stepMs
        val x =
          ((tickMs - timeline.startMs).toFloat() / spanMs) * contentWidthPx - scrollPx
        if (x >= 0f && x <= size.width) {
          drawLine(
            color = tickColor,
            start = androidx.compose.ui.geometry.Offset(x, size.height - 7.dp.toPx()),
            end = androidx.compose.ui.geometry.Offset(x, size.height),
            strokeWidth = 1.dp.toPx(),
          )
          val label = formatRulerLabel(tickMs, stepMs)
          if (label != null) {
            val textWidth = labelPaint.measureText(label)
            val pad = 3.dp.toPx()
            val labelX =
              if (size.width > textWidth + pad * 2f) {
                x.coerceIn(textWidth / 2f + pad, size.width - textWidth / 2f - pad)
              } else {
                size.width / 2f
              }
            drawContext.canvas.nativeCanvas.drawText(
              label,
              labelX,
              labelSize + 1.dp.toPx(),
              labelPaint,
            )
          }
        }
        val halfMs = tickMs + stepMs / 2
        val halfX =
          ((halfMs - timeline.startMs).toFloat() / spanMs) * contentWidthPx - scrollPx
        if (stepMs >= 200L && halfX >= 0f && halfX <= size.width) {
          drawLine(
            color = tickColor.copy(alpha = 0.25f),
            start = androidx.compose.ui.geometry.Offset(halfX, size.height - 4.dp.toPx()),
            end = androidx.compose.ui.geometry.Offset(halfX, size.height),
            strokeWidth = 1.dp.toPx(),
          )
        }
        index++
      }

      drawLine(
        color = HepaiColors.Line,
        start = androidx.compose.ui.geometry.Offset(0f, size.height - 0.5.dp.toPx()),
        end = androidx.compose.ui.geometry.Offset(size.width, size.height - 0.5.dp.toPx()),
        strokeWidth = 1.dp.toPx(),
      )

      val playheadX =
        ((playheadMs.value - timeline.startMs).toFloat() / spanMs) * contentWidthPx -
          scrollPx
      if (playheadX >= 0f && playheadX <= size.width) {
        drawLine(
          color = playheadColor,
          start = androidx.compose.ui.geometry.Offset(playheadX, 0f),
          end = androidx.compose.ui.geometry.Offset(playheadX, size.height),
          strokeWidth = 1.5.dp.toPx(),
        )
      }
    }
  }
}

private val rulerStepsMs =
  longArrayOf(
    100L,
    200L,
    500L,
    1_000L,
    2_000L,
    5_000L,
    10_000L,
    15_000L,
    30_000L,
    60_000L,
    120_000L,
    300_000L,
    600_000L,
  )

private fun rulerStepMs(spanMs: Long, zoom: Float): Long {
  val visibleSpanMs = spanMs.toFloat() / zoom.coerceAtLeast(1f)
  val target = visibleSpanMs / 5f
  return rulerStepsMs.firstOrNull { it >= target } ?: rulerStepsMs.last()
}

private fun formatRulerLabel(ms: Long, stepMs: Long): String? {
  if (stepMs <= 0L) return null
  val seconds = ms / 1000.0
  return when {
    abs(ms) >= 60_000L ->
      if (ms < 0) "-${abs(ms) / 60000}:${String.format(Locale.US, "%02d", (abs(ms) / 1000) % 60)}"
      else "${ms / 60000}:${String.format(Locale.US, "%02d", (ms / 1000) % 60)}"
    stepMs >= 1_000L -> String.format(Locale.US, "%.0fs", seconds)
    stepMs >= 100L -> String.format(Locale.US, "%.1fs", seconds)
    else -> String.format(Locale.US, "%.2fs", seconds)
  }
}

private const val HANDLE_STEP_MS = 100L

private const val RULER_STEP_MS = 1_000L
