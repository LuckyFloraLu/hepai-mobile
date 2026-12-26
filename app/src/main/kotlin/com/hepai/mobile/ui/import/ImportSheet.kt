package com.hepai.mobile.ui.import

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.metaSummary
import com.hepai.mobile.ui.components.HepaiPrimaryButton
import com.hepai.mobile.ui.components.accentColor
import com.hepai.mobile.ui.components.fullLabelRes
import com.hepai.mobile.ui.components.overlineRes
import com.hepai.mobile.ui.components.pickSubtitleRes
import com.hepai.mobile.ui.components.pickTitleRes
import com.hepai.mobile.ui.lumo.components.card.Card as LumoCard
import com.hepai.mobile.ui.lumo.components.card.CardDefaults as LumoCardDefaults
import com.hepai.mobile.ui.lumo.components.progressindicators.CircularProgressIndicator as LumoCircularProgressIndicator
import com.hepai.mobile.ui.lumo.components.IconButton as LumoIconButton
import com.hepai.mobile.ui.lumo.components.IconButtonVariant as LumoIconButtonVariant
import com.hepai.mobile.ui.theme.HepaiColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportSheet(
  draft: ImportDraft,
  failedRole: MediaRole?,
  onPickReference: () -> Unit,
  onPickPractice: () -> Unit,
  onDismiss: () -> Unit,
  onConfirm: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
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
    scrimColor = Color.Black.copy(alpha = 0.68f),
    dragHandle = { BottomSheetHandle() },
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = 18.dp)
          .padding(bottom = 24.dp),
    ) {
      Row(verticalAlignment = Alignment.Top) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.import_eyebrow),
            color = HepaiColors.Muted,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.8.sp,
          )
          Spacer(Modifier.height(6.dp))
          Text(
            text = stringResource(R.string.import_title),
            color = colors.onBackground,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
          )
        }
        LumoIconButton(
          variant = LumoIconButtonVariant.Ghost,
          shape = CircleShape,
          onClick = { hideThen(onDismiss) },
        ) {
          Icon(
            painter = painterResource(R.drawable.ic_close),
            contentDescription = stringResource(R.string.close),
            tint = colors.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
          )
        }
      }
      Spacer(Modifier.height(2.dp))
      Text(
        text = stringResource(R.string.import_lead),
        color = HepaiColors.Muted,
        fontSize = 13.sp,
        lineHeight = 20.sp,
      )
      Spacer(Modifier.height(16.dp))

      MediaSlotCard(
        role = MediaRole.Reference,
        state = draft.reference,
        enabled = !draft.isBusy,
        onClick = onPickReference,
      )
      Spacer(Modifier.height(10.dp))
      MediaSlotCard(
        role = MediaRole.Practice,
        state = draft.practice,
        enabled = !draft.isBusy,
        onClick = onPickPractice,
      )

      failedRole?.let { role ->
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            painter = painterResource(R.drawable.ic_warning),
            contentDescription = null,
            tint = colors.error,
            modifier = Modifier.size(15.dp),
          )
          Spacer(Modifier.width(6.dp))
          Text(
            text = stringResource(R.string.import_error_unreadable, stringResource(role.fullLabelRes)),
            color = colors.error,
            fontSize = 12.sp,
            lineHeight = 17.sp,
          )
        }
      }

      Spacer(Modifier.height(14.dp))
      Text(
        text = stringResource(R.string.import_note),
        color = HepaiColors.Faint,
        fontSize = 11.5.sp,
        lineHeight = 17.sp,
      )
      Spacer(Modifier.height(14.dp))
      HepaiPrimaryButton(
        text = stringResource(R.string.import_next),
        onClick = { hideThen(onConfirm) },
        enabled = draft.isComplete && !draft.isBusy,
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Composable
private fun BottomSheetHandle() {
  Box(
    modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 14.dp),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.size(width = 38.dp, height = 4.dp).background(Color(0xFF3A414C), CircleShape)
    )
  }
}

@Composable
private fun MediaSlotCard(
  role: MediaRole,
  state: ImportSlotState,
  enabled: Boolean,
  onClick: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  val accent = role.accentColor
  val filled = state.asset != null

  LumoCard(
    onClick = onClick,
    enabled = enabled,
    modifier = Modifier.fillMaxWidth(),
    colors =
      LumoCardDefaults.cardColors(
        containerColor = HepaiColors.Slot,
        contentColor = colors.onBackground,
      ),
    border = BorderStroke(1.dp, if (filled) accent.copy(alpha = 0.32f) else HepaiColors.Line),
  ) {
    Row(
      modifier = Modifier.padding(10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
    Box(
      modifier =
        Modifier.size(width = 50.dp, height = 74.dp)
          .clip(RoundedCornerShape(10.dp))
          .background(HepaiColors.SlotThumb)
          .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(10.dp)),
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
            tint = HepaiColors.Muted,
            modifier = Modifier.size(22.dp),
          )
      }
    }
    Spacer(Modifier.width(12.dp))
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = stringResource(role.overlineRes),
        color = HepaiColors.Faint,
        fontSize = 9.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.5.sp,
      )
      Spacer(Modifier.height(3.dp))
      Text(
        text = state.asset?.displayName ?: stringResource(role.pickTitleRes),
        color = colors.onBackground,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(4.dp))
      Text(
        text = state.asset?.metaSummary() ?: stringResource(role.pickSubtitleRes),
        color = HepaiColors.Muted,
        fontSize = 11.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    Spacer(Modifier.width(8.dp))
    Text(
      text =
        when {
          state.isLoading -> stringResource(R.string.slot_reading)
          filled -> stringResource(R.string.slot_action_replace)
          else -> stringResource(R.string.slot_action_pick)
        },
      color = if (state.isLoading) HepaiColors.Faint else accent,
      fontSize = 12.sp,
      fontWeight = FontWeight.Medium,
    )
    }
  }
}
