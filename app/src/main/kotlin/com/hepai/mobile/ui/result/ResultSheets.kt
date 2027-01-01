package com.hepai.mobile.ui.result

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.ExportQuality
import com.hepai.mobile.ExportRange
import com.hepai.mobile.R
import com.hepai.mobile.ResultAudioSettings
import com.hepai.mobile.ResultAudioSource
import com.hepai.mobile.audioSourceDurationMs
import com.hepai.mobile.normalizeResultAudio
import com.hepai.mobile.engine.ModelAlignmentResult
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.formatDuration
import com.hepai.mobile.media.formatPlaybackTime
import com.hepai.mobile.ui.align.ModelAlignmentResultContent
import com.hepai.mobile.ui.components.HepaiCompactTextButton
import com.hepai.mobile.ui.components.HepaiOptionPill
import com.hepai.mobile.ui.components.HepaiPillAction
import com.hepai.mobile.ui.components.HepaiSheetActions
import com.hepai.mobile.ui.components.HepaiSheetHandle
import com.hepai.mobile.ui.components.HepaiSheetHeader
import com.hepai.mobile.ui.components.HepaiTextButton
import com.hepai.mobile.ui.lumo.components.Slider as LumoSlider
import com.hepai.mobile.ui.theme.HepaiColors
import kotlin.math.roundToLong

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ResultMusicSheet(
  settings: ResultAudioSettings,
  isPlaying: Boolean,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
  referencePlayheadMs: Long,
  practicePlayheadMs: Long,
  resultClipEndMs: Long,
  playheadMs: Long,
  onSettingsChange: (ResultAudioSettings) -> Unit,
  onTogglePlay: () -> Unit,
  onApply: () -> Unit,
  onDismiss: () -> Unit,
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  val volumeLabel = stringResource(R.string.result_music_volume)
  val audioStartLabel = stringResource(R.string.result_audio_clip_start)
  val audioOffsetLabel = stringResource(R.string.result_audio_clip_offset)
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = HepaiColors.Panel,
    contentColor = MaterialTheme.colorScheme.onBackground,
    tonalElevation = 0.dp,
    scrimColor = HepaiColors.Scrim,
    dragHandle = { HepaiSheetHandle() },
  ) {
    Column(Modifier.fillMaxWidth()) {
      HepaiSheetHeader(
        title = stringResource(R.string.result_music_title),
        onClose = onDismiss,
      )
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val update: (ResultAudioSettings) -> Unit = { next ->
          onSettingsChange(normalizeResultAudio(next, referenceDurationMs, practiceDurationMs))
        }
        val sourceDurationMs =
          audioSourceDurationMs(settings.source, referenceDurationMs, practiceDurationMs)
        val sourcePlayheadMs =
          if (settings.source == ResultAudioSource.Reference) {
            referencePlayheadMs
          } else {
            practicePlayheadMs
          }
        val offsetMaxMs = maxOf(resultClipEndMs, settings.offsetMs, 1L)
        val offsetMinMs = minOf(-sourceDurationMs, settings.offsetMs)
        val offsetSpanMs = offsetMaxMs - offsetMinMs
        ResultAudioSource.entries.forEach { source ->
          ResultAudioChoice(
            source = source,
            selected = settings.source == source,
            onClick = { update(settings.copy(source = source)) },
          )
        }
        if (settings.source != ResultAudioSource.Mute) {
          Spacer(Modifier.height(8.dp))
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = stringResource(R.string.result_music_volume),
              color = MaterialTheme.colorScheme.onBackground,
              fontSize = 14.sp,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = stringResource(
                R.string.result_music_volume_value,
                (settings.volume * 100).toInt(),
              ),
              color = HepaiColors.Muted,
              fontSize = 13.sp,
            )
          }
          LumoSlider(
            value = settings.volume,
            onValueChange = { update(settings.copy(volume = it)) },
            valueRange = 0f..1f,
            modifier =
              Modifier.fillMaxWidth().height(48.dp).semantics {
                contentDescription = volumeLabel
              },
          )
        }
        if (settings.source != ResultAudioSource.Mute) {
          Spacer(Modifier.height(8.dp))
          HorizontalDivider(color = HepaiColors.Line)
          Spacer(Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.result_audio_alignment_section),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
          )
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = stringResource(R.string.result_audio_clip_start),
              color = MaterialTheme.colorScheme.onBackground,
              fontSize = 14.sp,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = formatPlaybackTime(settings.sourceStartMs),
              color = HepaiColors.Muted,
              fontSize = 13.sp,
            )
            Spacer(Modifier.width(4.dp))
            HepaiCompactTextButton(
              text = stringResource(R.string.result_audio_take_current),
              onClick = {
                update(
                  settings.copy(
                    sourceStartMs =
                      sourcePlayheadMs.coerceIn(0L, (sourceDurationMs - 1L).coerceAtLeast(0L))
                  )
                )
              },
            )
          }
          LumoSlider(
            value =
              if (sourceDurationMs > 0L) {
                settings.sourceStartMs.toFloat() / sourceDurationMs
              } else {
                0f
              },
            onValueChange = { fraction ->
              update(
                settings.copy(
                  sourceStartMs = (fraction * sourceDurationMs).roundToLong()
                )
              )
            },
            enabled = sourceDurationMs > 0L,
            modifier =
              Modifier.fillMaxWidth().height(48.dp).semantics {
                contentDescription = audioStartLabel
              },
          )
          Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
              text = stringResource(R.string.result_audio_clip_offset),
              color = MaterialTheme.colorScheme.onBackground,
              fontSize = 14.sp,
              modifier = Modifier.weight(1f),
            )
            Text(
              text = com.hepai.mobile.ui.components.stamp(settings.offsetMs),
              color = HepaiColors.Muted,
              fontSize = 13.sp,
            )
            Spacer(Modifier.width(4.dp))
            HepaiCompactTextButton(
              text = stringResource(R.string.result_audio_take_current),
              onClick = { update(settings.copy(offsetMs = playheadMs)) },
            )
          }
          LumoSlider(
            value = (settings.offsetMs - offsetMinMs).toFloat() / offsetSpanMs,
            onValueChange = { fraction ->
              update(settings.copy(offsetMs = offsetMinMs + (fraction * offsetSpanMs).roundToLong()))
            },
            enabled = sourceDurationMs > 0L,
            modifier =
              Modifier.fillMaxWidth().height(48.dp).semantics {
                contentDescription = audioOffsetLabel
              },
          )
          Text(
            text = stringResource(R.string.result_audio_alignment_note),
            color = HepaiColors.Muted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
          )
        }
        Spacer(Modifier.height(12.dp))
      }
      HepaiSheetActions {
        HepaiTextButton(
          text = stringResource(
            if (isPlaying) R.string.result_music_pause else R.string.result_music_listen
          ),
          onClick = onTogglePlay,
          leadingIcon = {
            Icon(
              painter = painterResource(
                if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
              ),
              contentDescription = null,
              modifier = Modifier.size(15.dp),
            )
          },
          contentPadding = androidx.compose.foundation.layout.PaddingValues(
            horizontal = 8.dp,
            vertical = 12.dp,
          ),
        )
        Spacer(Modifier.weight(1f))
        HepaiPillAction(
          text = stringResource(R.string.result_music_apply),
          onClick = onApply,
        )
      }
    }
  }
}

@Composable
private fun ResultAudioChoice(
  source: ResultAudioSource,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    onClick = onClick,
    modifier = Modifier.fillMaxWidth().semantics { this.selected = selected },
    shape = RoundedCornerShape(15.dp),
    color = if (selected) HepaiColors.Accent.copy(alpha = .06f) else Color(0x08FFFFFF),
    border = if (selected) BorderStroke(1.dp, HepaiColors.Accent.copy(alpha = .47f)) else null,
  ) {
    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Text(
        text = stringResource(
          when (source) {
            ResultAudioSource.Reference -> R.string.result_music_reference
            ResultAudioSource.Practice -> R.string.result_music_practice
            ResultAudioSource.Mute -> R.string.result_music_mute
          }
        ),
        color = if (selected) HepaiColors.Accent else MaterialTheme.colorScheme.onBackground,
        fontSize = 14.sp,
        fontWeight = FontWeight.Medium,
        modifier = Modifier.weight(1f),
      )
      if (selected) {
        Icon(
          painter = painterResource(R.drawable.ic_check),
          contentDescription = null,
          tint = HepaiColors.Accent,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ResultDetailsSheet(
  result: ModelAlignmentResult,
  onDismiss: () -> Unit,
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = HepaiColors.Panel,
    contentColor = MaterialTheme.colorScheme.onBackground,
    tonalElevation = 0.dp,
    scrimColor = HepaiColors.Scrim,
    dragHandle = { HepaiSheetHandle() },
  ) {
    Column(Modifier.fillMaxWidth()) {
      HepaiSheetHeader(
        title = stringResource(R.string.align_result_title),
        onClose = onDismiss,
      )
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
      ) {
        ModelAlignmentResultContent(result = result)
        Spacer(Modifier.height(8.dp))
      }
      HepaiSheetActions {
        Spacer(Modifier.weight(1f))
        HepaiTextButton(
          text = stringResource(R.string.result_back_preview),
          onClick = onDismiss,
        )
        Spacer(Modifier.weight(1f))
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ExportSpecSheet(
  practice: VideoAsset,
  commonDurationMs: Long,
  quality: ExportQuality,
  audioSource: ResultAudioSource,
  exportRange: ExportRange,
  onQualityChange: (ExportQuality) -> Unit,
  onExportRangeChange: (startMs: Long, endMs: Long) -> Unit,
  onDismiss: () -> Unit,
  onStart: () -> Unit,
) {
  val sheetState =
    rememberBottomSheetState(
      initialValue = SheetValue.Hidden,
      enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
    )
  ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = sheetState,
    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    containerColor = HepaiColors.Panel,
    contentColor = MaterialTheme.colorScheme.onBackground,
    tonalElevation = 0.dp,
    scrimColor = HepaiColors.Scrim,
    dragHandle = { HepaiSheetHandle() },
  ) {
    Column(Modifier.fillMaxWidth()) {
      HepaiSheetHeader(
        title = stringResource(R.string.export_sheet_title),
        onClose = onDismiss,
      )
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .weight(1f, fill = false)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(
            modifier =
              Modifier.size(width = 58.dp, height = 68.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(HepaiColors.Slot),
            contentAlignment = Alignment.Center,
          ) {
            val thumbnail = practice.thumbnail
            if (thumbnail != null) {
              Image(
                bitmap = thumbnail.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(width = 58.dp, height = 68.dp),
              )
            } else {
              Icon(
                painter = painterResource(R.drawable.ic_play),
                contentDescription = null,
                tint = HepaiColors.Muted,
              )
            }
          }
          Spacer(Modifier.width(12.dp))
          Column(Modifier.weight(1f)) {
            Text(
              text = practice.displayName,
              color = MaterialTheme.colorScheme.onBackground,
              fontSize = 16.sp,
              fontWeight = FontWeight.SemiBold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Text(
              text = stringResource(
                R.string.export_media_subtitle,
                "${formatDuration(practice.durationMs)} · ${aspectRatioLabel(practice.width, practice.height)}",
              ),
              color = HepaiColors.Muted,
              fontSize = 13.sp,
              lineHeight = 19.sp,
            )
          }
        }
        Spacer(Modifier.height(18.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = stringResource(R.string.export_range_title),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
          )
          HepaiCompactTextButton(
            text = stringResource(R.string.export_range_full),
            onClick = { onExportRangeChange(0L, commonDurationMs) },
            enabled = exportRange.startMs > 0L || exportRange.endMs < commonDurationMs,
          )
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
          Column(Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.export_range_start),
              color = HepaiColors.Muted,
              fontSize = 12.sp,
            )
            Text(
              text = formatPlaybackTime(exportRange.startMs),
              color = MaterialTheme.colorScheme.onBackground,
              fontSize = 15.sp,
              fontWeight = FontWeight.Medium,
            )
          }
          Column(Modifier.weight(1f)) {
            Text(
              text = stringResource(R.string.export_range_end),
              color = HepaiColors.Muted,
              fontSize = 12.sp,
            )
            Text(
              text =
                if (exportRange.endMs >= commonDurationMs) {
                  stringResource(R.string.export_range_end_at_tail)
                } else {
                  formatPlaybackTime(exportRange.endMs)
                },
              color = MaterialTheme.colorScheme.onBackground,
              fontSize = 15.sp,
              fontWeight = FontWeight.Medium,
            )
          }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = stringResource(R.string.export_range_timeline_hint),
            color = HepaiColors.Muted,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f),
          )
          Text(
            text = stringResource(
              R.string.export_range_duration,
              formatPlaybackTime(exportRange.durationMs),
            ),
            color = HepaiColors.Muted,
            fontSize = 12.sp,
          )
        }
        Spacer(Modifier.height(16.dp))
        Text(
          text = stringResource(R.string.export_quality),
          color = MaterialTheme.colorScheme.onBackground,
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
        )
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
          ExportQuality.entries.forEach { option ->
            HepaiOptionPill(
              label = option.label,
              selected = quality == option,
              onClick = { onQualityChange(option) },
              modifier = Modifier.weight(1f),
            )
          }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = stringResource(R.string.export_music_label),
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f),
          )
          Text(
            text = stringResource(
              when (audioSource) {
                ResultAudioSource.Reference -> R.string.result_music_reference
                ResultAudioSource.Practice -> R.string.result_music_practice
                ResultAudioSource.Mute -> R.string.result_music_mute
              }
            ),
            color = HepaiColors.Muted,
            fontSize = 13.sp,
          )
        }
        Spacer(Modifier.height(14.dp))
        Text(
          text = stringResource(R.string.export_note),
          color = HepaiColors.Muted,
          fontSize = 13.sp,
          lineHeight = 19.sp,
        )
        Spacer(Modifier.height(12.dp))
      }
      HepaiSheetActions {
        HepaiTextButton(
          text = stringResource(R.string.export_back_preview),
          onClick = onDismiss,
        )
        Spacer(Modifier.weight(1f))
        HepaiPillAction(
          text = stringResource(R.string.export_start),
          onClick = onStart,
          leadingIcon = {
            Icon(
              painter = painterResource(R.drawable.ic_save),
              contentDescription = null,
              tint = HepaiColors.AccentInk,
              modifier = Modifier.size(16.dp),
            )
          },
        )
      }
    }
  }
}

/** 导出规格里显示素材本身的画幅比例；原型里的默认素材是 9:16。 */
internal fun aspectRatioLabel(width: Int, height: Int): String {
  if (width <= 0 || height <= 0) return "9:16"
  val divisor = gcd(width, height).coerceAtLeast(1)
  return "${width / divisor}:${height / divisor}"
}

private tailrec fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
