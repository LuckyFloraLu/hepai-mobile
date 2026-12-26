package com.hepai.mobile.ui.align

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.hepai.mobile.engine.ModelAlignmentQuality
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.media.formatPreciseTime
import com.hepai.mobile.ui.components.HepaiPrimaryButton
import com.hepai.mobile.ui.theme.HepaiColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlignmentParameterSheet(
  fps: Int,
  mirror: String,
  ranges: AlignRanges,
  onFpsChange: (Int) -> Unit,
  onMirrorChange: (String) -> Unit,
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
        TextButton(onClick = onDismiss, modifier = Modifier.height(50.dp)) {
          Text(
            text = stringResource(R.string.align_close),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 13.sp,
          )
        }
        HepaiPrimaryButton(
          text = stringResource(R.string.align_start),
          onClick = onStart,
          modifier = Modifier.weight(1f),
        )
      }
    }
  }
}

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
          LinearProgressIndicator(
            progress = { state.progress.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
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
    Spacer(Modifier.height(4.dp))
    Text(
      text = stringResource(R.string.align_result_note),
      color = HepaiColors.Faint,
      fontSize = 10.5.sp,
      lineHeight = 16.sp,
    )

    if (result.mappingReferenceSeconds.size >= 2 &&
      result.mappingReferenceSeconds.size == result.mappingPracticeSeconds.size
    ) {
      Spacer(Modifier.height(18.dp))
      Text(
        text = stringResource(R.string.align_result_mapping_title),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        fontSize = 11.5.sp,
        fontWeight = FontWeight.Medium,
      )
      Spacer(Modifier.height(8.dp))
      MappingCurve(
        result = result,
        modifier =
          Modifier.fillMaxWidth()
            .height(148.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(HepaiColors.SlotThumb)
            .border(1.dp, HepaiColors.Line, RoundedCornerShape(14.dp))
            .padding(10.dp),
      )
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
    drawLine(lineColor, Offset(left, bottom), Offset(right, top), 1.dp.toPx())
    drawLine(lineColor, Offset(left, bottom), Offset(right, bottom), 1.dp.toPx())
    drawLine(lineColor, Offset(left, top), Offset(left, bottom), 1.dp.toPx())

    val path = Path()
    var started = false
    val count =
      minOf(result.mappingReferenceSeconds.size, result.mappingPracticeSeconds.size)
    for (index in 0 until count) {
      val x =
        (((result.mappingReferenceSeconds[index] - referenceStart) * 1000.0) /
          referenceSpan)
          .coerceIn(0.0, 1.0)
          .toFloat()
      val y =
        (1.0 -
            (((result.mappingPracticeSeconds[index] - practiceStart) * 1000.0) /
              practiceSpan)
              .coerceIn(0.0, 1.0))
          .toFloat()
      val point =
        Offset(
          x = left + x * (right - left),
          y = top + y * (bottom - top),
        )
      if (!started) {
        path.moveTo(point.x, point.y)
        started = true
      } else {
        path.lineTo(point.x, point.y)
      }
    }
    if (started) {
      drawPath(
        path = path,
        color = HepaiColors.Accent,
        style = Stroke(width = 2.dp.toPx()),
      )
    }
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
  Box(
    modifier =
      modifier
        .height(42.dp)
        .clip(RoundedCornerShape(12.dp))
        .background(if (selected) HepaiColors.Accent else HepaiColors.SlotThumb)
        .border(
          1.dp,
          if (selected) HepaiColors.Accent else HepaiColors.Line,
          RoundedCornerShape(12.dp),
        )
        .clickable(onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      color = if (selected) HepaiColors.AccentInk else MaterialTheme.colorScheme.onSurfaceVariant,
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium,
    )
  }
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
