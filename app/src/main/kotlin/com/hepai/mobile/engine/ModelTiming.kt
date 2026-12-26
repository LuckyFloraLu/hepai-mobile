package com.hepai.mobile.engine

import org.json.JSONArray
import org.json.JSONObject

/** The two timing policies supported by the desktop model-alignment workflow. */
enum class AlignmentTimingMode {
  Smooth,
  Precise,
}

data class AlignmentTimingPolicy(
  val minRate: Double = DEFAULT_MIN_RATE,
  val maxRate: Double = DEFAULT_MAX_RATE,
  val maxRateChange: Double = DEFAULT_MAX_RATE_CHANGE,
) {
  fun isValid(): Boolean =
    minRate.isFinite() &&
      minRate > 0.0 &&
      minRate <= 1.0 &&
      maxRate.isFinite() &&
      maxRate >= 1.0 &&
      maxRateChange.isFinite() &&
      maxRateChange > 0.0

  companion object {
    const val DEFAULT_MIN_RATE = 0.8
    const val DEFAULT_MAX_RATE = 1.2
    const val DEFAULT_MAX_RATE_CHANGE = 0.5
    val Default = AlignmentTimingPolicy()
  }
}

data class ModelAlignmentTimingIssue(
  val startSeconds: Double,
  val endSeconds: Double,
  val kind: String,
)

data class ModelAlignmentTiming(
  val averageRate: Double,
  val minSpeed: Double,
  val maxSpeed: Double,
  val maxOffsetSeconds: Double,
  val fallback: Boolean,
  val issues: List<ModelAlignmentTimingIssue>,
)

/**
 * Applies the selected timing policy to a raw model mapping.
 *
 * The smooth path calls the same desktop `smooth-v1` + HiGHS implementation through JNI. The
 * precise path strictly keeps the raw model mapping. Reapplying this to an already smoothed result
 * always starts from [ModelAlignmentResult.rawMappingReferenceSeconds] so switching back and forth
 * does not accumulate edits.
 */
internal object AlignmentTiming {
  fun apply(
    raw: ModelAlignmentResult,
    mode: AlignmentTimingMode,
    policy: AlignmentTimingPolicy,
  ): ModelAlignmentResult {
    require(policy.isValid()) { "流畅速度参数无效" }
    if (mode == AlignmentTimingMode.Precise) {
      requirePreviewShape(raw)
      return raw.copy(
        mappingReferenceSeconds = raw.rawMappingReferenceSeconds,
        mappingPracticeSeconds = raw.rawMappingPracticeSeconds,
        timingMode = AlignmentTimingMode.Precise,
        timingPolicy = policy,
        timing = null,
      )
    }
    requirePreviewShape(raw)
    val request =
      JSONObject()
        .put("referenceDuration", raw.referenceDurationMs / 1000.0)
        .put("practiceDuration", raw.practiceDurationMs / 1000.0)
        .put("practiceStart", raw.practiceStartMs / 1000.0)
        .put("practiceEnd", raw.practiceEndMs / 1000.0)
        .put("minRate", policy.minRate)
        .put("maxRate", policy.maxRate)
        .put("maxRateChange", policy.maxRateChange)
        .put(
          "mapping",
          JSONObject()
            .put("reference", raw.rawMappingReferenceSeconds.asJsonArray())
            .put("practice", raw.rawMappingPracticeSeconds.asJsonArray()),
        )
    val response = JSONObject(NativeAligner.smoothTiming(request.toString()))
    val mapping = response.getJSONObject("mapping")
    val reference = mapping.getJSONArray("reference").toDoubleList()
    val practice = mapping.getJSONArray("practice").toDoubleList()
    require(reference.size >= 2 && reference.size == practice.size) { "平滑映射结果无效" }
    val issuesJson = response.optJSONArray("issues") ?: JSONArray()
    val issues =
      List(issuesJson.length()) { index ->
        val issue = issuesJson.getJSONObject(index)
        ModelAlignmentTimingIssue(
          startSeconds = issue.getDouble("start"),
          endSeconds = issue.getDouble("end"),
          kind = issue.optString("kind", "speed"),
        )
      }
    val timing =
      ModelAlignmentTiming(
        averageRate = response.getDouble("average"),
        minSpeed = response.getDouble("min_speed"),
        maxSpeed = response.getDouble("max_speed"),
        maxOffsetSeconds = response.getDouble("max_offset"),
        fallback = response.optBoolean("fallback", false),
        issues = issues,
      )
    return raw.copy(
      mappingReferenceSeconds = reference,
      mappingPracticeSeconds = practice,
      timingMode = AlignmentTimingMode.Smooth,
      timingPolicy = policy,
      timing = timing,
    )
  }

  private fun requirePreviewShape(raw: ModelAlignmentResult) {
    require(raw.rawMappingReferenceSeconds.size >= 2) { "原始时间映射为空" }
    require(raw.rawMappingReferenceSeconds.size == raw.rawMappingPracticeSeconds.size) {
      "原始时间映射尺寸不匹配"
    }
    require(raw.referenceDurationMs > 0L && raw.practiceDurationMs > 0L) { "素材时长无效" }
    require(raw.practiceStartMs >= 0L && raw.practiceStartMs < raw.practiceEndMs) {
      "原片分析区间无效"
    }
  }
}

private fun List<Double>.asJsonArray(): JSONArray =
  JSONArray().also { array -> forEach { array.put(it) } }

private fun JSONArray.toDoubleList(): List<Double> = List(length()) { getDouble(it) }
