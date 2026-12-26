package com.hepai.mobile

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoFrameStripLoader
import com.hepai.mobile.media.VideoMetadataLoader
import com.hepai.mobile.ui.align.AlignRanges
import com.hepai.mobile.ui.align.clampRange
import com.hepai.mobile.ui.import.ImportDraft
import com.hepai.mobile.ui.import.ImportSlotState
import com.hepai.mobile.ui.import.ReadyMedia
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

  private val loadJobs = mutableMapOf<MediaRole, Job>()
  private var rangesOwner: Pair<Uri, Uri>? = null
  private var stripOwner: Pair<Uri, Uri>? = null
  private var stripJob: Job? = null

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
    }
    rangesOwner = owner
    ensureStrips(ready)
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
  }

  fun resetRanges() {
    val ready = draft.ready ?: return
    alignRanges = AlignRanges.full(ready.reference.durationMs, ready.practice.durationMs)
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
  }
}
