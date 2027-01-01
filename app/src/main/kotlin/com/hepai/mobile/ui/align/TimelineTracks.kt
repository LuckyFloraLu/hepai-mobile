package com.hepai.mobile.ui.align

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.PracticeSection
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.ui.theme.HepaiColors
import com.hepai.mobile.ui.components.stamp
import com.hepai.mobile.ui.components.TimelineWave
import kotlin.math.*

@Composable
internal fun TimelineTracks(
  editor: TimelineEditor, playback: EditorPlayback,
  referenceFrames: List<Bitmap>, practiceFrames: List<Bitmap>,
  referenceWave: AudioWaveform?, practiceWave: AudioWaveform?,
  alignedSections: List<PracticeSection>, ruler: Dp, laneHeight: Dp, onCommit: () -> Unit,
) {
  val commit by rememberUpdatedState(onCommit)
  val haptic = LocalHapticFeedback.current
  var drag by remember(editor) { mutableStateOf<TimelineDragMode?>(null) }
  val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { textAlign = Paint.Align.CENTER } }
  val src = remember { Rect() }
  val dst = remember { RectF() }
  val waveform = remember { TimelineWave() }
  val lime = HepaiColors.Accent.toArgb()
  val muted = 0xffb9bbc6.toInt()
  val white = -1
  fun adjust(label: String, delta: Long, start: Boolean? = null) = CustomAccessibilityAction(label) {
    playback.pause()
    val before = editor.snapshot()
    if (start == null) editor.center = (editor.center + delta).coerceIn(editor.axis.startMs, editor.axis.endMs)
    else {
      editor.trim(start, (if (start) editor.activeRange.startMs else editor.activeRange.endMs) + delta)
      editor.checkpoint(before)
      commit()
    }
    playback.show(false)
    true
  }
  Canvas(Modifier.fillMaxWidth().height(ruler + laneHeight * 2 + 8.dp).graphicsLayer { clip = true }.systemGestureExclusion()
    .semantics {
      contentDescription = "双轨时间轴，拖动白色指针定位，滑动轨道浏览"
      if (editor.separate) {
        val name = if (editor.lane == MediaRole.Reference) "示范" else "原片"
        val selected = editor.ranges.range(editor.lane)
        stateDescription = "正在编辑$name，从${stamp(selected.startMs)}到${stamp(selected.endMs)}"
      }
      customActions = listOf(
        adjust("后退一秒", -1000), adjust("前进一秒", 1000),
        adjust("起点提前", -50, true), adjust("起点推后", 50, true),
        adjust("终点提前", -50, false), adjust("终点推后", 50, false),
      )
    }.pointerInput(playback, editor.moving, editor.separate, laneHeight) {
      awaitEachGesture {
        val down = awaitFirstDown()
        val width = size.width.toFloat()
        if (width <= 0) return@awaitEachGesture
        playback.pause()
        if (editor.separate && !editor.moving && down.position.y >= ruler.toPx()) {
          editor.lane = if (down.position.y < (ruler + laneHeight + 2.dp).toPx())
            MediaRole.Reference else MediaRole.Practice
        }
        val base = editor.snapshot()
        val range = editor.activeRange
        val scale = editor.span / width
        val at = timelineTimeAt(down.position.x, width, editor.viewportCenter, editor.span)
        val mode = timelineDragModeAt(down.position.y, at, range, (18.dp.toPx() * scale).roundToLong(),
          ruler.toPx(), (ruler + laneHeight + 2.dp).toPx(), editor.moving,
          onCursor = abs(down.position.x - width * base.cursor) <= 18.dp.toPx())
        val handle = mode == TimelineDragMode.RangeStart || mode == TimelineDragMode.RangeEnd
        if (mode == TimelineDragMode.Reference) editor.lane = MediaRole.Reference
        if (mode == TimelineDragMode.Practice) editor.lane = MediaRole.Practice
        var pinch = false
        var moved = false
        var pressure = 0f
        var delta = 0L
        var last = down.uptimeMillis
        val axis = editor.axis
        try {
          while (true) {
            val event = if (pressure != 0f) withTimeoutOrNull(18L) { awaitPointerEvent() } else awaitPointerEvent()
            if (event != null) {
              val pointers = event.changes
              if (pointers.any { it.isConsumed }) break
              if (pointers.count { it.pressed } >= 2) {
                pressure = 0f
                pinch = true
                drag = null
                editor.inspected = null
                editor.zoomTo(editor.span / event.calculateZoom())
                pointers.forEach { it.consume() }
                continue
              }
              if (pinch) {
                if (pointers.none { it.pressed }) break
                continue
              }
              val finger = pointers.first()
              val x = finger.position.x.coerceIn(0f, width)
              val dx = x - down.position.x
              if (!moved) {
                if (abs(dx) < viewConfiguration.touchSlop) {
                  if (!finger.pressed) {
                    if (mode == TimelineDragMode.Seek || mode == TimelineDragMode.Cursor) {
                      editor.moveCursor(base, at - base.center)
                    }
                    break
                  }
                  continue
                }
                moved = true
                drag = mode
                if (handle || mode == TimelineDragMode.Cursor) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              finger.consume()
              delta = (dx * scale).roundToLong()
              if (handle) {
                val edge = 18.dp.toPx()
                pressure = max(0f, 1 - (width - x) / edge) - max(0f, 1 - x / edge)
              }
            }
            when (mode) {
              TimelineDragMode.Cursor -> editor.moveCursor(base, delta)
              TimelineDragMode.Seek -> editor.center = (base.center - delta).coerceIn(axis.startMs, axis.endMs)
              TimelineDragMode.Reference, TimelineDragMode.Practice -> {
                val previous = editor.offset
                editor.slide(base, delta, true)
                if (previous != 0L && editor.offset == 0L) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              }
              else -> {
                val start = mode == TimelineDragMode.RangeStart
                val edge = if (start) range.startMs else range.endMs
                val now = android.os.SystemClock.uptimeMillis()
                if (pressure != 0f) {
                  val drift = (pressure * editor.span * .00065f * (now - last).coerceIn(0, 50)).roundToLong()
                  editor.center = (editor.center + drift).coerceIn(axis.startMs, axis.endMs)
                }
                last = now
                editor.trim(start, edge + delta + editor.center - base.center)
                val selected = editor.activeRange
                editor.inspected = if (start) selected.startMs else selected.endMs
                val low = if (start) editor.limits.startMs else selected.startMs + MIN_RANGE_MS
                val high = if (start) selected.endMs - MIN_RANGE_MS else editor.limits.endMs
                if ((pressure < 0 && editor.inspected!! <= low) || (pressure > 0 && editor.inspected!! >= high)) pressure = 0f
              }
            }
            if (event != null && event.changes.none { it.pressed }) break
            playback.show(true)
          }
        } finally {
          drag = null
          editor.inspected = null
          editor.checkpoint(base)
          if (range != editor.activeRange || base.offset != editor.offset) commit()
          playback.show(false)
        }
      }
    }) {
    val c = drawContext.canvas.nativeCanvas
    val d = density
    val w = size.width
    val center = editor.viewportCenter
    val span = editor.span
    val axis = editor.axis
    val top = ruler.toPx()
    val height = laneHeight.toPx()
    val bottom = top + 2 * height + 5 * d
    fun x(t: Long) = (t - center) / span * w + w / 2
    fun rect(l: Float, t: Float, r: Float, b: Float, color: Int, radius: Float = 0f) {
      if (l >= r || t >= b) return
      paint.color = color
      if (radius == 0f) c.drawRect(l, t, r, b, paint)
      else c.drawRoundRect(l, t, r, b, radius * d, radius * d, paint)
    }
    val step = tickSteps.firstOrNull { it * w / span >= 50 * d } ?: (span / 5).toLong()
    val origin = editor.referenceStartMs
    var tick = floor((center + origin - span / 2) / step).toLong() * step - origin
    paint.textSize = 10.sp.toPx()
    while (tick <= center + span / 2 + step) {
      if (tick in axis.startMs..axis.endMs) {
        val time = tick + origin
        val label = if (step >= 1000) "${time / 1000}s" else "${time / 1000.0}s"
        paint.color = muted
        c.drawText(label, x(tick), top / 2 + 3 * d, paint)
      }
      val mid = tick + step / 2
      if (mid in axis.startMs..axis.endMs) c.drawCircle(x(mid), top / 2, d, paint)
      tick += step
    }
    fun lane(start: Long, duration: Long, frames: List<Bitmap>, wave: AudioWaveform?, y: Float, ref: Boolean) {
      val l = x(start)
      val r = x(start + duration)
      if (r <= 0 || l >= w || r <= l) return
      val active = (editor.lane == MediaRole.Reference) == ref
      val photo = if (editor.waves) 13 * d else height - 16 * d
      val waveTop = y + photo
      val end = y + height
      rect(l, y, r, waveTop, 0xff292931.toInt())
      val tile = 27 * d
      var a = l + max(0f, floor(-l / tile)) * tile
      paint.color = white
      while (frames.isNotEmpty() && a < min(w, r)) {
        val b = min(a + tile, r)
        val bitmap = frames[(((a + b) / 2 - l) / (r - l) * frames.size).toInt().coerceIn(frames.indices)]
        val scale = min(bitmap.width / (b - a), bitmap.height / photo)
        val dx = ((bitmap.width - scale * (b - a)) / 2).toInt().coerceAtLeast(0)
        val dy = ((bitmap.height - scale * photo) / 2).toInt().coerceAtLeast(0)
        src.set(dx, dy, bitmap.width - dx, bitmap.height - dy)
        dst.set(a, y, b, waveTop)
        c.drawBitmap(bitmap, src, dst, paint)
        a += tile
      }
      rect(l, waveTop, r, end, if (ref) 0xff1a3646.toInt() else 0xff48372a.toInt())
      val peaks = wave?.peaks
      if (peaks != null && peaks.isNotEmpty()) {
        val color = if (ref) 0xff8fdcff.toInt() else 0xffffd48a.toInt()
        waveform.draw(c, peaks, color, d, w, l, r, waveTop, end)
      } else {
        paint.color = muted
        c.drawText("无可用波形", (max(0f, l) + min(w, r)) / 2, (waveTop + end) / 2 + 3 * d, paint)
      }
      if (editor.moving) {
        if (active) {
          rect(l, y, r, y + d, lime)
          rect(l, end - d, r, end, lime)
          rect(l, y, l + d, end, lime)
          rect(r - d, y, r, end, lime)
        } else rect(l, y, r, end, 0x78000000)
      }
    }
    lane(0, editor.referenceMs, referenceFrames, referenceWave, top, true)
    lane(editor.offset, editor.practiceMs, practiceFrames, practiceWave, top + height + 5 * d, false)
    fun handles(range: ClipRange, y0: Float, y1: Float, color: Int) {
      val left = x(range.startMs)
      val right = x(range.endMs)
      if (!editor.moving) {
        rect(0f, y0, left, y1, HepaiColors.TimelineMask.toArgb())
        rect(right, y0, w, y1, HepaiColors.TimelineMask.toArgb())
        rect(left, y0 - 2*d, right, y0, color)
        rect(left, y1, right, y1 + 2*d, color)
      }
      for (edge in floatArrayOf(left, right)) {
        if (editor.moving) {
          var y = y0
          while (y < y1) {
            rect(edge, y, edge + d, y + 3*d, 0xbbffffff.toInt())
            y += 6*d
          }
        } else {
          val cy = (y0 + y1) / 2
          rect(edge - 5.5f*d, y0 - 2*d, edge + 5.5f*d, y1 + 2*d, color, 4f)
          rect(edge - 1.5f*d, cy - 10*d, edge + 1.5f*d, cy + 10*d, HepaiColors.AccentInk.toArgb(), 2f)
        }
      }
    }
    if (editor.separate) {
      val refActive = editor.lane == MediaRole.Reference
      handles(editor.selection, top, top + height, if (refActive) lime else HepaiColors.ReferenceWave.toArgb())
      handles(editor.selectionFor(MediaRole.Practice), bottom - height, bottom,
        if (refActive) HepaiColors.PracticeWave.toArgb() else lime)
    } else handles(editor.selection, top, bottom, lime)
    for (section in alignedSections) {
      rect(x(editor.offset + section.start / 1000), bottom - 3*d,
        x(editor.offset + section.end / 1000), bottom, HepaiColors.Cyan.toArgb())
    }
    val pointer = editor.cursor * w
    val grip = if (drag == TimelineDragMode.Cursor) 10*d else 7*d
    val split = editor.linearPreview
    rect(pointer - d, top - 7*d, pointer + d, if (split) top + height else bottom + 3*d, white)
    if (split) {
      val take = x(editor.offset + editor.practiceTime)
      rect(take - d, bottom - height, take + d, bottom + 3*d, white)
    }
    rect(pointer - grip, top - 10*d, pointer + grip, top - 3*d, white, 3f)
    val readout = when (drag) {
      TimelineDragMode.RangeStart -> "起点 " + stamp(origin + editor.activeRange.startMs)
      TimelineDragMode.RangeEnd -> "终点 " + stamp(origin + editor.activeRange.endMs)
      TimelineDragMode.Reference, TimelineDragMode.Practice -> editor.offsetLabel()
      else -> null
    }
    if (readout != null) {
      rect(w/2 - 50*d, 0f, w/2 + 50*d, top - 7*d, lime, 6f)
      paint.color = 0xff182008.toInt()
      paint.textSize = 11.sp.toPx()
      c.drawText(readout, w/2, top / 2, paint)
    }
  }
}

private val tickSteps = longArrayOf(100, 250, 500, 1000, 2000, 5000, 10000, 30000, 60000, 120000, 300000)
