package com.hepai.mobile.ui.align

import org.junit.Assert.assertEquals
import org.junit.Test

class TimelineGestureTest {
  private val selection = ClipRange(4_000L, 8_000L)
  private val toleranceMs = 200L
  private val seekBandBottomPx = 100f
  private val referenceTrackBottomPx = 200f

  private fun modeAt(y: Float, timeMs: Long, selection: ClipRange = this.selection, moving: Boolean = false) =
    timelineDragModeAt(
      yPx = y,
      timeMs = timeMs,
      selection = selection,
      handleToleranceMs = toleranceMs,
      rulerBottomPx = seekBandBottomPx,
      referenceBottomPx = referenceTrackBottomPx,
      moving = moving,
    )

  @Test
  fun rulerSeeksAwayFromSelectionEdges() {
    assertEquals(TimelineDragMode.Seek, modeAt(10f, 6_000L))
  }

  @Test
  fun selectionStripInteriorSeeks() {
    assertEquals(TimelineDragMode.Seek, modeAt(50f, 6_000L))
  }

  @Test
  fun handlesOnlyAcceptPressesInsideTheirTolerance() {
    assertEquals(TimelineDragMode.RangeStart, modeAt(150f, 4_200L))
    assertEquals(TimelineDragMode.RangeEnd, modeAt(150f, 7_800L))
    assertEquals(TimelineDragMode.Seek, modeAt(150f, 4_201L))
    assertEquals(TimelineDragMode.Seek, modeAt(150f, 7_799L))
  }

  @Test
  fun shortSelectionPicksTheNearestHandle() {
    val short = ClipRange(5_000L, 5_100L)

    assertEquals(TimelineDragMode.RangeStart, modeAt(150f, 5_020L, short))
    assertEquals(TimelineDragMode.RangeEnd, modeAt(150f, 5_080L, short))
  }

  @Test
  fun rulerAlwaysSeeksEvenAtHandles() {
    assertEquals(TimelineDragMode.Seek, modeAt(10f, 4_000L))
    assertEquals(TimelineDragMode.Seek, modeAt(10f, 4_000L, moving = true))
  }

  @Test
  fun bothTracksSeekUntilMoveIsEnabled() {
    assertEquals(TimelineDragMode.Seek, modeAt(150f, 6_000L))
    assertEquals(TimelineDragMode.Seek, modeAt(250f, 6_000L))
    assertEquals(TimelineDragMode.Reference, modeAt(seekBandBottomPx, 4_000L, moving = true))
    assertEquals(TimelineDragMode.Practice, modeAt(referenceTrackBottomPx, 4_000L, moving = true))
    assertEquals(TimelineDragMode.RangeEnd, modeAt(250f, 8_000L))
  }

  private fun editor(range: ClipRange? = selection): TimelineEditor {
    val axis = commonTimeline(0, 20000, 18000)
    return TimelineEditor(20000, 18000, commonRanges(axis, 0, range), 0)
  }

  @Test
  fun referenceDragKeepsPracticeFrameAndCustomSelection() {
    val editor = editor()
    editor.lane = com.hepai.mobile.media.MediaRole.Reference
    val base = editor.snapshot()
    editor.slide(base, 650, true)
    assertEquals(-650L, editor.offset)
    assertEquals(base.center, editor.center - editor.offset)
    assertEquals(selection, commonRanges(editor.axis, editor.offset, editor.selection).practice)
    assertEquals(ClipRange(3350, 7350), editor.selection)
  }

  @Test
  fun fullRangeExpandsAndContractsWithOverlap() {
    val editor = editor(null)
    editor.slide(editor.snapshot(), 3500, true)
    assertEquals(ClipRange(3500, 20000), editor.selection)
    editor.slide(editor.snapshot(), -3500, false)
    assertEquals(ClipRange(0, 18000), editor.selection)
    editor.slide(editor.snapshot(), -50000, false)
    assertEquals(ClipRange(0, 500), editor.selection)
  }

  @Test
  fun oneEntryPerDragAndNewEditClearsRedo() {
    val editor = editor()
    val base = editor.snapshot()
    editor.trim(true, 4072)
    assertEquals(4050L, editor.selection.startMs)
    editor.trim(true, 9000)
    assertEquals(7500L, editor.selection.startMs)
    editor.checkpoint(base)
    editor.restore(false)
    assertEquals(false, editor.canUndo)
    assertEquals(base, editor.snapshot())
    editor.restore(true)
    assertEquals(7500L, editor.selection.startMs)
    editor.restore(false)
    editor.slide(base, 50, false)
    editor.checkpoint(base)
    assertEquals(50L, editor.offset)
    assertEquals(false, editor.canRedo)
  }

  @Test
  fun zoomIsBoundedAndDoesNotEditContent() {
    val editor = editor()
    editor.zoomTo(1f)
    assertEquals(1000f, editor.span)
    editor.fit(false)
    assertEquals(6000L, editor.center)
    assertEquals(5400f, editor.span)
    editor.fit(true)
    assertEquals(selection, editor.selection)
    assertEquals(false, editor.canUndo)
  }

  @Test
  fun timeAtMapsViewportEdgesAndCenter() {
    assertEquals(6_000L, timelineTimeAt(200f, widthPx = 400f, centerMs = 6_000L, spanMs = 12_000f))
    assertEquals(0L, timelineTimeAt(0f, widthPx = 400f, centerMs = 6_000L, spanMs = 12_000f))
    assertEquals(12_000L, timelineTimeAt(400f, widthPx = 400f, centerMs = 6_000L, spanMs = 12_000f))
    assertEquals(3_000L, timelineTimeAt(100f, widthPx = 400f, centerMs = 6_000L, spanMs = 12_000f))
  }

  @Test
  fun timeAtReturnsCenterBeforeLayout() {
    assertEquals(6_000L, timelineTimeAt(0f, widthPx = 0f, centerMs = 6_000L, spanMs = 12_000f))
  }

  @Test
  fun draggingThePointerMovesTimeWithoutPanningOrChangingSelection() {
    val editor = editor()
    val before = editor.snapshot()
    editor.moveCursor(before, 6000)
    assertEquals(16000L, editor.center)
    assertEquals(.75f, editor.cursor, .001f)
    assertEquals(10000L, editor.viewportCenter)
    assertEquals(selection, editor.selection)
    editor.checkpoint(before)
    assertEquals(false, editor.canUndo)
    editor.moveCursor(before, 50000)
    assertEquals(20000L, editor.center)
    editor.fit(true)
    assertEquals(.5f, editor.cursor, .001f)
  }

  @Test
  fun pointerHeadWinsOnRulerButPreservesTrimAndMoveHandles() {
    fun drag(y: Float, time: Long, move: Boolean) =
      timelineDragModeAt(y, time, selection, 200, 100f, 200f, move, onCursor = true)
    assertEquals(TimelineDragMode.Cursor, drag(50f, 4000, true))
    assertEquals(TimelineDragMode.Cursor, drag(150f, 6000, false))
    assertEquals(TimelineDragMode.RangeStart, drag(150f, 4000, false))
    assertEquals(TimelineDragMode.Reference, drag(150f, 6000, true))
  }
}
