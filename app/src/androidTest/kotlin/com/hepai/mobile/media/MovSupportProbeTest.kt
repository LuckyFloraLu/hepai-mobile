package com.hepai.mobile.media

import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.engine.PoseExtractor
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 手动探针：把 iPhone 的 HEVC MOV 用 `adb shell run-as com.hepai.mobile ...` 放进 cache 后运行。
 * cache 里没有素材时自动跳过，因此不会影响常规 connectedAndroidTest。
 */
@RunWith(AndroidJUnit4::class)
class MovSupportProbeTest {
  private val tag = "MovSupportProbeTest"

  private fun probeVideo(): File {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    return File(context.cacheDir, "movprobe.MOV")
  }

  @Test
  fun movHasThumbnailAndFrameStrip() = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val file = probeVideo()
    assumeTrue("movprobe.MOV is not staged in app cache", file.exists())
    val uri = Uri.fromFile(file)

    val asset = VideoMetadataLoader.load(context, uri)
    assertNotNull("MOV metadata must load", asset)
    assertNotNull("MOV must have a thumbnail", asset!!.thumbnail)
    assertEquals(51029L, asset.durationMs)

    val frames = VideoFrameStripLoader.load(context, uri, asset.durationMs, asset.rotationDegrees)
    Log.i(
      tag,
      "MOV asset: ${asset.width}x${asset.height}, rotation=${asset.rotationDegrees}, " +
        "thumb=${asset.thumbnail?.width}x${asset.thumbnail?.height}, strip=${frames.size}",
    )
    assertEquals("MOV must produce all 10 timeline frames", 10, frames.size)
    assertTrue("timeline frames must be non-empty", frames.all { it.width > 0 && it.height > 0 })
  }

  @Test
  fun movPoseExtractionTiming() = runBlocking {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val file = probeVideo()
    assumeTrue("movprobe.MOV is not staged in app cache", file.exists())
    val uri = Uri.fromFile(file)

    val started = SystemClock.elapsedRealtime()
    val pose = PoseExtractor.extract(context, uri, 0L, 6_000L, 10)
    val elapsed = SystemClock.elapsedRealtime() - started
    Log.i(tag, "MOV pose: frames=${pose.frameCount}, elapsedMs=$elapsed, size=${pose.width}x${pose.height}")
    assertTrue("MOV pose extraction must sample frames", pose.frameCount >= 50)
  }
}
