package com.hepai.mobile.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri

/**
 * 抽帧生成对齐面板里的缩略图条。调用方需要在后台线程执行。
 * 用 [MediaMetadataRetriever.getScaledFrameAtTime] 避免把整帧读进内存。
 */
object VideoFrameStripLoader {
  private const val FRAME_COUNT = 10
  private const val FRAME_MAX_PX = 160

  fun load(
    context: Context,
    uri: Uri,
    durationMs: Long,
    rotationDegrees: Int = 0,
    frameCount: Int = FRAME_COUNT,
  ): List<Bitmap> {
    if (durationMs <= 0L || frameCount <= 0) return emptyList()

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

  private fun sampleTimeMs(index: Int, frameCount: Int, durationMs: Long): Long {
    // 每张图代表一个等分时间段的中点，最后一帧不落在视频结束点上。
    val ratio = (index + 0.5) / frameCount
    return (durationMs * ratio).toLong().coerceIn(0L, durationMs - 1)
  }
}
