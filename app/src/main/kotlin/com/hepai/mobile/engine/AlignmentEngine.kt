package com.hepai.mobile.engine

import android.content.Context
import android.net.Uri
import android.os.SystemClock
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
    onProgress: (AlignmentStage, Float) -> Unit = { _, _ -> },
  ): EngineRunResult {
    require(fps == 5 || fps == 10 || fps == 15) { "姿态采样率必须是 5/10/15 fps" }
    require(mirror == "no" || mirror == "yes" || mirror == "auto") { "镜像参数无效" }
    require(referenceStartMs >= 0L && referenceEndMs - referenceStartMs >= 500L) {
      "参考分析区间至少需要 0.5 秒"
    }
    require(practiceStartMs >= 0L && practiceEndMs - practiceStartMs >= 500L) {
      "原片分析区间至少需要 0.5 秒"
    }
    val referenceSeconds = (referenceEndMs - referenceStartMs) / 1000.0
    val practiceSeconds = (practiceEndMs - practiceStartMs) / 1000.0
    require(referenceSeconds * practiceSeconds * fps * fps <= MAX_SAMPLE_PAIRS) {
      "分析区间过长，请缩短区间或降低采样率"
    }

    val appContext = context.applicationContext
    val started = SystemClock.elapsedRealtime()

    onProgress(AlignmentStage.ReferencePose, 0f)
    val referenceStarted = SystemClock.elapsedRealtime()
    val reference =
      PoseExtractor.extract(appContext, referenceUri, referenceStartMs, referenceEndMs, fps) {
        fraction -> onProgress(AlignmentStage.ReferencePose, fraction * 0.35f)
      }
    val referencePoseMs = SystemClock.elapsedRealtime() - referenceStarted

    onProgress(AlignmentStage.PracticePose, 0.35f)
    val practiceStarted = SystemClock.elapsedRealtime()
    val practice =
      PoseExtractor.extract(appContext, practiceUri, practiceStartMs, practiceEndMs, fps) {
        fraction -> onProgress(AlignmentStage.PracticePose, 0.35f + fraction * 0.35f)
      }
    val practicePoseMs = SystemClock.elapsedRealtime() - practiceStarted

    onProgress(AlignmentStage.Match, 0.75f)
    val alignStarted = SystemClock.elapsedRealtime()
    val output =
      withContext(Dispatchers.Default) {
        NativeAligner.align(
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
      }
    val nativeAlignMs = SystemClock.elapsedRealtime() - alignStarted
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
}
