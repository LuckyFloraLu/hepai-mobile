package com.hepai.mobile.ui.components

import androidx.compose.ui.graphics.Color
import com.hepai.mobile.R
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.ui.theme.HepaiColors

val MediaRole.accentColor: Color
  get() =
    when (this) {
      MediaRole.Reference -> HepaiColors.Cyan
      MediaRole.Practice -> HepaiColors.Practice
    }

val MediaRole.shortLabelRes: Int
  get() =
    when (this) {
      MediaRole.Reference -> R.string.label_reference
      MediaRole.Practice -> R.string.label_practice
    }

val MediaRole.fullLabelRes: Int
  get() =
    when (this) {
      MediaRole.Reference -> R.string.role_reference_full
      MediaRole.Practice -> R.string.role_practice_full
    }

val MediaRole.overlineRes: Int
  get() =
    when (this) {
      MediaRole.Reference -> R.string.slot_reference_overline
      MediaRole.Practice -> R.string.slot_practice_overline
    }

val MediaRole.pickTitleRes: Int
  get() =
    when (this) {
      MediaRole.Reference -> R.string.slot_reference_title
      MediaRole.Practice -> R.string.slot_practice_title
    }

val MediaRole.pickSubtitleRes: Int
  get() =
    when (this) {
      MediaRole.Reference -> R.string.slot_reference_subtitle
      MediaRole.Practice -> R.string.slot_practice_subtitle
    }
