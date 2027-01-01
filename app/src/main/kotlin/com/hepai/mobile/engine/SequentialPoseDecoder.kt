package com.hepai.mobile.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.opengl.GLES20
import android.util.Log
import androidx.media3.common.GlObjectsProvider
import androidx.media3.common.GlTextureInfo
import androidx.media3.common.MediaItem
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.Clock
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.effect.GlEffect
import androidx.media3.effect.MatrixTransformation
import androidx.media3.effect.PassthroughShaderProgram
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExperimentalAnalyzerModeFactory
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.trySendBlocking
import kotlinx.coroutines.withTimeoutOrNull

internal class PoseFrame(val bitmap: Bitmap, val timestampMs: Long)

/**
 * Decode one clipped stream rather than repeatedly seeking back to the previous keyframe.
 * Analyzer mode has no file output. Only selected frames cross the GL/CPU boundary.
 */
@androidx.annotation.OptIn(UnstableApi::class)
internal object SequentialPoseDecoder {
  private const val TAG = "PoseExtractor"
  // A sample target in the last 250 ms may not have a decodable presentation
  // before the exclusive clip end. Shorten that tail rather than reprocessing
  // the whole track through per-frame seeks.
  private const val MAX_SAMPLE_TAIL_GAP_MS = 250L
  private const val MIN_POSE_FRAMES = 5

  suspend fun decode(
    context: Context,
    item: MediaItem,
    grid: PoseFrameGrid,
    frames: Channel<PoseFrame>,
  ) {
    // A B-frame just before the cut may depend on a later picture. Let the decoder
    // read ahead, while the grid still enforces the exact exclusive end time.
    val clip = MediaItem.ClippingConfiguration.Builder()
      .setStartPositionMs(grid.startMs).setEndPositionMs(grid.endMs + 500L).build()
    // OpenGL starts at the bottom left. Apply the same Y flip as Media3 FrameExtractor.
    val flip = MatrixTransformation { Matrix().apply { setScale(1f, -1f) } }
    val progress = AtomicLong()
    val capture = GlEffect { _, hdr ->
      if (hdr) throw VideoFrameProcessingException("HDR 交由原抽帧路径处理")
      FrameReader(grid, frames, progress)
    }
    val edit = EditedMediaItem.Builder(item.buildUpon().setClippingConfiguration(clip).build())
      .setRemoveAudio(true)
      .setEffects(Effects(emptyList(), listOf(flip, capture)))
      .build()
    // Match FrameExtractor's decoder priority to avoid changing pixel values for tracking.
    val decoder = DefaultDecoderFactory.Builder(context)
      .setMediaCodecSelector(MediaCodecSelector.PREFER_SOFTWARE)
      .setEnableDecoderFallback(true).build()
    val loader = DefaultAssetLoaderFactory(
      context, decoder, Clock.DEFAULT, DefaultMediaSourceFactory(context),
      DataSourceBitmapLoader.Builder(context).build(),
    )
    val done = CompletableDeferred<Unit>()
    val analyzer = ExperimentalAnalyzerModeFactory.buildAnalyzer(context).buildUpon()
      .setAssetLoaderFactory(loader)
      .addListener(object : Transformer.Listener {
        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
          done.complete(Unit)
        }
        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
          done.completeExceptionally(exportException)
        }
      }).build()
    try {
      analyzer.start(edit, "unused")
      // Analyzer mode has no muxer timeout. Only abandon a stalled decoder, not long clips.
      var previous = progress.get()
      while (withTimeoutOrNull(30_000L) { done.await() } == null) {
        val current = progress.get()
        check(current != previous) { "顺序解码超时" }
        previous = current
      }
      val missingFrom = grid.nextMs
      grid.verifyComplete(MAX_SAMPLE_TAIL_GAP_MS, MIN_POSE_FRAMES)
      if (missingFrom != null) {
        Log.w(
          TAG,
          "sequential tail shortened: delivered=${grid.deliveredCount} " +
            "next=${missingFrom}ms end=${grid.endMs}ms",
        )
      }
    } finally {
      // Unblock a GL callback waiting on a full channel before joining the decoder on cancel.
      if (!done.isCompleted) frames.cancel()
      analyzer.cancel()
    }
  }

  private class FrameReader(
    private val grid: PoseFrameGrid,
    private val frames: Channel<PoseFrame>,
    private val progress: AtomicLong,
  ) : PassthroughShaderProgram() {
    private var rgba = ByteBuffer.allocateDirect(0)

    override fun queueInputFrame(provider: GlObjectsProvider, texture: GlTextureInfo, presentationTimeUs: Long) {
      try {
        progress.incrementAndGet()
        val actualMs = grid.startMs + presentationTimeUs / 1000L
        grid.accept(actualMs) { timestamp ->
          val w = texture.width
          val h = texture.height
          GlUtil.focusFramebufferUsingCurrentContext(texture.fboId, w, h)
          val bytes = w * h * 4
          if (rgba.capacity() < bytes) rgba = ByteBuffer.allocateDirect(bytes)
          rgba.clear()
          GLES20.glReadPixels(0, 0, w, h, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, rgba)
          GlUtil.checkGlError()
          val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
          bitmap.copyPixelsFromBuffer(rgba)
          if (frames.trySendBlocking(PoseFrame(bitmap, timestamp)).isFailure) bitmap.recycle()
        }
        super.queueInputFrame(provider, texture, presentationTimeUs)
      } catch (failure: Exception) {
        onError(failure)
      }
    }
  }
}
