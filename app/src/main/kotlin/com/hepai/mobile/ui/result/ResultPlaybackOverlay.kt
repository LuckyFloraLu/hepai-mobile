package com.hepai.mobile.ui.result

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.ExportRange
import com.hepai.mobile.PracticeTimeline
import com.hepai.mobile.R
import com.hepai.mobile.ResultAudioSettings
import com.hepai.mobile.ResultAudioSource
import com.hepai.mobile.media.AudioWaveform
import com.hepai.mobile.ui.components.*
import com.hepai.mobile.ui.theme.HepaiColors
import java.util.Locale
import kotlin.math.*

@Composable
internal fun ResultPlaybackOverlay(
  isPlaying: Boolean,
  enabled: Boolean,
  elapsed: LongState,
  durationMs: Long,
  original: Boolean,
  plan: PracticeTimeline,
  referenceFrames: List<Bitmap>,
  practiceFrames: List<Bitmap>,
  referenceDurationMs: Long,
  practiceDurationMs: Long,
  bounds: PreviewBounds,
  referenceStartMs: Long,
  resultClipStartMs: Long,
  audioSettings: ResultAudioSettings,
  audioSourceDurationMs: Long,
  audioWaveform: AudioWaveform?,
  exportRange: ExportRange,
  onTogglePlay: () -> Unit,
  looping: Boolean,
  onLoop: () -> Unit,
  onInspect: (Long?) -> Unit,
  onScrub: (Long) -> Unit,
  onScrubFinished: () -> Unit,
  onPause: () -> Unit,
  onMove: (Boolean) -> Unit,
  onReferenceStartChange: (Long) -> Unit,
  onResultClipStartChange: (Long) -> Unit,
  onAudioOffsetChange: (Long) -> Unit,
  onExportRangeChange: (Long, Long) -> Unit,
  modifier: Modifier = Modifier,
) {
  var mode by rememberSaveable { mutableStateOf(ResultMode.Browse) }
  var lane by rememberSaveable { mutableStateOf(ResultLane.Video) }
  var cursor by rememberSaveable { mutableFloatStateOf(.5f) }
  var overview by rememberSaveable { mutableStateOf(true) }
  val latestBounds by rememberUpdatedState(bounds)
  val hasAudio = audioSettings.source != ResultAudioSource.Mute
  val activeLane = if (!hasAudio && lane == ResultLane.Audio) ResultLane.Video else lane
  val moving = mode == ResultMode.Move
  val selecting = mode == ResultMode.Select
  val visibleDurationMs = if (original) practiceDurationMs else plan.durationMs
  val baseSpan = max(1000f, visibleDurationMs * 1.2f)
  var span by rememberSaveable { mutableFloatStateOf(max(baseSpan, bounds.length * 1.2f)) }
  val maxSpan = max(baseSpan * 2, bounds.length * 1.2f)
  fun cursorPosition() = if (overview) {
    .5f + (elapsed.longValue - latestBounds.middle) / span
  } else cursor
  fun anchorCursor() {
    cursor = cursorPosition().coerceIn(.025f, .975f)
    overview = false
  }
  fun zoom(value: Float) {
    anchorCursor()
    span = value.coerceIn(1000f, maxSpan)
  }
  val history = remember(plan, audioSettings.source, audioSettings.sourceStartMs) { mutableStateListOf<ResultEdit>() }
  val future = remember(history, plan, audioSettings.source, audioSettings.sourceStartMs) { mutableStateListOf<ResultEdit>() }
  val current = ResultEdit(referenceStartMs, resultClipStartMs, audioSettings.offsetMs, exportRange)
  val audio = activeLane == ResultLane.Audio
  val guide = activeLane == ResultLane.Reference
  val selectedOffset = when {
    guide -> current.reference
    audio -> current.audio
    else -> current.video
  }
  fun checkpoint(edit: ResultEdit) {
    if (history.size >= 60) history.removeAt(0)
    history.add(edit)
    future.clear()
  }
  fun restore(redo: Boolean) {
    val source = if (redo) future else history
    if (source.isEmpty()) return
    onPause()
    val edit = source.removeAt(source.lastIndex)
    (if (redo) history else future).add(current)
    onReferenceStartChange(edit.reference)
    onResultClipStartChange(edit.video)
    onAudioOffsetChange(edit.audio)
    onExportRangeChange(edit.range.startMs, edit.range.endMs)
  }
  fun go(time: Long) {
    onPause()
    onScrub(bounds.clamp(time))
    onScrubFinished()
  }
  fun fit(all: Boolean) {
    zoom((if (all) bounds.length else exportRange.durationMs) * 1.2f)
    cursor = .5f
    overview = all && !moving
    go(if (all) bounds.middle else exportRange.startMs + exportRange.durationMs / 2)
  }
  fun changeRange(range: ExportRange) {
    if (range == exportRange) return
    onPause()
    checkpoint(current)
    onExportRangeChange(range.startMs, range.endMs)
  }
  fun offset(value: Long) {
    if (value == selectedOffset) return
    onPause()
    checkpoint(current)
    when {
      guide -> onReferenceStartChange(value)
      audio -> onAudioOffsetChange(value)
      else -> onResultClipStartChange(value)
    }
  }
  LaunchedEffect(bounds) {
    if (overview && bounds.length > span) span = bounds.length * 1.2f
  }
  val latestSpan by rememberUpdatedState(span)
  val latestDuration by rememberUpdatedState(durationMs)
  val latestEdit by rememberUpdatedState(current)
  val latestScrub by rememberUpdatedState(onScrub)
  val latestFinish by rememberUpdatedState(onScrubFinished)
  val latestInspect by rememberUpdatedState(onInspect)
  val latestMove by rememberUpdatedState(onMove)
  val latestPause by rememberUpdatedState(onPause)
  val latestGuide by rememberUpdatedState(onReferenceStartChange)
  val latestClip by rememberUpdatedState(onResultClipStartChange)
  val latestAudio by rememberUpdatedState(onAudioOffsetChange)
  val latestRange by rememberUpdatedState(onExportRangeChange)
  val latestMax by rememberUpdatedState(maxSpan)
  val paint = remember { Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG) }
  val src = remember { Rect() }
  val dst = remember { RectF() }
  val waveform = remember { TimelineWave() }
  val accent = HepaiColors.Accent.toArgb()
  val ink = android.graphics.Color.WHITE
  val quiet = Color(0xffb9bbc6)
  val muted = quiet.toArgb()
  val description = stringResource(R.string.result_timeline_description)
  val clipName = if (original) "原片" else "成片"
  val audioName = when (audioSettings.source) {
    ResultAudioSource.Reference -> "示范音"
    ResultAudioSource.Practice -> "原片音"
    ResultAudioSource.Mute -> "静音"
  }
  val selectedName = if (guide) "示范" else if (audio) "音频" else clipName
  val compact = LocalWindowInfo.current.containerSize.height < with(LocalDensity.current) { 740.dp.toPx() }
  val photo = if (compact) 31.dp else 39.dp
  val sound = if (compact) 26.dp else 34.dp
  val ruler = 30.dp
  val gap = 4.dp
  val bottom = ruler + (photo + gap) * 2 + sound
  val audioColor = if (audioSettings.source == ResultAudioSource.Reference) Color(0xff8fdcff) else Color(0xffffce82)

  Column(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
    TimelineTransport(
      { elapsed.longValue }, { bounds.end }, isPlaying, enabled,
      stringResource(if (isPlaying) R.string.result_pause else R.string.result_play),
      onTogglePlay, history.isNotEmpty(), future.isNotEmpty(), ::restore,
    )
    Column(Modifier.background(Color(0xff15161a))) {
      Spacer(Modifier.fillMaxWidth().height(1.dp).background(HepaiColors.Line))
      Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 5.dp, top = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f, fill = false).widthIn(max = 205.dp).background(Color(0xff25262b),
          RoundedCornerShape(10.dp)).padding(3.dp)) {
          for (item in ResultMode.entries) {
            val selected = item == mode
            Box(Modifier.weight(1f).height(32.dp).clip(RoundedCornerShape(8.dp))
              .background(if (selected) Color(0xff404147) else Color.Transparent)
              .semantics { this.selected = selected }
              .clickable(role = Role.Tab) {
                if (mode != item) {
                  onPause()
                  if (item == ResultMode.Move) anchorCursor()
                  mode = item
                  if (item == ResultMode.Select) fit(false)
                }
              }, Alignment.Center) {
              Text(item.title, fontSize = 13.sp, maxLines = 1,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                color = if (selected) Color.White else quiet)
            }
          }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
          TimelineZoom(span, baseSpan, 1000f, maxSpan, ::zoom) { fit(false) }
        }
      }
      Row(Modifier.fillMaxWidth().padding(bottom = 5.dp)) {
        Column(Modifier.width(46.dp), horizontalAlignment = Alignment.CenterHorizontally) {
          Box(Modifier.fillMaxWidth().height(ruler).clickable { fit(true) }, Alignment.Center) {
            Icon(painterResource(R.drawable.ic_tl_expand), "显示全部", Modifier.size(16.dp), quiet)
          }
          for (item in listOf(ResultLane.Reference, ResultLane.Video, ResultLane.Audio)) {
            val ref = item == ResultLane.Reference
            val wave = item == ResultLane.Audio
            val active = moving && activeLane == item
            if (!ref) Spacer(Modifier.height(gap))
            val name = if (ref) "示范" else if (wave) audioName else clipName
            val tint = if (active) HepaiColors.Accent else if (wave) audioColor
              else if (ref) Color(0xff8fdcff) else Color(0xffffce82)
            val icon = when {
              active -> R.drawable.ic_tl_move
              moving -> R.drawable.ic_tl_pin
              wave -> R.drawable.ic_waveform
              else -> R.drawable.ic_tl_film
            }
            Column(Modifier.fillMaxWidth().height(if (wave) sound else photo)
              .clickable(enabled = !wave || hasAudio, onClickLabel = "移动$name") {
                onPause()
                anchorCursor()
                mode = ResultMode.Move
                lane = item
              }, verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
              if (!compact || !wave) Icon(painterResource(icon), null, Modifier.size(14.dp), tint)
              Text(name, fontSize = 10.sp, lineHeight = 13.sp, color = if (active) tint else Color.White, maxLines = 1)
            }
          }
        }
        Canvas(Modifier.weight(1f).height(bottom + 2.dp).clipToBounds().systemGestureExclusion()
          .semantics {
            contentDescription = description
            customActions = buildList {
              add(CustomAccessibilityAction("后退一秒") { go(elapsed.longValue - 1000); true })
              add(CustomAccessibilityAction("前进一秒") { go(elapsed.longValue + 1000); true })
              if (selecting) {
                add(CustomAccessibilityAction("设导出起点") {
                  changeRange(exportRange.withBoundary(true, elapsed.longValue, durationMs)); true
                })
                add(CustomAccessibilityAction("设导出终点") {
                  changeRange(exportRange.withBoundary(false, elapsed.longValue, durationMs)); true
                })
              }
            }
          }
          .pointerInput(enabled, mode, hasAudio, compact, history) {
            if (!enabled) return@pointerInput
            awaitEachGesture {
              val down = awaitFirstDown()
              val width = size.width.toFloat()
              if (width <= 0) return@awaitEachGesture
              val time = elapsed.longValue
              val anchor = cursorPosition()
              val scale = latestSpan / width
              val at = time + ((down.position.x - width * anchor) * scale).roundToLong()
              val duration = latestDuration
              val base = latestEdit
              val track = when {
                down.position.y < ruler.toPx() -> ResultLane.Ruler
                down.position.y < (ruler + photo + gap).toPx() -> ResultLane.Reference
                down.position.y < (ruler + (photo + gap) * 2).toPx() -> ResultLane.Video
                else -> ResultLane.Audio
              }
              val drag = resultDragAt(mode, track, hasAudio, at, base.range, (16.dp.toPx() * scale).roundToLong())
              val move = drag == ResultDrag.Audio || drag == ResultDrag.Video || drag == ResultDrag.Reference
              val seek = drag == ResultDrag.Seek
              val marker = seek && abs(down.position.x - width * anchor) <= 16.dp.toPx()
              fun seekTo(target: Long, moveMarker: Boolean) {
                val t = latestBounds.clamp(target)
                if (!moveMarker && overview) {
                  cursor = anchor
                  overview = false
                }
                if (moveMarker && !overview) cursor = (anchor + (t - time) / latestSpan).coerceIn(.025f, .975f)
                latestScrub(t)
              }
              var pinched = false
              var started = false
              try {
                while (true) {
                  val event = awaitPointerEvent()
                  if (event.changes.any { it.isConsumed }) break
                  if (event.changes.count { it.pressed } > 1) {
                    if (!pinched) { latestPause(); anchorCursor() }
                    pinched = true
                    span = (span / event.calculateZoom()).coerceIn(1000f, latestMax)
                    event.changes.forEach { it.consume() }
                    continue
                  }
                  if (pinched) {
                    if (event.changes.none { it.pressed }) break
                    continue
                  }
                  val finger = event.changes.first()
                  val dx = finger.position.x - down.position.x
                  if (!started) {
                    if (abs(dx) < viewConfiguration.touchSlop) {
                      if (finger.pressed) continue
                      if (move) {
                        latestPause()
                        lane = track
                      } else if (seek) {
                        seekTo(at, true)
                        latestFinish()
                      }
                      break
                    }
                    started = true
                    if (!seek) {
                      latestPause()
                      checkpoint(base)
                      if (move) {
                        lane = track
                        latestMove(true)
                      }
                    }
                  }
                  finger.consume()
                  val delta = (dx * scale).roundToLong()
                  when (drag) {
                    ResultDrag.Seek -> seekTo(time + if (marker) delta else -delta, marker)
                    ResultDrag.Reference -> latestGuide(base.reference + delta)
                    ResultDrag.Video -> latestClip(base.video + delta)
                    ResultDrag.Audio -> latestAudio(base.audio + delta)
                    else -> {
                      val start = drag == ResultDrag.Start
                      val edge = if (start) base.range.startMs else base.range.endMs
                      val range = base.range.withBoundary(start, edge + delta, duration)
                      latestRange(range.startMs, range.endMs)
                      latestInspect(if (start) range.startMs else range.endMs)
                    }
                  }
                  if (!finger.pressed) break
                }
              } finally {
                if (started) {
                  if (seek) latestFinish() else if (move) latestMove(false) else latestInspect(null)
                }
              }
            }
          }) {
          val c = drawContext.canvas.nativeCanvas
          val d = density
          val width = size.width
          val marker = cursorPosition()
          val elapsedMs = if (overview) bounds.middle else elapsed.longValue + ((.5f - marker) * span).roundToLong()
          val referenceTop = ruler.toPx()
          val practiceTop = referenceTop + (photo + gap).toPx()
          val audioTop = practiceTop + (photo + gap).toPx()
          val endY = bottom.toPx()
          fun xAt(t: Long) = (t - elapsedMs) / span * width + width / 2
          val step = steps.firstOrNull { it * width / span >= 50*d } ?: (span / 5).toLong()
          var tick = floor(max(elapsedMs - span / 2, bounds.start.toFloat()) / step).toLong() * step
          paint.textSize = 10.sp.toPx()
          paint.textAlign = Paint.Align.CENTER
          paint.color = muted
          while (tick <= bounds.end && tick <= elapsedMs + span / 2 + step) {
            val label = if (step >= 1000) "${tick / 1000}s" else "${tick / 1000.0}s"
            c.drawText(label, xAt(tick), referenceTop / 2 + 2*d, paint)
            if (tick + step / 2 < bounds.end) c.drawCircle(xAt(tick + step/2), referenceTop/2, d, paint)
            tick += step
          }
          paint.color = 0xff25262b.toInt()
          val guideLeft = xAt(referenceStartMs)
          val guideRight = xAt(referenceStartMs + referenceDurationMs)
          c.drawRect(guideLeft, referenceTop, guideRight, referenceTop + photo.toPx(), paint)
          c.drawRect(xAt(resultClipStartMs), practiceTop, xAt(resultClipStartMs + visibleDurationMs), practiceTop + photo.toPx(), paint)
          fun drawFrames(
            top: Float,
            height: Float,
            frames: List<Bitmap>,
            sourceDurationMs: Long,
            activeStart: Long,
            activeEnd: Long,
            sourceAt: (Long) -> Long,
          ) {
            if (frames.isEmpty() || sourceDurationMs <= 0L) return
            val tile = 28f * d
            val origin = xAt(activeStart)
            val end = xAt(activeEnd)
            var left = origin + max(0f, kotlin.math.floor(-origin / tile)) * tile
            while (left < min(width, end)) {
              val right = min(end, left + tile)
              val xMid = (left + right) / 2f
              val timeMs = elapsedMs + ((xMid - width / 2f) / width * span).roundToLong()
              if (timeMs in activeStart until activeEnd) {
                val sourceMs = sourceAt(timeMs).coerceIn(0L, sourceDurationMs - 1L)
                val bitmap =
                  frames[
                    ((sourceMs.toDouble() / sourceDurationMs) * frames.size)
                      .toInt()
                      .coerceIn(frames.indices)
                  ]
                val scale = min(bitmap.width / (right - left), bitmap.height / height)
                val halfW = max(1, (scale * (right - left) / 2f).roundToInt())
                val halfH = max(1, (scale * height / 2f).roundToInt())
                src.set(
                    (bitmap.width / 2 - halfW).coerceAtLeast(0),
                    (bitmap.height / 2 - halfH).coerceAtLeast(0),
                    (bitmap.width / 2 + halfW).coerceAtMost(bitmap.width),
                    (bitmap.height / 2 + halfH).coerceAtMost(bitmap.height),
                  )
                paint.color = ink
                dst.set(left, top, right, top + height)
                c.drawBitmap(bitmap, src, dst, paint)
              }
              left += tile
            }
          }

          drawFrames(
            top = referenceTop,
            height = photo.toPx(),
            frames = referenceFrames,
            sourceDurationMs = referenceDurationMs,
            activeStart = referenceStartMs,
            activeEnd = referenceStartMs + referenceDurationMs,
            sourceAt = { timeMs -> guideTime(timeMs, referenceStartMs, referenceDurationMs) ?: 0L },
          )
          drawFrames(
            top = practiceTop,
            height = photo.toPx(),
            frames = practiceFrames,
            sourceDurationMs = practiceDurationMs,
            activeStart = resultClipStartMs,
            activeEnd = resultClipStartMs + visibleDurationMs,
            sourceAt = { timeMs -> if (original) timeMs - resultClipStartMs else plan.sourceMs(timeMs - resultClipStartMs) },
          )

          fun mark(sourceMs: Long) = resultClipStartMs + if (original) sourceMs else plan.outputMs(sourceMs)
          for (part in plan.alignedSections) {
            paint.color = HepaiColors.Cyan.toArgb()
            val from = mark(part.start / 1000)
            val to = mark(part.end / 1000)
            c.drawRect(xAt(from), practiceTop + photo.toPx() - 2*d, xAt(to), practiceTop + photo.toPx(), paint)
          }
          val audioStart = audioSettings.offsetMs
          val audioEnd = audioStart + (audioSourceDurationMs - audioSettings.sourceStartMs).coerceAtLeast(0)
          val audioLeft = xAt(audioStart)
          val audioRight = xAt(audioEnd)
          if (hasAudio) {
            paint.color = audioColor.copy(alpha = .17f).toArgb()
            c.drawRect(audioLeft, audioTop, audioRight, endY, paint)
            if (audioWaveform != null && audioSourceDurationMs > 0) {
              waveform.draw(c, audioWaveform.peaks, audioColor.toArgb(), d, width,
                audioLeft, audioRight, audioTop, endY, audioSettings.sourceStartMs.toFloat() / audioSourceDurationMs)
            } else {
              paint.color = muted
              c.drawText("暂无波形", width / 2, (audioTop + endY)/2 + 3*d, paint)
            }
          } else {
            paint.color = muted
            c.drawText("已关闭音频", width / 2, (audioTop + endY)/2 + 3*d, paint)
          }
          if (moving) {
            paint.color = 0x72000000
            if (!guide) c.drawRect(0f, referenceTop, width, referenceTop + photo.toPx(), paint)
            if (guide || audio) c.drawRect(0f, practiceTop, width, practiceTop + photo.toPx(), paint)
            if (!audio) c.drawRect(0f, audioTop, width, endY, paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f*d
            paint.color = accent
            if (guide) c.drawRect(guideLeft, referenceTop, guideRight, referenceTop + photo.toPx(), paint)
            else if (audio) c.drawRect(audioLeft, audioTop, audioRight, endY, paint)
            else c.drawRect(xAt(resultClipStartMs), practiceTop,
              xAt(resultClipStartMs + visibleDurationMs), practiceTop + photo.toPx(), paint)
            paint.style = Paint.Style.FILL
          }
          if (bounds.start < 0) {
            val zero = xAt(0L)
            paint.color = 0x46000000
            if (zero > 0) c.drawRect(0f, referenceTop, zero, endY, paint)
            paint.color = 0xb0ffffff.toInt()
            var y = referenceTop
            while (y < endY) {
              c.drawRect(zero - .5f*d, y, zero + .5f*d, y + 3*d, paint)
              y += 6*d
            }
          }
          val left = xAt(exportRange.startMs)
          val right = xAt(exportRange.endMs)
          if (selecting || exportRange.durationMs != durationMs) {
            paint.color = 0x88000000.toInt()
            if (left > 0) c.drawRect(0f, referenceTop, left, endY, paint)
            if (right < width) c.drawRect(right, referenceTop, width, endY, paint)
            paint.color = accent
            c.drawRect(left, referenceTop - 2*d, right, referenceTop, paint)
            if (selecting) {
              c.drawRect(left, endY, right, endY + 2*d, paint)
              for (edge in floatArrayOf(left, right)) {
                val mid = (referenceTop + endY)/2
                paint.color = accent
                c.drawRoundRect(edge - 5.5f*d, referenceTop - 2*d, edge + 5.5f*d, endY + 2*d, 4*d, 4*d, paint)
                paint.color = 0xff27320a.toInt()
                c.drawRoundRect(edge - 1.5f*d, mid - 9*d, edge + 1.5f*d, mid + 9*d, d, d, paint)
              }
            }
          }
          val pointer = width * marker
          paint.color = ink
          c.drawRect(pointer - d, referenceTop - 7*d, pointer + d, endY + 2*d, paint)
          c.drawRoundRect(pointer - 7*d, referenceTop - 10*d, pointer + 7*d, referenceTop - 3*d, 3*d, 3*d, paint)
        }
      }
      if (moving || selecting) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(48.dp),
          verticalAlignment = Alignment.CenterVertically) {
          @Composable
          fun RowScope.edge(start: Boolean) {
            val time = if (start) exportRange.startMs else exportRange.endMs
            val valid by remember(start, moving, selectedOffset, exportRange) { derivedStateOf {
              if (moving) true
              else if (start) elapsed.longValue < exportRange.endMs else elapsed.longValue > exportRange.startMs
            } }
            Column(Modifier.weight(1f).fillMaxHeight()
              .clickable(enabled && valid, role = Role.Button) {
                if (moving) offset(selectedOffset + if (start) -50 else 50)
                else changeRange(exportRange.withBoundary(start, elapsed.longValue, durationMs))
              }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
              Text(if (moving) { if (start) "−0.05 s" else "+0.05 s" }
                else if (start) "设起点" else "设终点",
                color = if (valid) Color.White else quiet.copy(alpha = .45f), fontSize = 12.sp)
              if (selecting) Text(stamp(time), color = quiet, fontSize = 10.sp)
            }
          }
          edge(true)
          Row(Modifier.height(40.dp).clip(RoundedCornerShape(10.dp))
            .background(if (looping) HepaiColors.Accent.copy(alpha = .14f) else Color.Transparent)
            .clickable(enabled = enabled, role = Role.Button) {
              if (moving) offset(0L) else onLoop()
            }.padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (selecting) Icon(painterResource(R.drawable.ic_tl_loop), if (looping) "停止循环" else "循环预览导出范围",
              Modifier.size(16.dp), HepaiColors.Accent)
            val text = if (moving) "$selectedName " +
              String.format(Locale.ROOT, "%+.2f s", selectedOffset / 1000.0)
            else String.format(Locale.ROOT, "导出 %.2f s", exportRange.durationMs / 1000.0)
            Text(text, Modifier.padding(horizontal = 4.dp), fontSize = 12.sp, color = HepaiColors.Accent,
              fontWeight = FontWeight.Bold, maxLines = 1)
            if (moving) Icon(painterResource(R.drawable.ic_reset), "偏移归零", Modifier.size(14.dp), HepaiColors.Accent)
          }
          if (selecting) {
            Box(Modifier.size(32.dp, 42.dp).clickable { changeRange(ExportRange(0, durationMs)); fit(true) },
              Alignment.Center) {
              Icon(painterResource(R.drawable.ic_reset), "恢复整片导出", Modifier.size(15.dp), quiet)
            }
          }
          edge(false)
        }
      }
    }
  }
}

private val steps = longArrayOf(100, 250, 500, 1000, 2000, 5000, 10000, 30000, 60000, 120000, 300000)
