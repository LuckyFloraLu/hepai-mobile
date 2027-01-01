package com.hepai.mobile

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.DefaultGainProvider
import androidx.media3.common.audio.GainProcessor
import androidx.media3.common.audio.SpeedProvider
import androidx.media3.effect.Presentation
import androidx.media3.transformer.*
import com.hepai.mobile.media.VideoAsset
import java.io.File
import kotlinx.coroutines.*
import kotlin.math.roundToInt

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal object VideoExporter {
  suspend fun save(
    context: Context, practice: VideoAsset, reference: VideoAsset, plan: PracticeTimeline,
    resultClipStartMs: Long, range: ExportRange, audio: ResultAudioSettings,
    quality: ExportQuality, destination: Uri?,
    onProgress: (ExportStage, Float) -> Unit,
  ): ExportSummary {
    val temp = File.createTempFile("hepai-render-", ".mp4", context.cacheDir)
    var target = destination
    var completed = false
    try {
      val composition = composition(practice, reference, plan, resultClipStartMs, range, audio, quality)
      val encoded = withContext(Dispatchers.Main.immediate) {
        val done = CompletableDeferred<ExportResult>()
        val transformer = Transformer.Builder(context)
          .setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
          .addListener(object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) { done.complete(exportResult) }
            override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
              done.completeExceptionally(exportException)
            }
          }).build()
        try {
          transformer.start(composition, temp.absolutePath)
          val progress = ProgressHolder()
          while (!done.isCompleted) {
            if (transformer.getProgress(progress) == Transformer.PROGRESS_STATE_AVAILABLE)
              onProgress(ExportStage.Composite, progress.progress * .0095f)
            delay(150)
          }
          done.await()
        } finally {
          transformer.cancel()
        }
      }
      onProgress(ExportStage.Save, .95f)
      withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        if (target == null && Build.VERSION.SDK_INT >= 29) {
          val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, "合拍-${System.currentTimeMillis()}.mp4")
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, "Movies/Hepai")
            put(MediaStore.Video.Media.IS_PENDING, 1)
          }
          target = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values)
        }
        val uri = requireNotNull(target) { "无法创建视频文件" }
        require(temp.length() > 0) { "编码器生成了空文件" }
        requireNotNull(resolver.openOutputStream(uri, "w")).use { out ->
          temp.inputStream().use { input ->
            val buffer = ByteArray(256 * 1024)
            while (true) {
              ensureActive()
              val count = input.read(buffer)
              if (count < 0) break
              out.write(buffer, 0, count)
            }
          }
        }
        ensureActive()
        if (Build.VERSION.SDK_INT >= 29 && destination == null) {
          check(resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null) == 1)
        }
      }
      completed = true
      return ExportSummary(quality, encoded.approximateDurationMs.takeIf { it > 0 } ?: range.durationMs,
        audio.source, requireNotNull(target), minOf(encoded.width, encoded.height))
    } finally {
      temp.delete()
      if (!completed) target?.let { runCatching { context.contentResolver.delete(it, null, null) } }
    }
  }

  internal fun composition(
    practice: VideoAsset, reference: VideoAsset, plan: PracticeTimeline,
    resultClipStartMs: Long, range: ExportRange, audio: ResultAudioSettings,
    quality: ExportQuality,
  ): Composition {
    val settings = normalizeResultAudio(audio, reference.durationMs, practice.durationMs)
    val clipStart = resultClipStartMs
    val commonDuration =
      computeCommonResultDurationMs(
        plan.durationMs,
        clipStart,
        settings,
        reference.durationMs,
        practice.durationMs,
      )
    val export = clampExportRange(range.startMs, range.endMs, commonDuration)
    val exportDurationUs = export.durationMs * 1000L

    val video = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_VIDEO))
    val intersectionStart = maxOf(export.startMs, clipStart)
    val intersectionEnd = minOf(export.endMs, clipStart + plan.durationMs)
    if (intersectionEnd > intersectionStart) {
      if (intersectionStart > export.startMs) {
        video.addGap((intersectionStart - export.startMs) * 1000L)
      }
      video.addItem(
        resultClipItem(
          practice,
          plan,
          localStartMs = intersectionStart - clipStart,
          localEndMs = intersectionEnd - clipStart,
        )
      )
      if (intersectionEnd < export.endMs) {
        video.addGap((export.endMs - intersectionEnd) * 1000L)
      }
    } else {
      video.addGap(exportDurationUs)
    }
    val sequences = mutableListOf(video.build())

    val placement =
      audioClipPlacement(
        settings,
        export.startMs,
        export.endMs,
        referenceDurationMs = reference.durationMs,
        practiceDurationMs = practice.durationMs,
      )
    if (placement != null) {
      val audioUri =
        if (settings.source == ResultAudioSource.Reference) reference.uri else practice.uri
      val audioTrack = EditedMediaItemSequence.Builder(setOf(C.TRACK_TYPE_AUDIO))
      if (placement.gapMs > 0L) audioTrack.addGap(placement.gapMs * 1000L)
      val audioClip =
        MediaItem.Builder().setUri(audioUri)
          .setClippingConfiguration(
            MediaItem.ClippingConfiguration.Builder()
              .setStartPositionMs(placement.sourceStartMs)
              .setEndPositionMs(placement.sourceStartMs + placement.playMs)
              .build()
          ).build()
      audioTrack.addItem(EditedMediaItem.Builder(audioClip).setRemoveVideo(true).build())
      val trailingMs = export.durationMs - placement.gapMs - placement.playMs
      if (trailingMs > 0L) audioTrack.addGap(trailingMs * 1000L)
      sequences.add(audioTrack.build())
    }

    val gain = GainProcessor(DefaultGainProvider.Builder(settings.volume).build())
    val (outputWidth, outputHeight) = outputDimensions(practice, quality)
    return Composition.Builder(sequences).setEffects(
      Effects(
        if (settings.source == ResultAudioSource.Mute) emptyList() else listOf(gain),
        // A leading video gap otherwise decides the sequence output format (square placeholder).
        listOf(
          Presentation.createForWidthAndHeight(
            outputWidth,
            outputHeight,
            Presentation.LAYOUT_SCALE_TO_FIT,
          )
        ),
      )
    ).build()
  }

  private fun outputDimensions(practice: VideoAsset, quality: ExportQuality): Pair<Int, Int> {
    val shortSide =
      when (quality) {
        ExportQuality.HD720 -> 720
        ExportQuality.FHD1080 -> 1080
        ExportQuality.UHD4K -> 2160
      }
    val width = practice.width.coerceAtLeast(1)
    val height = practice.height.coerceAtLeast(1)
    val longSide =
      (shortSide.toDouble() * maxOf(width, height) / minOf(width, height)).roundToInt().let {
        if (it % 2 == 0) it else it + 1
      }
    return if (width >= height) longSide to shortSide else shortSide to longSide
  }

  private fun resultClipItem(
    practice: VideoAsset,
    plan: PracticeTimeline,
    localStartMs: Long,
    localEndMs: Long,
  ): EditedMediaItem {
    val sourceStartMs = plan.sourceMs(localStartMs)
    val sourceEndMs = plan.sourceMs(localEndMs)
    val mediaBuilder = MediaItem.Builder().setUri(practice.uri)
    if (localStartMs > 0L || localEndMs < plan.durationMs) {
      mediaBuilder.setClippingConfiguration(
        MediaItem.ClippingConfiguration.Builder()
          .setStartPositionMs(sourceStartMs)
          .apply {
            if (localEndMs < plan.durationMs) setEndPositionMs(sourceEndMs)
          }.build()
      )
    }
    val itemBuilder =
      EditedMediaItem.Builder(mediaBuilder.build()).setRemoveAudio(true)
    if (plan.alignedSections.isNotEmpty()) {
      itemBuilder.setSpeed(speedProvider(plan, sourceStartMs))
    }
    return itemBuilder.build()
  }

  private fun speedProvider(plan: PracticeTimeline, sourceStartMs: Long): SpeedProvider =
    object : SpeedProvider {
      override fun getSpeed(timeUs: Long): Float =
        plan.speedAtSource(sourceStartMs * 1000L + timeUs)

      override fun getNextSpeedChangeTimeUs(timeUs: Long): Long {
        val next = plan.nextSpeedChange(sourceStartMs * 1000L + timeUs) ?: return C.TIME_UNSET
        return (next - sourceStartMs * 1000L).coerceAtLeast(0L)
      }
    }
}
