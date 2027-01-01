package com.hepai.mobile.ui.components

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.ui.theme.HepaiColors

/** 放弃草稿、重置、取消对齐等需要明确确认的动作共用这个对话框。 */
@Composable
fun HepaiConfirmDialog(
  title: String,
  body: String,
  confirmLabel: String,
  onConfirm: () -> Unit,
  onDismiss: () -> Unit,
  dismissLabel: String = stringResource(R.string.cancel),
  destructive: Boolean = false,
) {
  val colors = MaterialTheme.colorScheme
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = HepaiColors.Panel,
    tonalElevation = 0.dp,
    shape = RoundedCornerShape(20.dp),
    title = {
      Text(
        text = title,
        color = colors.onBackground,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
      )
    },
    text = {
      Text(
        text = body,
        color = HepaiColors.Muted,
        fontSize = 14.sp,
        lineHeight = 21.sp,
      )
    },
    confirmButton = {
      TextButton(
        onClick = onConfirm,
        colors =
          ButtonDefaults.textButtonColors(
            contentColor = if (destructive) colors.error else colors.primary
          ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
      ) {
        Text(text = confirmLabel, fontSize = 14.sp, fontWeight = FontWeight.Medium)
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
      ) {
        Text(
          text = dismissLabel,
          color = colors.onSurfaceVariant,
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
        )
      }
    },
  )
}

/** Three-action save prompt: explicit save, leave without saving, or stay. */
@Composable
fun HepaiProjectSaveDialog(
  exitApp: Boolean,
  onSave: () -> Unit,
  onSkip: () -> Unit,
  onDismiss: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = HepaiColors.Panel,
    tonalElevation = 0.dp,
    shape = RoundedCornerShape(20.dp),
    title = {
      Text(
        text = stringResource(R.string.project_save_title),
        color = colors.onBackground,
        fontSize = 18.sp,
        lineHeight = 24.sp,
        fontWeight = FontWeight.SemiBold,
      )
    },
    text = {
      Text(
        text = stringResource(
          if (exitApp) R.string.project_save_exit_body else R.string.project_save_leave_body
        ),
        color = HepaiColors.Muted,
        fontSize = 14.sp,
        lineHeight = 21.sp,
      )
    },
    confirmButton = {
      Row {
        TextButton(
          onClick = onSkip,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Text(
            text = stringResource(
              if (exitApp) R.string.project_save_skip_exit else R.string.project_save_skip_leave
            ),
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
          )
        }
        TextButton(
          onClick = onSave,
          contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
        ) {
          Text(
            text = stringResource(R.string.project_save_action),
            color = colors.primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
          )
        }
      }
    },
    dismissButton = {
      TextButton(
        onClick = onDismiss,
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
      ) {
        Text(
          text = stringResource(R.string.cancel),
          color = colors.onSurfaceVariant,
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
        )
      }
    },
  )
}
