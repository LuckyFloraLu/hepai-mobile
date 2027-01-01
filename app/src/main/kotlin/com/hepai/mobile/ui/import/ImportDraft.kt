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
) {
  val differentDurations get() = reference.durationMs != practice.durationMs
}

enum class ImportSheetMode { New, Replace, Again }

enum class ImportReadiness { Loading, Ready, MissingBoth, MissingReference, MissingPractice }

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

  val hasAnyAsset: Boolean
    get() = reference.asset != null || practice.asset != null

  val readiness: ImportReadiness
    get() =
      importReadiness(
        referenceSelected = reference.asset != null,
        practiceSelected = practice.asset != null,
        busy = isBusy,
      )
}

fun importReadiness(
  referenceSelected: Boolean,
  practiceSelected: Boolean,
  busy: Boolean,
): ImportReadiness =
  when {
    busy -> ImportReadiness.Loading
    referenceSelected && practiceSelected -> ImportReadiness.Ready
    !referenceSelected && !practiceSelected -> ImportReadiness.MissingBoth
    !referenceSelected -> ImportReadiness.MissingReference
    else -> ImportReadiness.MissingPractice
  }

/** 只有换了视频本身才需要重置区间、偏移和结果；重新选同一段素材不产生副作用。 */
fun ImportDraft.mediaChangedFrom(previous: ImportDraft): Boolean =
  mediaChanged(
    previousReferenceUri = previous.reference.asset?.uri?.toString(),
    previousPracticeUri = previous.practice.asset?.uri?.toString(),
    newReferenceUri = reference.asset?.uri?.toString(),
    newPracticeUri = practice.asset?.uri?.toString(),
  )

internal fun mediaChanged(
  previousReferenceUri: String?,
  previousPracticeUri: String?,
  newReferenceUri: String?,
  newPracticeUri: String?,
): Boolean =
  previousReferenceUri != newReferenceUri || previousPracticeUri != newPracticeUri
