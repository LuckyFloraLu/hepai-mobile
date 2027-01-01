package com.hepai.mobile.engine

import com.hepai.mobile.media.MediaRole
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** The VIDEO tracker depends on the whole sequence, including its guide-clock timestamps. */
internal data class PoseKey(
  val uri: String,
  val startMs: Long,
  val endMs: Long,
  val fps: Int,
  val samples: List<PoseSample>?,
)

/** Confined to one editor. At most one complete sequence per track, never any bitmaps. */
internal class PoseCache {
  private val entries = mutableMapOf<MediaRole, Pair<PoseKey, PoseSequenceData>>()

  fun invalidate(role: MediaRole) {
    entries.remove(role)
  }

  suspend fun getOrExtract(
    role: MediaRole,
    key: PoseKey,
    extract: suspend () -> PoseSequenceData,
  ): PoseSequenceData {
    currentCoroutineContext().ensureActive()
    val entry = entries[role]
    if (entry?.first == key) return entry.second
    val sequence = extract()
    currentCoroutineContext().ensureActive()
    entries[role] = key to sequence
    return sequence
  }
}
