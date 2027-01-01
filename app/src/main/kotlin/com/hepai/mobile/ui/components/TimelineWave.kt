package com.hepai.mobile.ui.components

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.*

/** Reduce all samples in a visible column, keeping short transients even when zoomed out. */
internal fun waveLevel(peaks: FloatArray, from: Float, to: Float): Float {
  if (peaks.isEmpty()) return 0f
  val start = floor(from * peaks.size).toInt().coerceIn(peaks.indices)
  val end = floor(to * peaks.size).toInt().coerceIn(start + 1, peaks.size)
  var peak = 0f
  var sum = 0f
  for (i in start until end) {
    peak = max(peak, peaks[i])
    sum += peaks[i]
  }
  val level = .4f * peak + .6f * sum / (end - start)
  return .65f * level + .35f * sqrt(level)
}

internal class TimelineWave {
  private val lines = FloatArray(2048)
  private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

  fun draw(
    canvas: Canvas, peaks: FloatArray, color: Int, density: Float, width: Float,
    left: Float, right: Float, top: Float, bottom: Float, sourceStart: Float = 0f,
  ) {
    if (right <= left || right <= 0 || left >= width || peaks.isEmpty()) return
    // At phone densities keep a single physical pixel between neighbouring columns.
    val stride = max(2f, density.roundToInt().toFloat())
    paint.strokeWidth = stride - 1f
    paint.color = color
    val center = (top + bottom) / 2
    val scale = (1 - sourceStart) / (right - left)
    var x = left + max(0f, floor(-left / stride)) * stride
    var count = 0
    while (x < min(width, right)) {
      val from = sourceStart + (x - left) * scale
      val level = waveLevel(peaks, from, from + stride * scale)
      val half = max(.5f * density, level * (bottom - top) * .46f)
      val mid = x + stride / 2
      lines[count++] = mid
      lines[count++] = center - half
      lines[count++] = mid
      lines[count++] = center + half
      if (count == lines.size) {
        canvas.drawLines(lines, paint)
        count = 0
      }
      x += stride
    }
    if (count > 0) canvas.drawLines(lines, 0, count, paint)
  }
}
