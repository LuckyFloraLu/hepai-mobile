package com.hepai.mobile.ui.result

import com.hepai.mobile.ExportRange

internal enum class ResultMode(val title: String) { Browse("浏览"), Move("移轨"), Select("选段") }
internal enum class ResultLane { Ruler, Reference, Video, Audio }
internal enum class ResultDrag { Seek, Start, End, Reference, Video, Audio }

internal data class ResultEdit(val reference: Long, val video: Long, val audio: Long, val range: ExportRange)

internal fun resultDragAt(
  mode: ResultMode, lane: ResultLane, hasAudio: Boolean, time: Long, range: ExportRange, tolerance: Long,
): ResultDrag {
  if (lane == ResultLane.Ruler || mode == ResultMode.Browse) return ResultDrag.Seek
  if (mode == ResultMode.Move) {
    return when {
      lane == ResultLane.Reference -> ResultDrag.Reference
      lane == ResultLane.Video -> ResultDrag.Video
      lane == ResultLane.Audio && hasAudio -> ResultDrag.Audio
      else -> ResultDrag.Seek
    }
  }
  val left = kotlin.math.abs(time - range.startMs)
  val right = kotlin.math.abs(time - range.endMs)
  return when {
    minOf(left, right) > tolerance -> ResultDrag.Seek
    left <= right -> ResultDrag.Start
    else -> ResultDrag.End
  }
}

internal fun ExportRange.withBoundary(start: Boolean, time: Long, duration: Long): ExportRange =
  if (start) copy(startMs = time.coerceIn(0, endMs - 1))
  else copy(endMs = time.coerceIn(startMs + 1, duration))

/** The guide and negative lead-in extend the preview, never the saved movie. */
internal data class PreviewBounds(val start: Long, val end: Long) {
  val length get() = end - start
  val middle get() = start + length / 2
  fun clamp(time: Long) = time.coerceIn(start, end)
}

internal fun previewBounds(
  referenceStart: Long, referenceDuration: Long, videoStart: Long, audioStart: Long?, outputEnd: Long,
) = PreviewBounds(
  minOf(0L, referenceStart, videoStart, audioStart ?: 0L),
  maxOf(outputEnd, referenceStart + referenceDuration),
)

// Only the practice picture is retimed. Applying the alignment map again to the guide
// would shift it twice inside a replaced interval and introduce a jump at each boundary.
internal fun guideTime(common: Long, start: Long, duration: Long): Long? =
  (common - start).takeIf { it in 0L..duration }
