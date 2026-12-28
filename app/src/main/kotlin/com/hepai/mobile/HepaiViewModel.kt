package com.hepai.mobile

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hepai.mobile.engine.AlignmentEngine
import com.hepai.mobile.engine.AlignmentStage
import com.hepai.mobile.engine.AlignmentTiming
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.engine.parseRawModelAlignmentResult
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.media.AudioWaveformLoader
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.VideoFrameStripLoader
import com.hepai.mobile.media.VideoMetadataLoader
import com.hepai.mobile.ui.align.AlignRanges
import com.hepai.mobile.ui.align.clampRange
import com.hepai.mobile.ui.align.repeatedPracticeRanges
import com.hepai.mobile.ui.align.snapAudioOffset
import com.hepai.mobile.ui.import.ImportDraft
import com.hepai.mobile.ui.import.ImportSheetMode
import com.hepai.mobile.ui.import.ImportSlotState
import com.hepai.mobile.ui.import.ReadyMedia
import com.hepai.mobile.ui.import.mediaChangedFrom
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen { Home, Align, Result, Export, Done }

/**
 * 一次对齐项目的临时状态。素材 URI、元数据、区间、参数和结果都保存在这里，
 * 因此旋转屏幕不会丢；进程重建后的项目持久化尚未接入。
 */
class HepaiViewModel(application: Application) : AndroidViewModel(application) {
  var screen by mutableStateOf(AppScreen.Home)
    private set

  /** 已提交的项目草稿；选片抽屉只编辑 [importDraft]，关闭时不会改动它。 */
  var draft by mutableStateOf(ImportDraft())
    private set

  var isImportSheetOpen by mutableStateOf(false)
    private set

  var importSheetMode by mutableStateOf<ImportSheetMode?>(null)
    private set

  var importDraft by mutableStateOf(ImportDraft())
    private set

  var importFailedRoles by mutableStateOf<Set<MediaRole>>(emptySet())
    private set

  private var lastReference by mutableStateOf<VideoAsset?>(null)

  val canReuseReference: Boolean
    get() = importSheetMode == ImportSheetMode.New && !importDraft.isBusy &&
      importDraft.reference.asset == null && lastReference != null

  fun reuseReference() {
    if (!canReuseReference) return
    val reference = lastReference ?: return
    importDraft = importDraft.withSlot(MediaRole.Reference, ImportSlotState(asset = reference))
    importFailedRoles = importFailedRoles - MediaRole.Reference
  }

  var alignRanges by mutableStateOf<AlignRanges?>(null)
    private set

  var audioOffsetMs by mutableStateOf(0L)
    private set

  var alignmentSettings by mutableStateOf(AlignmentSettings())
    private set

  var frameStrips by mutableStateOf<Map<MediaRole, List<Bitmap>>>(emptyMap())
    private set

  var audioWaveforms by mutableStateOf<Map<MediaRole, AudioWaveform?>>(emptyMap())
    private set

  var modelAlignmentState by mutableStateOf<ModelAlignmentState>(ModelAlignmentState.Idle)
    private set

  /** 关闭结果抽屉后仍保留的上一次结果；输入变化后作废并清空。 */
  var alignmentResultState by mutableStateOf(AlignmentResultState())
    private set

  val lastAlignmentResult: ModelAlignmentResult?
    get() = alignmentResultState.lastResult

  /** 曾经有结果，但输入变化后结果已作废；工作台据此显示“需要重新对齐”。 */
  val resultInvalidated: Boolean
    get() = alignmentResultState.invalidated

  var transientMessageRes by mutableStateOf<Int?>(null)
    private set

  var resultAudioSettings by mutableStateOf(ResultAudioSettings())
    private set

  var exportQuality by mutableStateOf(ExportQuality.FHD1080)
    private set

  var exportProgress by mutableStateOf(0f)
    private set

  var exportStage by mutableStateOf(ExportStage.Composite)
    private set

  var exportRunning by mutableStateOf(false)
    private set

  /** 最近一次演示导出的规格；完成页用它展示，不用再读会变化的项目状态。 */
  var lastExport by mutableStateOf<ExportSummary?>(null)
    private set

  val hasProjectDraft: Boolean
    get() = draft.hasAnyAsset

  val hasResumableProject: Boolean
    get() = draft.isComplete && alignRanges != null

  val hasValidResult: Boolean
    get() = alignmentResultState.hasValidResult

  private val loadJobs = mutableMapOf<MediaRole, Job>()
  private var importGeneration = 0
  private val importRoleTokens = mutableMapOf<MediaRole, Int>()

  private var rangesOwner: Pair<Uri, Uri>? = null
  private var stripOwner: Pair<Uri, Uri>? = null
  private var stripJob: Job? = null
  private var audioOwner: Pair<Uri, Uri>? = null
  private var audioJob: Job? = null
  private var modelAlignmentJob: Job? = null
  private var exportJob: Job? = null
  private var modelAlignmentToken = 0
  private var rawAlignmentKey: RawAlignmentKey? = null
  private var rawAlignmentResult: ModelAlignmentResult? = null
  private val mainHandler = Handler(Looper.getMainLooper())

  // ---------------------------------------------------------------------------
  // 首页与选片抽屉
  // ---------------------------------------------------------------------------

  /** 首页无草稿时新建；有草稿时界面必须先让用户确认，再调用 [confirmNewProject]。 */
  var demoLoading by mutableStateOf(false)
    private set

  fun openDemo() {
    if (demoLoading || screen != AppScreen.Home || isImportSheetOpen) return
    demoLoading = true
    viewModelScope.launch {
      try {
        val context = getApplication<Application>()
        val ready = withContext(Dispatchers.IO) {
          suspend fun loadSample(name: String): VideoAsset? {
            val file = File(context.cacheDir, "demo-$name-20s.mp4")
            context.assets.open("demo/$name-20s.mp4").use { source ->
              file.outputStream().use { source.copyTo(it) }
            }
            return VideoMetadataLoader.load(context, Uri.fromFile(file))
          }
          val reference = loadSample("reference")
          val practice = loadSample("practice")
          if (reference != null && practice != null) ReadyMedia(reference, practice) else null
        }
        if (ready == null) {
          transientMessageRes = R.string.home_demo_error
        } else if (screen == AppScreen.Home && !isImportSheetOpen) {
          resetProjectData(resetSettings = true)
          draft = ImportDraft(ImportSlotState(ready.reference), ImportSlotState(ready.practice))
          activateProject(ready, resetRanges = true)
        }
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (_: java.io.IOException) {
        transientMessageRes = R.string.home_demo_error
      } finally {
        demoLoading = false
      }
    }
  }

  fun openNewProject() {
    if (hasProjectDraft) return
    beginImport(ImportSheetMode.New, ImportDraft())
  }

  /** 用户确认放弃当前草稿后，真正清空并打开空白选片抽屉。 */
  fun confirmNewProject() {
    resetProjectData(resetSettings = true)
    beginImport(ImportSheetMode.New, ImportDraft())
  }

  /** 从工作台打开“更换素材”，抽屉盖在工作台上，编辑的是副本。 */
  fun changeMedia() {
    if (modelAlignmentState is ModelAlignmentState.Running) return
    beginImport(ImportSheetMode.Replace, draft)
  }

  fun swapImportVideos() {
    if (!isImportSheetOpen || importDraft.isBusy || !importDraft.isComplete) return
    importDraft = ImportDraft(reference = importDraft.practice, practice = importDraft.reference)
    importFailedRoles = importFailedRoles.mapTo(mutableSetOf()) {
      if (it == MediaRole.Reference) MediaRole.Practice else MediaRole.Reference
    }
  }

  fun closeImportSheet() {
    if (!isImportSheetOpen) return
    invalidateImportLoads()
    isImportSheetOpen = false
    importSheetMode = null
    importDraft = ImportDraft()
    importFailedRoles = emptySet()
  }

  fun onVideoPicked(role: MediaRole, uri: Uri?) {
    if (uri == null || !isImportSheetOpen) return

    importFailedRoles = importFailedRoles - role
    val previousAsset = importDraft.slot(role).asset
    importDraft =
      importDraft.withSlot(role, ImportSlotState(asset = previousAsset, isLoading = true))

    val generation = importGeneration
    val token = (importRoleTokens[role] ?: 0) + 1
    importRoleTokens[role] = token
    loadJobs[role]?.cancel()
    loadJobs[role] =
      viewModelScope.launch {
        val context = getApplication<Application>().applicationContext
        val asset = VideoMetadataLoader.load(context, uri)
        if (generation != importGeneration || importRoleTokens[role] != token) return@launch
        importDraft =
          importDraft.withSlot(
            role,
            ImportSlotState(asset = asset ?: previousAsset, isLoading = false),
          )
        if (asset == null) importFailedRoles = importFailedRoles + role
      }
  }

  /** 选片抽屉的“下一步 / 应用更换”：只有这里才提交副本。 */
  fun confirmImport() {
    val target = importDraft
    val mode = importSheetMode ?: return
    val ready = target.ready ?: return
    if (target.isBusy) return

    val previous = draft
    invalidateImportLoads()
    isImportSheetOpen = false
    importSheetMode = null
    importDraft = ImportDraft()
    importFailedRoles = emptySet()

    when (mode) {
      ImportSheetMode.New -> {
        // 新建项目从干净的时间线、参数和缓存开始；确认前不会改动现有项目。
        resetProjectData(resetSettings = true)
        draft = target
        activateProject(ready, resetRanges = true)
      }

      ImportSheetMode.Replace -> {
        val mediaChanged = target.mediaChangedFrom(previous)
        draft = target
        if (mediaChanged) {
          activateProject(ready, resetRanges = true)
        } else {
          // 重新选择同一段视频：不重置区间、偏移和结果。
          screen = AppScreen.Align
        }
      }

      ImportSheetMode.Again -> {
        // 保留示范区间和对齐设置，只重置“我的视频”的区间、偏移与结果。
        val previousRanges = alignRanges
        val referenceUnchanged =
          previous.reference.asset?.uri == ready.reference.uri
        val nextRanges =
          repeatedPracticeRanges(
            previous = previousRanges,
            referenceUnchanged = referenceUnchanged,
            referenceDurationMs = ready.reference.durationMs,
            practiceDurationMs = ready.practice.durationMs,
          )
        resetProjectData(resetSettings = false)
        draft = target
        alignRanges = nextRanges
        rangesOwner = ready.reference.uri to ready.practice.uri
        audioOffsetMs = 0L
        activateProject(ready, resetRanges = false)
      }
    }
  }

  /** 首页“继续上次对齐”：恢复素材、区间、偏移和全部对齐参数。 */
  fun continueProject() {
    if (!hasResumableProject) return
    val ready = draft.ready ?: return
    activateProject(ready, resetRanges = false)
  }

  private fun beginImport(mode: ImportSheetMode, initialDraft: ImportDraft) {
    invalidateImportLoads()
    importDraft = initialDraft
    importSheetMode = mode
    importFailedRoles = emptySet()
    isImportSheetOpen = true
  }

  private fun invalidateImportLoads() {
    importGeneration++
    importRoleTokens.clear()
    loadJobs.values.forEach { it.cancel() }
    loadJobs.clear()
  }

  // ---------------------------------------------------------------------------
  // 对齐工作台
  // ---------------------------------------------------------------------------

  private fun activateProject(ready: ReadyMedia, resetRanges: Boolean) {
    lastReference = ready.reference
    val owner = ready.reference.uri to ready.practice.uri
    if (resetRanges || rangesOwner != owner || alignRanges == null) {
      alignRanges = AlignRanges.full(ready.reference.durationMs, ready.practice.durationMs)
      audioOffsetMs = 0L
      rangesOwner = owner
      invalidateOfferedResult(clearRawCache = true)
    }
    ensureStrips(ready)
    ensureAudioWaveforms(ready)
    screen = AppScreen.Align
  }

  fun updateRange(role: MediaRole, startMs: Long, endMs: Long) {
    val ranges = alignRanges ?: return
    val durationMs =
      when (role) {
        MediaRole.Reference -> draft.reference.asset?.durationMs ?: 0L
        MediaRole.Practice -> draft.practice.asset?.durationMs ?: 0L
      }
    val next = ranges.withRange(role, clampRange(startMs, endMs, durationMs))
    if (next == ranges) return
    alignRanges = next
    invalidateOfferedResult(clearRawCache = true)
  }

  fun resetRanges() {
    val ready = draft.ready ?: return
    val next = AlignRanges.full(ready.reference.durationMs, ready.practice.durationMs)
    val rangesChanged = alignRanges != next
    alignRanges = next
    audioOffsetMs = 0L
    if (rangesChanged) invalidateOfferedResult(clearRawCache = true)
  }

  /**
   * 音频轴只调整共同预览时间线上的偏移；它不改变模型对齐结果，也不让结果失效。
   */
  fun updateAudioOffset(rawOffsetMs: Double, snapToZero: Boolean) {
    val ready = draft.ready ?: return
    if (audioWaveforms[MediaRole.Reference] == null || audioWaveforms[MediaRole.Practice] == null) {
      return
    }
    audioOffsetMs =
      snapAudioOffset(rawOffsetMs, ready.reference.durationMs, ready.practice.durationMs, snapToZero)
  }

  fun resetAudioOffset() {
    audioOffsetMs = 0L
  }

  private fun ensureAudioWaveforms(ready: ReadyMedia) {
    lastReference = ready.reference
    val owner = ready.reference.uri to ready.practice.uri
    if (audioOwner == owner && (audioWaveforms.isNotEmpty() || audioJob?.isActive == true)) return

    audioJob?.cancel()
    audioOwner = owner
    audioWaveforms = emptyMap()
    audioJob =
      viewModelScope.launch {
        val context = getApplication<Application>().applicationContext
        val reference =
          withContext(Dispatchers.IO) {
            AudioWaveformLoader.load(context, ready.reference.uri, ready.reference.durationMs)
          }
        val practice =
          withContext(Dispatchers.IO) {
            AudioWaveformLoader.load(context, ready.practice.uri, ready.practice.durationMs)
          }
        if (audioOwner != owner) return@launch
        audioWaveforms =
          mapOf(
            MediaRole.Reference to reference,
            MediaRole.Practice to practice,
          )
      }
  }

  private fun ensureStrips(ready: ReadyMedia) {
    lastReference = ready.reference
    val owner = ready.reference.uri to ready.practice.uri
    if (stripOwner == owner && frameStrips.isNotEmpty()) return

    stripJob?.cancel()
    stripOwner = owner
    frameStrips = emptyMap()
    stripJob =
      viewModelScope.launch {
        val context = getApplication<Application>().applicationContext
        val referenceFrames =
          VideoFrameStripLoader.load(
            context = context,
            uri = ready.reference.uri,
            durationMs = ready.reference.durationMs,
            rotationDegrees = ready.reference.rotationDegrees,
          )
        val practiceFrames =
          VideoFrameStripLoader.load(
            context = context,
            uri = ready.practice.uri,
            durationMs = ready.practice.durationMs,
            rotationDegrees = ready.practice.rotationDegrees,
          )
        if (stripOwner != owner) return@launch
        frameStrips =
          mapOf(
            MediaRole.Reference to referenceFrames,
            MediaRole.Practice to practiceFrames,
          )
      }
  }

  fun backToHome() {
    screen = AppScreen.Home
  }

  /** 结果页的“调整”和返回都回到工作台，保留已有结果而不是重新弹出结果抽屉。 */
  fun returnToAlign() {
    if (draft.ready == null || alignRanges == null) {
      screen = AppScreen.Home
      return
    }
    modelAlignmentState = ModelAlignmentState.Idle
    screen = AppScreen.Align
  }

  fun startAnotherPractice() {
    if (screen != AppScreen.Done) return
    if (draft.reference.asset == null) return
    // 重新练习保留示范和设置，所以只把示范放进新的选片副本。
    beginImport(
      ImportSheetMode.Again,
      ImportDraft(reference = draft.reference),
    )
  }

  fun updateResultAudioSettings(settings: ResultAudioSettings) {
    if (!settings.volume.isFinite()) return
    resultAudioSettings = settings.copy(volume = settings.volume.coerceIn(0f, 1f))
  }

  fun updateExportQuality(quality: ExportQuality) {
    exportQuality = quality
  }

  /**
   * 按原型演示导出流程：推进阶段和进度，完成时进入“再练一次”页。
   * 目前不会编码或写入视频文件，界面会明确标成演示导出。
   */
  fun startExport() {
    val result = alignmentResultState.lastResult ?: return
    if (!alignmentResultState.hasValidResult || exportRunning) return
    val summary =
      ExportSummary(
        quality = exportQuality,
        durationMs = result.referenceEndMs - result.referenceStartMs,
        audioSource = resultAudioSettings.source,
      )
    exportJob?.cancel()
    lastExport = null
    exportProgress = 0f
    exportStage = ExportStage.Composite
    exportRunning = true
    screen = AppScreen.Export
    exportJob =
      viewModelScope.launch {
        for (stage in ExportStage.entries) {
          exportStage = stage
          repeat(EXPORT_STEPS_PER_STAGE) { step ->
            delay(EXPORT_STEP_MS)
            exportProgress =
              (stage.ordinal + (step + 1).toFloat() / EXPORT_STEPS_PER_STAGE) /
                ExportStage.entries.size
          }
        }
        exportProgress = 1f
        exportRunning = false
        lastExport = summary
        exportJob = null
        if (screen == AppScreen.Export) screen = AppScreen.Done
      }
  }

  fun cancelExport() {
    if (!exportRunning) return
    exportJob?.cancel()
    exportJob = null
    exportRunning = false
    exportProgress = 0f
    exportStage = ExportStage.Composite
    transientMessageRes = R.string.export_cancelled_message
    if (alignmentResultState.hasValidResult) {
      screen = AppScreen.Result
    } else {
      screen = AppScreen.Align
    }
  }

  fun showShareDemo() {
    transientMessageRes = R.string.share_demo_toast
  }

  fun updateAlignmentSettings(settings: AlignmentSettings) {
    if (!settings.isValid) return
    val previous = alignmentSettings
    if (settings == previous) return
    val rawInputsChanged = settings.rawAnalysisInputsChanged(previous)
    alignmentSettings = settings
    invalidateOfferedResult(clearRawCache = rawInputsChanged)
  }

  // ---------------------------------------------------------------------------
  // 模型对齐
  // ---------------------------------------------------------------------------

  fun startModelAlignment() {
    val settings = alignmentSettings
    if (!settings.isValid) return
    if (modelAlignmentState is ModelAlignmentState.Running) return
    val ready = draft.ready ?: return
    val ranges = alignRanges ?: return

    val key = rawKey(ready, ranges, settings)
    val cached = rawAlignmentKey == key && rawAlignmentResult != null

    modelAlignmentJob?.cancel()
    val token = ++modelAlignmentToken
    modelAlignmentState =
      ModelAlignmentState.Running(
        if (cached) AlignmentStage.Timing else AlignmentStage.ReferencePose,
        if (cached) 0.9f else 0f,
      )
    modelAlignmentJob =
      viewModelScope.launch {
        try {
          val raw =
            if (cached) {
              rawAlignmentResult ?: error("缺少可复用的模型结果")
            } else {
              val run =
                AlignmentEngine.run(
                  context = getApplication(),
                  referenceUri = ready.reference.uri,
                  practiceUri = ready.practice.uri,
                  referenceStartMs = ranges.reference.startMs,
                  referenceEndMs = ranges.reference.endMs,
                  practiceStartMs = ranges.practice.startMs,
                  practiceEndMs = ranges.practice.endMs,
                  fps = settings.fps,
                  mirror = settings.mirror,
                  onProgress = { stage, fraction ->
                    mainHandler.post {
                      val current = modelAlignmentState as? ModelAlignmentState.Running
                      if (token == modelAlignmentToken && current != null && stage >= current.stage) {
                        modelAlignmentState = ModelAlignmentState.Running(
                          stage,
                          maxOf(current.progress, fraction.coerceIn(0f, 0.94f)),
                        )
                      }
                    }
                  },
                )
              if (token != modelAlignmentToken) return@launch
              parseRawModelAlignmentResult(
                run = run,
                mirrorMode = settings.mirror,
                referenceStartMs = ranges.reference.startMs,
                referenceEndMs = ranges.reference.endMs,
                practiceStartMs = ranges.practice.startMs,
                practiceEndMs = ranges.practice.endMs,
                referenceDurationMs = ready.reference.durationMs,
                practiceDurationMs = ready.practice.durationMs,
              ).also { parsed ->
                rawAlignmentKey = key
                rawAlignmentResult = parsed
              }
            }
          if (token != modelAlignmentToken) return@launch
          mainHandler.post {
            if (token == modelAlignmentToken &&
              modelAlignmentState is ModelAlignmentState.Running
            ) {
              modelAlignmentState =
                ModelAlignmentState.Running(
                  AlignmentStage.Timing,
                  maxOf(
                    (modelAlignmentState as? ModelAlignmentState.Running)?.progress ?: 0f,
                    0.96f,
                  ),
                )
            }
          }
          val result = withContext(Dispatchers.Default) {
            AlignmentTiming.apply(raw, settings.timingMode, settings.timingPolicy)
          }
          if (token == modelAlignmentToken) {
            alignmentResultState = alignmentResultState.completed(result)
            lastExport = null
            modelAlignmentState = ModelAlignmentState.Idle
            // 对齐完成后直接进入原型第 5 页；详细指标在结果页的「详情」中保留。
            screen = AppScreen.Result
            transientMessageRes = R.string.result_hold_hint
          }
        } catch (cancelled: CancellationException) {
          if (token == modelAlignmentToken) {
            modelAlignmentState = ModelAlignmentState.Idle
          }
          throw cancelled
        } catch (error: Throwable) {
          if (token == modelAlignmentToken) {
            modelAlignmentState =
              ModelAlignmentState.Failed(error.message ?: "模型对齐失败")
          }
        }
      }
  }

  /** 用户确认取消后：只取消本次任务，保留仍可复用的原始结果与上一份展示结果。 */
  fun cancelModelAlignment() {
    if (modelAlignmentState !is ModelAlignmentState.Running) return
    modelAlignmentToken++
    modelAlignmentJob?.cancel()
    modelAlignmentJob = null
    modelAlignmentState = ModelAlignmentState.Idle
    transientMessageRes = R.string.align_cancelled_message
  }

  fun dismissModelAlignment() {
    if (modelAlignmentState is ModelAlignmentState.Running) return
    modelAlignmentState = ModelAlignmentState.Idle
  }

  /** 从工作台进入效果对比页；技术详情在结果页里查看。 */
  fun viewLastAlignmentResult() {
    if (!alignmentResultState.hasValidResult) return
    modelAlignmentState = ModelAlignmentState.Idle
    screen = AppScreen.Result
    transientMessageRes = R.string.result_hold_hint
  }

  fun clearTransientMessage() {
    transientMessageRes = null
  }

  /**
   * 输入变化时统一走这里：关闭正在运行的旧任务、清掉展示结果；按需清掉原始姿态缓存。
   * 只有确实曾经产生过结果时才显示“需要重新对齐”，避免第一次调区间就出现噪音。
   */
  private fun invalidateOfferedResult(clearRawCache: Boolean) {
    val hadVisibleResult =
      lastAlignmentResult != null || modelAlignmentState is ModelAlignmentState.Completed
    modelAlignmentToken++
    modelAlignmentJob?.cancel()
    modelAlignmentJob = null
    if (clearRawCache) {
      rawAlignmentKey = null
      rawAlignmentResult = null
    }
    modelAlignmentState = ModelAlignmentState.Idle
    alignmentResultState = alignmentResultState.onInputChanged(hadVisibleResult)
    lastExport = null
  }

  /** 新建时彻底清空项目，包括参数；演示导出任务也必须一起停止。 */
  private fun resetProjectData(resetSettings: Boolean) {
    exportJob?.cancel()
    exportJob = null
    exportRunning = false
    exportProgress = 0f
    exportStage = ExportStage.Composite
    lastExport = null
    modelAlignmentToken++
    modelAlignmentJob?.cancel()
    modelAlignmentJob = null
    rawAlignmentKey = null
    rawAlignmentResult = null
    modelAlignmentState = ModelAlignmentState.Idle
    alignmentResultState = AlignmentResultState()

    stripJob?.cancel()
    stripJob = null
    audioJob?.cancel()
    audioJob = null
    loadJobs.values.forEach { it.cancel() }
    loadJobs.clear()
    importRoleTokens.clear()

    draft = ImportDraft()
    alignRanges = null
    audioOffsetMs = 0L
    frameStrips = emptyMap()
    audioWaveforms = emptyMap()
    rangesOwner = null
    stripOwner = null
    audioOwner = null
    if (resetSettings) {
      alignmentSettings = AlignmentSettings()
      resultAudioSettings = ResultAudioSettings()
      exportQuality = ExportQuality.FHD1080
    }
  }

  private fun rawKey(
    ready: ReadyMedia,
    ranges: AlignRanges,
    settings: AlignmentSettings,
  ): RawAlignmentKey =
    RawAlignmentKey(
      referenceUri = ready.reference.uri,
      practiceUri = ready.practice.uri,
      referenceStartMs = ranges.reference.startMs,
      referenceEndMs = ranges.reference.endMs,
      practiceStartMs = ranges.practice.startMs,
      practiceEndMs = ranges.practice.endMs,
      referenceDurationMs = ready.reference.durationMs,
      practiceDurationMs = ready.practice.durationMs,
      fps = settings.fps,
      mirror = settings.mirror,
    )

  override fun onCleared() {
    mainHandler.removeCallbacksAndMessages(null)
    super.onCleared()
  }
}

private const val EXPORT_STEPS_PER_STAGE = 20
private const val EXPORT_STEP_MS = 45L

private data class RawAlignmentKey(
  val referenceUri: Uri,
  val practiceUri: Uri,
  val referenceStartMs: Long,
  val referenceEndMs: Long,
  val practiceStartMs: Long,
  val practiceEndMs: Long,
  val referenceDurationMs: Long,
  val practiceDurationMs: Long,
  val fps: Int,
  val mirror: String,
)
