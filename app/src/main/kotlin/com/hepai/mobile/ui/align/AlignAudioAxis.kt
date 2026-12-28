package com.hepai.mobile.ui.align

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.ui.lumo.components.Slider as LumoSlider
import com.hepai.mobile.ui.theme.HepaiColors
import java.util.Locale

@Composable
internal fun AudioAxis(
  loading: Boolean,
  available: Boolean,
  offsetMs: Long,
  referenceWaveform: AudioWaveform?,
  practiceWaveform: AudioWaveform?,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
  timeline: CommonTimeline,
  timelineZoom: Float,
  scrollState: ScrollState,
  onOffsetChange: (Double, Boolean) -> Unit,
  onEditStart: () -> Unit,
  onEditEnd: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    if (!available || referenceWaveform == null || practiceWaveform == null) {
      Text(
        text = stringResource(if (loading) R.string.align_audio_loading else R.string.align_audio_unavailable),
        color = HepaiColors.Muted,
        fontSize = 13.sp,
      )
      return
    }
    Text(
      text = stringResource(R.string.align_audio_legend_reference),
      color = MaterialTheme.colorScheme.onBackground,
      fontSize = 15.sp,
      fontWeight = FontWeight.Bold,
    )
    AudioWaveformLane(
      accent = HepaiColors.ReferenceWave,
      peaks = referenceWaveform.peaks,
      clipOffsetMs = 0L,
      clipDurationMs = referenceDurationMs,
      timeline = timeline,
      timelineZoom = timelineZoom,
      scrollState = scrollState,
      draggable = false,
      onEditStart = onEditStart,
      onEditEnd = onEditEnd,
      onOffsetChange = { onOffsetChange(it, true) },
    )
    Text(
      text = stringResource(R.string.align_audio_legend_practice),
      color = MaterialTheme.colorScheme.onBackground,
      fontSize = 15.sp,
      fontWeight = FontWeight.Bold,
    )
    AudioWaveformLane(
      accent = HepaiColors.PracticeWave,
      peaks = practiceWaveform.peaks,
      clipOffsetMs = offsetMs,
      clipDurationMs = practiceDurationMs,
      timeline = timeline,
      timelineZoom = timelineZoom,
      scrollState = scrollState,
      draggable = true,
      onEditStart = onEditStart,
      onEditEnd = onEditEnd,
      onOffsetChange = { onOffsetChange(it, true) },
    )
    val earlier = stringResource(R.string.align_audio_nudge_earlier)
    val later = stringResource(R.string.align_audio_nudge_later)
    Row(
      Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically,
    ) {
      AudioNudge(
        label = "− 0.05s",
        description = earlier,
        onClick = { onOffsetChange((offsetMs - AUDIO_OFFSET_STEP_MS).toDouble(), false) },
      )
      Text(
        text = formatAudioOffset(offsetMs),
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
      )
      AudioNudge(
        label = "+ 0.05s",
        description = later,
        onClick = { onOffsetChange((offsetMs + AUDIO_OFFSET_STEP_MS).toDouble(), false) },
      )
    }
    val bounds = audioOffsetBounds(referenceDurationMs, practiceDurationMs)
    if (bounds != null && bounds.first < bounds.last) {
      val shiftDescription = stringResource(R.string.align_audio_offset_heading)
      LumoSlider(
        value = offsetMs.toFloat().coerceIn(bounds.first.toFloat(), bounds.last.toFloat()),
        valueRange = bounds.first.toFloat()..bounds.last.toFloat(),
        onValueChange = { onOffsetChange(it.toDouble(), false) },
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = shiftDescription },
      )
    }
  }
}

@Composable
private fun AudioNudge(label: String, description: String, onClick: () -> Unit) {
  Box(
    Modifier.heightIn(min = 48.dp).clip(CircleShape)
      .clickable(role = Role.Button, onClick = onClick)
      .semantics { contentDescription = description },
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      fontSize = 13.sp,
      color = MaterialTheme.colorScheme.onBackground,
      modifier = Modifier.background(Color(0x0EFFFFFF), CircleShape)
        .padding(horizontal = 13.dp, vertical = 6.dp),
    )
  }
}

@Composable
private fun AudioWaveformLane(
  accent: Color,
  peaks: FloatArray,
  clipOffsetMs: Long,
  clipDurationMs: Long,
  timeline: CommonTimeline,
  timelineZoom: Float,
  scrollState: ScrollState,
  draggable: Boolean,
  onEditStart: () -> Unit,
  onEditEnd: () -> Unit,
  onOffsetChange: (Double) -> Unit,
) {
  // The audio sheet uses a fixed reference-time axis: the practice waveform is translated by its
  // offset and allowed to run off the edges, but its width (and the reference width) never change.
  val placement = audioAxisPlacement(clipOffsetMs, clipDurationMs, timeline)
  val startFraction = placement.startFraction
  val widthFraction = placement.widthFraction

  BoxWithConstraints(
    modifier =
      Modifier.fillMaxWidth()
        .height(58.dp)
        .clip(RoundedCornerShape(8.dp))
        .background(Color(0x06FFFFFF))
  ) {
    val density = LocalDensity.current
    val viewportWidth = maxWidth
    val contentWidth = viewportWidth * timelineZoom
    val contentWidthPx = with(density) { contentWidth.toPx() }
    val latestOffset by rememberUpdatedState(clipOffsetMs)
    val latestSpan by rememberUpdatedState(timeline.spanMs)
    val latestOnEditStart by rememberUpdatedState(onEditStart)
    val latestOnEditEnd by rememberUpdatedState(onEditEnd)
    val latestOnOffsetChange by rememberUpdatedState(onOffsetChange)

    Box(modifier = Modifier.fillMaxSize().horizontalScroll(scrollState)) {
      Box(modifier = Modifier.width(contentWidth).fillMaxHeight()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
          drawWaveform(
            peaks = peaks,
            startFraction = startFraction,
            widthFraction = widthFraction,
            color = accent,
          )
        }

        if (draggable) {
          Box(
            modifier =
              Modifier.offset(x = contentWidth * startFraction)
                .width(contentWidth * widthFraction)
                .fillMaxHeight()
                .pointerInput(contentWidthPx) {
                  var baseOffset = 0L
                  var baseSpan = 0L
                  var accumulated = 0f
                  detectHorizontalDragGestures(
                    onDragStart = {
                      baseOffset = latestOffset
                      baseSpan = latestSpan
                      accumulated = 0f
                      latestOnEditStart()
                    },
                    onHorizontalDrag = { change, dragAmount ->
                      change.consume()
                      accumulated += dragAmount
                      if (contentWidthPx > 0f) {
                        latestOnOffsetChange(
                          baseOffset.toDouble() +
                            accumulated.toDouble() / contentWidthPx * baseSpan
                        )
                      }
                    },
                    onDragEnd = { latestOnEditEnd() },
                    onDragCancel = { latestOnEditEnd() },
                  )
                }
          )
        }
      }
    }
  }
}

private fun DrawScope.drawWaveform(
  peaks: FloatArray,
  startFraction: Float,
  widthFraction: Float,
  color: Color,
) {
  if (peaks.isEmpty()) return
  val laneWidth = size.width
  val laneHeight = size.height
  drawLine(
    color = color.copy(alpha = 0.16f),
    start = Offset(0f, laneHeight / 2f),
    end = Offset(laneWidth, laneHeight / 2f),
    strokeWidth = 1.dp.toPx(),
  )
  val slot = laneWidth * widthFraction / peaks.size
  if (slot <= 0f) return
  val barWidth = (slot * 0.62f).coerceAtLeast(1f)
  val startX = laneWidth * startFraction
  for (index in peaks.indices) {
    val x = startX + index * slot
    if (x + slot < 0f || x > laneWidth) continue
    val amplitude = peaks[index].coerceIn(0f, 1f)
    val barHeight = (amplitude * laneHeight * 0.84f).coerceAtLeast(1.dp.toPx())
    drawRect(
      color = color.copy(alpha = 0.82f),
      topLeft = Offset(x + (slot - barWidth) / 2f, (laneHeight - barHeight) / 2f),
      size = Size(barWidth, barHeight),
    )
  }
}

private fun formatAudioOffset(offsetMs: Long): String {
  val seconds = offsetMs / 1000.0
  val sign = if (offsetMs > 0) "+" else ""
  return String.format(Locale.US, "%s%.2f s", sign, seconds)
}
