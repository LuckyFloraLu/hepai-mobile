package com.hepai.mobile.engine

import org.json.JSONArray
import org.json.JSONObject

data class ModelAlignmentQuality(
  val detectionRate: Double,
  val torsoVisibleRate: Double,
  val samples: Int,
)

data class ModelAlignmentResult(
  val mirrored: Boolean,
  val mirrorMode: String,
  val cost: Double,
  val mirrorRatio: Double,
  val fps: Int,
  val referenceQuality: ModelAlignmentQuality,
  val practiceQuality: ModelAlignmentQuality,
  val rawMappingReferenceSeconds: List<Double>,
  val rawMappingPracticeSeconds: List<Double>,
  val mappingReferenceSeconds: List<Double>,
  val mappingPracticeSeconds: List<Double>,
  val timingMode: AlignmentTimingMode,
  val timingPolicy: AlignmentTimingPolicy,
  val timing: ModelAlignmentTiming?,
  val warnings: List<String>,
  val elapsedMs: Long,
  val referenceFrames: Int,
  val practiceFrames: Int,
  val referenceStartMs: Long,
  val referenceEndMs: Long,
  val practiceStartMs: Long,
  val practiceEndMs: Long,
  val referenceDurationMs: Long,
  val practiceDurationMs: Long,
)

enum class AlignmentStage { ReferencePose, PracticePose, Match, Timing }

/** A processing path that was abandoned in favour of a compatibility fallback. */
enum class AlignmentFallback { SequentialDecode, GpuInference }

sealed interface ModelAlignmentState {
  data object Idle : ModelAlignmentState

  data class Running(
    val stage: AlignmentStage,
    val progress: Float,
    val fallback: AlignmentFallback? = null,
  ) : ModelAlignmentState

  data class Completed(val result: ModelAlignmentResult) : ModelAlignmentState

  data class Failed(val message: String) : ModelAlignmentState
}

/**
 * Parses the raw model alignment output. The result initially uses the raw mapping in both the
 * "effective" and "raw" slots; [AlignmentTiming.apply] then attaches the selected timing mode.
 */
internal fun parseRawModelAlignmentResult(
  run: EngineRunResult,
  mirrorMode: String,
  referenceStartMs: Long,
  referenceEndMs: Long,
  practiceStartMs: Long,
  practiceEndMs: Long,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
): ModelAlignmentResult {
  val json = JSONObject(run.outputJson)
  val mapping = json.getJSONObject("mapping")
  val referenceTimes = mapping.getJSONArray("reference")
  val practiceTimes = mapping.getJSONArray("practice")
  val qualities = json.getJSONArray("quality")
  val warningsJson = json.optJSONArray("warnings") ?: JSONArray()
  val rawReference = referenceTimes.toDoubleList()
  val rawPractice = practiceTimes.toDoubleList()
  return ModelAlignmentResult(
    mirrored = json.getBoolean("mirrored"),
    mirrorMode = mirrorMode,
    cost = json.getDouble("cost"),
    mirrorRatio = json.optDouble("mirror_ratio", Double.NaN),
    fps = json.optInt("fps", 10),
    referenceQuality = parseQuality(qualities.getJSONObject(0)),
    practiceQuality = parseQuality(qualities.getJSONObject(1)),
    rawMappingReferenceSeconds = rawReference,
    rawMappingPracticeSeconds = rawPractice,
    mappingReferenceSeconds = rawReference,
    mappingPracticeSeconds = rawPractice,
    timingMode = AlignmentTimingMode.Precise,
    timingPolicy = AlignmentTimingPolicy.Default,
    timing = null,
    warnings = List(warningsJson.length()) { warningsJson.getString(it) },
    elapsedMs = run.totalMs,
    referenceFrames = run.referenceFrames,
    practiceFrames = run.practiceFrames,
    referenceStartMs = referenceStartMs,
    referenceEndMs = referenceEndMs,
    practiceStartMs = practiceStartMs,
    practiceEndMs = practiceEndMs,
    referenceDurationMs = referenceDurationMs,
    practiceDurationMs = practiceDurationMs,
  )
}

private fun parseQuality(json: JSONObject): ModelAlignmentQuality =
  ModelAlignmentQuality(
    detectionRate = json.optDouble("detection_rate", Double.NaN),
    torsoVisibleRate =
      json.optJSONObject("visible_rate")?.optDouble("torso", Double.NaN) ?: Double.NaN,
    samples = json.optInt("samples", 0),
  )

private fun JSONArray.toDoubleList(): List<Double> = List(length()) { getDouble(it) }
