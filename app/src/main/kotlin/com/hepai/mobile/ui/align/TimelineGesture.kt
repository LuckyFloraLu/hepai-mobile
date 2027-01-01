package com.hepai.mobile.ui.align

import androidx.compose.runtime.*
import com.hepai.mobile.media.MediaRole
import kotlin.math.abs
import kotlin.math.roundToLong

internal enum class TimelineDragMode { Seek, Cursor, RangeStart, RangeEnd, Reference, Practice }

internal fun timelineDragModeAt(
  yPx: Float,
  timeMs: Long,
  selection: ClipRange,
  handleToleranceMs: Long,
  rulerBottomPx: Float,
  referenceBottomPx: Float,
  moving: Boolean,
  onCursor: Boolean = false,
): TimelineDragMode {
  if (onCursor && yPx < rulerBottomPx) return TimelineDragMode.Cursor
  if (yPx < rulerBottomPx) return TimelineDragMode.Seek
  if (moving) {
    return if (yPx < referenceBottomPx) TimelineDragMode.Reference else TimelineDragMode.Practice
  }
  val left = abs(timeMs - selection.startMs)
  val right = abs(timeMs - selection.endMs)
  if (minOf(left, right) > handleToleranceMs) {
    return if (onCursor) TimelineDragMode.Cursor else TimelineDragMode.Seek
  }
  return if (left <= right) TimelineDragMode.RangeStart else TimelineDragMode.RangeEnd
}

internal fun timelineTimeAt(xPx: Float, widthPx: Float, centerMs: Long, spanMs: Float): Long {
  if (widthPx <= 0f) return centerMs
  return centerMs + ((xPx / widthPx - .5f) * spanMs).roundToLong()
}

internal data class TimelineEdit(
  val offset: Long, val selection: ClipRange, val center: Long, val cursor: Float,
  val referenceStartMs: Long, val separatePractice: ClipRange?, val lane: MediaRole,
)

private fun ClipRange.shift(delta: Long) = ClipRange(startMs + delta, endMs + delta)

/** One editor per project. All drag deltas are measured from the original press. */
@Stable
internal class TimelineEditor(
  val referenceMs: Long,
  val practiceMs: Long,
  initial: AlignRanges,
  initialOffset: Long,
  initialReferenceStartMs: Long = 0L,
  initiallySeparate: Boolean = initial.reference.durationMs != initial.practice.durationMs,
) {
  var referenceStartMs by mutableLongStateOf(initialReferenceStartMs)
    private set
  val practiceStartMs get() = referenceStartMs + offset
  // Keep both ranges in file coordinates. Only canvas and handle positions
  // include the practice track offset.
  private var separatePractice by mutableStateOf(initial.practice.takeIf { initiallySeparate })
  val separate get() = separatePractice != null
  val ranges get() = AlignRanges(selection, separatePractice ?: selection.shift(-offset))
  val canAlign get() = ranges.canAlign
  val linear by derivedStateOf { ranges.linearAlignment() }
  fun selectionFor(role: MediaRole): ClipRange =
    if (role == MediaRole.Practice && separate) ranges.practice.shift(offset) else selection
  val activeRange get() = selectionFor(lane)
  val limits get() = when {
    !separate -> ClipRange(axis.playStartMs, axis.playEndMs)
    lane == MediaRole.Reference -> ClipRange(0, referenceMs)
    else -> ClipRange(offset, offset + practiceMs)
  }

  fun setSeparate(enabled: Boolean) {
    moving = false
    if (enabled == separate) return
    if (enabled) {
      val full = !canAlign || selection == ClipRange(axis.playStartMs, axis.playEndMs)
      separatePractice = if (full) ClipRange(0, practiceMs) else ranges.practice
      if (full) selection = ClipRange(0, referenceMs)
    } else {
      separatePractice = null
      selection = VideoPlacement(referenceStartMs, practiceStartMs)
        .project(referenceMs, practiceMs, selection).reference
    }
  }
  var selection by mutableStateOf(initial.reference)
    private set
  var offset by mutableLongStateOf(initialOffset)
    private set
  val axis get() = commonTimeline(offset, referenceMs, practiceMs)
  var center by mutableLongStateOf((axis.startMs + axis.endMs) / 2)
  // Playhead time and screen position are independent while dragging the white marker.
  var cursor by mutableFloatStateOf(.5f)
    private set
  val viewportCenter get() = center + ((.5f - cursor) * span).roundToLong()
  fun moveCursor(base: TimelineEdit, delta: Long) {
    center = (base.center + delta).coerceIn(axis.startMs, axis.endMs)
    cursor = (base.cursor + (center - base.center) / span).coerceIn(.025f, .975f)
  }

  var inspected by mutableStateOf<Long?>(null)
  val previewTime get() = inspected ?: center
  // A single pass and a loop share the same two playheads. Raw track time is
  // still available when inspecting a handle or moving the clips.
  var singlePass by mutableStateOf(false)
  val linearPreview get() = (singlePass || looping) && separate && canAlign
  val practiceTime get() = if (linearPreview) requireNotNull(linear).practiceMs(previewTime) else previewTime - offset
  var moving by mutableStateOf(!separate && !canAlign)
  var lane by mutableStateOf(MediaRole.Practice)
  var waves by mutableStateOf(false)
  var looping by mutableStateOf(false)
  val baseSpan = (maxOf(referenceMs, practiceMs) * 1.2f).coerceAtLeast(1000f)
  var span by mutableFloatStateOf((axis.spanMs * 1.2f).coerceAtLeast(1000f))
    private set
  val maxSpan = maxOf(baseSpan * 2, span)
  val minSpan = 1000f
  private val past = mutableStateListOf<TimelineEdit>()
  private val future = mutableStateListOf<TimelineEdit>()
  val canUndo get() = past.isNotEmpty()
  val canRedo get() = future.isNotEmpty()

  init {
    if (initiallySeparate && canAlign) {
      // Start on the first selected frame without panning the ends off screen.
      moveCursor(snapshot(), selection.startMs - center)
      singlePass = true
    }
  }

  fun snapshot() = TimelineEdit(offset, selection, center, cursor, referenceStartMs, separatePractice, lane)

  fun zoomTo(ms: Float) { span = ms.coerceIn(minSpan, maxSpan) }

  fun fit(all: Boolean) {
    val take = selectionFor(MediaRole.Practice)
    val range = if (all) ClipRange(axis.startMs, axis.endMs)
      else ClipRange(minOf(selection.startMs, take.startMs), maxOf(selection.endMs, take.endMs))
    cursor = .5f
    center = (range.startMs + range.endMs) / 2
    zoomTo(range.durationMs * if (all) 1.2f else 1.35f)
  }

  fun trim(start: Boolean, timeMs: Long) {
    val bounds = limits
    val min = minOf(MIN_RANGE_MS, bounds.durationMs)
    val range = activeRange
    val t = (timeMs / 50.0).roundToLong() * 50
    val next = if (start) {
      range.copy(startMs = t.coerceIn(bounds.startMs, range.endMs - min))
    } else {
      range.copy(endMs = t.coerceIn(range.startMs + min, bounds.endMs))
    }
    if (separate && lane == MediaRole.Practice) separatePractice = next.shift(-offset)
    else selection = next
  }

  fun slide(base: TimelineEdit, delta: Long, snap: Boolean) {
    val reference = lane == MediaRole.Reference
    val requested = base.offset + if (reference) -delta else delta
    val bounded = snapAudioOffset(requested.toDouble(), referenceMs, practiceMs, snap)
    // Result editing permits disjoint tracks. Move back into overlap without jumping on touch.
    val limits = audioOffsetBounds(referenceMs, practiceMs)
    offset = if (limits != null && base.offset !in limits && requested !in limits &&
      (base.offset < limits.first) == (requested < limits.first)) {
      (requested / 50.0).roundToLong() * 50
    } else bounded
    // Reference time is the underlying clock. Shift the viewport by the same
    // amount as the origin so the other track stays still under the finger.
    val drift = if (reference) offset - base.offset else 0L
    referenceStartMs = base.referenceStartMs - drift
    val previous = commonTimeline(base.offset, referenceMs, practiceMs)
    val next = axis
    center = (base.center + drift).coerceIn(next.startMs, next.endMs)
    if (separate) return
    val full = base.selection.durationMs < MIN_RANGE_MS || base.selection == ClipRange(previous.playStartMs, previous.playEndMs)
    val length = if (full) next.playDurationMs else minOf(base.selection.durationMs, next.playDurationMs)
    val start = (base.selection.startMs + drift).coerceIn(next.playStartMs, next.playEndMs - length)
    selection = ClipRange(start, start + length)
  }

  fun checkpoint(previous: TimelineEdit) {
    if (previous.selection == selection && previous.offset == offset && previous.separatePractice == separatePractice) return
    if (past.size >= 60) past.removeAt(0)
    past.add(previous)
    future.clear()
  }

  fun restore(redo: Boolean) {
    val history = if (redo) future else past
    if (history.isEmpty()) return
    (if (redo) past else future).add(snapshot())
    val edit = history.removeAt(history.lastIndex)
    referenceStartMs = edit.referenceStartMs
    offset = edit.offset
    selection = edit.selection
    separatePractice = edit.separatePractice
    lane = edit.lane
    center = edit.center
    cursor = edit.cursor
  }
}
