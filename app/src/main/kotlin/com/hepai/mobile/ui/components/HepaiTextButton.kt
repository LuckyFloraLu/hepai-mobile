package com.hepai.mobile.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.hepai.mobile.ui.lumo.HepaiLumoTheme
import com.hepai.mobile.ui.lumo.LocalContentColor
import com.hepai.mobile.ui.lumo.components.Button as LumoButton
import com.hepai.mobile.ui.lumo.components.ButtonVariant as LumoButtonVariant
import com.hepai.mobile.ui.lumo.components.Text as LumoText
import com.hepai.mobile.ui.theme.HepaiColors

/**
 * 次级动作：不使用主色填充。用于“更换素材”“取消”“返回调整”等，
 * 让每个界面只剩一个主 CTA。
 */
@Composable
fun HepaiTextButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  destructive: Boolean = false,
  contentColor: Color? = null,
  leadingIcon: (@Composable () -> Unit)? = null,
  contentPadding: PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
) {
  val resolvedColor =
    when {
      !enabled -> HepaiColors.Faint
      destructive -> MaterialTheme.colorScheme.error
      contentColor != null -> contentColor
      else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
  CompositionLocalProvider(LocalContentColor provides resolvedColor) {
    LumoButton(
      text = if (leadingIcon == null) text else null,
      variant = LumoButtonVariant.Ghost,
      onClick = onClick,
      enabled = enabled,
      modifier = modifier,
      contentPadding = contentPadding,
      content =
        leadingIcon?.let {
          {
            Row(verticalAlignment = Alignment.CenterVertically) {
              it()
              Spacer(Modifier.width(6.dp))
              LumoText(
                text = text,
                color = resolvedColor,
                style = HepaiLumoTheme.typography.label1,
              )
            }
          }
        },
    )
  }
}

/** 紧凑但仍满足 48dp 的图标按钮，用于音频微调等辅助操作。 */
@Composable
fun HepaiCompactTextButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
) {
  CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurfaceVariant) {
    LumoButton(
      text = text,
      variant = LumoButtonVariant.Ghost,
      onClick = onClick,
      enabled = enabled,
      modifier = modifier,
      contentPadding = PaddingValues(horizontal = 8.dp, vertical = 12.dp),
    )
  }
}
