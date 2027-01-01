package com.hepai.mobile

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.VideoMetadataLoader
import java.io.File
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExportOffsetTest {
  private suspend fun loadDemo(app: Application, name: String): VideoAsset {
    val file = File(app.cacheDir, "export-offset-$name-20s.mp4")
    // Refresh the fixture even if a previous emulator session left an incomplete cache file.
    app.assets.open("demo/$name-20s.mp4").use { input ->
      file.outputStream().use { input.copyTo(it) }
    }
    return requireNotNull(VideoMetadataLoader.load(app, Uri.fromFile(file)))
  }

  private fun displaySize(retriever: MediaMetadataRetriever): Pair<Int, Int> {
    val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
    val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
    val rotation =
      retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
    return if (rotation == 90 || rotation == 270) height to width else width to height
  }

  private fun frameMean(retriever: MediaMetadataRetriever, atMs: Long): Double {
    val frame =
      requireNotNull(
        retriever.getFrameAtTime(atMs * 1_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
      ) { "No frame at ${atMs}ms" }
    var sum = 0.0
    var count = 0
    val stepX = (frame.width / 20).coerceAtLeast(1)
    val stepY = (frame.height / 20).coerceAtLeast(1)
    var y = 0
    while (y < frame.height) {
      var x = 0
      while (x < frame.width) {
        val color = frame.getPixel(x, y)
        sum += Color.red(color) + Color.green(color) + Color.blue(color)
        count += 3
        x += stepX
      }
      y += stepY
    }
    frame.recycle()
    return sum / count
  }

  @Test
  fun leadingVideoGapIsBlackAndKeepsTheSourceAspect() = runBlocking {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app = instrumentation.targetContext.applicationContext as Application
    val reference = loadDemo(app, "reference")
    val practice = loadDemo(app, "practice")
    val plan = PracticeTimeline.original(practice.durationMs)
    val range = ExportRange(startMs = 0L, endMs = 4_000L)
    val summary =
      VideoExporter.save(
        app,
        practice,
        reference,
        plan,
        1_000L,
        range,
        ResultAudioSettings(source = ResultAudioSource.Reference, sourceStartMs = 0L, offsetMs = 0L),
        ExportQuality.HD720,
        null,
      ) { _, _ -> }
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(app, summary.uri)
      val durationMs =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
      assertEquals(4_000.0, durationMs.toDouble(), 250.0)
      assertNotNull(retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))
      val (width, height) = displaySize(retriever)
      assertEquals(720, minOf(width, height))
      assertEquals(
        practice.width.toDouble() / practice.height,
        width.toDouble() / height,
        0.02,
      )
      assertTrue("Leading gap was not black", frameMean(retriever, 400L) < 4.0)
      assertTrue("Result clip did not resume after the gap", frameMean(retriever, 2_000L) > 12.0)
    } finally {
      retriever.release()
      app.contentResolver.delete(summary.uri, null, null)
    }
  }

  @Test
  fun rangeEntirelyBeforeTheResultClipExportsABlackSegment() = runBlocking {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app = instrumentation.targetContext.applicationContext as Application
    val reference = loadDemo(app, "reference")
    val practice = loadDemo(app, "practice")
    val plan = PracticeTimeline.original(practice.durationMs)
    val summary =
      VideoExporter.save(
        app,
        practice,
        reference,
        plan,
        3_000L,
        ExportRange(startMs = 0L, endMs = 1_000L),
        ResultAudioSettings(source = ResultAudioSource.Mute),
        ExportQuality.HD720,
        null,
      ) { _, _ -> }
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(app, summary.uri)
      val durationMs =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
      assertEquals(1_000.0, durationMs.toDouble(), 250.0)
      assertTrue("All-gap export was not black", frameMean(retriever, 400L) < 4.0)
      val (width, height) = displaySize(retriever)
      assertTrue("All-gap export lost the source aspect", abs(width.toDouble() / height - practice.width.toDouble() / practice.height) < 0.02)
    } finally {
      retriever.release()
      app.contentResolver.delete(summary.uri, null, null)
    }
  }
  @Test
  fun practiceAudioCanBeExportedAsItsOwnTrack() = runBlocking {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app = instrumentation.targetContext.applicationContext as Application
    val reference = loadDemo(app, "reference")
    val practice = loadDemo(app, "practice")
    val plan = PracticeTimeline.original(practice.durationMs)
    val summary =
      VideoExporter.save(
        app,
        practice,
        reference,
        plan,
        0L,
        ExportRange(startMs = 0L, endMs = 3_000L),
        ResultAudioSettings(
          source = ResultAudioSource.Practice,
          sourceStartMs = 500L,
          offsetMs = 250L,
        ),
        ExportQuality.HD720,
        null,
      ) { _, _ -> }
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(app, summary.uri)
      assertEquals(
        "yes",
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO),
      )
      val durationMs =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
      assertEquals(3_000.0, durationMs.toDouble(), 250.0)
    } finally {
      retriever.release()
      app.contentResolver.delete(summary.uri, null, null)
    }
  }


  @Test
  fun negativePlacementExportsFromTheAdvancedSourceFrame() = runBlocking {
    val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
    val practice = loadDemo(app, "practice")
    val reference = loadDemo(app, "reference")
    val summary = VideoExporter.save(
      app, practice, reference, PracticeTimeline.original(practice.durationMs),
      -4000L, ExportRange(0, 2500),
      ResultAudioSettings(offsetMs = -1000L), ExportQuality.HD720, null,
    ) { _, _ -> }
    val movie = MediaMetadataRetriever()
    val source = MediaMetadataRetriever()
    try {
      movie.setDataSource(app, summary.uri)
      source.setDataSource(app, practice.uri)
      assertEquals("yes", movie.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
      assertEquals(2500.0, movie.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toDouble(), 150.0)
      fun sample(reader: MediaMetadataRetriever, ms: Long): IntArray {
        val frame = requireNotNull(reader.getScaledFrameAtTime(
          ms * 1000, MediaMetadataRetriever.OPTION_CLOSEST, 48, 48,
        ))
        return IntArray(frame.width * frame.height).also {
          frame.getPixels(it, 0, frame.width, 0, 0, frame.width, frame.height)
          frame.recycle()
        }
      }
      for (time in listOf(0L, 1000L, 2000L)) {
        val actual = sample(movie, time)
        fun error(at: Long): Double {
          val expected = sample(source, at)
          assertEquals(expected.size, actual.size)
          return actual.indices.map { abs(Color.green(actual[it]) - Color.green(expected[it])) }.average()
        }
        assertTrue("Video did not advance by four seconds at ${time}ms", error(time + 4000) < error(time))
      }
    } finally {
      movie.release()
      source.release()
      app.contentResolver.delete(summary.uri, null, null)
    }
  }
}
