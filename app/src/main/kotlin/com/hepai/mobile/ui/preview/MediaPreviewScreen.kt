package com.hepai.mobile.ui.preview

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.hepai.mobile.R
import com.hepai.mobile.media.MediaRole
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.metaSummary
import com.hepai.mobile.ui.components.accentColor
import com.hepai.mobile.ui.components.shortLabelRes
import com.hepai.mobile.ui.theme.HepaiColors

/**
 * 两段已选素材的 Media3 预览：原片铺满，参考视频以右上角画中画同步起播。
 * 主画面有声音，画中画静音；点画面或底部播放键同时控制两个播放器。
 */
@Composable
fun MediaPreviewScreen(
  reference: VideoAsset,
  practice: VideoAsset,
  onBack: () -> Unit,
  onChangeMedia: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val lifecycleOwner = LocalLifecycleOwner.current
  val practicePlayer = remember(practice.uri) { createPlayer(context, audible = true) }
  val referencePlayer = remember(reference.uri) { createPlayer(context, audible = false) }

  var isPlaying by remember { mutableStateOf(false) }
  var practiceReady by remember { mutableStateOf(false) }
  var playbackError by remember { mutableStateOf(false) }
  var hasStarted by remember { mutableStateOf(false) }

  LaunchedEffect(practicePlayer) {
    practicePlayer.setMediaItem(MediaItem.fromUri(practice.uri))
    practicePlayer.repeatMode = Player.REPEAT_MODE_ONE
    practicePlayer.prepare()
  }
  LaunchedEffect(referencePlayer) {
    referencePlayer.setMediaItem(MediaItem.fromUri(reference.uri))
    referencePlayer.repeatMode = Player.REPEAT_MODE_ONE
    referencePlayer.prepare()
  }

  DisposableEffect(lifecycleOwner, practicePlayer, referencePlayer) {
    val practiceListener =
      object : Player.Listener {
        override fun onIsPlayingChanged(playing: Boolean) {
          isPlaying = playing
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
          if (playbackState == Player.STATE_READY) practiceReady = true
        }

        override fun onPlayerError(error: PlaybackException) {
          playbackError = true
        }
      }
    val referenceListener =
      object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
          playbackError = true
        }
      }
    val lifecycleObserver =
      LifecycleEventObserver { _, event ->
        if (event == Lifecycle.Event.ON_STOP) {
          practicePlayer.pause()
          referencePlayer.pause()
        }
      }

    practicePlayer.addListener(practiceListener)
    referencePlayer.addListener(referenceListener)
    lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

    onDispose {
      lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
      practicePlayer.removeListener(practiceListener)
      referencePlayer.removeListener(referenceListener)
      practicePlayer.release()
      referencePlayer.release()
    }
  }

  val togglePlayback = {
    if (!playbackError) {
      val shouldPlay = !(practicePlayer.isPlaying || practicePlayer.playWhenReady)
      if (shouldPlay) {
        if (!hasStarted) {
          practicePlayer.seekTo(0)
          referencePlayer.seekTo(0)
          hasStarted = true
        }
        practicePlayer.playWhenReady = true
        referencePlayer.playWhenReady = true
      } else {
        practicePlayer.playWhenReady = false
        referencePlayer.playWhenReady = false
      }
    }
  }

  Column(
    modifier = modifier.fillMaxSize().background(Color.Black),
  ) {
    PreviewTopBar(onBack = onBack, onChangeMedia = onChangeMedia)

    Box(
      modifier =
        Modifier.weight(1f)
          .fillMaxWidth()
          .background(Color.Black)
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClickLabel =
              stringResource(
                if (isPlaying) R.string.preview_pause else R.string.preview_play
              ),
          ) {
            togglePlayback()
          },
    ) {
      VideoPlayer(player = practicePlayer, modifier = Modifier.fillMaxSize())

      VideoTag(
        text = stringResource(R.string.label_practice),
        color = HepaiColors.Practice,
        modifier = Modifier.align(Alignment.TopStart).padding(12.dp),
      )

      Box(
        modifier =
          Modifier.align(Alignment.TopEnd)
            .padding(top = 12.dp, end = 12.dp)
            .width(84.dp)
            .aspectRatio(84f / 149f)
            .clip(RoundedCornerShape(16.dp))
            .background(Color.Black)
            .border(1.dp, Color.White.copy(alpha = 0.20f), RoundedCornerShape(16.dp)),
      ) {
        VideoPlayer(player = referencePlayer, modifier = Modifier.fillMaxSize())
        VideoTag(
          text = stringResource(R.string.label_reference),
          color = HepaiColors.Cyan,
          modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
        )
      }

      when {
        playbackError ->
          PlaybackErrorBadge(modifier = Modifier.align(Alignment.Center).padding(24.dp))
        !practiceReady ->
          CircularProgressIndicator(
            modifier = Modifier.align(Alignment.Center).size(30.dp),
            color = HepaiColors.Accent,
            strokeWidth = 2.5.dp,
          )
        !isPlaying -> CenterPlayBadge(modifier = Modifier.align(Alignment.Center))
      }
    }

    PreviewBottomPanel(
      reference = reference,
      practice = practice,
      isPlaying = isPlaying,
      playbackError = playbackError,
      onToggle = togglePlayback,
    )
  }
}

@Composable
private fun PreviewTopBar(
  onBack: () -> Unit,
  onChangeMedia: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Box(
    modifier =
      Modifier.fillMaxWidth()
        .background(colors.background)
        .statusBarsPadding()
        .height(64.dp)
        .padding(horizontal = 4.dp),
  ) {
    Column(
      modifier = Modifier.align(Alignment.Center).padding(horizontal = 84.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = stringResource(R.string.preview_title),
        color = colors.onBackground,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.height(2.dp))
      Text(
        text = stringResource(R.string.preview_subtitle),
        color = HepaiColors.Muted,
        fontSize = 10.5.sp,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }
    IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
      Icon(
        painter = painterResource(R.drawable.ic_chevron_left),
        contentDescription = stringResource(R.string.back),
        tint = colors.onBackground,
        modifier = Modifier.size(24.dp),
      )
    }
    TextButton(onClick = onChangeMedia, modifier = Modifier.align(Alignment.CenterEnd)) {
      Text(
        text = stringResource(R.string.preview_change_media),
        color = HepaiColors.Accent,
        fontSize = 12.5.sp,
        fontWeight = FontWeight.Medium,
      )
    }
  }
}

@Composable
private fun PreviewBottomPanel(
  reference: VideoAsset,
  practice: VideoAsset,
  isPlaying: Boolean,
  playbackError: Boolean,
  onToggle: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme

  Surface(
    modifier = Modifier.fillMaxWidth(),
    shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
    color = colors.surface,
    border = BorderStroke(1.dp, HepaiColors.Line),
  ) {
    Column(
      modifier = Modifier.navigationBarsPadding().padding(horizontal = 18.dp, vertical = 15.dp)
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(7.dp).background(HepaiColors.Accent, CircleShape))
        Spacer(Modifier.width(8.dp))
        Text(
          text = stringResource(R.string.preview_ready),
          color = colors.onBackground,
          fontSize = 14.sp,
          fontWeight = FontWeight.Medium,
        )
      }
      Spacer(Modifier.height(12.dp))
      VideoSummaryRow(role = MediaRole.Reference, asset = reference)
      Spacer(Modifier.height(8.dp))
      VideoSummaryRow(role = MediaRole.Practice, asset = practice)
      Spacer(Modifier.height(14.dp))
      Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(
          onClick = onToggle,
          enabled = !playbackError,
          shape = CircleShape,
          color = if (playbackError) colors.surfaceVariant else colors.primary,
          contentColor = colors.onPrimary,
          modifier = Modifier.size(50.dp),
        ) {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
              painter =
                painterResource(if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play),
              contentDescription =
                stringResource(
                  if (isPlaying) R.string.preview_pause else R.string.preview_play
                ),
              modifier = Modifier.size(22.dp),
            )
          }
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text =
              when {
                playbackError -> stringResource(R.string.preview_error)
                isPlaying -> stringResource(R.string.preview_playing)
                else -> stringResource(R.string.preview_play)
              },
            color = if (playbackError) colors.error else colors.onBackground,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.Medium,
          )
          if (!playbackError) {
            Spacer(Modifier.height(2.dp))
            Text(
              text = stringResource(R.string.preview_play_hint),
              color = HepaiColors.Muted,
              fontSize = 11.5.sp,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun VideoSummaryRow(
  role: MediaRole,
  asset: VideoAsset,
) {
  val colors = MaterialTheme.colorScheme
  Row(verticalAlignment = Alignment.CenterVertically) {
    Text(
      text = stringResource(role.shortLabelRes),
      color = role.accentColor,
      fontSize = 12.sp,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.width(34.dp),
    )
    Text(
      text = asset.displayName,
      color = colors.onBackground,
      fontSize = 13.sp,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )
    Spacer(Modifier.width(10.dp))
    Text(
      text = asset.metaSummary(),
      color = HepaiColors.Muted,
      fontSize = 11.5.sp,
    )
  }
}

@Composable
private fun VideoPlayer(
  player: Player,
  modifier: Modifier = Modifier,
) {
  AndroidView(
    factory = { context ->
      PlayerView(context).apply {
        useController = false
        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
        setShutterBackgroundColor(android.graphics.Color.BLACK)
        setKeepContentOnPlayerReset(true)
      }
    },
    update = { view -> view.player = player },
    onRelease = { view -> view.player = null },
    modifier = modifier,
  )
}

@Composable
private fun VideoTag(
  text: String,
  color: Color,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = CircleShape,
    color = Color.Black.copy(alpha = 0.66f),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
  ) {
    Text(
      text = text,
      color = color,
      fontSize = 10.sp,
      fontWeight = FontWeight.Medium,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
    )
  }
}

@Composable
private fun CenterPlayBadge(modifier: Modifier = Modifier) {
  Box(
    modifier =
      modifier
        .size(64.dp)
        .clip(CircleShape)
        .background(Color.Black.copy(alpha = 0.55f))
        .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape),
    contentAlignment = Alignment.Center,
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_play),
      contentDescription = null,
      tint = Color.White,
      modifier = Modifier.size(28.dp).padding(start = 3.dp),
    )
  }
}

@Composable
private fun PlaybackErrorBadge(modifier: Modifier = Modifier) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(16.dp),
    color = Color.Black.copy(alpha = 0.72f),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_warning),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.error,
        modifier = Modifier.size(18.dp),
      )
      Spacer(Modifier.width(8.dp))
      Text(
        text = stringResource(R.string.preview_error),
        color = MaterialTheme.colorScheme.onBackground,
        fontSize = 12.5.sp,
      )
    }
  }
}

private fun createPlayer(
  context: Context,
  audible: Boolean,
): ExoPlayer =
  ExoPlayer.Builder(context).build().apply {
    setAudioAttributes(
      AudioAttributes.Builder()
        .setUsage(android.media.AudioAttributes.USAGE_MEDIA)
        .setContentType(android.media.AudioAttributes.CONTENT_TYPE_MOVIE)
        .build(),
      audible,
    )
    volume = if (audible) 1f else 0f
  }
