package com.hepai.mobile.ui.result

import com.hepai.mobile.engine.ModelAlignmentResult

/**
 * 把模型输出的“参考时间 → 原片时间”映射变成结果预览能用的实时变速曲线。
 * 时间单位统一用毫秒；速度是「原片秒 / 参考秒」。
 */
internal class AlignmentPreviewMap private constructor(
  private val referenceMs: List<Double>,
  private val practiceMs: List<Double>,
) {
  val startReferenceMs: Double get() = referenceMs.first()
  val endReferenceMs: Double get() = referenceMs.last()

  /** 映射点之外的输入夹到首尾，结果预览不会因为模型采样边界跳回 0。 */
  fun practiceAt(reference: Double): Double {
    if (reference <= referenceMs.first()) return practiceMs.first()
    if (reference >= referenceMs.last()) return practiceMs.last()
    val index = lowerBound(reference)
    if (index <= 0) return practiceMs.first()
    val left = index - 1
    val span = referenceMs[index] - referenceMs[left]
    if (span <= 0.0) return practiceMs[index]
    val fraction = ((reference - referenceMs[left]) / span).coerceIn(0.0, 1.0)
    return practiceMs[left] + (practiceMs[index] - practiceMs[left]) * fraction
  }

  fun speedAt(reference: Double): Float {
    if (referenceMs.size < 2) return 1f
    val index =
      when {
        reference <= referenceMs.first() -> 0
        reference >= referenceMs.last() -> referenceMs.size - 2
        else -> (lowerBound(reference) - 1).coerceIn(0, referenceMs.size - 2)
      }
    val span = referenceMs[index + 1] - referenceMs[index]
    if (span <= 0.0) return 1f
    val speed = (practiceMs[index + 1] - practiceMs[index]) / span
    if (!speed.isFinite()) return 1f
    return speed.toFloat().coerceIn(MIN_PREVIEW_SPEED, MAX_PREVIEW_SPEED)
  }

  /** 供预览在结束后重置时取回映射终点。 */
  fun practiceAtReferenceEnd(): Double = practiceMs.last()

  private fun lowerBound(reference: Double): Int {
    var low = 0
    var high = referenceMs.size
    while (low < high) {
      val mid = (low + high) ushr 1
      if (referenceMs[mid] < reference) low = mid + 1 else high = mid
    }
    return low
  }

  companion object {
    const val MIN_PREVIEW_SPEED = 0.25f
    const val MAX_PREVIEW_SPEED = 4f

    fun from(result: ModelAlignmentResult): AlignmentPreviewMap? {
      val reference = result.mappingReferenceSeconds
      val practice = result.mappingPracticeSeconds
      val count = minOf(reference.size, practice.size)
      if (count < 2) return null
      val points =
        (0 until count)
          .mapNotNull { index ->
            val r = reference[index]
            val p = practice[index]
            if (r.isFinite() && p.isFinite()) r * 1000.0 to p * 1000.0 else null
          }
          .sortedBy { it.first }
          .fold(mutableListOf<Pair<Double, Double>>()) { acc, point ->
            if (acc.isNotEmpty() && kotlin.math.abs(acc.last().first - point.first) < 0.01) {
              acc[acc.lastIndex] = point
            } else {
              acc.add(point)
            }
            acc
          }
      if (points.size < 2) return null
      return AlignmentPreviewMap(
        referenceMs = points.map { it.first },
        practiceMs = points.map { it.second },
      )
    }
  }
}
