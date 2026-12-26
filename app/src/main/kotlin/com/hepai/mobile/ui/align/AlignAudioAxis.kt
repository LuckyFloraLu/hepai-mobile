package com.hepai.mobile.ui.align

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.media.AudioWaveform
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
  playheadMs: State<Long>,
  onOffsetChange: (Double) -> Unit,
  onEditStart: () -> Unit,
  onEditEnd: () -> Unit,
  onReset: () -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(R.string.align_audio_title),
        color = HepaiColors.Muted,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
      )
      Spacer(Modifier.weight(1f))
      when {
        loading ->
          Text(
            text = stringResource(R.string.align_audio_loading),
            color = HepaiColors.Faint,
            fontSize = 10.sp,
          )
        !available ->
          Text(
            text = stringResource(R.string.align_audio_unavailable),
            color = HepaiColors.Faint,
            fontSize = 10.sp,
          )
        else -> {
          Text(
            text = stringResource(R.string.align_audio_offset, formatAudioOffset(offsetMs)),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 10.5.sp,
            fontFamily = FontFamily.Monospace,
          )
          Spacer(Modifier.width(4.dp))
          MiniTextAction(
            text = stringResource(R.string.align_audio_reset),
            onClick = onReset,
          )
        }
      }
    }

    if (available && referenceWaveform != null && practiceWaveform != null) {
      Spacer(Modifier.height(4.dp))
      AudioWaveformLane(
        label = stringResource(R.string.align_audio_reference),
        hint = stringResource(R.string.align_audio_fixed),
        accent = HepaiColors.Cyan,
        peaks = referenceWaveform.peaks,
        clipOffsetMs = 0L,
        clipDurationMs = referenceDurationMs,
        timeline = timeline,
        playheadMs = playheadMs,
        draggable = false,
        onEditStart = onEditStart,
        onEditEnd = onEditEnd,
        onOffsetChange = onOffsetChange,
      )
      Spacer(Modifier.height(4.dp))
      AudioWaveformLane(
        label = stringResource(R.string.align_audio_practice),
        hint = stringResource(R.string.align_audio_draggable),
        accent = HepaiColors.Practice,
        peaks = practiceWaveform.peaks,
        clipOffsetMs = offsetMs,
        clipDurationMs = practiceDurationMs,
        timeline = timeline,
        playheadMs = playheadMs,
        draggable = true,
        onEditStart = onEditStart,
        onEditEnd = onEditEnd,
        onOffsetChange = onOffsetChange,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = stringResource(R.string.align_audio_alignment_hint),
        color = HepaiColors.Faint,
        fontSize = 9.5.sp,
      )
    }
  }
}

@Composable
private fun AudioWaveformLane(
  label: String,
  hint: String,
  accent: Color,
  peaks: FloatArray,
  clipOffsetMs: Long,
  clipDurationMs: Long,
  timeline: CommonTimeline,
  playheadMs: State<Long>,
  draggable: Boolean,
  onEditStart: () -> Unit,
  onEditEnd: () -> Unit,
  onOffsetChange: (Double) -> Unit,
) {
  val span = timeline.spanMs.toFloat()
  val startFraction =
    ((clipOffsetMs - timeline.startMs).toFloat() / span).coerceIn(0f, 1f)
  val widthFraction =
    (clipDurationMs.toFloat() / span).coerceIn(0f, 1f - startFraction).coerceAtLeast(0f)

  Row(
    modifier = Modifier.fillMaxWidth().height(40.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(
      modifier = Modifier.width(54.dp),
      verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
      Text(
        text = label,
        color = accent,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.Medium,
        maxLines = 1,
      )
      Text(
        text = hint,
        color = HepaiColors.Muted,
        fontSize = 9.sp,
        lineHeight = 11.sp,
        maxLines = 1,
      )
    }
    BoxWithConstraints(
      modifier =
        Modifier.weight(1f)
          .fillMaxHeight()
          .clip(RoundedCornerShape(8.dp))
          .background(HepaiColors.SlotThumb),
    ) {
      val density = LocalDensity.current
      val widthPx = with(density) { maxWidth.toPx() }
      val latestOffset by rememberUpdatedState(clipOffsetMs)
      val latestSpan by rememberUpdatedState(timeline.spanMs)
      val latestOnEditStart by rememberUpdatedState(onEditStart)
      val latestOnEditEnd by rememberUpdatedState(onEditEnd)
      val latestOnOffsetChange by rememberUpdatedState(onOffsetChange)
      val gestureModifier =
        if (draggable) {
          Modifier.pointerInput(widthPx) {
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
                if (widthPx > 0f) {
                  latestOnOffsetChange(
                    baseOffset.toDouble() + accumulated.toDouble() / widthPx * baseSpan
                  )
                }
              },
              onDragEnd = { latestOnEditEnd() },
              onDragCancel = { latestOnEditEnd() },
            )
          }
        } else {
          Modifier
        }

      Canvas(Modifier.fillMaxSize().then(gestureModifier)) {
        drawWaveform(
          peaks = peaks,
          startFraction = startFraction,
          widthFraction = widthFraction,
          color = accent,
        )
        val playheadFraction =
          ((playheadMs.value - timeline.startMs).toFloat() / span).coerceIn(0f, 1f)
        drawLine(
          color = Color.White.copy(alpha = 0.85f),
          start = Offset(size.width * playheadFraction, 0f),
          end = Offset(size.width * playheadFraction, size.height),
          strokeWidth = 1.5.dp.toPx(),
        )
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

@Composable
private fun MiniTextAction(
  text: String,
  onClick: () -> Unit,
) {
  Text(
    text = text,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize = 10.sp,
    modifier =
      Modifier.clip(RoundedCornerShape(8.dp))
        .clickable(onClick = onClick)
        .padding(horizontal = 5.dp, vertical = 2.dp),
  )
}

private fun formatAudioOffset(offsetMs: Long): String =
  String.format(Locale.US, "%+.2fs", offsetMs / 1000.0)
