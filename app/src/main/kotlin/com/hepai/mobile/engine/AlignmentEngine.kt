package com.hepai.mobile.engine

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.hepai.mobile.media.MediaRole
import org.json.JSONObject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class EngineRunResult(
  val outputJson: String,
  val referenceFrames: Int,
  val practiceFrames: Int,
  val referencePoseMs: Long,
  val practicePoseMs: Long,
  val nativeAlignMs: Long,
  val totalMs: Long,
  val referenceSize: Pair<Int, Int>,
  val practiceSize: Pair<Int, Int>,
)

/** On-device pose extraction followed by the JNI call into hepai's C++ alignment core. */
internal object AlignmentEngine {
  private const val MAX_SAMPLE_PAIRS = 12_000_000.0

  suspend fun run(
    context: Context,
    referenceUri: Uri,
    practiceUri: Uri,
    referenceStartMs: Long,
    referenceEndMs: Long,
    practiceStartMs: Long,
    practiceEndMs: Long,
    fps: Int = 10,
    mirror: String = "no",
    cache: PoseCache = PoseCache(),
    onProgress: (AlignmentStage, Float) -> Unit = { _, _ -> },
    onFallback: (AlignmentStage, AlignmentFallback) -> Unit = { _, _ -> },
  ): EngineRunResult {
    require(fps == 5 || fps == 10 || fps == 15) { "姿态采样率必须是 5/10/15 fps" }
    require(mirror == "no" || mirror == "yes" || mirror == "auto") { "镜像参数无效" }
    require(referenceStartMs >= 0L && referenceEndMs - referenceStartMs >= 500L) {
      "参考分析区间至少需要 0.5 秒"
    }
    require(practiceStartMs >= 0L && practiceEndMs - practiceStartMs >= 500L) {
      "原片分析区间至少需要 0.5 秒"
    }
    val linear = LinearAlignment(referenceStartMs, referenceEndMs, practiceStartMs, practiceEndMs)
    // Preserve the native frame grid for existing equal-length edits.
    val normalize = linear.rate != 1.0 || linear.durationMs * fps < 5000L
    val count = linear.sampleCount(fps).toDouble()
    require(count * count <= MAX_SAMPLE_PAIRS) {
      "分析区间过长，请缩短区间或降低采样率"
    }

    val appContext = context.applicationContext
    val started = SystemClock.elapsedRealtime()

    suspend fun poses(role: MediaRole, uri: Uri, start: Long, end: Long): PoseSequenceData {
      val take = role == MediaRole.Practice
      val stage = if (take) AlignmentStage.PracticePose else AlignmentStage.ReferencePose
      val base = if (take) 0.35f else 0f
      onProgress(stage, base)
      val samples = if (normalize) linear.samples(fps, practice = take) else null
      val key = PoseKey(uri.toString(), start, end, fps, samples)
      return cache.getOrExtract(role, key) {
        PoseExtractor.extract(
          appContext,
          uri,
          start,
          end,
          fps,
          samples,
          onProgress = { onProgress(stage, base + it * 0.35f) },
          onFallback = { onFallback(stage, it) },
        )
      }
    }

    val reference = poses(MediaRole.Reference, referenceUri, referenceStartMs, referenceEndMs)
    val practiceStarted = SystemClock.elapsedRealtime()
    val referencePoseMs = practiceStarted - started
    val practice = poses(MediaRole.Practice, practiceUri, practiceStartMs, practiceEndMs)
    val practicePoseMs = SystemClock.elapsedRealtime() - practiceStarted

    onProgress(AlignmentStage.Match, 0.75f)
    val alignStarted = SystemClock.elapsedRealtime()
    val output =
      withContext(Dispatchers.Default) {
        val json = NativeAligner.align(
          reference.timesSeconds,
          reference.points,
          reference.width,
          reference.height,
          practice.timesSeconds,
          practice.points,
          practice.width,
          practice.height,
          referenceStartMs / 1000.0,
          referenceEndMs / 1000.0,
          fps.toDouble(),
          mirror,
        )
        if (normalize) restoreSourceClock(json, linear) else json
      }
    val nativeAlignMs = SystemClock.elapsedRealtime() - alignStarted
    Log.i("HepaiTiming", "reference=${referencePoseMs}ms practice=${practicePoseMs}ms match=${nativeAlignMs}ms")
    onProgress(AlignmentStage.Match, 1f)

    return EngineRunResult(
      outputJson = output,
      referenceFrames = reference.frameCount,
      practiceFrames = practice.frameCount,
      referencePoseMs = referencePoseMs,
      practicePoseMs = practicePoseMs,
      nativeAlignMs = nativeAlignMs,
      totalMs = SystemClock.elapsedRealtime() - started,
      referenceSize = reference.width to reference.height,
      practiceSize = practice.width to practice.height,
    )
  }

  // DTW returns guide-clock times on both axes. Restore file seconds before
  // caching or smoothing, with the actual selection endpoints as hard anchors.
  private fun restoreSourceClock(json: String, linear: LinearAlignment): String {
    val result = JSONObject(json)
    val mapping = result.getJSONObject("mapping")
    val reference = mapping.getJSONArray("reference")
    val practice = mapping.getJSONArray("practice")
    require(reference.length() == practice.length() && reference.length() >= 2)
    practice.put(0, linear.practiceStartMs / 1000.0)
    for (i in 1 until practice.length()) {
      practice.put(i, linear.practiceSeconds(practice.getDouble(i)))
    }
    reference.put(linear.referenceEndMs / 1000.0)
    practice.put(linear.practiceEndMs / 1000.0)
    return result.toString()
  }
}
