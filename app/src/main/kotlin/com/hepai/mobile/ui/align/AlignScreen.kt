package com.hepai.mobile.ui.align

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.ui.components.PreviewMute
import com.hepai.mobile.PracticeSection
import com.hepai.mobile.AlignmentSettings
import com.hepai.mobile.R
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.ui.components.HepaiCompactTextButton
import com.hepai.mobile.ui.components.HepaiPillAction
import com.hepai.mobile.ui.components.HepaiSheetActions
import com.hepai.mobile.ui.components.HepaiTextButton
import com.hepai.mobile.ui.lumo.components.IconButton as LumoIconButton
import com.hepai.mobile.ui.lumo.components.IconButtonVariant as LumoIconButtonVariant
import com.hepai.mobile.ui.theme.HepaiColors

/**
 * 对齐工作台：双轨共享或独立选区和音频波形。
 * 参考与原片并排校准；预览是一个大画面和一个可拖动小窗，点击小窗交换显示顺序。
 */
@Composable
internal fun AlignScreen(
  reference: VideoAsset,
  practice: VideoAsset,
  editor: TimelineEditor,
  onCommit: () -> Unit,
  canUndoAlignment: Boolean,
  onUndoAlignment: () -> Unit,
  alignedSections: List<PracticeSection>,
  referenceFrames: List<Bitmap>,
  practiceFrames: List<Bitmap>,
  audioWaveforms: Map<MediaRole, AudioWaveform?>,
  modelAlignmentState: ModelAlignmentState,
  hasLastResult: Boolean,
  resultInvalidated: Boolean,
  alignmentSettings: AlignmentSettings,
  isImportSheetOpen: Boolean,
  onBack: () -> Unit,
  onChangeMedia: () -> Unit,
  onDeleteProject: () -> Unit,
  onStartModelAlignment: () -> Unit,
  onCancelModelAlignment: () -> Unit,
  onDismissModelAlignment: () -> Unit,
  onRetryModelAlignment: () -> Unit,
  onViewLastResult: () -> Unit,
  onSettingsChange: (AlignmentSettings) -> Unit,
  modifier: Modifier = Modifier,
) {
  val playback = rememberEditorPlayback(editor, reference, practice)
  BackHandler(onBack = {
    playback.pause()
    onBack()
  })
  var showAlignmentParams by rememberSaveable { mutableStateOf(false) }
  val blankReference by remember(editor) {
    derivedStateOf { editor.previewTime !in 0L..editor.referenceMs }
  }
  val blankPractice by remember(editor) {
    derivedStateOf { editor.practiceTime !in 0L..editor.practiceMs }
  }
  LaunchedEffect(isImportSheetOpen, playback) {
    if (isImportSheetOpen) playback.pause()
  }

  val editorState = rememberSaveableStateHolder()
  if (modelAlignmentState is ModelAlignmentState.Running) {
    AlignmentProgressScreen(
      state = modelAlignmentState,
      linearRate = editor.linear?.rate,
      onCancelConfirmed = onCancelModelAlignment,
      modifier = modifier,
    )
  } else editorState.SaveableStateProvider("editor") {
    BoxWithConstraints(modifier = modifier.fillMaxSize().background(HepaiColors.VideoBackground)) {
      val compact = maxHeight < 740.dp
      Column(Modifier.fillMaxSize()) {
        AlignTopBar(
          onBack = {
            playback.pause()
            onBack()
          },
          onChangeMedia = onChangeMedia,
          onDeleteProject = {
            playback.pause()
            onDeleteProject()
          },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
          AlignPreview(
            practicePlayer = playback.practice,
            referencePlayer = playback.reference,
            practiceAspect = if (practice.height > 0) practice.width.toFloat() / practice.height else 9f / 16f,
            referenceAspect = if (reference.height > 0) reference.width.toFloat() / reference.height else 9f / 16f,
            practiceReady = playback.takeReady,
            referenceReady = playback.refReady,
            playbackError = playback.failed,
            blankPractice = blankPractice,
            blankReference = blankReference,
            isPlaying = playback.playing,
            onTogglePlay = { playback.toggle() },
            onChangeMedia = onChangeMedia,
            modifier = Modifier.fillMaxSize(),
          )
          PreviewMute(
            playback.muted,
            stringResource(if (playback.muted) R.string.align_video_unmute else R.string.align_video_mute),
          ) { playback.muted = !playback.muted }
        }
        Column(
          Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding().heightIn(max = this@BoxWithConstraints.maxHeight * .62f).verticalScroll(rememberScrollState())
        ) {
          SharedTimeline(
            editor, playback, referenceFrames, practiceFrames,
            audioWaveforms[MediaRole.Reference], audioWaveforms[MediaRole.Practice],
            alignedSections, compact, canUndoAlignment,
            { playback.pause(); onUndoAlignment() }, onCommit,
          )
          if (!editor.canAlign) {
            Text(if (minOf(editor.referenceMs, editor.practiceMs) < MIN_RANGE_MS) "两段视频各需至少 0.5 秒，请更换素材"
              else "请移轨让视频重叠至少 0.5 秒，或点「分开选」", color = HepaiColors.Accent,
              fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 4.dp))
          }
          AlignActions(
            waves = editor.waves,
            showView = (hasLastResult && !resultInvalidated) || reference.durationMs != practice.durationMs,
            restart = hasLastResult || resultInvalidated,
            canAlign = editor.canAlign,
            onWaves = { editor.waves = !editor.waves },
            onSettings = {
              playback.pause()
              showAlignmentParams = true
            },
            onView = {
              playback.pause()
              onCommit()
              onViewLastResult()
            },
            onAlign = {
              playback.pause()
              onCommit()
              onStartModelAlignment()
            },
          )
        }
      }
    }
  }

  LaunchedEffect(modelAlignmentState) {
    if (modelAlignmentState !is ModelAlignmentState.Idle) {
      showAlignmentParams = false
    }
  }

  if (showAlignmentParams && modelAlignmentState is ModelAlignmentState.Idle) {
    AlignmentParameterSheet(
      initialSettings = alignmentSettings,
      onSettingsChange = onSettingsChange,
      onDismiss = { showAlignmentParams = false },
    )
  }

  ModelAlignmentSheet(
    state = modelAlignmentState,
    onDismiss = onDismissModelAlignment,
    onRetry = onRetryModelAlignment,
  )
}

@Composable
private fun AlignTopBar(
  onBack: () -> Unit,
  onChangeMedia: () -> Unit,
  onDeleteProject: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier = Modifier.fillMaxWidth().background(colors.background)
      .statusBarsPadding().heightIn(min = 52.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = stringResource(R.string.align_title),
      color = colors.onBackground,
      fontSize = 17.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.semantics { heading() },
    )
    Row(Modifier.align(Alignment.CenterStart).padding(start = 6.dp)) {
      LumoIconButton(
        variant = LumoIconButtonVariant.Ghost,
        shape = CircleShape,
        onClick = onBack,
      ) {
        Icon(
          painterResource(R.drawable.ic_chevron_left),
          stringResource(R.string.back),
          modifier = Modifier.size(22.dp),
        )
      }
    }
    Row(
      modifier = Modifier.align(Alignment.CenterEnd).padding(end = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      LumoIconButton(
        variant = LumoIconButtonVariant.Ghost,
        shape = CircleShape,
        onClick = onDeleteProject,
      ) {
        Icon(
          painterResource(R.drawable.ic_delete),
          stringResource(R.string.project_delete_action),
          tint = HepaiColors.Muted,
          modifier = Modifier.size(20.dp),
        )
      }
      HepaiTextButton(
        text = stringResource(R.string.align_change_media),
        onClick = onChangeMedia,
        contentColor = HepaiColors.Accent,
      )
    }
  }
}

@Composable
internal fun AlignActions(
  waves: Boolean,
  showView: Boolean,
  restart: Boolean,
  canAlign: Boolean,
  onWaves: () -> Unit,
  onSettings: () -> Unit,
  onView: () -> Unit,
  onAlign: () -> Unit,
) {
  HepaiSheetActions(horizontalPadding = 12.dp) {
    // Measure each label at its natural width. At large font scales wrap the
    // actions together, keeping the icon and its entire label on one line.
    FlowRow(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceAround,
      itemVerticalAlignment = Alignment.CenterVertically,
    ) {
      DockTool(R.drawable.ic_waveform, "波形", waves, onWaves)
      DockTool(R.drawable.ic_tune, stringResource(R.string.align_params), false, onSettings)
      Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showView) {
          HepaiCompactTextButton("查看", onView, Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp))
        }
        HepaiPillAction(
          text = stringResource(if (restart) R.string.align_restart else R.string.align_start),
          onClick = onAlign,
          enabled = canAlign,
          leadingIcon = {
            Icon(painterResource(R.drawable.ic_spark), null, Modifier.size(18.dp), tint = HepaiColors.AccentInk)
          },
        )
      }
    }
  }
}

@Composable
private fun DockTool(
  icon: Int,
  text: String,
  active: Boolean,
  onClick: () -> Unit,
) {
  Row(
    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(RoundedCornerShape(10.dp))
      .clickable(role = Role.Button, onClick = onClick),
    horizontalArrangement = Arrangement.Center,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val color = if (active) HepaiColors.Accent else MaterialTheme.colorScheme.onSurfaceVariant
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(17.dp), tint = color)
    Spacer(Modifier.width(5.dp))
    Text(text, fontSize = 13.sp, color = color, maxLines = 1, softWrap = false)
  }
}
