package com.hepai.mobile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.ui.align.AlignScreen
import com.hepai.mobile.ui.home.HomeScreen
import com.hepai.mobile.ui.import.ImportSheet

@Composable
fun HepaiApp(viewModel: HepaiViewModel = viewModel()) {
  val referencePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      viewModel.onVideoPicked(MediaRole.Reference, uri)
    }
  val practicePicker =
    rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
      viewModel.onVideoPicked(MediaRole.Practice, uri)
    }
  val videoOnlyRequest = remember {
    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
  }

  when (viewModel.screen) {
    AppScreen.Home -> {
      HomeScreen(onNewProject = viewModel::openImportSheet)
      if (viewModel.isImportSheetOpen) {
        ImportSheet(
          draft = viewModel.draft,
          failedRole = viewModel.failedRole,
          onPickReference = { referencePicker.launch(videoOnlyRequest) },
          onPickPractice = { practicePicker.launch(videoOnlyRequest) },
          onDismiss = viewModel::closeImportSheet,
          onConfirm = viewModel::startAlign,
        )
      }
    }

    AppScreen.Align -> {
      val ready = viewModel.draft.ready
      val ranges = viewModel.alignRanges
      if (ready == null || ranges == null) {
        LaunchedEffect(Unit) { viewModel.backToHome() }
      } else {
        BackHandler(onBack = viewModel::backToHome)
        AlignScreen(
          reference = ready.reference,
          practice = ready.practice,
          ranges = ranges,
          referenceFrames = viewModel.frameStrips[MediaRole.Reference].orEmpty(),
          practiceFrames = viewModel.frameStrips[MediaRole.Practice].orEmpty(),
          audioWaveforms = viewModel.audioWaveforms,
          audioOffsetMs = viewModel.audioOffsetMs,
          modelAlignmentState = viewModel.modelAlignmentState,
          onRangeChange = viewModel::updateRange,
          onAudioOffsetChange = viewModel::updateAudioOffset,
          onResetAudioOffset = viewModel::resetAudioOffset,
          onResetRanges = viewModel::resetRanges,
          onBack = viewModel::backToHome,
          onChangeMedia = viewModel::changeMedia,
          onStartModelAlignment = viewModel::startModelAlignment,
          onCancelModelAlignment = viewModel::cancelModelAlignment,
          onDismissModelAlignment = viewModel::dismissModelAlignment,
        )
      }
    }
  }
}
