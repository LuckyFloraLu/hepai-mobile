package com.hepai.mobile

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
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
import com.hepai.mobile.ui.components.HepaiConfirmDialog
import com.hepai.mobile.ui.components.HepaiProjectSaveDialog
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
  val context = androidx.compose.ui.platform.LocalContext.current
  val saveDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("video/mp4")) { uri ->
    if (uri != null) viewModel.startExport(uri)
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
          onDeleteProject = viewModel::requestDeleteProject,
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
          AlignScreen(
            reference = ready.reference,
            practice = ready.practice,
            editor = viewModel.editorForProject(),
            onCommit = viewModel::commitEditor,
            canUndoAlignment = viewModel.canUndoAlignment,
            onUndoAlignment = viewModel::undoAlignment,
            alignedSections = viewModel.timeline?.alignedSections.orEmpty(),
            referenceFrames = viewModel.frameStrips[MediaRole.Reference].orEmpty(),
            practiceFrames = viewModel.frameStrips[MediaRole.Practice].orEmpty(),
            audioWaveforms = viewModel.audioWaveforms,
            modelAlignmentState = viewModel.modelAlignmentState,
            hasLastResult = viewModel.hasValidResult,
            resultInvalidated = viewModel.resultInvalidated,
            alignmentSettings = viewModel.alignmentSettings,
            isImportSheetOpen = viewModel.isImportSheetOpen,
            onBack = viewModel::back,
            onChangeMedia = viewModel::changeMedia,
            onDeleteProject = viewModel::requestDeleteProject,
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
        val plan = viewModel.timeline
        if (ready == null || plan == null) {
          LaunchedEffect(Unit) { viewModel.backToHome() }
        } else {
          ResultScreen(
            reference = ready.reference,
            practice = ready.practice,
            result = result,
            plan = plan,
            referenceFrames = viewModel.frameStrips[MediaRole.Reference].orEmpty(),
            practiceFrames = viewModel.frameStrips[MediaRole.Practice].orEmpty(),
            referenceWaveform = viewModel.audioWaveforms[MediaRole.Reference],
            practiceWaveform = viewModel.audioWaveforms[MediaRole.Practice],
            resultReferenceStartMs = viewModel.resultReferenceStartMs,
            resultClipStartMs = viewModel.resultClipStartMs,
            commonDurationMs = viewModel.resultCommonDurationMs,
            audioSettings = viewModel.resultAudioSettings,
            exportQuality = viewModel.exportQuality,
            exportRange = viewModel.exportRange,
            onBack = viewModel::back,
            onHome = viewModel::requestLeaveProject,
            onAdjust = viewModel::returnToAlign,
            onDeleteProject = viewModel::requestDeleteProject,
            onUndoAlignment = if (viewModel.canUndoAlignment) viewModel::undoAlignment else null,
            onAudioSettingsChange = { settings, detach ->
              viewModel.updateResultAudioSettings(settings, detach)
            },
            onReferenceStartChange = viewModel::updateResultReferenceStart,
            onResultClipStartChange = viewModel::updateResultClipStart,
            onExportQualityChange = viewModel::updateExportQuality,
            onExportRangeChange = viewModel::updateExportRange,
            onStartExport = {
              if (android.os.Build.VERSION.SDK_INT >= 29) viewModel.startExport()
              else saveDocument.launch("合拍-${System.currentTimeMillis()}.mp4")
            },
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
            onHome = viewModel::requestLeaveProject,
            onBack = viewModel::requestLeaveProject,
            onShare = {
              val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                type = "video/mp4"
                putExtra(android.content.Intent.EXTRA_STREAM, export.uri)
                clipData = android.content.ClipData.newRawUri("合拍", export.uri)
                addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
              }
              context.startActivity(android.content.Intent.createChooser(send, "分享作品"))
            },
            onAgain = viewModel::startAnotherPractice,
          )
        }
      }
    }

    viewModel.exportError?.let { message ->
      androidx.compose.material3.AlertDialog(
        onDismissRequest = viewModel::dismissExportError,
        title = { androidx.compose.material3.Text("导出失败") },
        text = { androidx.compose.material3.Text(message) },
        confirmButton = { androidx.compose.material3.TextButton(onClick = viewModel::dismissExportError) {
          androidx.compose.material3.Text("返回预览")
        } },
      )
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

    BackHandler(
      enabled =
        viewModel.screen == AppScreen.Home &&
          viewModel.hasUnsavedProject &&
          !viewModel.isImportSheetOpen &&
          viewModel.savePrompt == null &&
          !viewModel.deletePrompt,
      onBack = viewModel::requestExitApp,
    )

    viewModel.savePrompt?.let { prompt ->
      HepaiProjectSaveDialog(
        exitApp = prompt == ProjectSavePrompt.ExitApp,
        onSave = viewModel::saveAndContinue,
        onSkip = viewModel::skipSaveAndContinue,
        onDismiss = viewModel::dismissSavePrompt,
      )
    }

    if (viewModel.deletePrompt) {
      HepaiConfirmDialog(
        title = stringResource(R.string.project_delete_title),
        body = stringResource(R.string.project_delete_body),
        confirmLabel = stringResource(R.string.project_delete_action),
        onConfirm = viewModel::confirmDeleteProject,
        onDismiss = viewModel::dismissDeleteProject,
        destructive = true,
      )
    }

    val activity = context.findActivity()
    LaunchedEffect(viewModel.exitRequested) {
      if (viewModel.exitRequested) {
        viewModel.consumeExitRequest()
        activity?.finish()
      }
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


private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }
