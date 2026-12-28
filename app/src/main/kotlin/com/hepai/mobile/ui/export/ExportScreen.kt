package com.hepai.mobile.ui.export

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.ExportStage
import com.hepai.mobile.R
import com.hepai.mobile.ui.components.HepaiPillAction
import com.hepai.mobile.ui.components.HepaiSheetActions
import com.hepai.mobile.ui.components.HepaiSheetHandle
import com.hepai.mobile.ui.components.HepaiSheetHeader
import com.hepai.mobile.ui.components.HepaiTextButton
import com.hepai.mobile.ui.lumo.components.progressindicators.CircularProgressIndicator as LumoCircularProgressIndicator
import com.hepai.mobile.ui.theme.HepaiColors

/** 原型第 6 页：保存作品时的合成、混音、保存阶段。 */
@Composable
fun ExportScreen(
  progress: Float,
  stage: ExportStage,
  onCancelConfirmed: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var confirmCancel by rememberSaveable { mutableStateOf(false) }
  BackHandler(enabled = !confirmCancel) { confirmCancel = true }
  val safeProgress = progress.coerceIn(0f, 1f)
  val colors = MaterialTheme.colorScheme

  BoxWithConstraints(modifier.fillMaxSize().background(colors.background).safeDrawingPadding()) {
    val ringSize = if (maxHeight < 590.dp) 136.dp else 180.dp
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 6.dp)) {
      Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
        Column(
          modifier =
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 16.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          Box(Modifier.size(ringSize), contentAlignment = Alignment.Center) {
            LumoCircularProgressIndicator(
              progress = safeProgress,
              modifier = Modifier.fillMaxSize(),
              color = HepaiColors.Accent,
              trackColor = HepaiColors.ProgressTrack,
              strokeWidth = 6.dp,
            )
            Text(
              text = stringResource(R.string.align_progress_percent, (safeProgress * 100).toInt()),
              color = colors.onBackground,
              fontSize = 42.sp,
              fontWeight = FontWeight.Bold,
            )
          }
          Spacer(Modifier.height(30.dp))
          Text(
            text = stringResource(R.string.export_running_title),
            color = colors.onBackground,
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = stringResource(R.string.export_running_hint),
            color = HepaiColors.Muted,
            fontSize = 14.sp,
          )
          Spacer(Modifier.height(24.dp))
          Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            ExportStage.entries.forEach { item ->
              ExportStepRow(
                label = stringResource(
                  when (item) {
                    ExportStage.Composite -> R.string.export_stage_composite
                    ExportStage.Audio -> R.string.export_stage_audio
                    ExportStage.Save -> R.string.export_stage_save
                  }
                ),
                done = item < stage,
                active = item == stage,
              )
            }
          }
        }
      }
      HepaiTextButton(
        text = stringResource(R.string.export_cancel),
        onClick = { confirmCancel = true },
        modifier = Modifier.align(Alignment.CenterHorizontally),
      )
    }
  }

  if (confirmCancel) {
    ExportCancelSheet(
      onConfirm = {
        confirmCancel = false
        onCancelConfirmed()
      },
      onDismiss = { confirmCancel = false },
    )
  }
}

@Composable
private fun ExportStepRow(label: String, done: Boolean, active: Boolean) {
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier =
        Modifier.size(20.dp)
          .background(if (done) HepaiColors.Accent else androidx.compose.ui.graphics.Color.Transparent, CircleShape)
          .border(
            1.dp,
            if (done) HepaiColors.Accent else HepaiColors.ProgressTrack,
            CircleShape,
          ),
      contentAlignment = Alignment.Center,
    ) {
      if (done) {
        Icon(
          painterResource(R.drawable.ic_check),
          null,
          Modifier.size(14.dp),
          tint = HepaiColors.AccentInk,
        )
      }
    }
    Spacer(Modifier.width(9.dp))
    Text(
      text = label,
      color =
        when {
          active -> MaterialTheme.colorScheme.onBackground
          done -> HepaiColors.Accent
          else -> HepaiColors.Muted
        },
      fontSize = 14.sp,
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExportCancelSheet(
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = HepaiColors.Panel,
    tonalElevation = 0.dp,
    scrimColor = HepaiColors.Scrim,
    dragHandle = { HepaiSheetHandle() },
  ) {
    HepaiSheetHeader(
      title = stringResource(R.string.export_cancel_confirm_title),
      onClose = onDismiss,
    )
    Text(
      text = stringResource(R.string.export_cancel_confirm_body),
      modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
      fontSize = 14.sp,
      color = HepaiColors.Muted,
    )
    HepaiSheetActions {
      HepaiTextButton(
        text = stringResource(R.string.export_confirm_cancel),
        onClick = onConfirm,
      )
      Spacer(Modifier.weight(1f))
      HepaiPillAction(
        text = stringResource(R.string.export_keep),
        onClick = onDismiss,
      )
    }
  }
}
