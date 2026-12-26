package com.hepai.mobile.engine

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.hepai.mobile.media.VideoMetadataLoader
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Minimal end-to-end probe for the model alignment engine. It intentionally does not touch the UI;
 * the result is written to files/engine-probe.json for comparison with the desktop backend.
 */
@RunWith(AndroidJUnit4::class)
class EnginePipelineTest {
  private val tag = "EnginePipelineTest"

  @Test
  fun alignsFixtureClipsWithOnDeviceCore() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val context = instrumentation.targetContext
    val referenceFile = copyAsset(instrumentation.context, context, "engine/reference.mp4")
    val practiceFile = copyAsset(instrumentation.context, context, "engine/practice.mp4")
    val referenceUri = Uri.fromFile(referenceFile)
    val practiceUri = Uri.fromFile(practiceFile)

    runBlocking {
      val referenceAsset =
        withContext(Dispatchers.IO) { VideoMetadataLoader.load(context, referenceUri) }
          ?: error("无法读取参考测试视频元数据")
      val practiceAsset =
        withContext(Dispatchers.IO) { VideoMetadataLoader.load(context, practiceUri) }
          ?: error("无法读取原片测试视频元数据")

      val started = SystemClock.elapsedRealtime()
      val run =
        AlignmentEngine.run(
          context = context,
          referenceUri = referenceUri,
          practiceUri = practiceUri,
          referenceStartMs = 0L,
          referenceEndMs = referenceAsset.durationMs,
          practiceStartMs = 0L,
          practiceEndMs = practiceAsset.durationMs,
          fps = 10,
          mirror = "auto",
        )
      val totalMs = SystemClock.elapsedRealtime() - started

      val alignment = JSONObject(run.outputJson)
      val report =
        JSONObject()
          .put("platform", "android")
          .put("fps", 10)
          .put("mirror", "auto")
          .put(
            "range",
            JSONObject()
              .put("referenceStart", 0.0)
              .put("referenceEnd", referenceAsset.durationMs / 1000.0)
              .put("practiceStart", 0.0)
              .put("practiceEnd", practiceAsset.durationMs / 1000.0)
          )
          .put(
            "timings",
            JSONObject()
              .put("referencePoseMs", run.referencePoseMs)
              .put("practicePoseMs", run.practicePoseMs)
              .put("nativeAlignMs", run.nativeAlignMs)
              .put("totalMs", totalMs)
          )
          .put(
            "frames",
            JSONObject()
              .put("reference", run.referenceFrames)
              .put("practice", run.practiceFrames)
          )
          .put(
            "analysisSize",
            JSONObject()
              .put("reference", sizeJson(run.referenceSize))
              .put("practice", sizeJson(run.practiceSize))
          )
          .put("alignment", alignment)

      val output = File(context.filesDir, "engine-probe.json")
      output.writeText(report.toString(2))
      Log.i(
        tag,
        "Engine probe written to ${output.absolutePath}: referenceFrames=${run.referenceFrames}, " +
          "practiceFrames=${run.practiceFrames}, poseMs=${run.referencePoseMs}/${run.practicePoseMs}, " +
          "nativeAlignMs=${run.nativeAlignMs}, totalMs=$totalMs",
      )
      Log.i(tag, "alignment=${alignment.toString()}")

      val mapping = alignment.getJSONObject("mapping")
      val referenceTimes = mapping.getJSONArray("reference")
      val practiceTimes = mapping.getJSONArray("practice")
      assertTrue("mapping must contain at least two points", referenceTimes.length() >= 2)
      assertEquals(referenceTimes.length(), practiceTimes.length())
      var previousPractice = Double.NEGATIVE_INFINITY
      for (i in 0 until practiceTimes.length()) {
        val referenceTime = referenceTimes.getDouble(i)
        val practiceTime = practiceTimes.getDouble(i)
        assertTrue(referenceTime >= 0.0 && referenceTime <= referenceAsset.durationMs / 1000.0 + 0.01)
        assertTrue(practiceTime >= 0.0 && practiceTime <= practiceAsset.durationMs / 1000.0 + 0.01)
        assertTrue("practice mapping must be monotonic", practiceTime >= previousPractice)
        previousPractice = practiceTime
      }
      assertTrue("cost must be finite", alignment.getDouble("cost").isFinite())
      assertTrue("quality must be present", alignment.getJSONArray("quality").length() == 2)
    }
  }

  /**
   * Feeds the desktop's own extracted pose sequence into the Android JNI core. If the core and
   * wrapper match the desktop binary, the mapping and cost must agree up to JSON precision.
   */
  @Test
  fun smoothTimingMatchesDesktop() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val golden =
      JSONObject(
        instrumentation.context.assets
          .open("engine/timing-golden.json")
          .bufferedReader()
          .use { it.readText() }
      )
    val expected = golden.getJSONObject("expected")
    val request =
      JSONObject()
        .put("referenceDuration", golden.getDouble("referenceDuration"))
        .put("practiceDuration", golden.getDouble("practiceDuration"))
        .put("practiceStart", golden.getDouble("practiceStart"))
        .put("practiceEnd", golden.getDouble("practiceEnd"))
        .put("minRate", golden.getDouble("minRate"))
        .put("maxRate", golden.getDouble("maxRate"))
        .put("maxRateChange", golden.getDouble("maxRateChange"))
        .put("mapping", golden.getJSONObject("mapping"))
    val result = JSONObject(NativeAligner.smoothTiming(request.toString()))

    val actualMapping = result.getJSONObject("mapping")
    val expectedMapping = expected.getJSONObject("mapping")
    val actualReference = actualMapping.getJSONArray("reference")
    val actualPractice = actualMapping.getJSONArray("practice")
    val expectedReference = expectedMapping.getJSONArray("reference")
    val expectedPractice = expectedMapping.getJSONArray("practice")
    assertEquals(expectedReference.length(), actualReference.length())
    assertEquals(expectedPractice.length(), actualPractice.length())
    for (i in 0 until expectedReference.length()) {
      assertEquals(expectedReference.getDouble(i), actualReference.getDouble(i), 2e-5)
    }
    for (i in 0 until expectedPractice.length()) {
      assertEquals(expectedPractice.getDouble(i), actualPractice.getDouble(i), 2e-5)
    }
    assertEquals(expected.getDouble("average"), result.getDouble("average"), 1e-5)
    assertEquals(expected.getDouble("min_speed"), result.getDouble("min_speed"), 1e-5)
    assertEquals(expected.getDouble("max_speed"), result.getDouble("max_speed"), 1e-5)
    assertEquals(expected.getDouble("max_offset"), result.getDouble("max_offset"), 1e-5)
    assertEquals(expected.getBoolean("fallback"), result.getBoolean("fallback"))
    val expectedIssues = expected.getJSONArray("issues")
    val actualIssues = result.getJSONArray("issues")
    assertEquals(expectedIssues.length(), actualIssues.length())
    for (i in 0 until expectedIssues.length()) {
      val expectedIssue = expectedIssues.getJSONObject(i)
      val actualIssue = actualIssues.getJSONObject(i)
      assertEquals(expectedIssue.getString("kind"), actualIssue.getString("kind"))
      assertEquals(expectedIssue.getDouble("start"), actualIssue.getDouble("start"), 1e-5)
      assertEquals(expectedIssue.getDouble("end"), actualIssue.getDouble("end"), 1e-5)
    }
    Log.i(
      tag,
      "Smooth timing parity: samples=${actualReference.length()}, " +
        "average=${result.getDouble("average")}, maxOffset=${result.getDouble("max_offset")}",
    )
  }

  @Test
  fun desktopPoseSequenceMatchesDesktopAlignment() {
    val instrumentation = InstrumentationRegistry.getInstrumentation()
    val golden =
      JSONObject(
        instrumentation.context.assets
          .open("engine/desktop-golden.json")
          .bufferedReader()
          .use { it.readText() }
      )
    val poses = golden.getJSONObject("poses")
    val reference = parseSkeleton(poses.getJSONObject("reference"))
    val practice = parseSkeleton(poses.getJSONObject("practice"))
    val range = golden.getJSONObject("range")
    val output =
      NativeAligner.align(
        reference.times,
        reference.points,
        reference.width,
        reference.height,
        practice.times,
        practice.points,
        practice.width,
        practice.height,
        range.getDouble("referenceStart"),
        range.getDouble("referenceEnd"),
        golden.getDouble("fps"),
        golden.getString("mirror"),
      )
    val result = JSONObject(output)
    val expected = golden.getJSONObject("expected")
    val actualMapping = result.getJSONObject("mapping")
    val expectedMapping = expected.getJSONObject("mapping")
    val actualReference = actualMapping.getJSONArray("reference")
    val actualPractice = actualMapping.getJSONArray("practice")
    val expectedReference = expectedMapping.getJSONArray("reference")
    val expectedPractice = expectedMapping.getJSONArray("practice")
    assertEquals(expectedReference.length(), actualReference.length())
    assertEquals(expectedPractice.length(), actualPractice.length())
    for (i in 0 until expectedReference.length()) {
      assertEquals(expectedReference.getDouble(i), actualReference.getDouble(i), 1e-6)
    }
    for (i in 0 until expectedPractice.length()) {
      assertEquals(expectedPractice.getDouble(i), actualPractice.getDouble(i), 5e-3)
    }
    assertEquals(expected.getBoolean("mirrored"), result.getBoolean("mirrored"))
    // The desktop skeleton export rounds normalized landmarks to 1e-4 and confidence to 1e-2,
    // so the derived cost can differ slightly even though the core binary is the same.
    assertEquals(expected.getDouble("cost"), result.getDouble("cost"), 5e-3)
    Log.i(tag, "Desktop-pose parity: cost=${result.getDouble("cost")}, mirrored=${result.getBoolean("mirrored")}")
  }

  private class Skeleton(
    val times: DoubleArray,
    val points: FloatArray,
    val width: Int,
    val height: Int,
  )

  private fun parseSkeleton(value: JSONObject): Skeleton {
    val width = value.getInt("width")
    val height = value.getInt("height")
    val timeArray = value.getJSONArray("t")
    val times = DoubleArray(timeArray.length()) { timeArray.getDouble(it) }
    val xy = value.getJSONArray("xy")
    val conf = value.getJSONArray("conf")
    val points = FloatArray(times.size * PoseSequenceData.LANDMARKS * PoseSequenceData.FIELDS)
    var at = 0
    for (frame in 0 until times.size) {
      for (landmark in 0 until PoseSequenceData.LANDMARKS) {
        val xyIndex = (frame * PoseSequenceData.LANDMARKS + landmark) * 2
        val confidence = conf.getDouble(frame * PoseSequenceData.LANDMARKS + landmark).toFloat()
        points[at++] =
          if (xy.isNull(xyIndex)) Float.NaN else (xy.getDouble(xyIndex) * width).toFloat()
        points[at++] =
          if (xy.isNull(xyIndex + 1)) Float.NaN else (xy.getDouble(xyIndex + 1) * height).toFloat()
        points[at++] = confidence
        points[at++] = Float.NaN
        points[at++] = Float.NaN
        points[at++] = Float.NaN
      }
    }
    return Skeleton(times, points, width, height)
  }

  private fun sizeJson(size: Pair<Int, Int>): JSONObject =
    JSONObject().put("width", size.first).put("height", size.second)

  private fun copyAsset(testContext: Context, targetContext: Context, assetPath: String): File {
    val destination = File(targetContext.cacheDir, assetPath.substringAfterLast('/'))
    testContext.assets.open(assetPath).use { input ->
      destination.outputStream().use { output -> input.copyTo(output) }
    }
    return destination
  }
}
