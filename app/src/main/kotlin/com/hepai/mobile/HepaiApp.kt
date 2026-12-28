package com.hepai.mobile

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.ui.align.AlignScreen
import com.hepai.mobile.ui.export.DoneScreen
import com.hepai.mobile.ui.export.ExportScreen
import com.hepai.mobile.ui.home.HomeScreen
import com.hepai.mobile.ui.components.HepaiTopMessageHost
import com.hepai.mobile.ui.import.ImportSheet
import com.hepai.mobile.ui.result.ResultScreen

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
  val transientMessage =
    viewModel.transientMessageRes?.let { stringResource(it) }

  Box(modifier = Modifier.fillMaxSize()) {
    when (viewModel.screen) {
      AppScreen.Home -> {
        HomeScreen(
          hasProjectDraft = viewModel.hasProjectDraft,
          hasResumableProject = viewModel.hasResumableProject,
          practice = viewModel.draft.practice.asset,
          onNewProject = viewModel::openNewProject,
          onContinueProject = viewModel::continueProject,
          onConfirmNewProject = viewModel::confirmNewProject,
          onDemo = viewModel::openDemo,
          demoLoading = viewModel.demoLoading,
        )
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
            hasLastResult = viewModel.hasValidResult,
            resultInvalidated = viewModel.resultInvalidated,
            alignmentSettings = viewModel.alignmentSettings,
            isImportSheetOpen = viewModel.isImportSheetOpen,
            onRangeChange = viewModel::updateRange,
            onAudioOffsetChange = viewModel::updateAudioOffset,
            onResetAudioOffset = viewModel::resetAudioOffset,
            onResetRanges = viewModel::resetRanges,
            onBack = viewModel::backToHome,
            onChangeMedia = viewModel::changeMedia,
            onStartModelAlignment = viewModel::startModelAlignment,
            onCancelModelAlignment = viewModel::cancelModelAlignment,
            onDismissModelAlignment = viewModel::dismissModelAlignment,
            onRetryModelAlignment = viewModel::startModelAlignment,
            onViewLastResult = viewModel::viewLastAlignmentResult,
            onSettingsChange = viewModel::updateAlignmentSettings,
          )
        }
      }

      AppScreen.Result -> {
        val ready = viewModel.draft.ready
        val result = viewModel.lastAlignmentResult
        if (
          ready == null ||
            result == null ||
            !viewModel.hasValidResult
        ) {
          LaunchedEffect(Unit) { viewModel.returnToAlign() }
        } else {
          ResultScreen(
            reference = ready.reference,
            practice = ready.practice,
            result = result,
            audioSettings = viewModel.resultAudioSettings,
            exportQuality = viewModel.exportQuality,
            onBack = viewModel::returnToAlign,
            onHome = viewModel::backToHome,
            onAdjust = viewModel::returnToAlign,
            onAudioSettingsChange = viewModel::updateResultAudioSettings,
            onExportQualityChange = viewModel::updateExportQuality,
            onStartExport = viewModel::startExport,
          )
        }
      }

      AppScreen.Export -> {
        ExportScreen(
          progress = viewModel.exportProgress,
          stage = viewModel.exportStage,
          onCancelConfirmed = viewModel::cancelExport,
        )
      }

      AppScreen.Done -> {
        val export = viewModel.lastExport
        if (export == null) {
          LaunchedEffect(Unit) { viewModel.backToHome() }
        } else {
          DoneScreen(
            practice = viewModel.draft.practice.asset,
            export = export,
            onHome = viewModel::backToHome,
            onShareDemo = viewModel::showShareDemo,
            onAgain = viewModel::startAnotherPractice,
          )
        }
      }
    }

    val mode = viewModel.importSheetMode
    if (viewModel.isImportSheetOpen && mode != null) {
      ImportSheet(
        draft = viewModel.importDraft,
        mode = mode,
        originalDraft = viewModel.draft,
        failedRoles = viewModel.importFailedRoles,
        onPickReference = { referencePicker.launch(videoOnlyRequest) },
        onPickPractice = { practicePicker.launch(videoOnlyRequest) },
        onSwap = viewModel::swapImportVideos,
        onReuseReference = if (viewModel.canReuseReference) viewModel::reuseReference else null,
        onDismiss = viewModel::closeImportSheet,
        onConfirm = viewModel::confirmImport,
      )
    }

    HepaiTopMessageHost(
      message = transientMessage,
      isError = viewModel.transientMessageRes == R.string.home_demo_error,
      onTimeout = viewModel::clearTransientMessage,
      modifier =
        Modifier.align(Alignment.TopCenter)
          .statusBarsPadding()
          .padding(horizontal = 16.dp, vertical = 10.dp),
    )
  }
}
