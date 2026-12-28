package com.hepai.mobile.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.ui.theme.HepaiColors
import kotlinx.coroutines.delay

private const val DEFAULT_DURATION_MS = 2_600L

/**
 * 全局轻提示。从屏幕顶部滑入、自动消失，替代底部 Snackbar / 系统 Toast。
 * [message] 为空时不显示；新的提示会直接替换当前内容和倒计时。
 */
@Composable
fun HepaiTopMessageHost(
  message: String?,
  modifier: Modifier = Modifier,
  isError: Boolean = false,
  durationMs: Long = DEFAULT_DURATION_MS,
  onTimeout: () -> Unit = {},
) {
  var text by remember { mutableStateOf("") }
  var error by remember { mutableStateOf(false) }
  var visible by remember { mutableStateOf(false) }

  LaunchedEffect(message) {
    if (message != null) {
      text = message
      error = isError
      visible = true
      delay(durationMs)
      visible = false
      onTimeout()
    }
  }

  AnimatedVisibility(
    visible = visible,
    enter = fadeIn(tween(180)) + slideInVertically(tween(240)) { height -> -height / 2 },
    exit = fadeOut(tween(160)) + slideOutVertically(tween(200)) { height -> -height / 2 },
    modifier = modifier,
  ) {
    HepaiTopMessageCard(message = text, isError = error)
  }
}

@Composable
private fun HepaiTopMessageCard(message: String, isError: Boolean) {
  val accent = if (isError) HepaiColors.Error else HepaiColors.Accent
  Surface(
    shape = RoundedCornerShape(18.dp),
    color = HepaiColors.Card,
    contentColor = Color.White,
    border = BorderStroke(1.dp, accent.copy(alpha = if (isError) 0.28f else 0.16f)),
    shadowElevation = 12.dp,
    modifier = Modifier.widthIn(max = 420.dp),
  ) {
    Row(
      modifier =
        Modifier
          .semantics { liveRegion = LiveRegionMode.Polite }
          .padding(start = 12.dp, end = 18.dp, top = 11.dp, bottom = 11.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(30.dp).background(accent.copy(alpha = 0.14f), CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painter = painterResource(if (isError) R.drawable.ic_warning else R.drawable.ic_info),
          contentDescription = null,
          tint = accent,
          modifier = Modifier.size(17.dp),
        )
      }
      Spacer(Modifier.width(11.dp))
      Text(
        text = message,
        color = Color(0xFFF3F5F7),
        fontSize = 14.sp,
        lineHeight = 19.sp,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}
