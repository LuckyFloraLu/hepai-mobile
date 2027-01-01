package com.hepai.mobile.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.concurrent.futures.await
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.frame.FrameExtractor
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 抽帧生成对齐面板里的缩略图条。调用方需要在后台线程执行。
 *
 * 先在后台请求缩小后的关键帧，减少预览启动时的解码竞争。
 * 系统提取器无法读取的 HEVC MOV 等素材仍走 Media3。
 */
@androidx.annotation.OptIn(UnstableApi::class)
object VideoFrameStripLoader {
  private const val FRAME_COUNT = 10
  private const val FRAME_MAX_PX = 160

  suspend fun load(
    context: Context,
    uri: Uri,
    durationMs: Long,
    rotationDegrees: Int = 0,
    frameCount: Int = FRAME_COUNT,
  ): List<Bitmap> {
    if (durationMs <= 0L || frameCount <= 0) return emptyList()

    val frames = withContext(Dispatchers.IO) {
      loadWithRetriever(context, uri, durationMs, rotationDegrees, frameCount)
    }
    if (frames.isNotEmpty()) return frames
    return withContext(Dispatchers.Main.immediate) {
      loadWithFrameExtractor(context.applicationContext, uri, durationMs, frameCount)
    }
  }

  private suspend fun loadWithFrameExtractor(
    context: Context,
    uri: Uri,
    durationMs: Long,
    frameCount: Int,
  ): List<Bitmap> {
    val extractor =
      try {
        FrameExtractor.Builder(context, MediaItem.fromUri(uri)).build()
      } catch (_: Exception) {
        return emptyList()
      }
    return try {
      buildList {
        for (index in 0 until frameCount) {
          val timeMs = sampleTimeMs(index, frameCount, durationMs)
          val frame =
            try {
              extractor.getFrame(timeMs).await()
            } catch (cancelled: CancellationException) {
              throw cancelled
            } catch (_: Exception) {
              continue
            }
          val source = frame.bitmap
          val scaled = scaleToMax(source, FRAME_MAX_PX)
          if (scaled !== source) source.recycle()
          add(scaled)
        }
      }
    } finally {
      extractor.close()
    }
  }

  private fun loadWithRetriever(
    context: Context,
    uri: Uri,
    durationMs: Long,
    rotationDegrees: Int,
    frameCount: Int,
  ): List<Bitmap> {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)
      buildList {
        for (index in 0 until frameCount) {
          val timeMs = sampleTimeMs(index, frameCount, durationMs)
          val frame =
            runCatching {
                retriever
                  .getScaledFrameAtTime(
                    timeMs * 1000L,
                    MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                    FRAME_MAX_PX,
                    FRAME_MAX_PX,
                  )
                  ?.rotatedBy(rotationDegrees)
              }
              .getOrNull()
          if (frame != null) add(frame)
        }
      }
    } catch (_: Exception) {
      emptyList()
    } finally {
      retriever.release()
    }
  }

  private fun scaleToMax(source: Bitmap, maxSize: Int): Bitmap {
    val maxDimension = maxOf(source.width, source.height)
    if (maxDimension <= maxSize) return source
    val scale = maxSize.toFloat() / maxDimension
    val width = (source.width * scale).roundToInt().coerceAtLeast(1)
    val height = (source.height * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, width, height, true)
  }

  private fun sampleTimeMs(index: Int, frameCount: Int, durationMs: Long): Long {
    // 每张图代表一个等分时间段的中点，最后一帧不落在视频结束点上。
    val ratio = (index + 0.5) / frameCount
    return (durationMs * ratio).toLong().coerceIn(0L, durationMs - 1)
  }
}
