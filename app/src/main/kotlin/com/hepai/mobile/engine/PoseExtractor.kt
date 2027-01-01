package com.hepai.mobile.engine

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.concurrent.futures.await
import androidx.media3.common.MediaItem
import androidx.media3.inspector.frame.FrameExtractor
import androidx.media3.common.util.UnstableApi
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarker
import com.google.mediapipe.tasks.vision.poselandmarker.PoseLandmarkerResult
import java.util.concurrent.Executors
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Decode a fixed sampling grid in one pass, with a seek-based compatibility path.
 * Media3 control stays on the main thread and GL readback on the processing thread;
 * MediaPipe runs on a dedicated single thread.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal object PoseExtractor {
  private const val MODEL_ASSET = "models/pose_landmarker_full.task"
  private const val TAG = "PoseExtractor"

  private class DecodeException(cause: Exception) : Exception(cause)

  suspend fun extract(
    context: Context,
    uri: Uri,
    startMs: Long,
    endMs: Long,
    fps: Int,
    samples: List<PoseSample>? = null,
    onProgress: (Float) -> Unit = {},
    onFallback: (AlignmentFallback) -> Unit = {},
  ): PoseSequenceData {
    var sequential = true
    var preferGpu = true
    while (true) {
      try {
        return extractOnce(context, uri, startMs, endMs, fps, samples, preferGpu, sequential, onProgress)
      } catch (failure: DecodeException) {
        if (!sequential) throw failure
        Log.w(TAG, "Sequential decode failed, retrying with FrameExtractor", failure)
        onFallback(AlignmentFallback.SequentialDecode)
        sequential = false
      } catch (failure: PoseGpuException) {
        if (!preferGpu) throw failure
        Log.w(TAG, "GPU pose inference failed, retrying with CPU", failure)
        onFallback(AlignmentFallback.GpuInference)
        preferGpu = false
      }
    }
  }

  private suspend fun extractOnce(
    context: Context,
    uri: Uri,
    startMs: Long,
    endMs: Long,
    fps: Int,
    planned: List<PoseSample>?,
    preferGpu: Boolean,
    sequential: Boolean,
    onProgress: (Float) -> Unit,
  ): PoseSequenceData {
    require(fps == 5 || fps == 10 || fps == 15) { "姿态采样率必须是 5/10/15 fps" }
    require(startMs >= 0L && endMs - startMs >= 500L) { "姿态采样区间至少需要 0.5 秒" }

    val appContext = context.applicationContext
    val poseDispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    var decodeNanos = 0L
    var prepareNanos = 0L
    var inferNanos = 0L
    val extractionStarted = System.nanoTime()
    try {
      return coroutineScope {
        val channel = Channel<PoseFrame>(capacity = 2, onUndeliveredElement = {
          if (sequential) it.bitmap.recycle()
        })
        val mediaItem = MediaItem.fromUri(uri)
        val producer =
          launch(Dispatchers.Main.immediate) {
            try {
              val grid = PoseFrameGrid(startMs, endMs, fps, planned)
              if (sequential) {
                val started = System.nanoTime()
                try {
                  SequentialPoseDecoder.decode(appContext, mediaItem, grid, channel)
                } catch (cancelled: CancellationException) {
                  throw cancelled
                } catch (failure: Exception) {
                  throw DecodeException(failure)
                } finally {
                  decodeNanos = System.nanoTime() - started
                }
              } else {
                val extractor = FrameExtractor.Builder(appContext, mediaItem).build()
                try {
                  while (true) {
                    val target = grid.nextMs ?: break
                    val started = System.nanoTime()
                    val frame = extractor.getFrame(target).await()
                    decodeNanos += System.nanoTime() - started
                    if (planned == null && frame.presentationTimeMs >= endMs) break
                    val timestamp = grid.consumeSeek(frame.presentationTimeMs)
                    channel.send(PoseFrame(frame.bitmap, timestamp))
                  }
                } finally {
                  extractor.close()
                }
              }
            } catch (error: Throwable) {
              channel.close(error)
              throw error
            } finally {
              channel.close()
            }
          }

        val sequence =
          withContext(poseDispatcher) {
            val session = createLandmarker(appContext, preferGpu)
            val landmarker = session.landmarker
            try {
              val times = ArrayList<Double>()
              val points = ArrayList<Float>()
              var width = 0
              var height = 0
              for (sample in channel) {
                val prepareStarted = System.nanoTime()
                val bitmap = fitAnalysisSize(sample.bitmap)
                val ownedBitmap = bitmap !== sample.bitmap
                try {
                  if (width == 0) {
                    width = bitmap.width
                    height = bitmap.height
                  } else if (width != bitmap.width || height != bitmap.height) {
                    throw IllegalStateException("视频帧尺寸发生变化，无法继续采样")
                  }
                  val image = BitmapImageBuilder(bitmap).build()
                  prepareNanos += System.nanoTime() - prepareStarted
                  val inferStarted = System.nanoTime()
                  val result =
                    try {
                      try {
                        landmarker.detectForVideo(image, sample.timestampMs)
                      } catch (error: Throwable) {
                        if (session.delegate == Delegate.GPU) throw PoseGpuException(error)
                        throw error
                      }
                    } finally {
                      image.close()
                    }
                  inferNanos += System.nanoTime() - inferStarted
                  times += sample.timestampMs / 1000.0
                  appendPose(result, width, height, points)
                  if (planned != null) onProgress(times.size.toFloat() / planned.size)
                  else onProgress(
                    ((sample.timestampMs - startMs).coerceAtLeast(0L).toFloat() /
                        (endMs - startMs).toFloat())
                      .coerceIn(0f, 1f)
                  )
                } finally {
                  if (ownedBitmap && sequential) sample.bitmap.recycle()
                }
              }
              if (times.isEmpty()) throw IllegalStateException("所选区间没有可解码画面")
              PoseSequenceData(times.toDoubleArray(), points.toFloatArray(), width, height)
            } finally {
              landmarker.close()
            }
          }

        producer.join()
        sequence
      }
    } finally {
      Log.i(
        TAG,
        "sequential=$sequential producer=${decodeNanos / 1_000_000}ms " +
          "prepare=${prepareNanos / 1_000_000}ms infer=${inferNanos / 1_000_000}ms " +
          "wall=${(System.nanoTime() - extractionStarted) / 1_000_000}ms",
      )
      poseDispatcher.close()
    }
  }

  private class PoseGpuException(cause: Throwable) : Exception("GPU 姿态推理失败", cause)

  private data class LandmarkerSession(
    val landmarker: PoseLandmarker,
    val delegate: Delegate,
  )

  private fun createLandmarker(context: Context, preferGpu: Boolean): LandmarkerSession {
    // GPU delegate 在大多数 Adreno/Mali 设备上明显快于 CPU；个别设备或版本不支持时退回 CPU。
    if (preferGpu) {
      try {
        val landmarker = createLandmarker(context, Delegate.GPU)
        Log.i(TAG, "using MediaPipe GPU delegate")
        return LandmarkerSession(landmarker, Delegate.GPU)
      } catch (error: Throwable) {
        Log.w(TAG, "GPU delegate unavailable, falling back to CPU", error)
      }
    }
    val landmarker = createLandmarker(context, Delegate.CPU)
    Log.i(TAG, "using MediaPipe CPU delegate")
    return LandmarkerSession(landmarker, Delegate.CPU)
  }

  private fun createLandmarker(context: Context, delegate: Delegate): PoseLandmarker {
    val baseOptions =
      BaseOptions.builder()
        .setModelAssetPath(MODEL_ASSET)
        .setDelegate(delegate)
        .build()
    val options =
      PoseLandmarker.PoseLandmarkerOptions.builder()
        .setBaseOptions(baseOptions)
        .setRunningMode(RunningMode.VIDEO)
        .setNumPoses(1)
        .setMinPoseDetectionConfidence(0.5f)
        .setMinPosePresenceConfidence(0.5f)
        .setMinTrackingConfidence(0.5f)
        .setOutputSegmentationMasks(false)
        .build()
    return PoseLandmarker.createFromOptions(context, options)
  }

  private fun appendPose(
    result: PoseLandmarkerResult,
    width: Int,
    height: Int,
    points: MutableList<Float>,
  ) {
    val landmarks = result.landmarks().firstOrNull()
    val world = result.worldLandmarks().firstOrNull()
    if (landmarks == null || landmarks.size != PoseSequenceData.LANDMARKS) {
      repeat(PoseSequenceData.LANDMARKS) {
        points += Float.NaN
        points += Float.NaN
        points += 0f
        points += Float.NaN
        points += Float.NaN
        points += Float.NaN
      }
      return
    }

    for (index in 0 until PoseSequenceData.LANDMARKS) {
      val point = landmarks[index]
      points += point.x() * width
      points += point.y() * height
      points += min(point.visibility().orElse(0f), point.presence().orElse(0f))
      val worldPoint = world?.getOrNull(index)
      if (worldPoint == null) {
        points += Float.NaN
        points += Float.NaN
        points += Float.NaN
      } else {
        points += worldPoint.x()
        points += worldPoint.y()
        points += worldPoint.z()
      }
    }
  }

  private fun fitAnalysisSize(bitmap: Bitmap): Bitmap {
    val (width, height) = analysisDimensions(bitmap.width, bitmap.height)
    if (width == bitmap.width && height == bitmap.height) return bitmap
    return Bitmap.createScaledBitmap(bitmap, width, height, true)
  }

  /** Mirrors the desktop analysis dimensions: cap the short side at 1080 and force even sizes. */
  internal fun analysisDimensions(width: Int, height: Int): Pair<Int, Int> {
    require(width > 0 && height > 0) { "视频尺寸无效" }
    var w = width
    var h = height
    if (w < h) {
      if (w > 1080) {
        val scale = 1080.0 / w
        w = 1080
        h = max(2, (h * scale).roundToInt())
      }
    } else if (h > 1080) {
      val scale = 1080.0 / h
      h = 1080
      w = max(2, (w * scale).roundToInt())
    }
    w = max(2, w / 2 * 2)
    h = max(2, h / 2 * 2)
    return w to h
  }
}
