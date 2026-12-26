package com.hepai.mobile.ui.components

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hepai.mobile.ui.lumo.HepaiLumoTheme
import com.hepai.mobile.ui.lumo.LocalContentColor
import com.hepai.mobile.ui.lumo.components.Button as LumoButton
import com.hepai.mobile.ui.lumo.components.ButtonVariant as LumoButtonVariant
import com.hepai.mobile.ui.lumo.components.Text as LumoText

@Composable
fun HepaiPrimaryButton(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  leadingIcon: (@Composable () -> Unit)? = null,
) {
  if (leadingIcon == null) {
    LumoButton(
      text = text,
      variant = LumoButtonVariant.Primary,
      onClick = onClick,
      enabled = enabled,
      modifier = modifier,
    )
  } else {
    LumoButton(
      variant = LumoButtonVariant.Primary,
      onClick = onClick,
      enabled = enabled,
      modifier = modifier,
      content = {
        val contentColor = LocalContentColor.current
        // Material icons still read Material 3's LocalContentColor; mirror the Lumo content
        // color so an optional leading icon matches the button label.
        CompositionLocalProvider(
          androidx.compose.material3.LocalContentColor provides contentColor
        ) {
          Row(verticalAlignment = Alignment.CenterVertically) {
            leadingIcon()
            Spacer(Modifier.width(8.dp))
            LumoText(
              text = text,
              color = contentColor,
              style = HepaiLumoTheme.typography.button,
            )
          }
        }
      },
    )
  }
}
