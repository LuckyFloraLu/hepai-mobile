package com.hepai.mobile.ui.import

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.media.formatDuration
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.metaSummary
import com.hepai.mobile.ui.components.HepaiNotice
import com.hepai.mobile.ui.components.HepaiNoticeTone
import com.hepai.mobile.ui.components.HepaiPillAction
import com.hepai.mobile.ui.components.HepaiSheetActions
import com.hepai.mobile.ui.components.HepaiSheetHandle
import com.hepai.mobile.ui.components.HepaiSheetHeader
import com.hepai.mobile.ui.components.HepaiTextButton
import com.hepai.mobile.ui.components.dashedRoundedBorder
import com.hepai.mobile.ui.components.fullLabelRes
import com.hepai.mobile.ui.components.pickSubtitleRes
import com.hepai.mobile.ui.components.pickTitleRes
import com.hepai.mobile.ui.lumo.components.card.Card as LumoCard
import com.hepai.mobile.ui.lumo.components.card.CardDefaults as LumoCardDefaults
import com.hepai.mobile.ui.lumo.components.progressindicators.CircularProgressIndicator as LumoCircularProgressIndicator
import com.hepai.mobile.ui.theme.HepaiColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSheet(
  draft: ImportDraft,
  mode: ImportSheetMode,
  originalDraft: ImportDraft,
  failedRoles: Set<MediaRole>,
  onPickReference: () -> Unit,
  onPickPractice: () -> Unit,
  onSwap: () -> Unit,
  onReuseReference: (() -> Unit)?,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val isReplacing = mode == ImportSheetMode.Replace
  val isAgain = mode == ImportSheetMode.Again
  val mediaChanged = isReplacing && draft.mediaChangedFrom(originalDraft)
  val separate = !draft.isBusy && draft.ready?.differentDurations == true && (!isReplacing || mediaChanged)
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  val scope = rememberCoroutineScope()

  // 先播完收起动画，再把状态切走，避免抽屉凭空消失。
  fun hideThen(action: () -> Unit) {
    scope.launch { sheetState.hide() }.invokeOnCompletion {
      if (!sheetState.isVisible) action()
    }
  }

  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = HepaiColors.Panel,
    contentColor = colors.onBackground,
    tonalElevation = 0.dp,
    scrimColor = HepaiColors.Scrim,
    dragHandle = { HepaiSheetHandle() },
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      HepaiSheetHeader(
        title =
          stringResource(
            when (mode) {
              ImportSheetMode.New -> R.string.import_title
              ImportSheetMode.Replace -> R.string.import_title_replace
              ImportSheetMode.Again -> R.string.import_again_title
            }
          ),
        onClose = { hideThen(onDismiss) },
      )

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
      ) {
        if (mediaChanged) {
          Spacer(Modifier.height(12.dp))
          HepaiNotice(
            text = stringResource(R.string.import_replace_warning),
            tone = HepaiNoticeTone.Warning,
          )
        }

        MediaSlotCard(
          role = MediaRole.Reference,
          state = draft.reference,
          enabled = !draft.isBusy,
          failed = MediaRole.Reference in failedRoles,
          onClick = onPickReference,
        )
        if (MediaRole.Reference in failedRoles) {
          Spacer(Modifier.height(8.dp))
          HepaiNotice(
            text =
              stringResource(
                R.string.import_error_unreadable,
                stringResource(MediaRole.Reference.fullLabelRes),
              ),
            tone = HepaiNoticeTone.Error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
          )
        }
        Spacer(Modifier.height(10.dp))
        MediaSlotCard(
          role = MediaRole.Practice,
          state = draft.practice,
          enabled = !draft.isBusy,
          failed = MediaRole.Practice in failedRoles,
          onClick = onPickPractice,
        )
        if (MediaRole.Practice in failedRoles) {
          Spacer(Modifier.height(8.dp))
          HepaiNotice(
            text =
              stringResource(
                R.string.import_error_unreadable,
                stringResource(MediaRole.Practice.fullLabelRes),
              ),
            tone = HepaiNoticeTone.Error,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
          )
        }
        Spacer(Modifier.height(14.dp))
        if (draft.isBusy) ImportReadinessLine(draft = draft)
        Row(verticalAlignment = Alignment.Top) {
          Icon(
            painter = painterResource(R.drawable.ic_info),
            contentDescription = null,
            tint = HepaiColors.Muted,
            modifier = Modifier.size(14.dp),
          )
          Spacer(Modifier.width(7.dp))
          Text(
            text =
              stringResource(
                when {
                  separate -> R.string.import_linear_tip
                  isAgain -> R.string.import_again_note
                  else -> R.string.import_pair_tip
                }
              ),
            color = HepaiColors.Muted,
            fontSize = 13.sp,
            lineHeight = 18.sp,
          )
        }
        Spacer(Modifier.height(8.dp))
      }

      HepaiSheetActions {
        val ready = draft.isComplete && !draft.isBusy
        val nextLabel =
          when {
            isReplacing && !mediaChanged -> stringResource(R.string.import_return)
            isReplacing -> stringResource(R.string.import_apply_replace)
            separate -> stringResource(R.string.import_linear_next)
            else -> stringResource(R.string.import_next)
          }
        if (ready) {
          HepaiTextButton(
            text = stringResource(R.string.import_swap),
            onClick = onSwap,
          )
        } else if (onReuseReference != null) {
          HepaiTextButton(
            text = stringResource(R.string.import_reuse_reference),
            onClick = onReuseReference,
          )
        }
        Spacer(Modifier.weight(1f))
        HepaiPillAction(
          text = nextLabel,
          onClick = { hideThen(onConfirm) },
          enabled = ready,
          trailingIcon =
            if (isReplacing && !mediaChanged) {
              null
            } else {
              {
                Icon(
                  painter = painterResource(R.drawable.ic_chevron_right),
                  contentDescription = null,
                  tint = if (ready) HepaiColors.AccentInk else HepaiColors.AccentInk.copy(alpha = .55f),
                  modifier = Modifier.size(16.dp),
                )
              }
            },
        )
      }
    }
  }
}

@Composable
private fun ImportReadinessLine(draft: ImportDraft) {
  val readiness = draft.readiness
  val text =
    when (readiness) {
      ImportReadiness.Loading -> stringResource(R.string.import_ready_loading)
      ImportReadiness.Ready -> stringResource(R.string.import_ready_both)
      ImportReadiness.MissingBoth -> stringResource(R.string.import_ready_missing_both)
      ImportReadiness.MissingReference -> stringResource(R.string.import_ready_missing_reference)
      ImportReadiness.MissingPractice -> stringResource(R.string.import_ready_missing_practice)
    }
  val complete = readiness == ImportReadiness.Ready
  Row(verticalAlignment = Alignment.CenterVertically) {
    Box(
      modifier =
        Modifier.size(7.dp)
          .background(if (complete) HepaiColors.Accent else HepaiColors.Subtle, CircleShape)
    )
    Spacer(Modifier.width(8.dp))
    Text(
      text = text,
      color = if (complete) HepaiColors.Accent else HepaiColors.Muted,
      fontSize = 12.sp,
      fontWeight = if (complete) FontWeight.Medium else FontWeight.Normal,
    )
  }
}

@Composable
private fun MediaSlotCard(
  role: MediaRole,
  state: ImportSlotState,
  enabled: Boolean,
  failed: Boolean,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val accent = HepaiColors.Accent
  val filled = state.asset != null
  val borderColor =
    when {
      failed -> colors.error.copy(alpha = 0.55f)
      else -> HepaiColors.Line
    }

  LumoCard(
    onClick = onClick,
    enabled = enabled,
    shape = RoundedCornerShape(17.dp),
    modifier = Modifier.fillMaxWidth(),
    colors =
      LumoCardDefaults.cardColors(
        containerColor = HepaiColors.Slot,
        contentColor = colors.onBackground,
      ),
    border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.padding(14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(width = 65.dp, height = 76.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(HepaiColors.SlotThumb)
            .then(
              if (!filled && !state.isLoading) {
                Modifier.dashedRoundedBorder(HepaiColors.VideoLineSubtle, 12.dp)
              } else {
                Modifier
              }
            ),
        contentAlignment = Alignment.Center,
      ) {
        val thumbnail = state.asset?.thumbnail
        val bitmap = remember(thumbnail) { thumbnail?.asImageBitmap() }
        when {
          state.isLoading ->
            LumoCircularProgressIndicator(
              modifier = Modifier.size(20.dp),
              color = accent,
              trackColor = HepaiColors.Line,
            )
          bitmap != null ->
            Image(
              bitmap = bitmap,
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          else ->
            Icon(
              painter = painterResource(R.drawable.ic_plus),
              contentDescription = null,
              tint = HepaiColors.Accent,
              modifier = Modifier.size(22.dp),
            )
        }
      }
      Spacer(Modifier.width(12.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(role.pickTitleRes),
          color = colors.onBackground,
          fontSize = 16.sp,
          fontWeight = FontWeight.SemiBold,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
          text = state.asset?.let { "${it.displayName} · ${formatDuration(it.durationMs)}" }
            ?: stringResource(role.pickSubtitleRes),
          color = HepaiColors.Muted,
          fontSize = 13.sp,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(8.dp))
      Text(
        text =
          when {
            state.isLoading -> stringResource(R.string.slot_reading)
            failed -> stringResource(R.string.slot_action_retry)
            filled -> stringResource(R.string.slot_action_replace)
            else -> stringResource(R.string.slot_action_pick)
          },
        color =
          when {
            state.isLoading -> HepaiColors.Subtle
            failed -> colors.error
            else -> accent
          },
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
      )
    }
  }
}
