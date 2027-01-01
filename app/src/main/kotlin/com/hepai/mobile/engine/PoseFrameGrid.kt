package com.hepai.mobile.engine

import kotlin.math.ceil
import kotlin.math.max

/** Select the first presentation at or after each request, independent of decode order or FPS. */
internal class PoseFrameGrid(
  val startMs: Long,
  val endMs: Long,
  private val fps: Int,
  private val planned: List<PoseSample>?,
) {
  private var grid = ceil(startMs * fps / 1000.0 - 1e-6).toLong()
  private var count = 0
  private var previous = -1L

  val nextMs: Long?
    get() = if (planned != null) planned.getOrNull(count)?.seekMs
      else (grid * 1000L / fps).takeIf { it < endMs }

  val deliveredCount: Int
    get() = count

  fun accept(actualMs: Long, emit: (Long) -> Unit) {
    if (actualMs >= endMs) return
    while (actualMs >= (nextMs ?: return)) {
      emit(consumeSeek(actualMs))
      if (planned == null) return
    }
  }

  fun consumeSeek(actualMs: Long): Long {
    val timestamp = planned?.get(count)?.clockMs ?: max(actualMs, previous + 1)
    previous = timestamp
    count++
    if (planned == null) grid = max(grid + 1, actualMs * fps / 1000L + 1)
    return timestamp
  }

  /**
   * A clip whose container runs slightly past its last decodable frame can leave
   * the final sample target uncovered. A tail shorter than [tailToleranceMs] is
   * safe to shorten; anything larger (or too few frames) still takes the slow
   * FrameExtractor fallback. Frames are only ever missing from the end here:
   * every interior target is emitted as soon as a later presentation arrives.
   */
  fun verifyComplete(tailToleranceMs: Long = 0L, minimumFrames: Int = 1) {
    val missingFrom = nextMs
    if (missingFrom == null) {
      check(count >= minimumFrames) {
        "顺序解码采样不足（已取 $count 帧，至少需要 $minimumFrames 帧）"
      }
      return
    }
    val gapMs = endMs - missingFrom
    check(tailToleranceMs > 0L && gapMs in 0..tailToleranceMs) {
      "顺序解码未覆盖请求的采样区间（已取 $count 帧，下一采样点距选区终点 ${gapMs}ms）"
    }
    check(count >= minimumFrames) {
      "顺序解码采样不足（已取 $count 帧，至少需要 $minimumFrames 帧）"
    }
  }
}
