package com.hepai.mobile.ui.align

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import com.hepai.mobile.engine.ModelAlignmentQuality
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.media.formatPreciseTime
import com.hepai.mobile.ui.components.HepaiPrimaryButton
import com.hepai.mobile.ui.lumo.HepaiLumoTheme
import com.hepai.mobile.ui.lumo.components.Button as LumoButton
import com.hepai.mobile.ui.lumo.components.ButtonVariant as LumoButtonVariant
import com.hepai.mobile.ui.lumo.components.Chip as LumoChip
import com.hepai.mobile.ui.lumo.components.RangeSlider as LumoRangeSlider
import com.hepai.mobile.ui.lumo.components.Slider as LumoSlider
import com.hepai.mobile.ui.lumo.components.Text as LumoText
import com.hepai.mobile.ui.lumo.components.card.Card as LumoCard
import com.hepai.mobile.ui.lumo.components.progressindicators.LinearProgressIndicator as LumoLinearProgressIndicator
import com.hepai.mobile.ui.theme.HepaiColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlignmentParameterSheet(
  fps: Int,
  mirror: String,
  timingMode: AlignmentTimingMode,
  timingPolicy: AlignmentTimingPolicy,
  ranges: AlignRanges,
  onFpsChange: (Int) -> Unit,
  onMirrorChange: (String) -> Unit,
  onTimingModeChange: (AlignmentTimingMode) -> Unit,
  onTimingPolicyChange: (AlignmentTimingPolicy) -> Unit,
  onDismiss: () -> Unit,
  onStart: () -> Unit,
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  val autoLabel = stringResource(R.string.align_params_mirror_auto)
  val noLabel = stringResource(R.string.align_params_mirror_no)
  val yesLabel = stringResource(R.string.align_params_mirror_yes)
  val mirrorOptions = listOf("auto" to autoLabel, "no" to noLabel, "yes" to yesLabel)

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = HepaiColors.Panel,
    contentColor = MaterialTheme.colorScheme.onBackground,
    tonalElevation = 0.dp,
    scrimColor = Color.Black.copy(alpha = 0.68f),
    dragHandle = { BottomSheetHandle() },
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 20.dp)
          .padding(bottom = 24.dp),
    ) {
      SheetEyebrow(stringResource(R.string.align_params_title))
      Spacer(Modifier.height(16.dp))

      ParameterLabel(stringResource(R.string.align_timing_mode))
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        OptionPill(
          label = stringResource(R.string.align_timing_smooth),
          selected = timingMode == AlignmentTimingMode.Smooth,
          modifier = Modifier.weight(1f),
          onClick = { onTimingModeChange(AlignmentTimingMode.Smooth) },
        )
        OptionPill(
          label = stringResource(R.string.align_timing_precise),
          selected = timingMode == AlignmentTimingMode.Precise,
          modifier = Modifier.weight(1f),
          onClick = { onTimingModeChange(AlignmentTimingMode.Precise) },
        )
      }
      Spacer(Modifier.height(6.dp))
      Text(
        text = stringResource(
          if (timingMode == AlignmentTimingMode.Smooth) R.string.align_timing_smooth_hint
          else R.string.align_timing_precise_hint
        ),
        color = HepaiColors.Muted,
        fontSize = 10.5.sp,
        lineHeight = 16.sp,
      )

      Spacer(Modifier.height(18.dp))
      ParameterLabel(stringResource(R.string.align_params_fps))
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        listOf(5, 10, 15).forEach { option ->
          OptionPill(
            label = stringResource(R.string.align_fps_value, option),
            selected = fps == option,
            modifier = Modifier.weight(1f),
            onClick = { onFpsChange(option) },
          )
        }
      }

      Spacer(Modifier.height(18.dp))
      ParameterLabel(stringResource(R.string.align_params_mirror))
      Spacer(Modifier.height(8.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        mirrorOptions.forEach { (key, label) ->
          OptionPill(
            label = label,
            selected = mirror == key,
            modifier = Modifier.weight(1f),
            onClick = { onMirrorChange(key) },
          )
        }
      }

      Spacer(Modifier.height(18.dp))
      TimingPolicyControls(
        mode = timingMode,
        policy = timingPolicy,
        onPolicyChange = onTimingPolicyChange,
      )
      Spacer(Modifier.height(18.dp))
      ParameterLabel(stringResource(R.string.align_params_ranges))
      Spacer(Modifier.height(6.dp))
      Text(
        text =
          stringResource(
            R.string.align_params_ranges_value,
            formatPreciseTime(ranges.reference.startMs),
            formatPreciseTime(ranges.reference.endMs),
            formatPreciseTime(ranges.practice.startMs),
            formatPreciseTime(ranges.practice.endMs),
          ),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        fontFamily = FontFamily.Monospace,
      )
      Spacer(Modifier.height(14.dp))
      Text(
        text = stringResource(R.string.align_params_note),
        color = HepaiColors.Muted,
        fontSize = 11.sp,
        lineHeight = 17.sp,
      )
      Spacer(Modifier.height(22.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        LumoButton(
          text = stringResource(R.string.align_close),
          variant = LumoButtonVariant.PrimaryGhost,
          onClick = onDismiss,
        )
        HepaiPrimaryButton(
          text = stringResource(R.string.align_start),
          onClick = onStart,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

@Composable
private fun TimingPolicyControls(
  mode: AlignmentTimingMode,
  policy: AlignmentTimingPolicy,
  onPolicyChange: (AlignmentTimingPolicy) -> Unit,
) {
  val smooth = mode == AlignmentTimingMode.Smooth
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    ParameterLabel(stringResource(R.string.align_timing_range))
    Spacer(Modifier.weight(1f))
    Text(
      text =
        stringResource(
          R.string.align_timing_range_value,
          (policy.minRate * 100).roundToInt(),
          (policy.maxRate * 100).roundToInt(),
        ),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize = 11.5.sp,
      fontFamily = FontFamily.Monospace,
    )
  }
  LumoRangeSlider(
    value = policy.minRate.toFloat()..policy.maxRate.toFloat(),
    onValueChange = { range ->
      onPolicyChange(
        policy.copy(
          minRate = roundPolicyValue(range.start.coerceIn(0.1f, 1f)),
          maxRate = roundPolicyValue(range.endInclusive.coerceIn(1f, 3f)),
        )
      )
    },
    valueRange = 0.1f..3f,
    enabled = smooth,
    modifier = Modifier.fillMaxWidth(),
  )
  Text(
    text = stringResource(R.string.align_timing_range_hint),
    color = HepaiColors.Faint,
    fontSize = 10.5.sp,
    lineHeight = 16.sp,
  )

  Spacer(Modifier.height(12.dp))
  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    ParameterLabel(stringResource(R.string.align_timing_change))
    Spacer(Modifier.weight(1f))
    Text(
      text =
        stringResource(
          R.string.align_timing_change_value,
          String.format(Locale.US, "%.2f", policy.maxRateChange),
        ),
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize = 11.5.sp,
      fontFamily = FontFamily.Monospace,
    )
  }
  LumoSlider(
    value = policy.maxRateChange.toFloat(),
    onValueChange = { value ->
      onPolicyChange(
        policy.copy(maxRateChange = roundPolicyValue(value.coerceIn(0.1f, 2f)))
      )
    },
    valueRange = 0.1f..2f,
    enabled = smooth,
    modifier = Modifier.fillMaxWidth(),
  )
  Text(
    text = stringResource(R.string.align_timing_change_hint),
    color = HepaiColors.Faint,
    fontSize = 10.5.sp,
    lineHeight = 16.sp,
  )

  Spacer(Modifier.height(4.dp))
  LumoButton(
    text = stringResource(R.string.align_timing_restore),
    variant = LumoButtonVariant.PrimaryGhost,
    enabled = smooth && policy != AlignmentTimingPolicy.Default,
    onClick = { onPolicyChange(AlignmentTimingPolicy.Default) },
  )
}

private fun roundPolicyValue(value: Float): Double =
  ((value * 100f).roundToInt() / 100.0).coerceIn(0.1, 3.0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelAlignmentSheet(
  state: ModelAlignmentState,
  onCancel: () -> Unit,
  onDismiss: () -> Unit,
) {
  if (state is ModelAlignmentState.Idle) return
  val running = state is ModelAlignmentState.Running
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  ModalBottomSheet(
    onDismissRequest = { if (running) onCancel() else onDismiss() },
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = HepaiColors.Panel,
    contentColor = MaterialTheme.colorScheme.onBackground,
    tonalElevation = 0.dp,
    scrimColor = Color.Black.copy(alpha = 0.68f),
    dragHandle = { BottomSheetHandle() },
  ) {
    when (state) {
      is ModelAlignmentState.Running ->
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 20.dp)
              .padding(bottom = 26.dp),
        ) {
          SheetEyebrow(stringResource(R.string.align_running_title))
          Spacer(Modifier.height(14.dp))
          Text(
            text = state.stage,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = stringResource(R.string.align_running_hint),
            color = HepaiColors.Muted,
            fontSize = 11.5.sp,
            lineHeight = 17.sp,
          )
          Spacer(Modifier.height(18.dp))
          LumoLinearProgressIndicator(
            progress = state.progress.coerceIn(0f, 1f),
            modifier = Modifier.fillMaxWidth(),
            color = HepaiColors.Accent,
            trackColor = HepaiColors.Line,
          )
          Spacer(Modifier.height(8.dp))
          Text(
            text = "${(state.progress.coerceIn(0f, 1f) * 100).toInt()}%",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 11.sp,
            fontFamily = FontFamily.Monospace,
            modifier = Modifier.align(Alignment.End),
          )
          Spacer(Modifier.height(18.dp))
          HepaiPrimaryButton(
            text = stringResource(R.string.align_cancel),
            onClick = onCancel,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      is ModelAlignmentState.Completed ->
        ModelAlignmentResultContent(
          result = state.result,
          onClose = onDismiss,
        )
      is ModelAlignmentState.Failed ->
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 20.dp)
              .padding(bottom = 26.dp),
        ) {
          SheetEyebrow(stringResource(R.string.align_failed_title))
          Spacer(Modifier.height(14.dp))
          Text(
            text = state.message,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 13.sp,
            lineHeight = 20.sp,
          )
          Spacer(Modifier.height(22.dp))
          HepaiPrimaryButton(
            text = stringResource(R.string.align_close),
            onClick = onDismiss,
            modifier = Modifier.fillMaxWidth(),
          )
        }
      ModelAlignmentState.Idle -> Unit
    }
  }
}

@Composable
private fun ModelAlignmentResultContent(
  result: ModelAlignmentResult,
  onClose: () -> Unit,
) {
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(bottom = 26.dp),
  ) {
    SheetEyebrow(stringResource(R.string.align_result_title))
    Spacer(Modifier.height(14.dp))
    ResultLine(resultMirrorText(result))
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
    ResultLine(
      stringResource(
        R.string.align_result_mode,
        stringResource(
          if (result.timingMode == AlignmentTimingMode.Smooth) R.string.align_timing_smooth
          else R.string.align_timing_precise
        ),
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
        Text(
          text = stringResource(R.string.align_result_fallback),
          color = HepaiColors.Practice,
          fontSize = 12.sp,
          lineHeight = 18.sp,
        )
      }
    }
    Spacer(Modifier.height(4.dp))
    Text(
      text = stringResource(R.string.align_result_preview_note),
      color = HepaiColors.Faint,
      fontSize = 10.5.sp,
      lineHeight = 16.sp,
    )

    if (result.mappingReferenceSeconds.size >= 2 &&
      result.mappingReferenceSeconds.size == result.mappingPracticeSeconds.size
    ) {
      Spacer(Modifier.height(18.dp))
      Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = stringResource(R.string.align_result_mapping_title),
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          fontSize = 11.5.sp,
          fontWeight = FontWeight.Medium,
        )
        if (result.timingMode == AlignmentTimingMode.Smooth) {
          Spacer(Modifier.weight(1f))
          CurveLegend(color = HepaiColors.Accent, text = stringResource(R.string.align_curve_smooth))
          Spacer(Modifier.width(10.dp))
          CurveLegend(
            color = Color.White.copy(alpha = 0.28f),
            text = stringResource(R.string.align_curve_raw),
          )
        }
      }
      Spacer(Modifier.height(8.dp))
      LumoCard(
        modifier = Modifier.fillMaxWidth(),
        border = BorderStroke(1.dp, HepaiColors.Line),
      ) {
        MappingCurve(
          result = result,
          modifier =
            Modifier.fillMaxWidth()
              .height(148.dp)
              .padding(10.dp),
        )
      }
      Spacer(Modifier.height(6.dp))
      Row(modifier = Modifier.fillMaxWidth()) {
        Text(
          text = stringResource(R.string.align_axis_reference),
          color = HepaiColors.Faint,
          fontSize = 9.5.sp,
        )
        Spacer(Modifier.weight(1f))
        Text(
          text =
            "${formatPreciseTime(result.referenceStartMs)} – " +
              formatPreciseTime(result.referenceEndMs),
          color = HepaiColors.Faint,
          fontSize = 9.5.sp,
          fontFamily = FontFamily.Monospace,
        )
      }
    }

    if (result.warnings.isNotEmpty()) {
      Spacer(Modifier.height(16.dp))
      Text(
        text = stringResource(R.string.align_result_warnings),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
      )
      Spacer(Modifier.height(4.dp))
      result.warnings.forEach { warning ->
        Text(
          text = "· $warning",
          color = HepaiColors.Muted,
          fontSize = 11.sp,
          lineHeight = 17.sp,
        )
      }
    }

    Spacer(Modifier.height(22.dp))
    HepaiPrimaryButton(
      text = stringResource(R.string.align_close),
      onClick = onClose,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun MappingCurve(
  result: ModelAlignmentResult,
  modifier: Modifier = Modifier,
) {
  val referenceSpan = (result.referenceEndMs - result.referenceStartMs).coerceAtLeast(1L)
  val practiceSpan = (result.practiceEndMs - result.practiceStartMs).coerceAtLeast(1L)
  val referenceStart = result.referenceStartMs / 1000.0
  val practiceStart = result.practiceStartMs / 1000.0
  Canvas(modifier = modifier) {
    val left = 4.dp.toPx()
    val right = size.width - 4.dp.toPx()
    val top = 4.dp.toPx()
    val bottom = size.height - 4.dp.toPx()
    val lineColor = Color.White.copy(alpha = 0.14f)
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
          color = Color.White.copy(alpha = 0.28f),
          style = Stroke(width = 1.2.dp.toPx()),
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
private fun CurveLegend(color: Color, text: String) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier =
        Modifier.width(12.dp)
          .height(2.dp)
          .background(color, RoundedCornerShape(1.dp))
    )
    Spacer(Modifier.width(4.dp))
    LumoText(
      text = text,
      color = HepaiColors.Faint,
      style = HepaiLumoTheme.typography.label2,
    )
  }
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

@Composable
private fun ResultLine(text: String) {
  Text(
    text = text,
    color = MaterialTheme.colorScheme.onBackground,
    fontSize = 12.5.sp,
    lineHeight = 20.sp,
  )
}

@Composable
private fun SheetEyebrow(text: String) {
  Text(
    text = text,
    color = HepaiColors.Muted,
    fontSize = 10.sp,
    fontWeight = FontWeight.SemiBold,
    letterSpacing = 1.8.sp,
  )
}

@Composable
private fun ParameterLabel(text: String) {
  Text(
    text = text,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize = 11.5.sp,
    fontWeight = FontWeight.Medium,
  )
}

@Composable
private fun OptionPill(
  label: String,
  selected: Boolean,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  LumoChip(
    selected = selected,
    onClick = onClick,
    modifier = modifier,
    label = {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        LumoText(text = label, style = HepaiLumoTheme.typography.label2)
      }
    },
  )
}

@Composable
private fun BottomSheetHandle() {
  Box(
    modifier =
      Modifier.padding(top = 10.dp, bottom = 14.dp)
        .width(34.dp)
        .height(4.dp)
        .clip(RoundedCornerShape(2.dp))
        .background(HepaiColors.Faint),
  )
}
