package com.hepai.mobile

import android.app.Application
import android.content.Intent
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
import com.hepai.mobile.engine.AlignmentFallback
import com.hepai.mobile.engine.AlignmentStage
import com.hepai.mobile.engine.AlignmentTiming
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.engine.PoseCache
import com.hepai.mobile.engine.parseRawModelAlignmentResult
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.media.AudioWaveformLoader
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.VideoFrameStripLoader
import com.hepai.mobile.media.VideoMetadataLoader
import com.hepai.mobile.ui.align.TimelineEditor
import com.hepai.mobile.ui.align.VideoPlacement
import com.hepai.mobile.ui.align.AlignRanges
import com.hepai.mobile.ui.align.ClipRange
import com.hepai.mobile.ui.align.clampRange
import com.hepai.mobile.ui.align.commonRanges
import com.hepai.mobile.ui.align.commonTimeline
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen { Home, Align, Result, Export, Done }

/** Why the save dialog was opened. */
enum class ProjectSavePrompt { LeaveProject, ExitApp }

/**
 * 当前编辑会话。素材 URI、元数据、区间、参数和结果都保存在这里；保存草稿时
 * 会写入本地文件，下一次启动可以继续。
 */
class HepaiViewModel(application: Application) : AndroidViewModel(application) {
  var screen by mutableStateOf(AppScreen.Home)
    private set

  private val history = mutableListOf<AppScreen>()
  private var restorePicker: ImportSheetMode? = null
  var timeline by mutableStateOf<PracticeTimeline?>(null)
    private set
  var exportError by mutableStateOf<String?>(null)
    private set
  fun dismissExportError() { exportError = null }

  private fun push(next: AppScreen) {
    if (screen != next) { history.add(screen); screen = next }
  }

  /**
   * Result and Align are two views of one editing step, not two independent history
   * layers. Drop stale copies before opening either so Back can never bounce between
   * them forever while still returning Adjust to the result it came from.
   */
  private fun pushDestination(next: AppScreen) {
    if (screen == next) return
    if (next == AppScreen.Align || next == AppScreen.Result) {
      history.removeAll { it == AppScreen.Align || it == AppScreen.Result }
    }
    push(next)
  }
  fun back() {
    val next = history.lastOrNull() ?: AppScreen.Home
    if (next == AppScreen.Home && hasUnsavedProject) {
      savePrompt = ProjectSavePrompt.LeaveProject
      return
    }
    screen = history.removeLastOrNull() ?: AppScreen.Home
    if (screen == AppScreen.Result) applyLinearAnchor()
    if (screen == AppScreen.Home) restorePicker?.let { mode ->
      restorePicker = null
      beginImport(mode, draft)
    }
  }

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

  private var projectEditor: TimelineEditor? = null
  private var placement by mutableStateOf(VideoPlacement())
  // Preserve the requested interval while a result drag temporarily reduces the overlap.
  // Null means all overlapping frames, including newly exposed footage.
  private var selectedReference by mutableStateOf<ClipRange?>(null)
  private var separateRanges by mutableStateOf<AlignRanges?>(null)
  private var pendingLinearAnchor = false
  private var alignmentUndo: AlignmentUndoSnapshot? = null
  val audioOffsetMs get() = placement.relativeMs
  val alignRanges: AlignRanges?
    get() {
      val ready = draft.ready ?: return null
      if (rangesOwner != (ready.reference.uri to ready.practice.uri)) return null
      return separateRanges ?: placement.project(ready.reference.durationMs, ready.practice.durationMs, selectedReference)
    }

  var alignmentSettings by mutableStateOf(AlignmentSettings())
    private set

  var frameStrips by mutableStateOf<Map<MediaRole, List<Bitmap>>>(emptyMap())
    private set

  var audioWaveforms by mutableStateOf<Map<MediaRole, AudioWaveform?>>(emptyMap())
    private set

  var modelAlignmentState by mutableStateOf<ModelAlignmentState>(ModelAlignmentState.Idle)
    private set

  /** 最近一次提交的对齐结果，修改选区草稿时保留。 */
  var alignmentResultState by mutableStateOf(AlignmentResultState())
    private set

  val lastAlignmentResult: ModelAlignmentResult?
    get() = alignmentResultState.lastResult

  /** 曾经有结果，但输入变化后结果已作废；工作台据此显示“需要重新对齐”。 */
  val resultInvalidated: Boolean
    get() = alignmentResultState.invalidated

  /** True after a model alignment until it is undone, reset, or another result replaces it. */
  val canUndoAlignment: Boolean
    get() = alignmentUndo != null

  var transientMessageRes by mutableStateOf<Int?>(null)
    private set

  var resultAudioSettings by mutableStateOf(ResultAudioSettings())
    private set

  /** The default reference soundtrack follows the reference video until it is moved by hand. */
  private var audioLinkedToReference = true

  var exportQuality by mutableStateOf(ExportQuality.FHD1080)
    private set

  var exportStartMs by mutableStateOf(0L)
    private set

  /** Null means "through the end of the result". */
  var exportEndMs by mutableStateOf<Long?>(null)
    private set

  val resultReferenceStartMs get() = placement.reference
  val resultClipStartMs get() = placement.practice

  /** Length of the common result timeline including the shifted result clip and audio tail. */
  val resultCommonDurationMs: Long
    get() {
      val plan = timeline ?: return 1L
      val referenceDurationMs = draft.reference.asset?.durationMs ?: 0L
      val practiceDurationMs = draft.practice.asset?.durationMs ?: 0L
      val audio = normalizeResultAudio(resultAudioSettings, referenceDurationMs, practiceDurationMs)
      return computeCommonResultDurationMs(
        planDurationMs = plan.durationMs,
        clipStartMs = resultClipStartMs,
        settings = audio,
        referenceDurationMs = referenceDurationMs,
        practiceDurationMs = practiceDurationMs,
      )
    }

  val exportRange: ExportRange
    get() = clampExportRange(exportStartMs, exportEndMs, resultCommonDurationMs)

  var exportProgress by mutableStateOf(0f)
    private set

  var exportStage by mutableStateOf(ExportStage.Composite)
    private set

  var exportRunning by mutableStateOf(false)
    private set

  /** 最近一次成功保存的文件。 */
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

  private var rangesOwner by mutableStateOf<Pair<Uri, Uri>?>(null)
  private var stripOwner: Pair<Uri, Uri>? = null
  private var stripJob: Job? = null
  private var audioOwner: Pair<Uri, Uri>? = null
  private var audioJob: Job? = null
  private var modelAlignmentJob: Job? = null
  private var exportJob: Job? = null
  private var modelAlignmentToken = 0
  private var poseCache = PoseCache()
  private var rawAlignmentKey: RawAlignmentKey? = null
  private var rawAlignmentResult: ModelAlignmentResult? = null
  private val mainHandler = Handler(Looper.getMainLooper())

  /** True when the editable project differs from the last local save. */
  var projectDirty by mutableStateOf(false)
    private set

  /** Set after the user explicitly chooses not to save; cleared by the next edit. */
  private var backgroundSaveSuppressed = false

  var savePrompt by mutableStateOf<ProjectSavePrompt?>(null)
    private set

  var deletePrompt by mutableStateOf(false)
    private set

  /** Set after the user explicitly confirms leaving the app. */
  var exitRequested by mutableStateOf(false)
    private set

  val hasUnsavedProject: Boolean
    get() = draft.ready != null && projectDirty

  init {
    restoreSavedProject()
  }

  private fun markProjectDirty() {
    if (draft.ready != null) {
      projectDirty = true
      backgroundSaveSuppressed = false
    }
  }

  /**
   * Android cannot show an exit dialog when the user presses Home or swipes the app away,
   * so keep the draft safe instead. Explicit in-app exits still ask first.
   */
  fun saveOnBackground() {
    if (!hasUnsavedProject || backgroundSaveSuppressed || savePrompt != null || deletePrompt) return
    if (saveProjectDraft()) {
      transientMessageRes = R.string.project_saved
    }
  }

  private fun persistReadPermission(uri: Uri) {
    if (uri.scheme != "content") return
    runCatching {
      getApplication<Application>().contentResolver.takePersistableUriPermission(
        uri,
        Intent.FLAG_GRANT_READ_URI_PERMISSION,
      )
    }
  }

  private fun canRead(uri: Uri): Boolean =
    if (uri.scheme == "file") File(uri.path.orEmpty()).canRead()
    else runCatching {
      getApplication<Application>().contentResolver
        .openAssetFileDescriptor(uri, "r")
        ?.use { true } ?: false
    }.getOrDefault(false)

  /** Restore only the editable project; the app still opens on the home screen. */
  private fun restoreSavedProject() {
    val saved = ProjectStore.load(getApplication()) ?: return
    if (!canRead(saved.reference.uri) || !canRead(saved.practice.uri)) {
      ProjectStore.clear(getApplication())
      transientMessageRes = R.string.project_restore_unavailable
      return
    }
    lastReference = saved.reference
    draft =
      ImportDraft(
        ImportSlotState(asset = saved.reference),
        ImportSlotState(asset = saved.practice),
      )
    rangesOwner = saved.reference.uri to saved.practice.uri
    separateRanges = saved.ranges.takeIf { saved.separate }
    selectedReference = saved.ranges.reference.takeUnless { saved.separate }
    placement = saved.placement
    alignmentSettings = saved.settings
    timeline = saved.timeline
    alignmentResultState = saved.resultState
    resultAudioSettings =
      normalizeResultAudio(
        saved.audioSettings,
        saved.reference.durationMs,
        saved.practice.durationMs,
      )
    audioLinkedToReference = saved.audioLinked
    exportQuality = saved.exportQuality
    exportStartMs = saved.exportStartMs
    exportEndMs = saved.exportEndMs
    pendingLinearAnchor = saved.pendingLinearAnchor
    projectEditor = null
    rawAlignmentKey = null
    rawAlignmentResult = null
    alignmentUndo = saved.alignmentUndo
    projectDirty = false
    refreshRestoredThumbnails(saved)
  }

  /** Thumbnails are display-only, so they are not part of the saved project. */
  private fun refreshRestoredThumbnails(saved: SavedProject) {
    viewModelScope.launch {
      val context = getApplication<Application>().applicationContext
      val reference = VideoMetadataLoader.load(context, saved.reference.uri) ?: return@launch
      val practice = VideoMetadataLoader.load(context, saved.practice.uri) ?: return@launch
      if (draft.reference.asset?.uri != saved.reference.uri ||
        draft.practice.asset?.uri != saved.practice.uri
      ) {
        return@launch
      }
      var next = draft
      reference.thumbnail?.let { thumbnail ->
        val current = next.reference.asset ?: return@let
        next = next.withSlot(MediaRole.Reference, currentSlot(next, MediaRole.Reference, current.copy(thumbnail = thumbnail)))
      }
      practice.thumbnail?.let { thumbnail ->
        val current = next.practice.asset ?: return@let
        next = next.withSlot(MediaRole.Practice, currentSlot(next, MediaRole.Practice, current.copy(thumbnail = thumbnail)))
      }
      draft = next
      lastReference = next.reference.asset
    }
  }

  private fun currentSlot(
    draft: ImportDraft,
    role: MediaRole,
    asset: VideoAsset,
  ): ImportSlotState = draft.slot(role).copy(asset = asset)

  /** Write the complete project so the Home screen can offer Continue after a fresh launch. */
  private fun saveProjectDraft(): Boolean {
    val ready = draft.ready ?: return false
    val ranges = alignRanges ?: return false
    val plan = timeline ?: return false
    persistReadPermission(ready.reference.uri)
    persistReadPermission(ready.practice.uri)
    val saved =
      SavedProject(
        reference = ready.reference,
        practice = ready.practice,
        ranges = ranges,
        separate = separateRanges != null,
        placement = placement,
        settings = alignmentSettings,
        timeline = plan,
        resultState = alignmentResultState,
        audioSettings = resultAudioSettings,
        audioLinked = audioLinkedToReference,
        exportQuality = exportQuality,
        exportStartMs = exportStartMs,
        exportEndMs = exportEndMs,
        pendingLinearAnchor = pendingLinearAnchor,
        alignmentUndo = alignmentUndo,
      )
    if (!ProjectStore.save(getApplication(), saved)) return false
    projectDirty = false
    return true
  }

  fun requestLeaveProject() {
    if (screen == AppScreen.Home) return
    if (modelAlignmentState is ModelAlignmentState.Running) return
    if (hasUnsavedProject) savePrompt = ProjectSavePrompt.LeaveProject
    else backToHome()
  }

  fun requestExitApp() {
    if (hasUnsavedProject) savePrompt = ProjectSavePrompt.ExitApp
    else exitRequested = true
  }

  fun requestDeleteProject() {
    if (!hasProjectDraft) return
    if (modelAlignmentState is ModelAlignmentState.Running || exportRunning) return
    deletePrompt = true
  }

  fun confirmDeleteProject() {
    if (!deletePrompt) return
    deletePrompt = false
    resetProjectData(resetSettings = true)
    lastReference = null
    transientMessageRes = R.string.project_deleted
  }

  fun dismissDeleteProject() {
    deletePrompt = false
  }

  fun saveAndContinue() {
    val reason = savePrompt ?: return
    if (!saveProjectDraft()) {
      transientMessageRes = R.string.project_save_failed
      return
    }
    savePrompt = null
    transientMessageRes = R.string.project_saved
    when (reason) {
      ProjectSavePrompt.LeaveProject -> backToHome()
      ProjectSavePrompt.ExitApp -> exitRequested = true
    }
  }

  fun skipSaveAndContinue() {
    val reason = savePrompt ?: return
    backgroundSaveSuppressed = true
    savePrompt = null
    when (reason) {
      ProjectSavePrompt.LeaveProject -> backToHome()
      ProjectSavePrompt.ExitApp -> exitRequested = true
    }
  }

  fun dismissSavePrompt() {
    savePrompt = null
  }

  fun consumeExitRequest() {
    exitRequested = false
  }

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
          markProjectDirty()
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

    persistReadPermission(uri)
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
    for (role in MediaRole.entries) {
      if (previous.slot(role).asset !== target.slot(role).asset) poseCache.invalidate(role)
    }
    invalidateImportLoads()
    isImportSheetOpen = false
    importSheetMode = null
    importDraft = ImportDraft()
    importFailedRoles = emptySet()

    when (mode) {
      ImportSheetMode.New -> {
        // 新建项目从干净的时间线、参数和缓存开始；确认前不会改动现有项目。
        val changed = target.mediaChangedFrom(previous) || timeline == null
        if (changed) resetProjectData(resetSettings = true)
        draft = target
        restorePicker = ImportSheetMode.New
        activateProject(ready, resetRanges = changed)
        markProjectDirty()
      }

      ImportSheetMode.Replace -> {
        val mediaChanged = target.mediaChangedFrom(previous)
        draft = target
        if (mediaChanged) {
          activateProject(ready, resetRanges = true)
          markProjectDirty()
        } else {
          // 重新选择同一段视频：不重置区间、偏移和结果。
          screen = AppScreen.Align
        }
      }

      ImportSheetMode.Again -> {
        // 再练一次沿用对齐设置。新素材不等长时两轨都从整段开始。
        val previousRanges = alignRanges
        val wasSeparate = separateRanges != null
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
        restorePicker = ImportSheetMode.Again
        draft = target
        separateRanges = ready.defaultSeparateRanges()
          ?: nextRanges.takeIf { wasSeparate && referenceUnchanged }
        selectedReference = nextRanges.reference.takeUnless { it == ClipRange(0L, ready.reference.durationMs) }
        rangesOwner = ready.reference.uri to ready.practice.uri
        placement = VideoPlacement()
        activateProject(ready, resetRanges = false)
        markProjectDirty()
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
      placement = VideoPlacement()
      selectedReference = null
      separateRanges = ready.defaultSeparateRanges()
      projectEditor = null
      rangesOwner = owner
      invalidateOfferedResult(clearRawCache = true)
      alignmentResultState = AlignmentResultState()
      timeline = null
      exportStartMs = 0L
      exportEndMs = null
    }
    if (timeline == null) refreshLinearDraft(ready)
    ensureStrips(ready)
    ensureAudioWaveforms(ready)
    pushDestination(if (ready.differentDurations && !hasValidResult) AppScreen.Align else AppScreen.Result)
  }

  private fun ReadyMedia.defaultSeparateRanges() = if (differentDurations) {
    AlignRanges.full(reference.durationMs, practice.durationMs)
  } else null

  // The provisional linear edit can be viewed or saved without running the
  // model. After the first match, edits must preserve all committed sections.
  private fun refreshLinearDraft(ready: ReadyMedia) {
    if (hasValidResult) return
    val mapping = separateRanges?.linearAlignment()?.takeIf { ready.differentDurations }
    pendingLinearAnchor = mapping != null
    timeline = if (mapping == null) PracticeTimeline.original(ready.practice.durationMs)
      else PracticeTimeline.linear(ready.practice.durationMs, mapping)
  }

  // Align the guide on entry to the result page, never under a moving handle.
  private fun applyLinearAnchor() {
    if (!pendingLinearAnchor) return
    pendingLinearAnchor = false
    val ranges = separateRanges ?: return
    anchorGuide(requireNotNull(timeline), ranges)
  }

  private fun anchorGuide(plan: PracticeTimeline, ranges: AlignRanges) {
    val anchor = placement.practice + plan.outputMs(ranges.practice.startMs)
    placeVideo(placement.copy(reference = anchor - ranges.reference.startMs))
  }

  internal fun editorForProject(): TimelineEditor {
    val ready = requireNotNull(draft.ready)
    return projectEditor ?: TimelineEditor(
      ready.reference.durationMs, ready.practice.durationMs, requireNotNull(alignRanges), audioOffsetMs,
      initialReferenceStartMs = placement.reference,
      initiallySeparate = separateRanges != null,
    ).also { projectEditor = it }
  }

  internal fun commitEditor() {
    val editor = projectEditor ?: return
    val next = VideoPlacement(editor.referenceStartMs, editor.practiceStartMs)
    val independent = editor.ranges.takeIf { editor.separate }
    if (next == placement && independent == separateRanges && editor.ranges == alignRanges) return
    placeVideo(next)
    projectEditor = editor
    if (independent != separateRanges) {
      separateRanges = independent
      refreshLinearDraft(requireNotNull(draft.ready))
    }
    selectedReference = editor.selection.takeUnless {
      it == ClipRange(editor.axis.playStartMs, editor.axis.playEndMs)
    }
    markProjectDirty()
    invalidateOfferedResult(clearRawCache = true)
  }

  fun updateRange(role: MediaRole, startMs: Long, endMs: Long) {
    val ready = draft.ready ?: return
    separateRanges?.let { ranges ->
      val duration = if (role == MediaRole.Reference) ready.reference.durationMs else ready.practice.durationMs
      val next = ranges.withRange(role, clampRange(startMs, endMs, duration))
      if (next == ranges) return
      separateRanges = next
      refreshLinearDraft(ready)
      projectEditor = null
      markProjectDirty()
      invalidateOfferedResult(clearRawCache = true)
      return
    }
    val offset = if (role == MediaRole.Reference) 0 else audioOffsetMs
    val axis = commonTimeline(audioOffsetMs, ready.reference.durationMs, ready.practice.durationMs)
    val next = commonRanges(axis, audioOffsetMs, ClipRange(startMs + offset, endMs + offset))
    if (alignRanges == next) return
    projectEditor = null
    selectedReference = next.reference.takeUnless { it == ClipRange(axis.playStartMs, axis.playEndMs) }
    markProjectDirty()
    invalidateOfferedResult(clearRawCache = true)
  }

  fun resetRanges() {
    val ready = draft.ready ?: return
    separateRanges = ready.defaultSeparateRanges()
    refreshLinearDraft(ready)
    projectEditor = null
    selectedReference = null
    placeVideo(VideoPlacement())
    markProjectDirty()
    invalidateOfferedResult(clearRawCache = true)
  }

  fun updateAudioOffset(rawOffsetMs: Double, snapToZero: Boolean) {
    val ready = draft.ready ?: return
    val next = snapAudioOffset(rawOffsetMs, ready.reference.durationMs, ready.practice.durationMs, snapToZero)
    if (next == audioOffsetMs) return
    projectEditor = null
    placement = placement.copy(practice = placement.reference + next)
    markProjectDirty()
    invalidateOfferedResult(clearRawCache = true)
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
        if (audioOwner != owner) return@launch
        audioWaveforms = mapOf(MediaRole.Reference to reference)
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
    history.clear()
    restorePicker = null
    screen = AppScreen.Home
  }

  /** 结果页的“调整”和返回都回到工作台，保留已有结果而不是重新弹出结果抽屉。 */
  fun returnToAlign() {
    if (draft.ready == null || alignRanges == null) {
      screen = AppScreen.Home
      return
    }
    modelAlignmentState = ModelAlignmentState.Idle
    pushDestination(AppScreen.Align)
  }

  /** Remove the model mapping without changing the selected inputs or settings. */
  fun undoAlignment() {
    val previous = alignmentUndo ?: return
    if (modelAlignmentState is ModelAlignmentState.Running) return
    alignmentUndo = null
    modelAlignmentState = ModelAlignmentState.Idle
    timeline = previous.timeline
    if (timeline == null) draft.ready?.let { refreshLinearDraft(it) }
    alignmentResultState = previous.resultState
    placement = previous.placement
    resultAudioSettings = previous.audioSettings
    audioLinkedToReference = previous.audioLinked
    exportStartMs = previous.exportStartMs
    exportEndMs = previous.exportEndMs
    pendingLinearAnchor = previous.pendingLinearAnchor
    projectEditor = null
    lastExport = null
    markProjectDirty()
    transientMessageRes = R.string.align_undone_message
    pushDestination(AppScreen.Align)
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

  fun updateResultAudioSettings(
    settings: ResultAudioSettings,
    detachFromReference: Boolean = false,
  ) {
    val ready = draft.ready
    val plan = timeline
    val next =
      if (ready != null && plan != null) {
        normalizeResultAudio(settings, ready.reference.durationMs, ready.practice.durationMs)
      } else if (settings.volume.isFinite()) {
        settings.copy(volume = settings.volume.coerceIn(0f, 1f))
      } else {
        settings
      }
    val current = resultAudioSettings
    val wasLinked = audioLinkedToReference
    val referenceAudio = next.source == ResultAudioSource.Reference
    audioLinkedToReference =
      !detachFromReference && referenceAudio &&
        when {
          next.offsetMs == 0L -> true
          next.offsetMs != current.offsetMs -> false
          else -> audioLinkedToReference
        }
    val updated =
      if (audioLinkedToReference) next.copy(offsetMs = placement.reference) else next
    if (updated != current || audioLinkedToReference != wasLinked) {
      resultAudioSettings = updated
      markProjectDirty()
    }
  }

  /** Called by the result timeline and export sheet; the range is resolved against the common result length. */
  fun updateExportRange(startMs: Long, endMs: Long) {
    val duration = resultCommonDurationMs
    val safe = clampExportRange(startMs, endMs, duration)
    val nextEnd = safe.endMs.takeIf { it < duration }
    if (exportStartMs != safe.startMs || exportEndMs != nextEnd) {
      exportStartMs = safe.startMs
      exportEndMs = nextEnd
      markProjectDirty()
    }
  }

  fun updateResultReferenceStart(startMs: Long) {
    placeVideo(placement.copy(reference = snapResultClipStartMs(startMs)))
  }

  fun updateResultClipStart(startMs: Long) {
    placeVideo(placement.copy(practice = snapResultClipStartMs(startMs)))
  }

  private fun placeVideo(next: VideoPlacement) {
    if (placement == next) return
    markProjectDirty()
    val referenceChanged = placement.reference != next.reference
    placement = next
    if (referenceChanged) followReferenceAudio(next.reference)
    projectEditor = null
    // The next alignment checks its raw cache key against both projected intervals.
  }

  private fun followReferenceAudio(referenceStartMs: Long) {
    if (!audioLinkedToReference) return
    val current = resultAudioSettings
    if (current.source != ResultAudioSource.Reference) return
    val ready = draft.ready ?: return
    val next = normalizeResultAudio(
      current.copy(offsetMs = referenceStartMs),
      ready.reference.durationMs,
      ready.practice.durationMs,
    )
    if (next != current) resultAudioSettings = next
  }

  fun updateExportQuality(quality: ExportQuality) {
    if (exportQuality == quality) return
    exportQuality = quality
    markProjectDirty()
  }

  fun startExport(destination: Uri? = null) {
    val ready = draft.ready ?: return
    val plan = timeline ?: return
    if (screen != AppScreen.Result || exportRunning) return
    val audio =
      normalizeResultAudio(resultAudioSettings, ready.reference.durationMs, ready.practice.durationMs)
    val quality = exportQuality
    val commonDurationMs = resultCommonDurationMs
    val range = clampExportRange(exportStartMs, exportEndMs, commonDurationMs)
    exportRunning = true
    lastExport = null
    exportProgress = 0f
    exportStage = ExportStage.Composite
    push(AppScreen.Export)
    exportJob = viewModelScope.launch {
      try {
        val saved = VideoExporter.save(getApplication(), ready.practice, ready.reference, plan, resultClipStartMs, range, audio, quality, destination) { stage, progress ->
          exportStage = stage
          exportProgress = progress
        }
        lastExport = saved
        exportProgress = 1f
        screen = AppScreen.Done
      } catch (cancelled: CancellationException) {
        throw cancelled
      } catch (failure: Exception) {
        android.util.Log.e("HepaiExport", "Export failed", failure)
        exportError = failure.localizedMessage ?: "无法保存视频"
        back()
      } finally {
        exportRunning = false
      }
    }
  }

  fun cancelExport() {
    if (!exportRunning) return
    exportJob?.cancel()
    transientMessageRes = R.string.export_cancelled_message
    back()
  }

  fun updateAlignmentSettings(settings: AlignmentSettings) {
    if (!settings.isValid) return
    val previous = alignmentSettings
    if (settings == previous) return
    val rawInputsChanged = settings.rawAnalysisInputsChanged(previous)
    alignmentSettings = settings
    markProjectDirty()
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
    if (!ranges.canAlign) return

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
                  cache = poseCache,
                  onProgress = { stage, fraction ->
                    mainHandler.post {
                      val current = modelAlignmentState as? ModelAlignmentState.Running
                      if (token == modelAlignmentToken && current != null && stage >= current.stage) {
                        modelAlignmentState = ModelAlignmentState.Running(
                          stage,
                          maxOf(current.progress, fraction.coerceIn(0f, 0.94f)),
                          // Keep the compatibility note while that same stage retries.
                          fallback = if (stage == current.stage) current.fallback else null,
                        )
                      }
                    }
                  },
                  onFallback = { stage, fallback ->
                    android.util.Log.w(
                      "HepaiTiming",
                      "fallback=${fallback.name} stage=${stage.name}",
                    )
                    mainHandler.post {
                      val current = modelAlignmentState as? ModelAlignmentState.Running
                      if (token == modelAlignmentToken && current != null && stage >= current.stage) {
                        modelAlignmentState = ModelAlignmentState.Running(
                          stage,
                          when (stage) {
                            AlignmentStage.ReferencePose -> 0f
                            AlignmentStage.PracticePose -> 0.35f
                            AlignmentStage.Match -> 0.75f
                            AlignmentStage.Timing -> 0.96f
                          },
                          fallback,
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
          val timingStart = android.os.SystemClock.elapsedRealtime()
          val result = withContext(Dispatchers.Default) {
            AlignmentTiming.apply(raw, settings.timingMode, settings.timingPolicy)
          }
          val timingMs = android.os.SystemClock.elapsedRealtime() - timingStart
          android.util.Log.i("HepaiTiming", "timing=${timingMs}ms rawCache=$cached")
          if (token == modelAlignmentToken) {
            val previous =
              AlignmentUndoSnapshot(
                timeline = timeline,
                resultState = alignmentResultState,
                placement = placement,
                audioSettings = resultAudioSettings,
                audioLinked = audioLinkedToReference,
                exportStartMs = exportStartMs,
                exportEndMs = exportEndMs,
                pendingLinearAnchor = pendingLinearAnchor,
              )
            val base = if (hasValidResult) requireNotNull(timeline)
              else PracticeTimeline.original(ready.practice.durationMs)
            val updated = base.replace(result)
            pendingLinearAnchor = false
            timeline = updated
            if (separateRanges != null) anchorGuide(updated, ranges)
            alignmentResultState = alignmentResultState.completed(result)
            alignmentUndo = previous
            markProjectDirty()
            lastExport = null
            modelAlignmentState = ModelAlignmentState.Idle
            // 对齐完成后直接进入原型第 5 页；详细指标在结果页的「详情」中保留。
            pushDestination(AppScreen.Result)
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
    if (!hasValidResult && draft.ready?.differentDurations != true) return
    applyLinearAnchor()
    modelAlignmentState = ModelAlignmentState.Idle
    pushDestination(AppScreen.Result)
    if (timeline?.alignedSections?.isNotEmpty() == true) transientMessageRes = R.string.result_hold_hint
  }

  fun clearTransientMessage() {
    transientMessageRes = null
  }

  /**
   * 输入变化时取消旧任务，按需清除原始匹配。各轨的姿态按完整采样网格独立复用。
   */
  private fun invalidateOfferedResult(clearRawCache: Boolean) {
    modelAlignmentToken++
    modelAlignmentJob?.cancel()
    modelAlignmentJob = null
    if (clearRawCache) {
      rawAlignmentKey = null
      rawAlignmentResult = null
    }
    modelAlignmentState = ModelAlignmentState.Idle
    // Draft changes keep the committed sections viewable. The saved pre-alignment
    // snapshot is still an exact way to remove the generated mapping.
    markProjectDirty()
    lastExport = null
  }

  /** 新建时彻底清空项目，包括参数；演示导出任务也必须一起停止。 */
  private fun resetProjectData(resetSettings: Boolean) {
    ProjectStore.clear(getApplication())
    projectDirty = false
    savePrompt = null
    deletePrompt = false
    isImportSheetOpen = false
    importSheetMode = null
    importDraft = ImportDraft()
    importFailedRoles = emptySet()
    // “再练一次”保留未更换的示范轨，其他新项目不跨项目复用。
    if (resetSettings) poseCache = PoseCache()
    history.clear()
    screen = AppScreen.Home
    timeline = null
    pendingLinearAnchor = false
    restorePicker = null
    exportJob?.cancel()
    exportJob = null
    exportRunning = false
    exportProgress = 0f
    exportStage = ExportStage.Composite
    exportStartMs = 0L
    exportEndMs = null
    placement = VideoPlacement()
    lastExport = null
    modelAlignmentToken++
    modelAlignmentJob?.cancel()
    modelAlignmentJob = null
    rawAlignmentKey = null
    rawAlignmentResult = null
    alignmentUndo = null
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
    projectEditor = null
    selectedReference = null
    separateRanges = null
    frameStrips = emptyMap()
    audioWaveforms = emptyMap()
    rangesOwner = null
    stripOwner = null
    audioOwner = null
    if (resetSettings) {
      alignmentSettings = AlignmentSettings()
      resultAudioSettings = ResultAudioSettings()
      audioLinkedToReference = true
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
