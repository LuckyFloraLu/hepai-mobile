package com.hepai.mobile.ui.import

import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset

data class ImportSlotState(
  val asset: VideoAsset? = null,
  val isLoading: Boolean = false,
)

/** 两段素材都被读取完成时，下一步才可用。 */
data class ReadyMedia(
  val reference: VideoAsset,
  val practice: VideoAsset,
)

data class ImportDraft(
  val reference: ImportSlotState = ImportSlotState(),
  val practice: ImportSlotState = ImportSlotState(),
) {
  fun slot(role: MediaRole): ImportSlotState =
    when (role) {
      MediaRole.Reference -> reference
      MediaRole.Practice -> practice
    }

  fun withSlot(role: MediaRole, state: ImportSlotState): ImportDraft =
    when (role) {
      MediaRole.Reference -> copy(reference = state)
      MediaRole.Practice -> copy(practice = state)
    }

  val isComplete: Boolean
    get() = reference.asset != null && practice.asset != null

  val isBusy: Boolean
    get() = reference.isLoading || practice.isLoading

  val ready: ReadyMedia?
    get() {
      val reference = reference.asset ?: return null
      val practice = practice.asset ?: return null
      return ReadyMedia(reference = reference, practice = practice)
    }
}
