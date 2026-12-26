package com.hepai.mobile

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoMetadataLoader
import com.hepai.mobile.ui.import.ImportDraft
import com.hepai.mobile.ui.import.ImportSlotState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class AppScreen { Home, Preview }

/**
 * 一次新建流程的临时状态。素材 URI 与已读取的元数据都保存在这里，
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

  private val loadJobs = mutableMapOf<MediaRole, Job>()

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

  fun startPreview() {
    if (!draft.isComplete || draft.isBusy) return
    failedRole = null
    isImportSheetOpen = false
    screen = AppScreen.Preview
  }

  fun backToHome() {
    screen = AppScreen.Home
  }

  /** 从预览页回到选片抽屉，保留已有选择，只替换需要更换的素材。 */
  fun changeMedia() {
    screen = AppScreen.Home
    failedRole = null
    isImportSheetOpen = true
  }
}
