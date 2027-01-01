package com.hepai.mobile.engine

import android.net.Uri
import androidx.concurrent.futures.await
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.inspector.frame.FrameExtractor
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@androidx.annotation.OptIn(UnstableApi::class)
class SequentialPoseDecoderTest {
  private val inst = InstrumentationRegistry.getInstrumentation()
  private val context = inst.targetContext

  private fun fixture(): MediaItem {
    val name = InstrumentationRegistry.getArguments().getString("fixture") ?: "engine/reference.mp4"
    val file = File(context.cacheDir, "frame-parity.mp4")
    inst.context.assets.open(name).use { file.outputStream().use(it::copyTo) }
    return MediaItem.fromUri(Uri.fromFile(file))
  }

  @Test fun matchesPointSeeksOnInteriorSelection() {
    compare(327, 1527, null)
  }

  @Test fun matchesEndOfFile() {
    compare(2100, 3000, null)
  }

  @Test fun matchesLinearSampling() {
    compare(0, 1200, LinearAlignment(0, 1000, 0, 1200).samples(10, practice = true))
  }

  private fun compare(start: Long, end: Long, planned: List<PoseSample>?) = runBlocking {
    val item = fixture()
    val frames = Channel<PoseFrame>(2)
    val grid = PoseFrameGrid(start, end, 10, planned)
    val old = PoseFrameGrid(start, end, 10, planned)
    val job = launch(Dispatchers.Main) {
      try {
        SequentialPoseDecoder.decode(context, item, grid, frames)
      } finally {
        frames.close()
      }
    }
    val original = withContext(Dispatchers.Main) { FrameExtractor.Builder(context, item).build() }
    try {
      for (frame in frames) {
        val target = requireNotNull(old.nextMs)
        val expected = withContext(Dispatchers.Main) { original.getFrame(target).await() }
        assertEquals("requested $target", old.consumeSeek(expected.presentationTimeMs), frame.timestampMs)
        val a = expected.bitmap
        val b = frame.bitmap
        assertEquals(a.width, b.width)
        assertEquals(a.height, b.height)
        // Rotation metadata can introduce a single 8-bit rounding step in the GL transform.
        if (!a.sameAs(b)) {
          fun pixels(bitmap: android.graphics.Bitmap) = IntArray(a.width * a.height).also {
            bitmap.getPixels(it, 0, a.width, 0, 0, a.width, a.height)
          }
          val ref = pixels(a)
          val actual = pixels(b)
          var maximum = 0
          var changed = 0
          for (i in ref.indices) {
            if (ref[i] == actual[i]) continue
            changed++
            for (shift in 0..24 step 8) {
              maximum = maxOf(maximum, kotlin.math.abs(((ref[i] ushr shift) and 255) - ((actual[i] ushr shift) and 255)))
            }
          }
          assertTrue("target $target, different $changed/${ref.size}, max $maximum", maximum <= 1)
        }
        frame.bitmap.recycle()
      }
      old.verifyComplete()
    } finally {
      job.cancel()
      withContext(Dispatchers.Main) { original.close() }
    }
  }

  @Test fun cancelWhileConsumerIsStalled() = runBlocking {
    val item = fixture()
    val frames = Channel<PoseFrame>(1)
    withTimeout(30000) {
      val job = launch(Dispatchers.Main) {
        SequentialPoseDecoder.decode(context, item, PoseFrameGrid(0, 2000, 10, null), frames)
      }
      frames.receive().bitmap.recycle()
      kotlinx.coroutines.delay(400)
      job.cancel()
      job.join()
      assertTrue(job.isCancelled)
    }
  }
}
