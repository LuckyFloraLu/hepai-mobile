package com.hepai.mobile.media

import android.content.Context
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AudioWaveformLoaderTest {
  @Test
  fun decodesFixtureAudioIntoPeaks() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context = instrumentation.targetContext
    val file = copyAsset(instrumentation.context, context, "engine/reference.mp4")
    val waveform =
      runBlocking {
        withContext(Dispatchers.IO) {
          AudioWaveformLoader.load(context, Uri.fromFile(file), durationMs = 3_000L)
        }
      }
    assertTrue("fixture audio should decode", waveform != null)
    assertEquals(AudioWaveformLoader.BUCKET_COUNT, waveform!!.peaks.size)
    assertTrue("fixture audio should not be silent", waveform.peaks.any { it > 0f })
  }

  private fun copyAsset(testContext: Context, targetContext: Context, assetPath: String): File {
    val destination = File(targetContext.cacheDir, assetPath.substringAfterLast('/'))
    testContext.assets.open(assetPath).use { input ->
      destination.outputStream().use { output -> input.copyTo(output) }
    }
    return destination
  }
}
