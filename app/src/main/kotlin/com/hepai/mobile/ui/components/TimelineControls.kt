package com.hepai.mobile.ui.components

import android.graphics.Paint
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.zIndex
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import java.util.Locale
import kotlin.math.abs

private val quiet = Color(0xffb9bbc6)
private val white = Color(0xfff6f6f8)

internal fun stamp(ms: Long, precise: Boolean = true): String {
  val t = abs(ms)
  fun two(value: Long) = value.toString().padStart(2, '0')
  return (if (ms < 0) "−" else "") + two(t / 60000) + ":" + two(t / 1000 % 60) +
    if (precise) "." + two(t / 10 % 100) else ""
}

@Composable
private fun Tool(
  icon: Int, label: String, enabled: Boolean = true, large: Boolean = false, action: () -> Unit,
) {
  Box(Modifier.size(if (large) 48.dp else 40.dp)
    .clip(RoundedCornerShape(12.dp)).clickable(enabled, role = Role.Button, onClick = action),
    contentAlignment = Alignment.Center) {
    Icon(painterResource(icon), label, Modifier.size(if (large) 24.dp else 18.dp),
      tint = if (enabled) white else white.copy(alpha = .32f))
  }
}

@Composable
private fun Clock(time: () -> Long, end: () -> Long) {
  val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
  Canvas(Modifier.width(142.dp).height(36.dp).semantics {
    contentDescription = stamp(time()) + " / " + stamp(end(), false)
  }) {
    val c = drawContext.canvas.nativeCanvas
    val time = stamp(time())
    paint.textSize = 13.sp.toPx().coerceAtMost(16.dp.toPx())
    paint.isFakeBoldText = true
    paint.color = white.toArgb()
    val baseline = size.height / 2 - (paint.ascent() + paint.descent()) / 2
    c.drawText(time, 0f, baseline, paint)
    val width = paint.measureText(time)
    paint.textSize *= .86f
    paint.color = quiet.toArgb()
    paint.isFakeBoldText = false
    c.drawText(" / " + stamp(end(), false), width, baseline, paint)
  }
}

@Composable
internal fun TimelineTransport(
  time: () -> Long,
  end: () -> Long,
  playing: Boolean,
  enabled: Boolean,
  playDescription: String,
  onPlay: () -> Unit,
  canUndo: Boolean,
  canRedo: Boolean,
  restore: (Boolean) -> Unit,
) {
  Box(Modifier.fillMaxWidth().height(48.dp).padding(start = 16.dp, end = 8.dp),
    contentAlignment = Alignment.CenterStart) {
    Clock(time, end)
    Box(Modifier.align(Alignment.Center)) {
      Tool(if (playing) R.drawable.ic_pause else R.drawable.ic_play, playDescription, enabled, true, onPlay)
    }
    Row(Modifier.align(Alignment.CenterEnd)) {
      Tool(R.drawable.ic_tl_undo, "撤销", canUndo) { restore(false) }
      Tool(R.drawable.ic_tl_redo, "重做", canRedo) { restore(true) }
    }
  }
}

@Composable
internal fun TimelineZoom(
  span: Float, baseSpan: Float, minSpan: Float, maxSpan: Float,
  onZoom: (Float) -> Unit, fit: () -> Unit,
) {
  Tool(R.drawable.ic_tl_minus, "缩小时间轴", span < maxSpan) { onZoom(span * 2) }
  Box(Modifier.size(42.dp, 40.dp).clickable(onClickLabel = "适配选区", onClick = fit),
    contentAlignment = Alignment.Center) {
    val zoom = baseSpan / span
    Text(String.format(Locale.ROOT, if (zoom % 1f < .01f || zoom > 100) "%.0f×" else "%.1f×", zoom),
      color = white, fontSize = 12.sp, maxLines = 1)
  }
  Tool(R.drawable.ic_plus, "放大时间轴", span > minSpan) { onZoom(span / 2) }
}

@Composable
internal fun BoxScope.PreviewMute(muted: Boolean, label: String, onToggle: () -> Unit) {
  Box(
    Modifier.align(Alignment.BottomEnd).zIndex(3f).padding(5.dp).size(46.dp)
      .clip(CircleShape).clickable(role = Role.Button, onClick = onToggle),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painterResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on),
      label, Modifier.size(34.dp).background(Color(0xaa18191d), CircleShape).padding(7.dp),
      tint = Color.White,
    )
  }
}
