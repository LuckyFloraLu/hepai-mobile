package com.hepai.mobile.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Size
import androidx.concurrent.futures.await
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.frame.FrameExtractor
import com.hepai.mobile.R
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 从系统选片入口拿到的 content URI 读取展示所需的元数据。
 * 这里只做读取，不复制素材；调用方需要在后台线程执行。
 */
@androidx.annotation.OptIn(UnstableApi::class)
object VideoMetadataLoader {
  private const val THUMBNAIL_PX = 320

  suspend fun load(context: Context, uri: Uri): VideoAsset? {
    val displayName = withContext(Dispatchers.IO) {
      readDisplayName(context, uri) ?: fallbackName(context, uri)
    }
    val asset =
      withContext(Dispatchers.IO) { loadWithRetriever(context, uri, displayName) } ?: return null
    if (asset.thumbnail != null) return asset

    // iPhone 的 HEVC MOV 往往读得到元数据，但 MediaMetadataRetriever 取不出首帧。
    // 优先用预览播放同一套 Media3 解码链路补一张缩略图。
    val thumbnail =
      withContext(Dispatchers.Main.immediate) { loadWithFrameExtractor(context, uri) }
        ?: return asset
    return asset.copy(thumbnail = thumbnail)
  }

  private fun loadWithRetriever(context: Context, uri: Uri, displayName: String): VideoAsset? {
    val retriever = MediaMetadataRetriever()
    return try {
      retriever.setDataSource(context, uri)

      val durationMs =
        retriever
          .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
          ?.toLongOrNull()
          ?.coerceAtLeast(0L) ?: 0L

      var width =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
      var height =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
      val rotation =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
      if (rotation == 90 || rotation == 270) {
        val swap = width
        width = height
        height = swap
      }

      // 后续要对齐区间，读不到时长或画面尺寸的素材直接按读取失败处理。
      if (durationMs <= 0L || width <= 0 || height <= 0) return null

      VideoAsset(
        uri = uri,
        displayName = displayName,
        durationMs = durationMs,
        width = width,
        height = height,
        rotationDegrees = rotation,
        thumbnail = loadThumbnail(context, retriever, uri, rotation),
      )
    } catch (_: Exception) {
      null
    } finally {
      retriever.release()
    }
  }

  private suspend fun loadWithFrameExtractor(context: Context, uri: Uri): Bitmap? {
    val extractor =
      try {
        FrameExtractor.Builder(context.applicationContext, MediaItem.fromUri(uri)).build()
      } catch (_: Exception) {
        return null
      }
    return try {
      val frame = extractor.getThumbnail().await()
      val source = frame.bitmap
      val scaled = scaleDown(source, THUMBNAIL_PX)
      if (scaled !== source) source.recycle()
      scaled
    } catch (_: Exception) {
      null
    } finally {
      extractor.close()
    }
  }

  private fun readDisplayName(context: Context, uri: Uri): String? =
    runCatching {
      context.contentResolver
        .query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { cursor ->
          if (!cursor.moveToFirst()) return@use null
          val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          if (index < 0) null else cursor.getString(index)?.takeIf { it.isNotBlank() }
        }
    }.getOrNull()

  private fun fallbackName(context: Context, uri: Uri): String =
    uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
      ?: context.getString(R.string.unnamed_video)

  private fun loadThumbnail(
    context: Context,
    retriever: MediaMetadataRetriever,
    uri: Uri,
    rotationDegrees: Int,
  ): Bitmap? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      val systemThumbnail =
        runCatching {
            context.contentResolver.loadThumbnail(uri, Size(THUMBNAIL_PX, THUMBNAIL_PX), null)
          }
          .getOrNull()
      if (systemThumbnail != null) return systemThumbnail
    }

    val frame =
      runCatching { retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) }
        .getOrNull() ?: return null
    return scaleDown(frame.rotatedBy(rotationDegrees), THUMBNAIL_PX)
  }

  private fun scaleDown(source: Bitmap, maxSize: Int): Bitmap {
    val maxDimension = maxOf(source.width, source.height)
    if (maxDimension <= maxSize) return source
    val scale = maxSize.toFloat() / maxDimension
    val width = (source.width * scale).roundToInt().coerceAtLeast(1)
    val height = (source.height * scale).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, width, height, true)
  }
}
