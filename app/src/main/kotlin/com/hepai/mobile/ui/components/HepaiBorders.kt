package com.hepai.mobile.ui.components

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** 设计稿里空素材占位用的虚线圆角描边，只负责绘制，不拦截点击。 */
fun Modifier.dashedRoundedBorder(
  color: Color,
  cornerRadius: Dp,
  strokeWidth: Dp = 1.dp,
  dashLength: Dp = 5.dp,
  gapLength: Dp = 5.dp,
): Modifier =
  drawBehind {
    val stroke = strokeWidth.toPx()
    drawRoundRect(
      color = color,
      cornerRadius = CornerRadius(cornerRadius.toPx()),
      style =
        Stroke(
          width = stroke,
          pathEffect = PathEffect.dashPathEffect(
            intervals = floatArrayOf(dashLength.toPx(), gapLength.toPx()),
            phase = 0f,
          ),
        ),
    )
  }
