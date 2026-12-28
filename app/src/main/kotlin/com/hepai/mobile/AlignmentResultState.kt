package com.hepai.mobile

import com.hepai.mobile.engine.ModelAlignmentResult

/**
 * 关闭结果抽屉后仍保留的上一次结果，以及“输入已经改过、结果作废”的状态。
 * 把这两个易错转换集中在这里，流程规则可以直接做纯逻辑测试。
 */
data class AlignmentResultState(
  val lastResult: ModelAlignmentResult? = null,
  val invalidated: Boolean = false,
) {
  val hasValidResult: Boolean
    get() = lastResult != null && !invalidated

  fun completed(result: ModelAlignmentResult): AlignmentResultState =
    AlignmentResultState(lastResult = result, invalidated = false)

  fun onInputChanged(hadVisibleResult: Boolean): AlignmentResultState =
    AlignmentResultState(
      lastResult = null,
      invalidated = invalidated || hadVisibleResult,
    )
}
