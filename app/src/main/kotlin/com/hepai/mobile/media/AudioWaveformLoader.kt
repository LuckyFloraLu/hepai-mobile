package com.hepai.mobile.media

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

/** A normalized amplitude envelope over the full duration of a video's audio track. */
data class AudioWaveform(val peaks: FloatArray)

/**
 * Decodes the first audio track of a local video with MediaExtractor + MediaCodec and reduces it
 * to a small envelope for the timeline. Runs off the main thread.
 */
internal object AudioWaveformLoader {
  // One envelope sample per 2 ms. Bound memory for long recordings.
  fun bucketCountFor(durationMs: Long) = (durationMs / 2).coerceIn(240L, 360_000L).toInt()

  private const val DECODE_TIMEOUT_MS = 60_000L

  fun load(
    context: Context,
    uri: Uri,
    durationMs: Long,
    bucketCount: Int = bucketCountFor(durationMs),
  ): AudioWaveform? {
    if (durationMs <= 0L || bucketCount <= 0) return null
    val extractor = MediaExtractor()
    var codec: MediaCodec? = null
    try {
      extractor.setDataSource(context, uri, null)
      val trackIndex = firstAudioTrack(extractor) ?: return null
      extractor.selectTrack(trackIndex)
      val inputFormat = extractor.getTrackFormat(trackIndex)
      val mime = inputFormat.getString(MediaFormat.KEY_MIME) ?: return null
      codec = MediaCodec.createDecoderByType(mime)
      codec.configure(inputFormat, null, null, 0)
      codec.start()

      val peaks = FloatArray(bucketCount)
      var sampleRate = inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
      var channelCount = inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
      var encoding = AudioFormat.ENCODING_PCM_16BIT
      var fallbackPositionUs = 0L
      var sawSamples = false
      var inputDone = false
      var outputDone = false
      val bufferInfo = MediaCodec.BufferInfo()
      val deadline = System.nanoTime() + DECODE_TIMEOUT_MS * 1_000_000L

      while (!outputDone) {
        if (System.nanoTime() > deadline) return null
        if (!inputDone) {
          val inputIndex = codec.dequeueInputBuffer(10_000L)
          if (inputIndex >= 0) {
            val inputBuffer = codec.getInputBuffer(inputIndex)
            val size = inputBuffer?.let { extractor.readSampleData(it, 0) } ?: -1
            if (size < 0) {
              codec.queueInputBuffer(
                inputIndex,
                0,
                0,
                0L,
                MediaCodec.BUFFER_FLAG_END_OF_STREAM,
              )
              inputDone = true
            } else {
              codec.queueInputBuffer(inputIndex, 0, size, extractor.sampleTime, 0)
              extractor.advance()
            }
          }
        }

        val outputIndex = codec.dequeueOutputBuffer(bufferInfo, 10_000L)
        when {
          outputIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            val format = codec.outputFormat
            if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
              sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            }
            if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
              channelCount = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }
            if (format.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
              encoding = format.getInteger(MediaFormat.KEY_PCM_ENCODING)
            }
          }
          outputIndex >= 0 -> {
            if (bufferInfo.size > 0 && sampleRate > 0 && channelCount > 0) {
              val outputBuffer = codec.getOutputBuffer(outputIndex)
              if (outputBuffer != null) {
                val data = outputBuffer.duplicate()
                data.position(bufferInfo.offset)
                data.limit(bufferInfo.offset + bufferInfo.size)
                val declaredStartUs = bufferInfo.presentationTimeUs
                val startUs =
                  if (declaredStartUs >= fallbackPositionUs - 1_000L) {
                    declaredStartUs.coerceAtLeast(0L)
                  } else {
                    fallbackPositionUs
                  }
                val consumed = consumePcm(
                  data = data,
                  startUs = startUs,
                  sampleRate = sampleRate,
                  channelCount = channelCount,
                  encoding = encoding,
                  durationMs = durationMs,
                  peaks = peaks,
                )
                if (consumed) {
                  sawSamples = true
                  fallbackPositionUs = startUs + bufferInfo.size.toLong() * 1_000_000L /
                    (sampleRate.toLong() * channelCount * bytesPerSample(encoding))
                }
                if (startUs / 1000.0 >= durationMs) outputDone = true
              }
            }
            codec.releaseOutputBuffer(outputIndex, false)
            if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
              outputDone = true
            }
          }
        }
      }
      if (!sawSamples) return null
      normalize(peaks)
      return AudioWaveform(peaks)
    } catch (_: Throwable) {
      return null
    } finally {
      runCatching { codec?.stop() }
      runCatching { codec?.release() }
      runCatching { extractor.release() }
    }
  }

  private fun firstAudioTrack(extractor: MediaExtractor): Int? {
    for (index in 0 until extractor.trackCount) {
      val format = extractor.getTrackFormat(index)
      val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
      if (mime.startsWith("audio/")) return index
    }
    return null
  }

  private fun bytesPerSample(encoding: Int): Int =
    when (encoding) {
      AudioFormat.ENCODING_PCM_FLOAT -> 4
      AudioFormat.ENCODING_PCM_8BIT -> 1
      AudioFormat.ENCODING_PCM_16BIT -> 2
      else -> 2
    }

  private fun consumePcm(
    data: ByteBuffer,
    startUs: Long,
    sampleRate: Int,
    channelCount: Int,
    encoding: Int,
    durationMs: Long,
    peaks: FloatArray,
  ): Boolean {
    val bytesPerSample = bytesPerSample(encoding)
    val sampleBytes = channelCount * bytesPerSample
    if (sampleBytes <= 0) return false
    val frames = data.remaining() / sampleBytes
    if (frames <= 0) return false

    val bucketCount = peaks.size
    val durationSeconds = durationMs / 1000.0
    val startSeconds = startUs / 1_000_000.0
    data.order(ByteOrder.LITTLE_ENDIAN)
    return when (encoding) {
      AudioFormat.ENCODING_PCM_16BIT -> {
        val samples = data.asShortBuffer()
        for (frame in 0 until frames) {
          var peak = 0f
          repeat(channelCount) {
            val value = abs(samples.get().toInt()) / 32768f
            if (value > peak) peak = value
          }
          addPeak(peaks, bucketCount, durationSeconds, startSeconds + frame.toDouble() / sampleRate, peak)
        }
        true
      }
      AudioFormat.ENCODING_PCM_FLOAT -> {
        val samples = data.asFloatBuffer()
        for (frame in 0 until frames) {
          var peak = 0f
          repeat(channelCount) {
            val value = abs(samples.get()).coerceAtMost(1f)
            if (value > peak) peak = value
          }
          addPeak(peaks, bucketCount, durationSeconds, startSeconds + frame.toDouble() / sampleRate, peak)
        }
        true
      }
      AudioFormat.ENCODING_PCM_8BIT -> {
        for (frame in 0 until frames) {
          var peak = 0f
          repeat(channelCount) {
            val unsigned = data.get().toInt() and 0xFF
            val value = abs(unsigned - 128) / 128f
            if (value > peak) peak = value
          }
          addPeak(peaks, bucketCount, durationSeconds, startSeconds + frame.toDouble() / sampleRate, peak)
        }
        true
      }
      else -> false
    }
  }

  private fun addPeak(
    peaks: FloatArray,
    bucketCount: Int,
    durationSeconds: Double,
    seconds: Double,
    value: Float,
  ) {
    if (durationSeconds <= 0.0) return
    val bucket = (seconds / durationSeconds * bucketCount).toInt()
    if (bucket !in peaks.indices) return
    if (value > peaks[bucket]) peaks[bucket] = value
  }

  private fun normalize(peaks: FloatArray) {
    var maxPeak = 0f
    for (peak in peaks) if (peak > maxPeak) maxPeak = peak
    if (maxPeak <= 0.0001f) return
    for (index in peaks.indices) peaks[index] = max(0f, (peaks[index] / maxPeak).coerceAtMost(1f))
  }
}
