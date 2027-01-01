package com.hepai.mobile.ui.align

import android.graphics.Bitmap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.PracticeSection
import com.hepai.mobile.R
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.ui.theme.HepaiColors
import java.util.Locale
import com.hepai.mobile.ui.components.TimelineTransport
import com.hepai.mobile.ui.components.TimelineZoom
import com.hepai.mobile.ui.components.stamp

private enum class SelectionMode(val label: String) { Shared("选区"), Separate("分开选"), Move("移轨") }

private val accent = HepaiColors.Accent
private val quiet = Color(0xffb9bbc6)
private val white = Color(0xfff6f6f8)

internal fun TimelineEditor.offsetLabel(): String {
  val take = lane == MediaRole.Practice
  val value = if (take) practiceStartMs else referenceStartMs
  return (if (take) "原片 " else "示范 ") +
    (if (value == 0L) "0.00 s" else String.format(Locale.ROOT, "%+.2f s", value / 1000.0))
}

@Composable
internal fun SharedTimeline(
  editor: TimelineEditor, playback: EditorPlayback,
  referenceFrames: List<Bitmap>, practiceFrames: List<Bitmap>,
  referenceWave: AudioWaveform?, practiceWave: AudioWaveform?,
  alignedSections: List<PracticeSection>, compact: Boolean,
  canUndoAlignment: Boolean, onUndoAlignment: () -> Unit, onCommit: () -> Unit,
) {
  fun change(action: () -> Unit) {
    playback.pause()
    action()
    playback.show(false)
    onCommit()
  }
  fun fit(all: Boolean) = change { editor.fit(all) }
  val laneHeight = if (compact) 46.dp else 57.dp
  val rulerHeight = if (compact) 26.dp else 34.dp
  TimelineTransport(
    { editor.previewTime + editor.referenceStartMs },
    { (if (editor.linearPreview) editor.selection.endMs else editor.axis.endMs) + editor.referenceStartMs },
    playback.playing, playback.enabled,
    stringResource(if (playback.playing) R.string.align_pause_preview else R.string.align_play_preview),
    { playback.toggle() }, editor.canUndo || canUndoAlignment, editor.canRedo,
  ) { redo ->
    if (!redo && canUndoAlignment) onUndoAlignment()
    else change { editor.restore(redo) }
  }
  Column(Modifier.background(Color(0xff15161a))) {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(HepaiColors.Line))
    Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 6.dp, top = 4.dp),
      verticalAlignment = Alignment.CenterVertically) {
      Row(Modifier.weight(1f).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.widthIn(max = 206.dp).background(HepaiColors.SlotThumb, RoundedCornerShape(10.dp))
          .padding(horizontal = 3.dp)) {
          for (mode in SelectionMode.entries) {
            val active = when (mode) {
              SelectionMode.Shared -> !editor.moving && !editor.separate
              SelectionMode.Separate -> !editor.moving && editor.separate
              SelectionMode.Move -> editor.moving
            }
            Box(Modifier.weight(if (mode == SelectionMode.Separate) 1.25f else 1f)
              .heightIn(min = 42.dp).clip(RoundedCornerShape(8.dp))
              .background(if (active) HepaiColors.Handle else Color.Transparent)
              .selectMode(active) {
                change {
                  if (mode == SelectionMode.Move) editor.moving = true
                  else {
                    val previous = editor.snapshot()
                    editor.setSeparate(mode == SelectionMode.Separate)
                    editor.checkpoint(previous)
                  }
                }
              }, contentAlignment = Alignment.Center) {
              Text(mode.label, fontSize = 13.sp, color = if (active) white else quiet,
                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
            }
          }
        }
      }
      TimelineZoom(editor.span, editor.baseSpan, editor.minSpan, editor.maxSpan, editor::zoomTo) { fit(false) }
    }
    Row(Modifier.fillMaxWidth()) {
      Column(Modifier.width(46.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth().height(rulerHeight).clickable { fit(true) }, Alignment.Center) {
          Icon(painterResource(R.drawable.ic_tl_expand), "显示全部", Modifier.size(16.dp), quiet)
        }
        for (role in listOf(MediaRole.Reference, MediaRole.Practice)) {
          val active = (editor.moving || editor.separate) && editor.lane == role
          val ref = role == MediaRole.Reference
          if (!ref) Spacer(Modifier.height(5.dp))
          Column(Modifier.fillMaxWidth().height(laneHeight).selectMode(active) {
            playback.pause()
            if (!editor.separate) editor.moving = true
            editor.lane = role
            playback.show(false)
          }, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            val icon = when {
              active && editor.moving -> R.drawable.ic_tl_move
              active -> R.drawable.ic_tl_interval
              editor.moving -> R.drawable.ic_tl_pin
              else -> R.drawable.ic_tl_film
            }
            Icon(painterResource(icon), null, Modifier.size(16.dp),
              if (active) accent else if (ref) Color(0xff83dbff) else Color(0xffffd081))
            Text(if (ref) "示范" else "原片", color = if (active) accent else white, fontSize = 11.sp)
          }
        }
      }
      TimelineTracks(editor, playback, referenceFrames, practiceFrames, referenceWave, practiceWave,
        alignedSections, rulerHeight, laneHeight, onCommit)
    }
    if (editor.separate && !editor.moving) {
      val ranges = editor.ranges
      Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Text(String.format(Locale.ROOT, "原片 %.2f s → 示范 %.2f s", ranges.practice.durationMs / 1000.0,
          ranges.reference.durationMs / 1000.0), color = quiet, fontSize = 12.sp)
        editor.linear?.let {
          Text(String.format(Locale.ROOT, "  %.2f×", it.rate), color = accent,
            fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
      }
    }
    EditActions(editor, playback, onCommit)
  }
}

private fun Modifier.selectMode(active: Boolean, action: () -> Unit) =
  semantics { selected = active }.clickable(role = Role.Button, onClick = action)

@Composable
private fun EditActions(editor: TimelineEditor, playback: EditorPlayback, onCommit: () -> Unit) {
  fun edit(action: (TimelineEdit) -> Unit) {
    playback.pause()
    val base = editor.snapshot()
    action(base)
    editor.checkpoint(base)
    playback.show(false)
    onCommit()
  }
  val moving = editor.moving
  val range = editor.activeRange
  val canStart by remember(editor) { derivedStateOf {
    editor.center in editor.limits.startMs..(editor.activeRange.endMs - MIN_RANGE_MS)
  } }
  val canEnd by remember(editor) { derivedStateOf {
    editor.center in (editor.activeRange.startMs + MIN_RANGE_MS)..editor.limits.endMs
  } }
  @Composable
  fun RowScope.edge(start: Boolean) {
    val enabled = moving || if (start) canStart else canEnd
    val tint = if (enabled) white else quiet.copy(alpha = .45f)
    Row(Modifier.weight(1f).fillMaxHeight().clickable(enabled, role = Role.Button) {
      edit { base ->
        if (moving) editor.slide(base, if (start) -50 else 50, false)
        else editor.trim(start, editor.center)
      }
    }, verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = if (start) Arrangement.Start else Arrangement.End) {
      if (start) Icon(painterResource(if (moving) R.drawable.ic_tl_left_step else R.drawable.ic_tl_start_mark),
        if (moving) "左移" else null, Modifier.size(17.dp), tint)
      Column(Modifier.padding(horizontal = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(if (moving) "0.05 s" else if (start) "设起点" else "设终点", color = tint, fontSize = 12.sp, lineHeight = 16.sp)
        if (!moving) Text(stamp(editor.referenceStartMs + if (start) range.startMs else range.endMs), color = quiet, fontSize = 10.sp, lineHeight = 14.sp)
      }
      if (!start) Icon(painterResource(if (moving) R.drawable.ic_tl_right_step else R.drawable.ic_tl_end_mark),
        if (moving) "右移" else null, Modifier.size(17.dp), tint)
    }
  }
  Row(Modifier.fillMaxWidth().height(50.dp).padding(horizontal = 18.dp),
    verticalAlignment = Alignment.CenterVertically) {
    edge(true)
    Row(Modifier.height(40.dp).clip(RoundedCornerShape(12.dp))
      .background(if (editor.looping) accent.copy(alpha = .13f) else Color.Transparent)
      .clickable(enabled = moving || (playback.enabled && editor.canAlign), role = Role.Button) {
        if (moving) edit { editor.slide(it, if (editor.lane == MediaRole.Practice) -editor.practiceStartMs else -editor.referenceStartMs, false) }
        else playback.toggle(loop = true)
      }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
      if (!moving) Icon(painterResource(R.drawable.ic_tl_loop), if (editor.looping) "停止循环" else "循环预览选区",
        Modifier.size(16.dp), accent)
      Text(if (moving) editor.offsetLabel() else if (editor.separate) "线性循环"
        else String.format(Locale.ROOT, "%.2f s", range.durationMs / 1000.0),
        Modifier.padding(horizontal = 5.dp), color = accent, fontSize = 13.sp, fontWeight = FontWeight.Bold)
      if (moving) Icon(painterResource(R.drawable.ic_reset), "偏移归零", Modifier.size(14.dp), accent)
    }
    edge(false)
  }
}
