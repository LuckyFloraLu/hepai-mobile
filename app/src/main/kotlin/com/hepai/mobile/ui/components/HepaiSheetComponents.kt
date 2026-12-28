package com.hepai.mobile.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.ui.lumo.components.IconButton as LumoIconButton
import com.hepai.mobile.ui.lumo.components.IconButtonVariant as LumoIconButtonVariant
import com.hepai.mobile.ui.theme.HepaiColors
import androidx.compose.foundation.layout.Arrangement

/** 所有底部抽屉共用的抓手，避免再出现几种宽度和颜色。 */
@Composable
fun HepaiSheetHandle(
  modifier: Modifier = Modifier,
  topPadding: Dp = 10.dp,
  bottomPadding: Dp = 14.dp,
) {
  Box(
    modifier = modifier.fillMaxWidth().padding(top = topPadding, bottom = bottomPadding),
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier =
        Modifier.size(width = 38.dp, height = 4.dp)
          .background(HepaiColors.Handle, CircleShape)
    )
  }
}

/** 弹层统一标题：eyebrow + 20sp 标题 + 可选的 48dp 关闭按钮。 */
@Composable
fun HepaiSheetHeader(
  title: String,
  modifier: Modifier = Modifier,
  eyebrow: String? = null,
  subtitle: String? = null,
  onClose: (() -> Unit)? = null,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, bottom = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f)) {
      if (eyebrow != null) {
        Text(
          text = eyebrow,
          color = HepaiColors.Muted,
          fontSize = 11.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 1.5.sp,
        )
        Spacer(Modifier.height(4.dp))
      }
      Text(
        text = title,
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 20.sp,
        lineHeight = 26.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        modifier = Modifier.semantics { heading() },
      )
      if (subtitle != null) {
        Spacer(Modifier.height(4.dp))
        Text(
          text = subtitle,
          color = HepaiColors.Muted,
          fontSize = 13.sp,
          lineHeight = 19.sp,
        )
      }
    }
    if (onClose != null) {
      LumoIconButton(
        variant = LumoIconButtonVariant.Ghost,
        shape = CircleShape,
        onClick = onClose,
      ) {
        Box(
          modifier =
            Modifier.size(32.dp)
              .background(Color(0x0DFFFFFF), CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            painter = painterResource(R.drawable.ic_close),
            contentDescription = stringResource(R.string.close),
            tint = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.size(18.dp),
          )
        }
      }
    } else {
      Spacer(Modifier.width(12.dp))
    }
  }
}

/** Keeps actions visible below scrollable sheet content. */
@Composable
fun HepaiSheetActions(
  modifier: Modifier = Modifier,
  horizontalPadding: Dp = 20.dp,
  content: @Composable RowScope.() -> Unit,
) {
  Column(modifier.fillMaxWidth().padding(horizontal = horizontalPadding)) {
    HorizontalDivider(color = HepaiColors.Line)
    Row(
      modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 6.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
      content = content,
    )
  }
}

/** Compact capsule within a separate 48dp touch target. */
@Composable
fun HepaiPillAction(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  leadingIcon: (@Composable () -> Unit)? = null,
  trailingIcon: (@Composable () -> Unit)? = null,
) {
  Box(
    modifier = modifier.heightIn(min = 48.dp)
      .clip(CircleShape)
      .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    contentAlignment = Alignment.Center,
  ) {
    Surface(
      shape = CircleShape,
      color = if (enabled) HepaiColors.Accent else HepaiColors.Accent.copy(alpha = .38f),
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
      ) {
        leadingIcon?.invoke()
        Text(
          text = text,
          color = if (enabled) HepaiColors.AccentInk else HepaiColors.AccentInk.copy(alpha = .55f),
          fontSize = 14.sp,
          fontWeight = FontWeight.SemiBold,
          textAlign = TextAlign.Center,
        )
        trailingIcon?.invoke()
      }
    }
  }
}

enum class HepaiNoticeTone { Info, Warning, Error }

/** 信息 / 警告 / 错误统一成图标 + 文案，不只靠颜色。 */
@Composable
fun HepaiNotice(
  text: String,
  tone: HepaiNoticeTone,
  modifier: Modifier = Modifier,
) {
  val iconRes =
    when (tone) {
      HepaiNoticeTone.Info -> R.drawable.ic_info
      HepaiNoticeTone.Warning -> R.drawable.ic_warning
      HepaiNoticeTone.Error -> R.drawable.ic_warning
    }
  val (iconColor, containerColor, borderColor) =
    when (tone) {
      HepaiNoticeTone.Info ->
        Triple(HepaiColors.Cyan, HepaiColors.Slot, HepaiColors.Line)
      HepaiNoticeTone.Warning ->
        Triple(HepaiColors.Practice, HepaiColors.Slot, HepaiColors.Practice.copy(alpha = 0.35f))
      HepaiNoticeTone.Error ->
        Triple(HepaiColors.Error, HepaiColors.Error.copy(alpha = 0.10f), HepaiColors.Error.copy(alpha = 0.42f))
    }
  Surface(
    modifier = modifier.fillMaxWidth(),
    shape = RoundedCornerShape(14.dp),
    color = containerColor,
    border = BorderStroke(1.dp, borderColor),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 11.dp),
      verticalAlignment = Alignment.Top,
    ) {
      Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        tint = iconColor,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(9.dp))
      Text(
        text = text,
        color =
          if (tone == HepaiNoticeTone.Error) HepaiColors.Error
          else MaterialTheme.colorScheme.onBackground,
        fontSize = 12.sp,
        lineHeight = 18.sp,
        modifier = Modifier.weight(1f),
      )
    }
  }
}

/** 设计稿里的透明选项卡：未选深灰底，选中只加荧光绿边和文字色，保留 48dp 命中区。 */
@Composable
fun HepaiOptionPill(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  val colors = MaterialTheme.colorScheme
  Surface(
    onClick = onClick,
    enabled = enabled,
    modifier =
      modifier
        .heightIn(min = 48.dp)
        .semantics { this.selected = selected },
    shape = RoundedCornerShape(15.dp),
    color = if (selected) HepaiColors.Accent.copy(alpha = .05f) else Color(0x08FFFFFF),
    border = if (selected) BorderStroke(1.dp, HepaiColors.Accent.copy(alpha = .47f)) else null,
  ) {
    Box(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 14.dp),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = label,
        color = if (selected) HepaiColors.Accent else colors.onBackground,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}
