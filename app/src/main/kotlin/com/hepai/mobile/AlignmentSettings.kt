package com.hepai.mobile

import com.hepai.mobile.engine.AlignmentTimingMode
import com.hepai.mobile.engine.AlignmentTimingPolicy

/**
 * 对齐参数属于当前项目。它们和素材 / 区间 / 结果一起保存在 ViewModel，
 * 这样从工作台返回首页再继续时不会悄悄恢复成默认值。
 */
data class AlignmentSettings(
  val fps: Int = DEFAULT_FPS,
  val mirror: String = DEFAULT_MIRROR,
  val timingMode: AlignmentTimingMode = AlignmentTimingMode.Smooth,
  val timingPolicy: AlignmentTimingPolicy = AlignmentTimingPolicy.Default,
) {
  val isValid: Boolean
    get() = fps in VALID_FPS && mirror in VALID_MIRRORS && timingPolicy.isValid()

  fun withFps(value: Int): AlignmentSettings = copy(fps = value)

  fun withMirror(value: String): AlignmentSettings = copy(mirror = value)

  fun withTimingMode(value: AlignmentTimingMode): AlignmentSettings = copy(timingMode = value)

  fun withTimingPolicy(value: AlignmentTimingPolicy): AlignmentSettings = copy(timingPolicy = value)

  companion object {
    const val DEFAULT_FPS = 10
    const val DEFAULT_MIRROR = "auto"
    val VALID_FPS = setOf(5, 10, 15)
    val VALID_MIRRORS = setOf("auto", "no", "yes")
  }
}

/** 采样率改变需重新提取姿态，镜像改变只需重新匹配；模式 / 速度改动只重算时序。 */
fun AlignmentSettings.rawAnalysisInputsChanged(other: AlignmentSettings): Boolean =
  fps != other.fps || mirror != other.mirror

fun AlignmentSettings.timingInputsChanged(other: AlignmentSettings): Boolean =
  timingMode != other.timingMode || timingPolicy != other.timingPolicy
