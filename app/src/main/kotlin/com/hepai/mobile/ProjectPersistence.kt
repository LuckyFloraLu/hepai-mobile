package com.hepai.mobile

import android.content.Context
import android.net.Uri
import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy
import com.hepai.mobile.engine.ModelAlignmentQuality
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.engine.ModelAlignmentTiming
import com.hepai.mobile.engine.ModelAlignmentTimingIssue
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.ui.align.AlignRanges
import com.hepai.mobile.ui.align.ClipRange
import com.hepai.mobile.ui.align.VideoPlacement
import java.io.File
import java.io.FileOutputStream
import org.json.JSONArray
import org.json.JSONObject

/** A complete, editable project. Runtime caches, bitmaps and undo stacks are deliberately omitted. */
internal data class SavedProject(
  val reference: VideoAsset,
  val practice: VideoAsset,
  val ranges: AlignRanges,
  val separate: Boolean,
  val placement: VideoPlacement,
  val settings: AlignmentSettings,
  val timeline: PracticeTimeline,
  val resultState: AlignmentResultState,
  val audioSettings: ResultAudioSettings,
  val audioLinked: Boolean,
  val exportQuality: ExportQuality,
  val exportStartMs: Long,
  val exportEndMs: Long?,
  val pendingLinearAnchor: Boolean,
  val alignmentUndo: AlignmentUndoSnapshot? = null,
)

/** State to restore when the user presses 撤销对齐 after an alignment. */
internal data class AlignmentUndoSnapshot(
  val timeline: PracticeTimeline?,
  val resultState: AlignmentResultState,
  val placement: VideoPlacement,
  val audioSettings: ResultAudioSettings,
  val audioLinked: Boolean,
  val exportStartMs: Long,
  val exportEndMs: Long?,
  val pendingLinearAnchor: Boolean,
)

internal object ProjectStore {
  private const val FILE_NAME = "saved-project.json"
  private const val SCHEMA = 1

  fun load(context: Context): SavedProject? =
    runCatching {
      val file = File(context.filesDir, FILE_NAME)
      if (!file.isFile || file.length() == 0L) return null
      decodeProject(JSONObject(file.readText()))
    }.getOrNull()

  fun save(context: Context, project: SavedProject): Boolean =
    runCatching {
      val file = File(context.filesDir, FILE_NAME)
      val temporary = File(context.filesDir, "$FILE_NAME.tmp")
      val bytes = encodeProject(project).toByteArray()
      FileOutputStream(temporary).use { output ->
        output.write(bytes)
        output.fd.sync()
      }
      if (!temporary.renameTo(file)) {
        FileOutputStream(file).use { output ->
          output.write(bytes)
          output.fd.sync()
        }
        temporary.delete()
      }
      true
    }.getOrDefault(false)

  fun clear(context: Context) {
    File(context.filesDir, FILE_NAME).delete()
    File(context.filesDir, "$FILE_NAME.tmp").delete()
  }

  private fun encodeProject(project: SavedProject): String =
    JSONObject()
      .put("schema", SCHEMA)
      .put("reference", project.reference.toStoredJson())
      .put("practice", project.practice.toStoredJson())
      .put("ranges", project.ranges.toStoredJson())
      .put("separate", project.separate)
      .put("placement", project.placement.toStoredJson())
      .put("settings", project.settings.toStoredJson())
      .put("timeline", project.timeline.toStoredJson())
      .put("result", project.resultState.lastResult?.toStoredJson() ?: JSONObject.NULL)
      .put("resultInvalidated", project.resultState.invalidated)
      .put("audio", project.audioSettings.toStoredJson())
      .put("audioLinked", project.audioLinked)
      .put("exportQuality", project.exportQuality.name)
      .put("exportStartMs", project.exportStartMs)
      .put("exportEndMs", project.exportEndMs ?: JSONObject.NULL)
      .put("pendingLinearAnchor", project.pendingLinearAnchor)
      .put("alignmentUndo", project.alignmentUndo?.toStoredJson() ?: JSONObject.NULL)
      .toString()

  private fun decodeProject(json: JSONObject): SavedProject {
    require(json.getInt("schema") == SCHEMA) { "项目草稿版本不支持" }
    val reference = json.getJSONObject("reference").toVideoAsset()
    val practice = json.getJSONObject("practice").toVideoAsset()
    val ranges = json.getJSONObject("ranges").toAlignRanges()
    require(ranges.reference.startMs >= 0L && ranges.reference.endMs <= reference.durationMs) {
      "示范选区超出素材"
    }
    require(ranges.practice.startMs >= 0L && ranges.practice.endMs <= practice.durationMs) {
      "原片选区超出素材"
    }
    require(ranges.canAlign) { "项目选区无效" }
    val timeline = json.getJSONObject("timeline").toTimeline()
    require(timeline.sections.first().start == 0L) { "时间线未从视频起点开始" }
    require(timeline.sections.last().end == practice.durationMs * 1000L) { "时间线与原片时长不一致" }
    val result = json.opt("result")?.takeIf { it != JSONObject.NULL }?.let {
      require(it is JSONObject)
      it.toModelResult()
    }
    val settings = json.getJSONObject("settings").toSettings()
    require(settings.isValid) { "对齐设置无效" }
    val audio = json.getJSONObject("audio").toAudioSettings()
    require(audio.volume.isFinite() && audio.volume in 0f..1f) { "音量无效" }
    val quality = ExportQuality.valueOf(json.getString("exportQuality"))
    val exportStart = json.getLong("exportStartMs")
    val exportEnd = if (json.isNull("exportEndMs")) null else json.getLong("exportEndMs")
    val undo = json.opt("alignmentUndo")?.takeIf { it != JSONObject.NULL }?.let {
      require(it is JSONObject)
      it.toUndoSnapshot()
    }
    return SavedProject(
      reference = reference,
      practice = practice,
      ranges = ranges,
      separate = json.getBoolean("separate"),
      placement = json.getJSONObject("placement").toPlacement(),
      settings = settings,
      timeline = timeline,
      resultState = AlignmentResultState(result, json.optBoolean("resultInvalidated", false)),
      audioSettings = audio,
      audioLinked = json.optBoolean("audioLinked", true),
      exportQuality = quality,
      exportStartMs = exportStart,
      exportEndMs = exportEnd,
      pendingLinearAnchor = json.optBoolean("pendingLinearAnchor", false),
      alignmentUndo = undo,
    )
  }
}

private fun VideoAsset.toStoredJson(): JSONObject =
  JSONObject()
    .put("uri", uri.toString())
    .put("displayName", displayName)
    .put("durationMs", durationMs)
    .put("width", width)
    .put("height", height)
    .put("rotationDegrees", rotationDegrees)

private fun JSONObject.toVideoAsset(): VideoAsset {
  val duration = getLong("durationMs")
  val width = getInt("width")
  val height = getInt("height")
  require(duration > 0L && width > 0 && height > 0) { "素材尺寸无效" }
  return VideoAsset(
    uri = Uri.parse(getString("uri")),
    displayName = getString("displayName"),
    durationMs = duration,
    width = width,
    height = height,
    rotationDegrees = optInt("rotationDegrees", 0),
  )
}

private fun ClipRange.toStoredJson(): JSONObject =
  JSONObject().put("startMs", startMs).put("endMs", endMs)

private fun JSONObject.toClipRange(): ClipRange =
  ClipRange(getLong("startMs"), getLong("endMs"))

private fun AlignRanges.toStoredJson(): JSONObject =
  JSONObject()
    .put("reference", reference.toStoredJson())
    .put("practice", practice.toStoredJson())

private fun JSONObject.toAlignRanges(): AlignRanges =
  AlignRanges(
    reference = getJSONObject("reference").toClipRange(),
    practice = getJSONObject("practice").toClipRange(),
  )

private fun VideoPlacement.toStoredJson(): JSONObject =
  JSONObject().put("reference", reference).put("practice", practice)

private fun JSONObject.toPlacement(): VideoPlacement =
  VideoPlacement(getLong("reference"), getLong("practice"))

private fun AlignmentSettings.toStoredJson(): JSONObject =
  JSONObject()
    .put("fps", fps)
    .put("mirror", mirror)
    .put("timingMode", timingMode.name)
    .put(
      "policy",
      JSONObject()
        .put("minRate", timingPolicy.minRate)
        .put("maxRate", timingPolicy.maxRate)
        .put("maxRateChange", timingPolicy.maxRateChange),
    )

private fun JSONObject.toSettings(): AlignmentSettings {
  val policy = getJSONObject("policy")
  return AlignmentSettings(
    fps = getInt("fps"),
    mirror = getString("mirror"),
    timingMode = AlignmentTimingMode.valueOf(getString("timingMode")),
    timingPolicy =
      AlignmentTimingPolicy(
        minRate = policy.getDouble("minRate"),
        maxRate = policy.getDouble("maxRate"),
        maxRateChange = policy.getDouble("maxRateChange"),
      ),
  )
}

private fun PracticeTimeline.toStoredJson(): JSONObject =
  JSONObject().put(
    "sections",
    JSONArray().apply {
      for (section in sections) {
        put(
          JSONObject()
            .put("referenceStart", section.referenceStart ?: JSONObject.NULL)
            .put(
              "knots",
              JSONArray().apply {
                for (knot in section.knots) {
                  put(JSONArray().put(knot.source).put(knot.output))
                }
              },
            ),
        )
      }
    },
  )

private fun JSONObject.toTimeline(): PracticeTimeline {
  val array = getJSONArray("sections")
  require(array.length() > 0) { "时间线为空" }
  val sections =
    List(array.length()) { index ->
      val section = array.getJSONObject(index)
      val knots = section.getJSONArray("knots")
      require(knots.length() >= 2) { "时间线节点不足" }
      val points =
        List(knots.length()) { point ->
          val pair = knots.getJSONArray(point)
          TimeKnot(pair.getLong(0), pair.getLong(1))
        }
      PracticeSection(
        knots = points,
        referenceStart = if (section.isNull("referenceStart")) null else section.getLong("referenceStart"),
      )
    }
  require(sections.all { it.length > 0L }) { "时间线区间为空" }
  for (index in 1 until sections.size) {
    require(sections[index].start == sections[index - 1].end) { "时间线存在空隙或重叠" }
  }
  sections.forEach { section ->
    require(section.knots.first().source == section.start) { "时间线节点无效" }
    require(section.knots.last().source == section.end) { "时间线节点无效" }
    require(section.knots.first().output == 0L) { "时间线节点无效" }
    require(section.knots.zipWithNext().all { (a, b) -> a.source < b.source && a.output < b.output }) {
      "时间线不是递增映射"
    }
  }
  return PracticeTimeline.fromSections(sections)
}

private fun ResultAudioSettings.toStoredJson(): JSONObject =
  JSONObject()
    .put("source", source.name)
    .put("volume", volume.toDouble())
    .put("sourceStartMs", sourceStartMs)
    .put("offsetMs", offsetMs)

private fun JSONObject.toAudioSettings(): ResultAudioSettings =
  ResultAudioSettings(
    source = ResultAudioSource.valueOf(getString("source")),
    volume = getDouble("volume").toFloat(),
    sourceStartMs = getLong("sourceStartMs"),
    offsetMs = getLong("offsetMs"),
  )

private fun AlignmentUndoSnapshot.toStoredJson(): JSONObject =
  JSONObject()
    .put("timeline", timeline?.toStoredJson() ?: JSONObject.NULL)
    .put("result", resultState.lastResult?.toStoredJson() ?: JSONObject.NULL)
    .put("resultInvalidated", resultState.invalidated)
    .put("placement", placement.toStoredJson())
    .put("audio", audioSettings.toStoredJson())
    .put("audioLinked", audioLinked)
    .put("exportStartMs", exportStartMs)
    .put("exportEndMs", exportEndMs ?: JSONObject.NULL)
    .put("pendingLinearAnchor", pendingLinearAnchor)

private fun JSONObject.toUndoSnapshot(): AlignmentUndoSnapshot {
  val result = opt("result")?.takeIf { it != JSONObject.NULL }?.let {
    require(it is JSONObject)
    it.toModelResult()
  }
  return AlignmentUndoSnapshot(
    timeline = if (isNull("timeline")) null else getJSONObject("timeline").toTimeline(),
    resultState = AlignmentResultState(result, optBoolean("resultInvalidated", false)),
    placement = getJSONObject("placement").toPlacement(),
    audioSettings = getJSONObject("audio").toAudioSettings(),
    audioLinked = optBoolean("audioLinked", true),
    exportStartMs = getLong("exportStartMs"),
    exportEndMs = if (isNull("exportEndMs")) null else getLong("exportEndMs"),
    pendingLinearAnchor = optBoolean("pendingLinearAnchor", false),
  )
}

private fun ModelAlignmentQuality.toStoredJson(): JSONObject =
  JSONObject()
    .putFinite("detectionRate", detectionRate)
    .putFinite("torsoVisibleRate", torsoVisibleRate)
    .put("samples", samples)

private fun JSONObject.toQuality(): ModelAlignmentQuality =
  ModelAlignmentQuality(
    detectionRate = optFinite("detectionRate"),
    torsoVisibleRate = optFinite("torsoVisibleRate"),
    samples = optInt("samples", 0),
  )

private fun ModelAlignmentTimingIssue.toStoredJson(): JSONObject =
  JSONObject().put("start", startSeconds).put("end", endSeconds).put("kind", kind)

private fun ModelAlignmentTiming.toStoredJson(): JSONObject =
  JSONObject()
    .put("averageRate", averageRate)
    .put("minSpeed", minSpeed)
    .put("maxSpeed", maxSpeed)
    .put("maxOffsetSeconds", maxOffsetSeconds)
    .put("fallback", fallback)
    .put("issues", JSONArray().apply { issues.forEach { put(it.toStoredJson()) } })

private fun JSONObject.toTiming(): ModelAlignmentTiming =
  ModelAlignmentTiming(
    averageRate = getDouble("averageRate"),
    minSpeed = getDouble("minSpeed"),
    maxSpeed = getDouble("maxSpeed"),
    maxOffsetSeconds = getDouble("maxOffsetSeconds"),
    fallback = optBoolean("fallback", false),
    issues =
      getJSONArray("issues").let { array ->
        List(array.length()) { index ->
          val issue = array.getJSONObject(index)
          ModelAlignmentTimingIssue(issue.getDouble("start"), issue.getDouble("end"), issue.getString("kind"))
        }
      },
  )

private fun ModelAlignmentResult.toStoredJson(): JSONObject =
  JSONObject()
    .put("mirrored", mirrored)
    .put("mirrorMode", mirrorMode)
    .putFinite("cost", cost)
    .putFinite("mirrorRatio", mirrorRatio)
    .put("fps", fps)
    .put("referenceQuality", referenceQuality.toStoredJson())
    .put("practiceQuality", practiceQuality.toStoredJson())
    .put("rawReference", JSONArray(rawMappingReferenceSeconds))
    .put("rawPractice", JSONArray(rawMappingPracticeSeconds))
    .put("reference", JSONArray(mappingReferenceSeconds))
    .put("practice", JSONArray(mappingPracticeSeconds))
    .put("timingMode", timingMode.name)
    .put("timingPolicy", timingPolicy.toStoredJson())
    .put("timing", timing?.toStoredJson() ?: JSONObject.NULL)
    .put("warnings", JSONArray(warnings))
    .put("elapsedMs", elapsedMs)
    .put("referenceFrames", referenceFrames)
    .put("practiceFrames", practiceFrames)
    .put("referenceStartMs", referenceStartMs)
    .put("referenceEndMs", referenceEndMs)
    .put("practiceStartMs", practiceStartMs)
    .put("practiceEndMs", practiceEndMs)
    .put("referenceDurationMs", referenceDurationMs)
    .put("practiceDurationMs", practiceDurationMs)

private fun AlignmentTimingPolicy.toStoredJson(): JSONObject =
  JSONObject()
    .put("minRate", minRate)
    .put("maxRate", maxRate)
    .put("maxRateChange", maxRateChange)

private fun JSONArray.toDoubleList(): List<Double> = List(length()) { getDouble(it) }

private fun JSONObject.toModelResult(): ModelAlignmentResult {
  val rawReference = getJSONArray("rawReference").toDoubleList()
  val rawPractice = getJSONArray("rawPractice").toDoubleList()
  val reference = getJSONArray("reference").toDoubleList()
  val practice = getJSONArray("practice").toDoubleList()
  require(rawReference.size >= 2 && rawReference.size == rawPractice.size) { "对齐映射无效" }
  require(reference.size >= 2 && reference.size == practice.size) { "对齐映射无效" }
  val policy = getJSONObject("timingPolicy")
  return ModelAlignmentResult(
    mirrored = getBoolean("mirrored"),
    mirrorMode = getString("mirrorMode"),
    cost = optFinite("cost"),
    mirrorRatio = optFinite("mirrorRatio"),
    fps = getInt("fps"),
    referenceQuality = getJSONObject("referenceQuality").toQuality(),
    practiceQuality = getJSONObject("practiceQuality").toQuality(),
    rawMappingReferenceSeconds = rawReference,
    rawMappingPracticeSeconds = rawPractice,
    mappingReferenceSeconds = reference,
    mappingPracticeSeconds = practice,
    timingMode = AlignmentTimingMode.valueOf(getString("timingMode")),
    timingPolicy =
      AlignmentTimingPolicy(
        minRate = policy.getDouble("minRate"),
        maxRate = policy.getDouble("maxRate"),
        maxRateChange = policy.getDouble("maxRateChange"),
      ),
    timing = if (isNull("timing")) null else getJSONObject("timing").toTiming(),
    warnings = getJSONArray("warnings").let { List(it.length()) { index -> it.getString(index) } },
    elapsedMs = getLong("elapsedMs"),
    referenceFrames = getInt("referenceFrames"),
    practiceFrames = getInt("practiceFrames"),
    referenceStartMs = getLong("referenceStartMs"),
    referenceEndMs = getLong("referenceEndMs"),
    practiceStartMs = getLong("practiceStartMs"),
    practiceEndMs = getLong("practiceEndMs"),
    referenceDurationMs = getLong("referenceDurationMs"),
    practiceDurationMs = getLong("practiceDurationMs"),
  )
}

private fun JSONObject.putFinite(name: String, value: Double): JSONObject =
  put(name, if (value.isFinite()) value else JSONObject.NULL)

private fun JSONObject.optFinite(name: String): Double =
  if (isNull(name)) Double.NaN else getDouble(name)
