package com.hepai.mobile.engine

import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Opt-in benchmark. Fixture copying and report serialization are outside the measured interval. */
@RunWith(AndroidJUnit4::class)
class AlignmentBenchmarkTest {
  @Test fun compareSelections() {
    val args = InstrumentationRegistry.getArguments()
    val inst = InstrumentationRegistry.getInstrumentation()
    val context = inst.targetContext
    assumeTrue(context.packageName.endsWith(".benchmark"))
    val hd = args.getString("hd") == "true"
    fun fixture(name: String): Uri {
      val file = File(context.cacheDir, "$name.mp4")
      val input = if (hd) inst.context.assets.open("hd/$name.mp4")
        else context.assets.open("demo/$name-20s.mp4")
      input.use { file.outputStream().use(it::copyTo) }
      return Uri.fromFile(file)
    }
    val guide = fixture("reference")
    val practice = fixture("practice")
    runBlocking {
      repeat(args.getString("rounds")?.toInt() ?: 1) { round ->
        val cache = PoseCache()
        suspend fun measure(label: String, mirror: String, end: Long) {
          val start = SystemClock.elapsedRealtime()
          val run = AlignmentEngine.run(context, guide, practice, 0, 10000, 0, end, 10, mirror, cache)
          val raw = parseRawModelAlignmentResult(run, mirror, 0, 10000, 0, end, 20000, 20000)
          val result = AlignmentTiming.apply(raw, AlignmentTimingMode.Smooth, AlignmentTimingPolicy.Default)
          val elapsed = SystemClock.elapsedRealtime() - start
          assertEquals(100, run.referenceFrames)
          assertEquals(100, run.practiceFrames)
          assertTrue(result.mappingPracticeSeconds.zipWithNext().all { it.first <= it.second })
          val report = JSONObject()
            .put("case", label).put("round", round).put("hd", hd)
            .put("ref", run.referencePoseMs).put("take", run.practicePoseMs)
            .put("match", run.nativeAlignMs).put("smoothAndParse", elapsed - run.totalMs)
            .put("total", elapsed).put("raw", JSONObject(run.outputJson))
            .put("x", org.json.JSONArray(result.mappingReferenceSeconds))
            .put("y", org.json.JSONArray(result.mappingPracticeSeconds))
          inst.sendStatus(2, Bundle().apply { putString("hepaiPerf", report.toString()) })
        }
        measure("first", "auto", 12000)
        if (args.getString("onlyFirst") != "true") {
          measure("mirror", "no", 12000)
          measure("trim", "no", 11000)
        }
      }
    }
  }
}
