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
import com.hepai.mobile.engine.AlignmentTiming
import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.engine.ModelAlignmentState
import com.hepai.mobile.engine.parseRawModelAlignmentResult
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.media.AudioWaveformLoader
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoFrameStripLoader
import com.hepai.mobile.media.VideoMetadataLoader
import com.hepai.mobile.ui.align.AlignRanges
import com.hepai.mobile.ui.align.clampRange
import com.hepai.mobile.ui.align.snapAudioOffset
import com.hepai.mobile.ui.import.ImportDraft
import com.hepai.mobile.ui.import.ImportSlotState
import com.hepai.mobile.ui.import.ReadyMedia
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen { Home, Align }

/**
 * 一次新建流程的临时状态。素材 URI、元数据、区间选择都保存在这里，
 * 因此旋转屏幕不会丢；进程重建后的项目持久化尚未接入。
 */
class HepaiViewModel(application: Application) : AndroidViewModel(application) {
  var screen by mutableStateOf(AppScreen.Home)
    private set

  var draft by mutableStateOf(ImportDraft())
    private set

  var isImportSheetOpen by mutableStateOf(false)
    private set

  var failedRole by mutableStateOf<MediaRole?>(null)
    private set

  var alignRanges by mutableStateOf<AlignRanges?>(null)
    private set

  var frameStrips by mutableStateOf<Map<MediaRole, List<Bitmap>>>(emptyMap())
    private set

  var audioWaveforms by mutableStateOf<Map<MediaRole, AudioWaveform?>>(emptyMap())
    private set

  var audioOffsetMs by mutableStateOf(0L)
    private set

  var modelAlignmentState by mutableStateOf<ModelAlignmentState>(ModelAlignmentState.Idle)
    private set

  private val loadJobs = mutableMapOf<MediaRole, Job>()
  private var rangesOwner: Pair<Uri, Uri>? = null
  private var stripOwner: Pair<Uri, Uri>? = null
  private var stripJob: Job? = null
  private var audioOwner: Pair<Uri, Uri>? = null
  private var audioJob: Job? = null
  private var modelAlignmentJob: Job? = null
  private var modelAlignmentToken = 0
  private var rawAlignmentKey: RawAlignmentKey? = null
  private var rawAlignmentResult: ModelAlignmentResult? = null
  private val mainHandler = Handler(Looper.getMainLooper())

  fun openImportSheet() {
    failedRole = null
    isImportSheetOpen = true
  }

  fun closeImportSheet() {
    failedRole = null
    isImportSheetOpen = false
  }

  fun onVideoPicked(role: MediaRole, uri: Uri?) {
    if (uri == null) return

    failedRole = null
    resetModelAlignment()
    val previousAsset = draft.slot(role).asset
    draft = draft.withSlot(role, ImportSlotState(asset = previousAsset, isLoading = true))

    loadJobs[role]?.cancel()
    loadJobs[role] =
      viewModelScope.launch {
        val context = getApplication<Application>().applicationContext
        val asset = withContext(Dispatchers.IO) { VideoMetadataLoader.load(context, uri) }
        val currentAsset = asset ?: draft.slot(role).asset
        draft = draft.withSlot(role, ImportSlotState(asset = currentAsset, isLoading = false))
        if (asset == null) failedRole = role
      }
  }

  fun startAlign() {
    if (!draft.isComplete || draft.isBusy) return
    val ready = draft.ready ?: return
    failedRole = null
    isImportSheetOpen = false

    val owner = ready.reference.uri to ready.practice.uri
    if (rangesOwner != owner || alignRanges == null) {
      alignRanges = AlignRanges.full(ready.reference.durationMs, ready.practice.durationMs)
      audioOffsetMs = 0L
      resetModelAlignment()
    }
    rangesOwner = owner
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
    alignRanges = ranges.withRange(role, clampRange(startMs, endMs, durationMs))
    resetModelAlignment()
  }

  fun resetRanges() {
    val ready = draft.ready ?: return
    alignRanges = AlignRanges.full(ready.reference.durationMs, ready.practice.durationMs)
    audioOffsetMs = 0L
    resetModelAlignment()
  }

  /**
   * The audio axis places the practice clip (video + audio) on the common timeline. It is a
   * timeline offset only; the two video selections remain independently editable and are not
   * rewritten by this action.
   */
  fun updateAudioOffset(rawOffsetMs: Double) {
    val ready = draft.ready ?: return
    if (audioWaveforms[MediaRole.Reference] == null || audioWaveforms[MediaRole.Practice] == null) {
      return
    }
    audioOffsetMs =
      snapAudioOffset(rawOffsetMs, ready.reference.durationMs, ready.practice.durationMs)
  }

  fun resetAudioOffset() {
    audioOffsetMs = 0L
  }

  private fun ensureAudioWaveforms(ready: ReadyMedia) {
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
    val owner = ready.reference.uri to ready.practice.uri
    if (stripOwner == owner && frameStrips.isNotEmpty()) return

    stripJob?.cancel()
    stripOwner = owner
    frameStrips = emptyMap()
    stripJob =
      viewModelScope.launch {
        val context = getApplication<Application>().applicationContext
        val referenceFrames =
          withContext(Dispatchers.IO) {
            VideoFrameStripLoader.load(
              context = context,
              uri = ready.reference.uri,
              durationMs = ready.reference.durationMs,
              rotationDegrees = ready.reference.rotationDegrees,
            )
          }
        val practiceFrames =
          withContext(Dispatchers.IO) {
            VideoFrameStripLoader.load(
              context = context,
              uri = ready.practice.uri,
              durationMs = ready.practice.durationMs,
              rotationDegrees = ready.practice.rotationDegrees,
            )
          }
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

  /** 从对齐页回到选片抽屉，保留已有选择与区间，只替换需要更换的素材。 */
  fun changeMedia() {
    screen = AppScreen.Home
    failedRole = null
    isImportSheetOpen = true
    resetModelAlignment()
  }

  fun startModelAlignment(
    fps: Int,
    mirror: String,
    timingMode: AlignmentTimingMode,
    timingPolicy: AlignmentTimingPolicy,
  ) {
    if (fps != 5 && fps != 10 && fps != 15) return
    if (mirror != "auto" && mirror != "no" && mirror != "yes") return
    if (!timingPolicy.isValid()) return
    if (modelAlignmentState is ModelAlignmentState.Running) return
    val ready = draft.ready ?: return
    val ranges = alignRanges ?: return

    val key =
      RawAlignmentKey(
        referenceUri = ready.reference.uri,
        practiceUri = ready.practice.uri,
        referenceStartMs = ranges.reference.startMs,
        referenceEndMs = ranges.reference.endMs,
        practiceStartMs = ranges.practice.startMs,
        practiceEndMs = ranges.practice.endMs,
        referenceDurationMs = ready.reference.durationMs,
        practiceDurationMs = ready.practice.durationMs,
        fps = fps,
        mirror = mirror,
      )
    val cached = rawAlignmentKey == key && rawAlignmentResult != null

    modelAlignmentJob?.cancel()
    val token = ++modelAlignmentToken
    modelAlignmentState =
      ModelAlignmentState.Running(if (cached) "应用时序参数" else "准备分析", 0f)
    modelAlignmentJob =
      viewModelScope.launch {
        try {
          val raw =
            if (cached) {
              rawAlignmentResult
                ?: error("缺少可复用的模型结果")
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
                  fps = fps,
                  mirror = mirror,
                  onProgress = { stage, fraction ->
                    mainHandler.post {
                      if (token == modelAlignmentToken &&
                        modelAlignmentState is ModelAlignmentState.Running
                      ) {
                        modelAlignmentState =
                          ModelAlignmentState.Running(stage, fraction.coerceIn(0f, 1f))
                      }
                    }
                  },
                )
              if (token != modelAlignmentToken) return@launch
              parseRawModelAlignmentResult(
                run = run,
                mirrorMode = mirror,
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
              modelAlignmentState = ModelAlignmentState.Running("应用时序参数", 0.96f)
            }
          }
          val result = withContext(Dispatchers.Default) {
            AlignmentTiming.apply(raw, timingMode, timingPolicy)
          }
          if (token == modelAlignmentToken) {
            modelAlignmentState = ModelAlignmentState.Completed(result)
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

  fun cancelModelAlignment() {
    if (modelAlignmentState !is ModelAlignmentState.Running) return
    resetModelAlignment()
  }

  fun dismissModelAlignment() {
    if (modelAlignmentState is ModelAlignmentState.Running) return
    modelAlignmentState = ModelAlignmentState.Idle
  }

  private fun resetModelAlignment() {
    modelAlignmentToken++
    modelAlignmentJob?.cancel()
    modelAlignmentJob = null
    rawAlignmentKey = null
    rawAlignmentResult = null
    modelAlignmentState = ModelAlignmentState.Idle
  }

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
