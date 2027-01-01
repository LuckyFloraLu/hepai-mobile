package com.hepai.mobile

/**
 * Which source is used for the result soundtrack. Both sources are independent 1x audio tracks
 * placed on the common result timeline; [Mute] has no track.
 */
enum class ResultAudioSource { Reference, Practice, Mute }

const val RESULT_AUDIO_STEP_MS = 50L
const val RESULT_CLIP_STEP_MS = 50L
private const val MAX_RESULT_OFFSET_MS = 24L * 60L * 60L * 1000L

data class ResultAudioSettings(
  val source: ResultAudioSource = ResultAudioSource.Reference,
  val volume: Float = 1f,
  /** Start position inside the selected audio source (ms). */
  val sourceStartMs: Long = 0L,
  /** Common-timeline position where the selected audio clip starts (ms). */
  val offsetMs: Long = 0L,
)

/** Result-timeline range included in an export. [endMs] is exclusive. */
data class ExportRange(
  val startMs: Long,
  val endMs: Long,
) {
  val durationMs: Long
    get() = (endMs - startMs).coerceAtLeast(0L)
}

enum class ExportQuality(val label: String) {
  HD720("720p"),
  FHD1080("1080p"),
  UHD4K("4K"),
}

enum class ExportStage { Composite, Save }

/** What the done page needs to describe the last (completed) export. */
data class ExportSummary(
  val quality: ExportQuality,
  val durationMs: Long,
  val audioSource: ResultAudioSource,
  val uri: android.net.Uri,
  val encodedShortSide: Int,
)

private fun snapToAudioStep(valueMs: Long, maxMs: Long): Long {
  if (maxMs <= 0L) return 0L
  val bounded = valueMs.coerceIn(0L, maxMs)
  val stepped = ((bounded + RESULT_AUDIO_STEP_MS / 2) / RESULT_AUDIO_STEP_MS) * RESULT_AUDIO_STEP_MS
  return stepped.coerceIn(0L, maxMs)
}

internal fun audioSourceDurationMs(
  source: ResultAudioSource,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): Long =
  when (source) {
    ResultAudioSource.Reference -> referenceDurationMs
    ResultAudioSource.Practice -> practiceDurationMs
    ResultAudioSource.Mute -> 0L
  }.coerceAtLeast(0L)

internal fun audioClipLengthMs(
  settings: ResultAudioSettings,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): Long {
  if (settings.source == ResultAudioSource.Mute) return 0L
  val duration = audioSourceDurationMs(settings.source, referenceDurationMs, practiceDurationMs)
  return (duration - settings.sourceStartMs).coerceAtLeast(0L)
}

internal fun computeCommonResultDurationMs(
  planDurationMs: Long,
  clipStartMs: Long,
  settings: ResultAudioSettings,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): Long {
  val resultEnd = clipStartMs + planDurationMs.coerceAtLeast(0L)
  val audioEnd =
    if (settings.source == ResultAudioSource.Mute) {
      0L
    } else {
      settings.offsetMs +
        audioClipLengthMs(settings, referenceDurationMs, practiceDurationMs)
    }
  return maxOf(resultEnd, audioEnd, 1L)
}

/** Keeps saved draft values valid while media or the selected audio source changes. */
internal fun normalizeResultAudio(
  settings: ResultAudioSettings,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): ResultAudioSettings {
  val sourceDuration =
    audioSourceDurationMs(settings.source, referenceDurationMs, practiceDurationMs)
  val maxStart = (sourceDuration - 1L).coerceAtLeast(0L)
  val volume = if (settings.volume.isFinite()) settings.volume.coerceIn(0f, 1f) else 1f
  val offset = snapResultClipStartMs(settings.offsetMs)
  return settings.copy(
    volume = volume,
    sourceStartMs = snapToAudioStep(settings.sourceStartMs, maxStart),
    offsetMs = offset,
  )
}

/**
 * Position inside the selected audio source for a common result time. Returns null while the
 * audio has not started yet, after the source ends, or when the source is muted.
 */
internal fun resultAudioPositionMs(
  settings: ResultAudioSettings,
  elapsedMs: Long,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): Long? {
  if (settings.source == ResultAudioSource.Mute) return null
  if (elapsedMs < settings.offsetMs) return null
  val sourceDuration =
    audioSourceDurationMs(settings.source, referenceDurationMs, practiceDurationMs)
  val position = settings.sourceStartMs + (elapsedMs - settings.offsetMs)
  return position.takeIf { it >= 0L && it < sourceDuration }
}

/** How the selected audio is clipped for an export window on the common result timeline. */
internal data class AudioClipPlacement(
  /** Silence before the audio starts, relative to the beginning of the export. */
  val gapMs: Long,
  /** First source sample used, in ms. */
  val sourceStartMs: Long,
  /** How many ms of the source are included. */
  val playMs: Long,
)

internal fun audioClipPlacement(
  settings: ResultAudioSettings,
  exportStartMs: Long,
  exportEndMs: Long,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): AudioClipPlacement? {
  if (settings.source == ResultAudioSource.Mute) return null
  val exportDuration = exportEndMs - exportStartMs
  if (exportDuration <= 0L) return null
  val sourceDuration =
    audioSourceDurationMs(settings.source, referenceDurationMs, practiceDurationMs)
  if (sourceDuration <= 0L) return null
  val audioOffset = settings.offsetMs
  val gap = (audioOffset - exportStartMs).coerceIn(0L, exportDuration)
  if (gap >= exportDuration) return null
  val consumedBefore = (exportStartMs - audioOffset).coerceAtLeast(0L)
  val sourceStart = settings.sourceStartMs + consumedBefore
  if (sourceStart >= sourceDuration) return null
  val play = minOf(sourceDuration - sourceStart, exportDuration - gap)
  if (play <= 0L) return null
  return AudioClipPlacement(gapMs = gap, sourceStartMs = sourceStart, playMs = play)
}

/** Signed placement on the common clock. Time before zero is available for preview. */
internal fun snapResultClipStartMs(valueMs: Long): Long {
  val bounded = valueMs.coerceIn(-MAX_RESULT_OFFSET_MS, MAX_RESULT_OFFSET_MS)
  val magnitude = ((kotlin.math.abs(bounded) + RESULT_CLIP_STEP_MS / 2) / RESULT_CLIP_STEP_MS) * RESULT_CLIP_STEP_MS
  return if (bounded < 0) -magnitude else magnitude
}

/** Resolves an export range against the current result duration. A null end means full movie. */
internal fun clampExportRange(startMs: Long, endMs: Long?, durationMs: Long): ExportRange {
  val duration = durationMs.coerceAtLeast(1L)
  val safeEnd = (endMs ?: duration).coerceIn(1L, duration)
  val safeStart = startMs.coerceIn(0L, (safeEnd - 1L).coerceAtLeast(0L))
  return ExportRange(safeStart, safeEnd)
}
