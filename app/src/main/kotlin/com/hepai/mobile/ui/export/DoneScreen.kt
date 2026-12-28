package com.hepai.mobile.ui.export

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.ExportSummary
import com.hepai.mobile.ResultAudioSource
import com.hepai.mobile.R
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.formatDuration
import com.hepai.mobile.ui.components.HepaiPillAction
import com.hepai.mobile.ui.components.HepaiSheetActions
import com.hepai.mobile.ui.components.HepaiSheetHandle
import com.hepai.mobile.ui.components.HepaiSheetHeader
import com.hepai.mobile.ui.components.HepaiTextButton
import com.hepai.mobile.ui.theme.HepaiColors

/** 原型第 7 页：导出完成，可回首页、分享或保留示范与设置再练一次。 */
@Composable
fun DoneScreen(
  practice: VideoAsset?,
  export: ExportSummary,
  onHome: () -> Unit,
  onShareDemo: () -> Unit,
  onAgain: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showShare by rememberSaveable { mutableStateOf(false) }
  BackHandler(enabled = !showShare) { onHome() }
  val colors = MaterialTheme.colorScheme

  Column(
    modifier = modifier.fillMaxSize().background(colors.background).safeDrawingPadding(),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Column(
      modifier =
        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Spacer(Modifier.height(56.dp))
      Box {
        Box(
          modifier =
            Modifier.size(width = 154.dp, height = 240.dp)
              .clip(RoundedCornerShape(17.dp))
              .background(HepaiColors.Slot),
          contentAlignment = Alignment.Center,
        ) {
          val thumbnail = practice?.thumbnail
          if (thumbnail != null) {
            Image(
              bitmap = thumbnail.asImageBitmap(),
              contentDescription = null,
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            Icon(
              painterResource(R.drawable.ic_play),
              contentDescription = null,
              tint = HepaiColors.Muted,
              modifier = Modifier.size(32.dp),
            )
          }
        }
        Box(
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .offset(y = 25.dp)
              .size(50.dp)
              .background(colors.background, CircleShape)
              .padding(4.dp)
              .background(HepaiColors.Accent, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            painterResource(R.drawable.ic_check),
            contentDescription = null,
            tint = HepaiColors.AccentInk,
            modifier = Modifier.size(25.dp),
          )
        }
      }
      Spacer(Modifier.height(44.dp))
      Text(
        text = stringResource(R.string.export_done_title),
        color = colors.onBackground,
        fontSize = 26.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics { heading() },
      )
      Spacer(Modifier.height(10.dp))
      Text(
        text = stringResource(
          R.string.export_done_meta,
          export.quality.label,
          formatDuration(export.durationMs),
        ),
        color = HepaiColors.Muted,
        fontSize = 14.sp,
      )
      Spacer(Modifier.height(8.dp))
      Text(
        text = stringResource(R.string.export_done_notice),
        color = HepaiColors.Muted,
        fontSize = 13.sp,
        modifier = Modifier.padding(horizontal = 32.dp),
      )
      Spacer(Modifier.height(20.dp))
    }
    HorizontalDivider(color = HepaiColors.Line)
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 20.dp, vertical = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
      HepaiTextButton(
        text = stringResource(R.string.done_home),
        onClick = onHome,
        leadingIcon = {
          Icon(
            painterResource(R.drawable.ic_home),
            null,
            Modifier.size(17.dp),
          )
        },
      )
      HepaiTextButton(
        text = stringResource(R.string.done_share),
        onClick = { showShare = true },
        leadingIcon = {
          Icon(
            painterResource(R.drawable.ic_share),
            null,
            Modifier.size(17.dp),
          )
        },
      )
      Spacer(Modifier.weight(1f))
      HepaiPillAction(
        text = stringResource(R.string.done_again),
        onClick = onAgain,
        leadingIcon = {
          Icon(
            painterResource(R.drawable.ic_reset),
            null,
            Modifier.size(16.dp),
            tint = HepaiColors.AccentInk,
          )
        },
      )
    }
  }

  if (showShare) {
    ShareSheet(
      onShareDemo = {
        showShare = false
        onShareDemo()
      },
      onDismiss = { showShare = false },
    )
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ShareSheet(
  onShareDemo: () -> Unit,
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
      title = stringResource(R.string.share_sheet_title),
      onClose = onDismiss,
    )
    Text(
      text = stringResource(R.string.share_note),
      modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
      fontSize = 14.sp,
      color = HepaiColors.Muted,
    )
    HepaiSheetActions {
      HepaiTextButton(
        text = stringResource(R.string.share_wechat),
        onClick = onShareDemo,
        modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
          horizontal = 4.dp,
          vertical = 12.dp,
        ),
      )
      HepaiTextButton(
        text = stringResource(R.string.share_moments),
        onClick = onShareDemo,
        modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
          horizontal = 4.dp,
          vertical = 12.dp,
        ),
      )
      HepaiTextButton(
        text = stringResource(R.string.share_more),
        onClick = onShareDemo,
        modifier = Modifier.weight(1f),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
          horizontal = 4.dp,
          vertical = 12.dp,
        ),
      )
    }
  }
}
