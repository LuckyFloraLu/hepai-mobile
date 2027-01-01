package com.hepai.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.media.formatPlaybackTime
import com.hepai.mobile.ui.theme.HepaiColors

/** Play / clock / mute controls drawn on top of the video instead of below it. */
@Composable
internal fun PlaybackOverlayRow(
  isPlaying: Boolean,
  enabled: Boolean,
  elapsedMs: Long,
  durationMs: Long?,
  muted: Boolean,
  playDescription: String,
  muteDescription: String,
  onTogglePlay: () -> Unit,
  onToggleMute: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(48.dp)
          .clip(CircleShape)
          .background(HepaiColors.VideoScrim)
          .clickable(enabled = enabled, role = Role.Button, onClick = onTogglePlay)
          .semantics { contentDescription = playDescription },
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        painter = painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
        contentDescription = null,
        tint = if (enabled) HepaiColors.VideoInk else HepaiColors.Faint,
        modifier = Modifier.size(18.dp),
      )
    }
    Spacer(Modifier.width(10.dp))
    PlayerClockText(elapsedMs = elapsedMs, durationMs = durationMs)
    Spacer(Modifier.weight(1f))
    Box(
      modifier =
        Modifier.size(48.dp)
          .clip(CircleShape)
          .background(HepaiColors.VideoScrim)
          .clickable(role = Role.Button, onClick = onToggleMute)
          .semantics { contentDescription = muteDescription },
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        painter = painterResource(if (muted) R.drawable.ic_volume_off else R.drawable.ic_volume_on),
        contentDescription = null,
        tint = HepaiColors.VideoInk,
        modifier = Modifier.size(19.dp),
      )
    }
  }
}

/** Tabular sans clock: 0:06.2 / 0:20.0. */
@Composable
internal fun PlayerClockText(
  elapsedMs: Long,
  durationMs: Long?,
  modifier: Modifier = Modifier,
) {
  val text =
    buildAnnotatedString {
      append(formatPlaybackTime(elapsedMs))
      if (durationMs != null) {
        withStyle(SpanStyle(color = HepaiColors.Muted)) {
          append(" / ")
          append(formatPlaybackTime(durationMs))
        }
      }
    }
  Text(
    text = text,
    modifier = modifier,
    style =
      LocalTextStyle.current.copy(
        color = HepaiColors.VideoInk,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        fontFeatureSettings = "tnum",
      ),
    maxLines = 1,
    softWrap = false,
    overflow = TextOverflow.Clip,
  )
}
