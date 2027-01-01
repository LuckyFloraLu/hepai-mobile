package com.hepai.mobile

import android.app.Application
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import com.hepai.mobile.engine.ModelAlignmentQuality
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.VideoMetadataLoader
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExportRangeTest {
  private suspend fun loadDemo(app: Application, name: String): VideoAsset {
    val file = File(app.cacheDir, "export-range-$name-20s.mp4")
    // Refresh the fixture even if a previous emulator session left an incomplete cache file.
    app.assets.open("demo/$name-20s.mp4").use { input ->
      file.outputStream().use { input.copyTo(it) }
    }
    return requireNotNull(VideoMetadataLoader.load(app, Uri.fromFile(file)))
  }

  @Test
  fun exportsAlignedSpeedMappingOnASelectedResultRange() = runBlocking {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val app = instrumentation.targetContext.applicationContext as Application
    val reference = loadDemo(app, "reference")
    val practice = loadDemo(app, "practice")
    val mapping = sampleMap()
    val plan = PracticeTimeline.original(practice.durationMs).replace(mapping)
    val range = ExportRange(startMs = 6_000L, endMs = 9_000L)

    val summary = VideoExporter.save(
      app,
      practice,
      reference,
      plan,
      0L,
      range,
      ResultAudioSettings(
        source = ResultAudioSource.Reference,
        volume = 1f,
        sourceStartMs = 500L,
        offsetMs = 1_000L,
      ),
      ExportQuality.HD720,
      null,
    ) { _, _ -> }
    val retriever = MediaMetadataRetriever()
    try {
      retriever.setDataSource(app, summary.uri)
      val durationMs =
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)!!.toLong()
      assertEquals(3_000.0, durationMs.toDouble(), 300.0)
      assertEquals("yes", retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))
      assertTrue(summary.durationMs > 0L)
    } finally {
      retriever.release()
      app.contentResolver.delete(summary.uri, null, null)
    }
  }

  /** practice 5–10s -> reference 0–5s with 0.5x, 2x and 1x sub-segments. */
  private fun sampleMap() =
    ModelAlignmentResult(
      mirrored = false,
      mirrorMode = "auto",
      cost = 1.0,
      mirrorRatio = 1.0,
      fps = 10,
      referenceQuality = ModelAlignmentQuality(1.0, 1.0, 2),
      practiceQuality = ModelAlignmentQuality(1.0, 1.0, 2),
      rawMappingReferenceSeconds = listOf(0.0, 5.0),
      rawMappingPracticeSeconds = listOf(5.0, 10.0),
      mappingReferenceSeconds = listOf(0.0, 2.0, 3.0, 5.0),
      mappingPracticeSeconds = listOf(5.0, 6.0, 8.0, 10.0),
      timingMode = AlignmentTimingMode.Precise,
      timingPolicy = AlignmentTimingPolicy.Default,
      timing = null,
      warnings = emptyList(),
      elapsedMs = 100,
      referenceFrames = 2,
      practiceFrames = 2,
      referenceStartMs = 0,
      referenceEndMs = 5_000,
      practiceStartMs = 5_000,
      practiceEndMs = 10_000,
      referenceDurationMs = 20_000,
      practiceDurationMs = 20_000,
    )
}
