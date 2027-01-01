package com.hepai.mobile.ui.align

import androidx.compose.foundation.BorderStroke
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.AlignmentSettings
import com.hepai.mobile.R
import com.hepai.mobile.engine.AlignmentStage
import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import com.hepai.mobile.engine.AlignmentFallback
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.ui.components.HepaiNotice
import com.hepai.mobile.ui.components.HepaiNoticeTone
import com.hepai.mobile.ui.components.HepaiOptionPill
import com.hepai.mobile.ui.components.HepaiPillAction
import com.hepai.mobile.ui.components.HepaiSheetActions
import com.hepai.mobile.ui.components.HepaiSheetHandle
import com.hepai.mobile.ui.components.HepaiSheetHeader
import com.hepai.mobile.ui.components.HepaiTextButton
import com.hepai.mobile.ui.lumo.components.Slider as LumoSlider
import com.hepai.mobile.ui.lumo.components.progressindicators.CircularProgressIndicator as LumoCircularProgressIndicator
import com.hepai.mobile.ui.theme.HepaiColors
import java.util.Locale
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlignmentParameterSheet(
  initialSettings: AlignmentSettings,
  onSettingsChange: (AlignmentSettings) -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  var settings by remember(initialSettings) { mutableStateOf(initialSettings) }
  val autoLabel = stringResource(R.string.align_params_mirror_auto)
  val noLabel = stringResource(R.string.align_params_mirror_no)
  val yesLabel = stringResource(R.string.align_params_mirror_yes)
  val mirrorOptions = listOf("auto" to autoLabel, "no" to noLabel, "yes" to yesLabel)
  var advancedExpanded by rememberSaveable { mutableStateOf(false) }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = HepaiColors.Panel,
    contentColor = MaterialTheme.colorScheme.onBackground,
    tonalElevation = 0.dp,
    scrimColor = HepaiColors.Scrim,
    dragHandle = { HepaiSheetHandle() },
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      HepaiSheetHeader(
        title = stringResource(R.string.align_params_title),
        onClose = onDismiss,
      )
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
      ) {
        TimingModeCard(
          title = stringResource(R.string.align_timing_smooth),
          description = stringResource(R.string.align_timing_smooth_hint),
          selected = settings.timingMode == AlignmentTimingMode.Smooth,
          onClick = { settings = settings.withTimingMode(AlignmentTimingMode.Smooth) },
        )
        Spacer(Modifier.height(12.dp))
        TimingModeCard(
          title = stringResource(R.string.align_timing_precise),
          description = stringResource(R.string.align_timing_precise_hint),
          selected = settings.timingMode == AlignmentTimingMode.Precise,
          onClick = { settings = settings.withTimingMode(AlignmentTimingMode.Precise) },
        )

        Spacer(Modifier.height(12.dp))
        AdvancedToggle(
          expanded = advancedExpanded,
          onClick = { advancedExpanded = !advancedExpanded },
        )
        if (advancedExpanded) {
          Spacer(Modifier.height(18.dp))
          ParameterLabel(stringResource(R.string.align_params_mirror))
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            mirrorOptions.forEach { (key, label) ->
              HepaiOptionPill(
                label = label,
                selected = settings.mirror == key,
                modifier = Modifier.weight(1f),
                onClick = { settings = settings.withMirror(key) },
              )
            }
          }

          Spacer(Modifier.height(16.dp))
          ParameterLabel(stringResource(R.string.align_params_fps))
          Spacer(Modifier.height(8.dp))
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            listOf(5, 10, 15).forEach { option ->
              HepaiOptionPill(
                label = stringResource(R.string.align_fps_value, option),
                selected = settings.fps == option,
                modifier = Modifier.weight(1f),
                onClick = { settings = settings.withFps(option) },
              )
            }
          }

          if (settings.timingMode == AlignmentTimingMode.Smooth) {
            Spacer(Modifier.height(16.dp))
            TimingPolicyControls(
              policy = settings.timingPolicy,
              onPolicyChange = { settings = settings.withTimingPolicy(it) },
            )
          }
        }
        Spacer(Modifier.height(18.dp))
      }

      HepaiSheetActions {
        HepaiTextButton(
          text = stringResource(R.string.align_settings_defaults),
          onClick = { settings = AlignmentSettings() },
          leadingIcon = {
            Icon(
              painter = painterResource(R.drawable.ic_reset),
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(16.dp),
            )
          },
          contentPadding = PaddingValues(horizontal = 4.dp, vertical = 12.dp),
        )
        Spacer(Modifier.weight(1f))
        HepaiPillAction(
          text = stringResource(R.string.align_settings_done),
          onClick = {
            onSettingsChange(settings)
            onDismiss()
          },
        )
      }
    }
  }
}

@Composable
private fun TimingModeCard(
  title: String,
  description: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().semantics { this.selected = selected },
    shape = RoundedCornerShape(15.dp),
    color = if (selected) HepaiColors.Accent.copy(alpha = .05f) else HepaiColors.Slot,
    border = if (selected) BorderStroke(1.dp, HepaiColors.Accent.copy(alpha = .48f)) else null,
  ) {
    Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) {
        Text(
          title,
          fontSize = 15.sp,
          fontWeight = FontWeight.SemiBold,
          color = if (selected) HepaiColors.Accent else MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(4.dp))
        Text(description, fontSize = 13.sp, color = HepaiColors.Muted)
      }
      if (selected) {
        Spacer(Modifier.width(8.dp))
        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(19.dp), tint = HepaiColors.Accent)
      }
    }
  }
}

@Composable
private fun AdvancedToggle(
  expanded: Boolean,
  onClick: () -> Unit,
) {
  val stateText =
    stringResource(if (expanded) R.string.state_expanded else R.string.state_collapsed)
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = 48.dp)
        .clip(RoundedCornerShape(12.dp))
        .clickable(onClick = onClick)
        .semantics {
          role = Role.Button
          stateDescription = stateText
        },
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      text = stringResource(R.string.align_params_advanced),
      color = HepaiColors.Muted,
      fontSize = 14.sp,
      fontWeight = FontWeight.Medium,
    )
    Spacer(Modifier.weight(1f))
    Icon(
      painter = painterResource(
        if (expanded) R.drawable.ic_chevron_down else R.drawable.ic_chevron_right
      ),
      contentDescription = null,
      tint = HepaiColors.Muted,
      modifier = Modifier.size(18.dp),
    )
  }
}

@Composable
private fun TimingPolicyControls(
  policy: AlignmentTimingPolicy,
  onPolicyChange: (AlignmentTimingPolicy) -> Unit,
) {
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
      fontSize = 12.sp,
    )
  }
  LumoSlider(
    value = speedDeltaPercent(policy),
    onValueChange = { percent ->
      val rounded = (percent / SPEED_DELTA_STEP_PERCENT).roundToInt() * SPEED_DELTA_STEP_PERCENT
      val delta = rounded.coerceIn(SPEED_DELTA_MIN_PERCENT, SPEED_DELTA_MAX_PERCENT) / 100.0
      onPolicyChange(
        policy.copy(
          minRate = roundPolicyValue((1.0 - delta).toFloat()),
          maxRate = roundPolicyValue((1.0 + delta).toFloat()),
        )
      )
    },
    valueRange = SPEED_DELTA_MIN_PERCENT.toFloat()..SPEED_DELTA_MAX_PERCENT.toFloat(),
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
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
      fontSize = 12.sp,
    )
  }
  LumoSlider(
    value = policy.maxRateChange.toFloat(),
    onValueChange = { value ->
      onPolicyChange(policy.copy(maxRateChange = roundPolicyValue(value.coerceIn(0.1f, 2f))))
    },
    valueRange = 0.1f..2f,
    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
  )
}

private const val SPEED_DELTA_MIN_PERCENT = 5
private const val SPEED_DELTA_MAX_PERCENT = 50
private const val SPEED_DELTA_STEP_PERCENT = 5

/** 原型用一个滑块同时调节上下限：20% → 80%–120%，10% → 90%–110%。 */
private fun speedDeltaPercent(policy: AlignmentTimingPolicy): Float {
  val delta = maxOf(1.0 - policy.minRate, policy.maxRate - 1.0)
  val rounded = ((delta * 100.0) / SPEED_DELTA_STEP_PERCENT).roundToInt() * SPEED_DELTA_STEP_PERCENT
  return rounded.coerceIn(SPEED_DELTA_MIN_PERCENT, SPEED_DELTA_MAX_PERCENT).toFloat()
}

private fun roundPolicyValue(value: Float): Double =
  ((value * 100f).roundToInt() / 100.0).coerceIn(0.1, 3.0)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ModelAlignmentSheet(
  state: ModelAlignmentState,
  onDismiss: () -> Unit,
  onRetry: () -> Unit,
) {
  if (state is ModelAlignmentState.Idle || state is ModelAlignmentState.Running) return
  val sheetState = rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = HepaiColors.Panel,
    contentColor = MaterialTheme.colorScheme.onBackground,
    tonalElevation = 0.dp,
    scrimColor = HepaiColors.Scrim,
    dragHandle = { HepaiSheetHandle() },
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      when (state) {
        is ModelAlignmentState.Completed -> {
          HepaiSheetHeader(
            title = stringResource(R.string.align_result_title),
            onClose = onDismiss,
          )
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
          ) {
            ModelAlignmentResultContent(result = state.result)
            Spacer(Modifier.height(8.dp))
          }
          HepaiSheetActions {
            Spacer(Modifier.weight(1f))
            HepaiTextButton(
              text = stringResource(R.string.align_result_back),
              onClick = onDismiss,
            )
            Spacer(Modifier.weight(1f))
          }
        }

        is ModelAlignmentState.Failed -> {
          HepaiSheetHeader(title = stringResource(R.string.align_failed_title))
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
          ) {
            HepaiNotice(
              text = state.message,
              tone = HepaiNoticeTone.Error,
              modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.height(14.dp))
            Text(
              text = stringResource(R.string.align_failed_guide),
              color = HepaiColors.Muted,
              fontSize = 13.sp,
              lineHeight = 20.sp,
            )
            Spacer(Modifier.height(8.dp))
          }
          HepaiSheetActions {
            HepaiTextButton(
              text = stringResource(R.string.align_failed_retry),
              onClick = onRetry,
            )
            Spacer(Modifier.weight(1f))
            HepaiPillAction(
              text = stringResource(R.string.align_failed_back),
              onClick = onDismiss,
            )
          }
        }

        is ModelAlignmentState.Running, ModelAlignmentState.Idle -> Unit
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AlignmentProgressScreen(
  state: ModelAlignmentState.Running,
  linearRate: Double?,
  onCancelConfirmed: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var confirmCancel by rememberSaveable { mutableStateOf(false) }
  BackHandler(enabled = !confirmCancel) { confirmCancel = true }
  val progress = state.progress.coerceIn(0f, 1f)
  val colors = MaterialTheme.colorScheme

  BoxWithConstraints(modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
    val ringSize = if (maxHeight < 590.dp) 136.dp else 180.dp
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 6.dp)) {
      Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        Column(
          modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
            LumoCircularProgressIndicator(
              progress = progress,
              modifier = Modifier.fillMaxSize(),
              color = HepaiColors.Accent,
              trackColor = HepaiColors.ProgressTrack,
              strokeWidth = 6.dp,
            )
            Text(
              text = stringResource(R.string.align_progress_percent, (progress * 100).roundToInt()),
              color = colors.onBackground,
              fontSize = 42.sp,
              fontWeight = FontWeight.Bold,
            )
          }
          Spacer(Modifier.height(30.dp))
          Text(
            text = stringResource(R.string.align_running_title),
            color = colors.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
          )
          Spacer(Modifier.height(6.dp))
          Text(stringResource(R.string.align_running_hint), color = HepaiColors.Muted, fontSize = 14.sp)
          state.fallback?.let { fallback ->
            Spacer(Modifier.height(8.dp))
            Text(
              text =
                stringResource(
                  when (fallback) {
                    AlignmentFallback.SequentialDecode -> R.string.align_fallback_decode
                    AlignmentFallback.GpuInference -> R.string.align_fallback_gpu
                  }
                ),
              color = HepaiColors.Accent,
              fontSize = 13.sp,
            )
          }
          Spacer(Modifier.height(24.dp))
          Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            AlignmentStage.entries.forEach { stage ->
              val label = when (stage) {
                AlignmentStage.ReferencePose -> stringResource(R.string.align_stage_reference)
                AlignmentStage.PracticePose -> if (linearRate != null && linearRate != 1.0) {
                  stringResource(R.string.align_stage_linear, String.format(Locale.ROOT, "%.2f", linearRate))
                } else stringResource(R.string.align_stage_practice)
                AlignmentStage.Match -> stringResource(R.string.align_stage_map)
                AlignmentStage.Timing -> stringResource(R.string.align_stage_apply)
              }
              AlignmentStepRow(
                label = label,
                done = stage < state.stage,
                active = stage == state.stage,
              )
            }
          }
        }
      }
      HepaiTextButton(
        text = stringResource(R.string.align_cancel_confirm_action),
        onClick = { confirmCancel = true },
        modifier = Modifier.align(Alignment.CenterHorizontally),
      )
    }
  }

  if (confirmCancel) {
    ModalBottomSheet(
      onDismissRequest = { confirmCancel = false },
      sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
      ),
      shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
      containerColor = HepaiColors.Panel,
      tonalElevation = 0.dp,
      scrimColor = HepaiColors.Scrim,
      dragHandle = { HepaiSheetHandle() },
    ) {
      HepaiSheetHeader(
        title = stringResource(R.string.align_cancel_confirm_title),
        onClose = { confirmCancel = false },
      )
      Text(
        text = stringResource(R.string.align_cancel_confirm_body),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
        fontSize = 14.sp,
        color = HepaiColors.Muted,
      )
      HepaiSheetActions {
        HepaiTextButton(
          text = stringResource(R.string.align_cancel_yes),
          onClick = onCancelConfirmed,
        )
        Spacer(Modifier.weight(1f))
        HepaiPillAction(
          text = stringResource(R.string.align_cancel_confirm_keep),
          onClick = { confirmCancel = false },
        )
      }
    }
  }
}

@Composable
private fun AlignmentStepRow(
  label: String,
  done: Boolean,
  active: Boolean,
) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier = Modifier.size(20.dp)
        .background(if (done) HepaiColors.Accent else Color.Transparent, CircleShape)
        .border(1.dp, if (done) HepaiColors.Accent else HepaiColors.ProgressTrack, CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      if (done) {
        Icon(painterResource(R.drawable.ic_check), null, Modifier.size(14.dp), tint = HepaiColors.AccentInk)
      }
    }
    Spacer(Modifier.width(9.dp))
    Text(
      text = label,
      color = when {
        active -> MaterialTheme.colorScheme.onBackground
        done -> HepaiColors.Accent
        else -> HepaiColors.Muted
      },
      fontSize = 14.sp,
    )
  }
}

@Composable
private fun ParameterLabel(text: String) {
  Text(
    text = text,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    fontSize = 13.sp,
    fontWeight = FontWeight.Medium,
  )
}
