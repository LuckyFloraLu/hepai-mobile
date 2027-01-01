package com.hepai.mobile.ui.align

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.ModelAlignmentQuality
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.media.formatPreciseTime
import com.hepai.mobile.ui.components.HepaiNotice
import com.hepai.mobile.ui.components.HepaiNoticeTone
import com.hepai.mobile.ui.lumo.components.card.Card as LumoCard
import com.hepai.mobile.ui.lumo.components.card.CardDefaults as LumoCardDefaults
import com.hepai.mobile.ui.theme.HepaiColors
import java.util.Locale
import kotlin.math.roundToInt

@Composable
internal fun ModelAlignmentResultContent(
  result: ModelAlignmentResult,
  modifier: Modifier = Modifier,
) {
  val timing = result.timing
  val modeLabel =
    stringResource(
      if (result.timingMode == AlignmentTimingMode.Smooth) R.string.align_timing_smooth
      else R.string.align_timing_precise
    )
  val warnings =
    buildList {
      if (timing?.fallback == true) add(stringResource(R.string.align_result_fallback))
      addAll(result.warnings)
    }

  Column(modifier = modifier.fillMaxWidth()) {
    HepaiNotice(
      text = stringResource(R.string.align_result_status),
      tone = HepaiNoticeTone.Info,
    )
    Spacer(Modifier.height(14.dp))

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
      ResultMetric(stringResource(R.string.align_result_summary_mode), modeLabel)
      ResultMetric(
        stringResource(R.string.align_result_duration),
        formatPreciseTime(result.referenceEndMs - result.referenceStartMs),
      )
      val practiceDuration = result.practiceEndMs - result.practiceStartMs
      val referenceDuration = result.referenceEndMs - result.referenceStartMs
      if (practiceDuration != referenceDuration) {
        ResultMetric("线性对齐", String.format(Locale.ROOT, "%.2f s → %.2f s · %.2f×",
          practiceDuration / 1000.0, referenceDuration / 1000.0, practiceDuration.toDouble() / referenceDuration))
      }
      if (result.timingMode == AlignmentTimingMode.Smooth && timing != null) {
        ResultMetric(
          stringResource(R.string.align_result_speed_label),
          String.format(Locale.ROOT, "%.2f× – %.2f×", timing.minSpeed, timing.maxSpeed),
        )
      }
      ResultMetric(stringResource(R.string.align_result_demo_detection), formatRate(result.referenceQuality))
      ResultMetric(stringResource(R.string.align_result_practice_detection), formatRate(result.practiceQuality))
    }

    if (warnings.isNotEmpty()) {
      Spacer(Modifier.height(18.dp))
      Text(
        text = stringResource(R.string.align_result_warnings),
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.semantics { heading() },
      )
      Spacer(Modifier.height(8.dp))
      warnings.forEachIndexed { index, warning ->
        HepaiNotice(text = warning, tone = HepaiNoticeTone.Warning)
        if (index != warnings.lastIndex) Spacer(Modifier.height(8.dp))
      }
    }

    Spacer(Modifier.height(18.dp))
    MappingSection(result = result, modeLabel = modeLabel)
    Spacer(Modifier.height(16.dp))
    TechnicalDetails(result = result, modeLabel = modeLabel)
  }
}

@Composable
private fun ResultMetric(label: String, value: String) {
  Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(label, modifier = Modifier.weight(1f), color = HepaiColors.Muted, fontSize = 14.sp)
    Text(value, color = MaterialTheme.colorScheme.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
  }
}

@Composable
private fun MappingSection(
  result: ModelAlignmentResult,
  modeLabel: String,
) {
  val hasMapping =
    result.mappingReferenceSeconds.size >= 2 &&
      result.mappingReferenceSeconds.size == result.mappingPracticeSeconds.size
  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = stringResource(R.string.align_result_mapping_title),
      color = MaterialTheme.colorScheme.onBackground,
      fontSize = 14.sp,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.semantics { heading() },
    )
    if (result.timingMode == AlignmentTimingMode.Smooth && hasMapping) {
      Spacer(Modifier.height(8.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        CurveLegend(
          color = HepaiColors.Accent,
          text = stringResource(R.string.align_curve_smooth),
          dashed = false,
        )
        Spacer(Modifier.width(14.dp))
        CurveLegend(
          color = HepaiColors.Subtle,
          text = stringResource(R.string.align_curve_raw),
          dashed = true,
        )
      }
    }
    if (!hasMapping) {
      Spacer(Modifier.height(8.dp))
      Text(
        text = stringResource(R.string.align_result_no_mapping),
        color = HepaiColors.Muted,
        fontSize = 12.sp,
        lineHeight = 18.sp,
      )
      return
    }

    Spacer(Modifier.height(8.dp))
    Text(
      text = stringResource(R.string.align_axis_practice),
      color = HepaiColors.Muted,
      fontSize = 11.sp,
    )
    Spacer(Modifier.height(6.dp))
    val curveDescription =
      stringResource(
        R.string.align_curve_description,
        formatPreciseTime(result.referenceStartMs),
        formatPreciseTime(result.referenceEndMs),
        formatPreciseTime(result.practiceStartMs),
        formatPreciseTime(result.practiceEndMs),
      )
    LumoCard(
      modifier = Modifier.fillMaxWidth(),
      border = BorderStroke(1.dp, HepaiColors.Line),
    ) {
      MappingCurve(
        result = result,
        description = curveDescription,
        modifier =
          Modifier.fillMaxWidth()
            .height(148.dp)
            .padding(10.dp)
      )
    }
    Spacer(Modifier.height(6.dp))
    Row(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = stringResource(R.string.align_axis_reference),
        color = HepaiColors.Muted,
        fontSize = 11.sp,
      )
      Spacer(Modifier.weight(1f))
      Text(
        text =
          "${formatPreciseTime(result.referenceStartMs)} – " +
            formatPreciseTime(result.referenceEndMs),
        color = HepaiColors.Muted,
        fontSize = 11.sp,
        fontFamily = FontFamily.Monospace,
      )
    }
  }
}

@Composable
private fun TechnicalDetails(
  result: ModelAlignmentResult,
  modeLabel: String,
) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  val stateText =
    stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
  Column(modifier = Modifier.fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = 48.dp)
          .clickable { expanded = !expanded }
          .semantics {
            role = Role.Button
            stateDescription = stateText
          },
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.align_result_technical_details),
          color = MaterialTheme.colorScheme.onBackground,
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          modifier = Modifier.semantics { heading() },
        )
        Text(
          text = stringResource(R.string.align_result_technical_summary),
          color = HepaiColors.Muted,
          fontSize = 12.sp,
        )
      }
      Icon(
        painter = painterResource(R.drawable.ic_chevron_down),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.size(18.dp).rotate(if (expanded) 180f else 0f),
      )
    }
    if (expanded) {
      Spacer(Modifier.height(6.dp))
      Column(modifier = Modifier.fillMaxWidth()) {
        ResultLine(resultMirrorText(result))
        ResultLine(stringResource(R.string.align_result_mode, modeLabel))
        ResultLine(stringResource(R.string.align_result_fps, result.fps))
        ResultLine(
          stringResource(
            R.string.align_result_cost,
            String.format(Locale.US, "%.3f", result.cost),
          )
        )
        ResultLine(
          stringResource(
            R.string.align_result_detection,
            formatRate(result.referenceQuality),
            formatRate(result.practiceQuality),
          )
        )
        ResultLine(
          stringResource(
            R.string.align_result_elapsed,
            String.format(Locale.US, "%.1f", result.elapsedMs / 1000.0),
          )
        )
        ResultLine(
          stringResource(
            R.string.align_result_ranges,
            formatPreciseTime(result.referenceStartMs),
            formatPreciseTime(result.referenceEndMs),
            formatPreciseTime(result.practiceStartMs),
            formatPreciseTime(result.practiceEndMs),
          )
        )
        val timing = result.timing
        if (result.timingMode == AlignmentTimingMode.Smooth && timing != null) {
          ResultLine(
            stringResource(
              R.string.align_result_timing_policy,
              (result.timingPolicy.minRate * 100).roundToInt(),
              (result.timingPolicy.maxRate * 100).roundToInt(),
              String.format(Locale.US, "%.2f", result.timingPolicy.maxRateChange),
            )
          )
          ResultLine(
            stringResource(
              R.string.align_result_timing_summary,
              String.format(Locale.US, "%.2f", timing.averageRate),
              String.format(Locale.US, "%.2f", timing.minSpeed),
              String.format(Locale.US, "%.2f", timing.maxSpeed),
            )
          )
          val limitsText =
            if (timing.issues.isEmpty()) {
              stringResource(R.string.align_result_no_speed_limits)
            } else {
              stringResource(R.string.align_result_speed_limited_segments, timing.issues.size)
            }
          ResultLine(
            stringResource(
              R.string.align_result_timing_offset,
              String.format(Locale.US, "%.3f", timing.maxOffsetSeconds),
              limitsText,
            )
          )
          if (timing.fallback) {
            ResultLine(stringResource(R.string.align_result_fallback))
          }
        }
      }
    }
  }
}

@Composable
private fun MappingCurve(
  result: ModelAlignmentResult,
  description: String,
  modifier: Modifier = Modifier,
) {
  val referenceSpan = (result.referenceEndMs - result.referenceStartMs).coerceAtLeast(1L)
  val practiceSpan = (result.practiceEndMs - result.practiceStartMs).coerceAtLeast(1L)
  val referenceStart = result.referenceStartMs / 1000.0
  val practiceStart = result.practiceStartMs / 1000.0
  Canvas(modifier = modifier.semantics { contentDescription = description }) {
    val left = 4.dp.toPx()
    val right = size.width - 4.dp.toPx()
    val top = 4.dp.toPx()
    val bottom = size.height - 4.dp.toPx()
    val lineColor = HepaiColors.VideoLineSubtle
    drawLine(lineColor, Offset(left, bottom), Offset(right, bottom), 1.dp.toPx())
    drawLine(lineColor, Offset(left, top), Offset(left, bottom), 1.dp.toPx())

    fun mappingPath(reference: List<Double>, practice: List<Double>): Path? {
      val count = minOf(reference.size, practice.size)
      if (count < 2) return null
      val path = Path()
      for (index in 0 until count) {
        val x =
          (((reference[index] - referenceStart) * 1000.0) / referenceSpan)
            .coerceIn(0.0, 1.0)
            .toFloat()
        val y =
          (1.0 -
              (((practice[index] - practiceStart) * 1000.0) / practiceSpan)
                .coerceIn(0.0, 1.0))
            .toFloat()
        val point =
          Offset(
            x = left + x * (right - left),
            y = top + y * (bottom - top),
          )
        if (index == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
      }
      return path
    }

    if (result.timingMode == AlignmentTimingMode.Smooth) {
      mappingPath(result.rawMappingReferenceSeconds, result.rawMappingPracticeSeconds)?.let { raw ->
        drawPath(
          path = raw,
          color = HepaiColors.Subtle,
          style =
            Stroke(
              width = 1.2.dp.toPx(),
              pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
            ),
        )
      }
    }
    mappingPath(result.mappingReferenceSeconds, result.mappingPracticeSeconds)?.let { path ->
      drawPath(
        path = path,
        color = HepaiColors.Accent,
        style = Stroke(width = 2.dp.toPx()),
      )
    }
  }
}

@Composable
private fun CurveLegend(
  color: Color,
  text: String,
  dashed: Boolean,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Canvas(modifier = Modifier.width(16.dp).height(4.dp)) {
      drawLine(
        color = color,
        start = Offset(0f, size.height / 2f),
        end = Offset(size.width, size.height / 2f),
        strokeWidth = 2.dp.toPx(),
        pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(4f, 4f)) else null,
      )
    }
    Spacer(Modifier.width(6.dp))
    Text(
      text = text,
      color = HepaiColors.Muted,
      fontSize = 11.sp,
    )
  }
}

@Composable
private fun ResultLine(text: String) {
  Text(
    text = text,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize = 12.sp,
    lineHeight = 20.sp,
  )
}

@Composable
private fun resultMirrorText(result: ModelAlignmentResult): String {
  val mirroredLabel =
    stringResource(
      if (result.mirrored) R.string.align_params_mirror_yes else R.string.align_params_mirror_no
    )
  return if (result.mirrorMode == "auto") {
    stringResource(R.string.align_result_mirror_auto, mirroredLabel)
  } else {
    stringResource(R.string.align_result_mirror_mode, mirroredLabel)
  }
}

private fun formatRate(quality: ModelAlignmentQuality): String =
  if (quality.detectionRate.isNaN()) {
    "—"
  } else {
    String.format(Locale.US, "%.0f%%", quality.detectionRate * 100)
  }
