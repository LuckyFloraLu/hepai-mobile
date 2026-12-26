package com.hepai.mobile.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hepai.mobile.R
import com.hepai.mobile.ui.components.HepaiPrimaryButton
import com.hepai.mobile.ui.lumo.components.card.Card as LumoCard
import com.hepai.mobile.ui.lumo.components.card.CardDefaults as LumoCardDefaults
import com.hepai.mobile.ui.theme.HepaiColors
import com.hepai.mobile.ui.theme.HepaiTheme

@Composable
fun HomeScreen(
  onNewProject: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colors = MaterialTheme.colorScheme

  Column(
    modifier =
      modifier
        .fillMaxSize()
        .background(colors.background)
        .safeDrawingPadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = 20.dp)
        .padding(top = 8.dp, bottom = 22.dp),
  ) {
    HomeHeader()
    Spacer(Modifier.height(20.dp))
    HeroCard(onNewProject)
    Spacer(Modifier.height(28.dp))
    RecentProjects(onNewProject)
    Spacer(Modifier.height(22.dp))
    Text(
      text = stringResource(R.string.home_footnote),
      color = HepaiColors.Faint,
      fontSize = 11.sp,
      lineHeight = 16.sp,
      textAlign = TextAlign.Center,
      modifier = Modifier.fillMaxWidth(),
    )
  }
}

@Composable
private fun HomeHeader() {
  val colors = MaterialTheme.colorScheme

  Row(
    modifier = Modifier.fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Box(
      modifier =
        Modifier.size(38.dp)
          .clip(RoundedCornerShape(12.dp))
          .background(colors.surfaceVariant)
          .border(1.dp, colors.outline, RoundedCornerShape(12.dp)),
      contentAlignment = Alignment.Center,
    ) {
      Text(
        text = stringResource(R.string.brand_mark),
        color = colors.primary,
        fontSize = 17.sp,
        fontWeight = FontWeight.Bold,
      )
    }
    Spacer(Modifier.width(10.dp))
    Column {
      Text(
        text = stringResource(R.string.brand_wordmark),
        color = colors.onBackground,
        fontSize = 18.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Text(
        text = stringResource(R.string.brand_subtitle),
        color = colors.onSurfaceVariant.copy(alpha = 0.8f),
        fontSize = 9.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 1.9.sp,
      )
    }
    Spacer(Modifier.weight(1f))
    Surface(color = colors.surfaceVariant, shape = CircleShape) {
      Row(
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(Modifier.size(6.dp).background(colors.primary, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.local_processing),
          color = colors.onSurfaceVariant,
          fontSize = 10.5.sp,
        )
      }
    }
  }
}

@Composable
private fun HeroCard(onNewProject: () -> Unit) {
  val colors = MaterialTheme.colorScheme
  val shape = RoundedCornerShape(26.dp)

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .clip(shape)
        .background(
          Brush.linearGradient(
            colors =
              listOf(
                HepaiColors.Accent.copy(alpha = 0.14f),
                Color(0xFF11151A),
                Color(0xFF11151A),
                HepaiColors.Cyan.copy(alpha = 0.08f),
              ),
            start = Offset.Zero,
            end = Offset(1100f, 900f),
          )
        )
        .border(1.dp, Color.White.copy(alpha = 0.09f), shape),
  ) {
    Box(
      modifier =
        Modifier.align(Alignment.TopEnd)
          .size(230.dp)
          .offset(x = 80.dp, y = (-90).dp)
          .background(
            Brush.radialGradient(
              colors = listOf(HepaiColors.Cyan.copy(alpha = 0.20f), Color.Transparent)
            ),
            CircleShape,
          )
    )
    HeroCurve(
      modifier = Modifier.align(Alignment.BottomEnd).width(250.dp).height(170.dp),
    )

    Column(modifier = Modifier.padding(20.dp)) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(HepaiColors.Accent, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(
          text = stringResource(R.string.hero_eyebrow),
          color = HepaiColors.Muted,
          fontSize = 10.sp,
          fontWeight = FontWeight.SemiBold,
          letterSpacing = 1.8.sp,
        )
      }
      Spacer(Modifier.height(12.dp))
      Text(
        text = stringResource(R.string.hero_title),
        color = colors.onBackground,
        fontSize = 34.sp,
        fontWeight = FontWeight.SemiBold,
        lineHeight = 39.sp,
        letterSpacing = (-0.6).sp,
      )
      Spacer(Modifier.height(10.dp))
      Text(
        text = stringResource(R.string.hero_subtitle),
        color = colors.onSurfaceVariant,
        fontSize = 13.sp,
        lineHeight = 20.sp,
      )
      Spacer(Modifier.height(20.dp))
      HepaiPrimaryButton(
        text = stringResource(R.string.new_project),
        onClick = onNewProject,
        leadingIcon = {
          Icon(
            painter = painterResource(R.drawable.ic_plus),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
        },
      )
      Spacer(Modifier.height(16.dp))
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        HeroChip(text = stringResource(R.string.chip_model_align))
        HeroChip(text = stringResource(R.string.chip_interval_scale))
        HeroChip(text = stringResource(R.string.chip_no_upload), subtle = true)
      }
    }
  }
}

@Composable
private fun HeroCurve(modifier: Modifier = Modifier) {
  Canvas(modifier) {
    val w = size.width
    val h = size.height

    val secondary =
      Path().apply {
        moveTo(0f, h * 0.98f)
        cubicTo(w * 0.16f, h * 0.92f, w * 0.24f, h * 0.86f, w * 0.35f, h * 0.80f)
        cubicTo(w * 0.46f, h * 0.74f, w * 0.52f, h * 0.64f, w * 0.63f, h * 0.58f)
        cubicTo(w * 0.74f, h * 0.52f, w * 0.82f, h * 0.42f, w, h * 0.28f)
      }
    drawPath(
      path = secondary,
      color = Color.White.copy(alpha = 0.12f),
      style = Stroke(width = 1.dp.toPx(), cap = StrokeCap.Round),
    )

    val firstPoint = Offset(w * 0.53f, h * 0.50f)
    val secondPoint = Offset(w * 0.76f, h * 0.28f)

    val main =
      Path().apply {
        moveTo(0f, h * 0.92f)
        cubicTo(w * 0.14f, h * 0.86f, w * 0.22f, h * 0.74f, w * 0.32f, h * 0.70f)
        cubicTo(w * 0.40f, h * 0.67f, w * 0.46f, h * 0.65f, firstPoint.x, firstPoint.y)
        cubicTo(w * 0.61f, h * 0.42f, w * 0.68f, h * 0.43f, secondPoint.x, secondPoint.y)
        cubicTo(w * 0.84f, h * 0.22f, w * 0.90f, h * 0.22f, w, h * 0.08f)
      }
    drawPath(
      path = main,
      brush =
        Brush.linearGradient(
          colors =
            listOf(
              HepaiColors.Accent.copy(alpha = 0f),
              HepaiColors.Accent.copy(alpha = 0.70f),
              HepaiColors.Cyan.copy(alpha = 0.95f),
            ),
          start = Offset(0f, h),
          end = Offset(w, 0f),
        ),
      style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round),
    )
    drawLine(
      color = HepaiColors.Accent.copy(alpha = 0.35f),
      start = firstPoint,
      end = secondPoint,
      strokeWidth = 1.dp.toPx(),
      pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)),
    )
    drawCircle(color = HepaiColors.Accent, radius = 3.dp.toPx(), center = firstPoint)
    drawCircle(color = HepaiColors.Accent, radius = 3.dp.toPx(), center = secondPoint)
  }
}

@Composable
private fun HeroChip(
  text: String,
  subtle: Boolean = false,
) {
  Surface(
    shape = CircleShape,
    color = Color(0x5207080A),
    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.08f)),
  ) {
    Text(
      text = text,
      color = if (subtle) HepaiColors.Faint else Color(0xFFC7CDD6),
      fontSize = 10.sp,
      lineHeight = 11.sp,
      modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
    )
  }
}

@Composable
private fun RecentProjects(onNewProject: () -> Unit) {
  val colors = MaterialTheme.colorScheme

  Column(modifier = Modifier.fillMaxWidth()) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Text(
        text = stringResource(R.string.recent_projects),
        color = colors.onBackground,
        fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.weight(1f))
      Text(
        text = stringResource(R.string.project_count, 0),
        color = HepaiColors.Faint,
        fontSize = 11.5.sp,
      )
    }
    Spacer(Modifier.height(12.dp))
    LumoCard(
      onClick = onNewProject,
      modifier = Modifier.fillMaxWidth(),
      colors =
        LumoCardDefaults.cardColors(
          containerColor = colors.surfaceVariant,
          contentColor = colors.onBackground,
        ),
      border = BorderStroke(1.dp, HepaiColors.Line),
    ) {
      Row(
        modifier = Modifier.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Box(
          modifier =
            Modifier.size(44.dp)
              .clip(CircleShape)
              .background(HepaiColors.SlotThumb)
              .border(1.dp, HepaiColors.Line, CircleShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            painter = painterResource(R.drawable.ic_plus),
            contentDescription = null,
            tint = HepaiColors.Muted,
            modifier = Modifier.size(20.dp),
          )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.projects_empty_title),
            color = colors.onBackground,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
          )
          Spacer(Modifier.height(3.dp))
          Text(
            text = stringResource(R.string.projects_empty_subtitle),
            color = HepaiColors.Muted,
            fontSize = 12.sp,
          )
        }
        Spacer(Modifier.width(10.dp))
        Text(
          text = stringResource(R.string.projects_empty_action),
          color = HepaiColors.Accent,
          fontSize = 12.sp,
          fontWeight = FontWeight.Medium,
        )
      }
    }
  }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 844)
@Composable
private fun HomeScreenPreview() {
  HepaiTheme { HomeScreen(onNewProject = {}) }
}
