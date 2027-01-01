package com.hepai.mobile.ui.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import com.hepai.mobile.ui.components.HepaiTextButton
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.media.VideoAsset
import com.hepai.mobile.media.formatDuration
import com.hepai.mobile.ui.components.HepaiConfirmDialog
import com.hepai.mobile.ui.components.dashedRoundedBorder
import com.hepai.mobile.ui.theme.HepaiColors
import com.hepai.mobile.ui.theme.HepaiTheme

@Composable
fun HomeScreen(
  hasProjectDraft: Boolean,
  hasResumableProject: Boolean,
  practice: VideoAsset?,
  onNewProject: () -> Unit,
  onContinueProject: () -> Unit,
  onDeleteProject: () -> Unit,
  onConfirmNewProject: () -> Unit,
  onDemo: () -> Unit,
  demoLoading: Boolean,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme
  var confirmDemo by rememberSaveable { mutableStateOf(false) }
  var showNewConfirm by rememberSaveable { mutableStateOf(false) }

  val requestNewProject: () -> Unit = {
    if (hasProjectDraft) {
      confirmDemo = false
      showNewConfirm = true
    } else {
      onNewProject()
    }
  }

  if (showNewConfirm) {
    HepaiConfirmDialog(
      title = stringResource(R.string.new_project_confirm_title),
      body = stringResource(R.string.new_project_confirm_body),
      confirmLabel = stringResource(R.string.new_project_confirm_action),
      onConfirm = {
        showNewConfirm = false
        if (confirmDemo) onDemo() else onConfirmNewProject()
      },
      onDismiss = { showNewConfirm = false },
      destructive = true,
    )
  }

  BoxWithConstraints(modifier.fillMaxSize().background(colors.background)) {
    val headlineSpace = (maxWidth * .51f).coerceIn(124.dp, 218.dp)
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
      Box {
        Image(
          painter = painterResource(R.drawable.home_dance),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxWidth().aspectRatio(1f),
        )
        Box(
          Modifier.matchParentSize().background(
            Brush.verticalGradient(
              0f to Color.Black.copy(alpha = .38f),
              .25f to Color.Transparent,
              .45f to Color.Transparent,
              1f to colors.background,
            ),
          ),
        )
        Column(Modifier.fillMaxWidth().safeDrawingPadding().padding(horizontal = 22.dp)) {
          Spacer(Modifier.height(4.dp))
          HomeHeader()
          Spacer(Modifier.height(headlineSpace))
          Text(
            text = stringResource(R.string.home_headline),
            fontSize = 34.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
            color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
          )
          Spacer(Modifier.height(4.dp))
          Text(
            text = stringResource(R.string.home_subtitle),
            color = colors.onSurfaceVariant,
            fontSize = 14.sp,
          )
          Spacer(Modifier.height(20.dp))
          Button(
            onClick = requestNewProject,
            enabled = !demoLoading,
            modifier = Modifier.fillMaxWidth().height(56.dp),
            shape = RoundedCornerShape(17.dp),
            colors = ButtonDefaults.buttonColors(containerColor = HepaiColors.Accent),
          ) {
            Icon(painterResource(R.drawable.ic_plus), null, Modifier.size(22.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.new_project), fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
          }
          HepaiTextButton(
            text = stringResource(if (demoLoading) R.string.home_demo_loading else R.string.home_demo),
            enabled = !demoLoading,
            modifier = Modifier.align(Alignment.CenterHorizontally),
            leadingIcon = {
              Icon(
                painter = painterResource(R.drawable.ic_demo_play),
                contentDescription = null,
                modifier = Modifier.size(17.dp),
              )
            },
            onClick = {
              if (hasProjectDraft) {
                confirmDemo = true
                showNewConfirm = true
              } else onDemo()
            },
          )
        }
      }
      Column(Modifier.padding(horizontal = 22.dp, vertical = 14.dp)) {
        if (hasResumableProject && practice != null) {
          Text(
            stringResource(R.string.recent_projects), fontSize = 20.sp,
            fontWeight = FontWeight.Bold, color = colors.onBackground,
            modifier = Modifier.semantics { heading() },
          )
          ContinueProjectRow(practice, onContinueProject, onDeleteProject)
        } else {
          RecentProjects(onNewProject = requestNewProject)
        }
      }
    }
  }
}

@Composable
private fun HomeHeader() {
  val colors = MaterialTheme.colorScheme

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      painterResource(R.drawable.ic_brand_mark),
      contentDescription = null,
      tint = HepaiColors.Accent,
      modifier = Modifier.size(30.dp),
    )
    Spacer(Modifier.width(8.dp))
    Text(
      text = stringResource(R.string.brand_wordmark),
      color = colors.onBackground,
      fontSize = 24.sp,
      fontWeight = FontWeight.Bold,
    )
    Spacer(Modifier.weight(1f))
    Surface(color = colors.surfaceVariant, shape = CircleShape) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_local_shield),
          contentDescription = null,
          tint = colors.onBackground,
          modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
          text = stringResource(R.string.local_processing),
          color = colors.onBackground,
          fontSize = 12.sp,
        )
      }
    }
  }
}

@Composable
private fun ContinueProjectRow(
  practice: VideoAsset,
  onClick: () -> Unit,
  onDelete: () -> Unit,
) {
  val colors = MaterialTheme.colorScheme
  Row(
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
      .clickable(onClick = onClick).padding(vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier = Modifier.size(65.dp, 76.dp).clip(RoundedCornerShape(12.dp)).background(HepaiColors.Slot),
      contentAlignment = Alignment.Center,
    ) {
      val thumbnail = practice.thumbnail
      if (thumbnail != null) {
        Image(thumbnail.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
      } else {
        Icon(painterResource(R.drawable.ic_play), null, tint = HepaiColors.Muted)
      }
    }
    Spacer(Modifier.width(14.dp))
    Column(Modifier.weight(1f)) {
      Text(
        practice.displayName, color = colors.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold,
        maxLines = 2, overflow = TextOverflow.Ellipsis,
      )
      Spacer(Modifier.height(6.dp))
      Text(
        stringResource(R.string.home_draft_info, formatDuration(practice.durationMs)),
        color = HepaiColors.Muted, fontSize = 13.sp,
      )
    }
    Spacer(Modifier.width(8.dp))
    Text(
      stringResource(R.string.continue_alignment_action),
      color = HepaiColors.Accent, fontSize = 13.sp,
      modifier = Modifier.background(HepaiColors.Accent.copy(alpha = .12f), CircleShape)
        .padding(horizontal = 12.dp, vertical = 6.dp),
    )
    Spacer(Modifier.width(4.dp))
    Box(
      modifier =
        Modifier.size(48.dp)
          .clip(CircleShape)
          .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onDelete),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_delete),
        contentDescription = stringResource(R.string.project_delete_action),
        tint = HepaiColors.Muted,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Composable
private fun RecentProjects(onNewProject: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(12.dp)

  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      text = stringResource(R.string.recent_projects),
      color = colors.onBackground,
      fontSize = 20.sp,
      fontWeight = FontWeight.Bold,
      modifier = Modifier.semantics { heading() },
    )
    Spacer(Modifier.height(10.dp))
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clip(shape)
          .clickable(role = androidx.compose.ui.semantics.Role.Button, onClick = onNewProject)
          .padding(vertical = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Box(
        modifier =
          Modifier.size(width = 65.dp, height = 76.dp)
            .clip(shape)
            .background(HepaiColors.Slot.copy(alpha = .55f))
            .dashedRoundedBorder(HepaiColors.VideoLineSubtle, 12.dp),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_plus),
          contentDescription = null,
          tint = colors.primary,
          modifier = Modifier.size(22.dp),
        )
      }
      Spacer(Modifier.width(14.dp))
      Column(modifier = Modifier.weight(1f)) {
        Text(
          text = stringResource(R.string.projects_empty_title),
          color = colors.onBackground,
          fontSize = 16.sp,
          fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(6.dp))
        Text(
          text = stringResource(R.string.projects_empty_subtitle),
          color = HepaiColors.Muted,
          fontSize = 13.sp,
          lineHeight = 18.sp,
          maxLines = 3,
          overflow = TextOverflow.Ellipsis,
        )
      }
      Spacer(Modifier.width(10.dp))
      Text(
        text = stringResource(R.string.projects_empty_action),
        color = HepaiColors.Accent,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        modifier =
          Modifier.background(HepaiColors.Accent.copy(alpha = .12f), CircleShape)
            .padding(horizontal = 13.dp, vertical = 6.dp),
      )
    }
  }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenPreview() {
  HepaiTheme {
    HomeScreen(
      hasProjectDraft = true,
      hasResumableProject = true,
      practice = null,
      onNewProject = {},
      onContinueProject = {},
      onDeleteProject = {},
      onConfirmNewProject = {},
      onDemo = {},
      demoLoading = false,
    )
  }
}
