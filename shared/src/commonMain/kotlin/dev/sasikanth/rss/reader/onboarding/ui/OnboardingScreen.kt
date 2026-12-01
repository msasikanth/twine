/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 *
 */

package dev.sasikanth.rss.reader.onboarding.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.sasikanth.rss.reader.components.Button
import dev.sasikanth.rss.reader.components.shaders.HalftoneBackdrop
import dev.sasikanth.rss.reader.components.shaders.HalftoneConfig
import dev.sasikanth.rss.reader.onboarding.OnboardingEffect
import dev.sasikanth.rss.reader.onboarding.OnboardingEvent
import dev.sasikanth.rss.reader.onboarding.OnboardingViewModel
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.appName
import twine.shared.generated.resources.ic_launcher_foreground
import twine.shared.generated.resources.onboardingGetStarted
import twine.shared.generated.resources.onboardingSubtitle
import twine.shared.generated.resources.onboardingSubtitle2

@Composable
internal fun OnboardingScreen(
  viewModel: OnboardingViewModel,
  onNavigateToPlans: () -> Unit,
  onNavigateToAccountSelection: () -> Unit,
  modifier: Modifier = Modifier,
) {
  LaunchedEffect(Unit) {
    viewModel.effects.collect { effect ->
      when (effect) {
        OnboardingEffect.NavigateToPlans -> onNavigateToPlans()
        OnboardingEffect.NavigateToAccountSelection -> onNavigateToAccountSelection()
      }
    }
  }

  OnboardingContent(onEvent = viewModel::dispatch, modifier = modifier)
}

@Composable
private fun OnboardingContent(onEvent: (OnboardingEvent) -> Unit, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val isInPreview = LocalInspectionMode.current
  val density = LocalDensity.current

  val entranceProgress = remember { Animatable(if (isInPreview) 1f else 0f) }
  LaunchedEffect(isInPreview) {
    if (!isInPreview) {
      entranceProgress.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 650, easing = EaseOutCubic),
      )
    }
  }

  val slideOffsetPx = with(density) { 20.dp.toPx() }

  Box(modifier = modifier.fillMaxSize()) {
    HalftoneBackdrop(modifier = Modifier.fillMaxSize(), config = HalftoneConfig.Onboarding)

    Scaffold(
      modifier = Modifier.fillMaxSize(),
      containerColor = Color.Transparent,
      bottomBar = {
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .wrapContentWidth(Alignment.CenterHorizontally)
              .widthIn(max = Constants.MAX_CONTENT_WIDTH)
              .fillMaxWidth()
              .navigationBarsPadding()
              .padding(
                start = 28.dp,
                end = 28.dp,
                bottom = if (platform !is Platform.Apple) 16.dp else 0.dp,
              )
        ) {
          Button(
            onClick = { onEvent(OnboardingEvent.GetStartedClicked) },
            modifier =
              Modifier.fillMaxWidth().height(56.dp).graphicsLayer {
                val p = entranceProgress.value
                alpha = p
                translationY = (1f - p) * slideOffsetPx * 1.4f
              },
            shape = MaterialTheme.shapes.extraLarge,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = colorScheme.primary,
                contentColor = colorScheme.onPrimary,
              ),
          ) {
            Text(
              text = stringResource(Res.string.onboardingGetStarted).uppercase(),
              style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.8.sp),
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      },
    ) { paddingValues ->
      Column(
        modifier =
          Modifier.restrictContentWidth().padding(paddingValues).padding(horizontal = 28.dp)
      ) {
        Spacer(Modifier.weight(1f))

        val iconShape = RoundedCornerShape(20.dp)
        val iconHighlight = colorScheme.primary.copy(alpha = 0.80f).compositeOver(Color.White)
        val iconBackgroundBrush =
          Brush.linearGradient(
            0f to iconHighlight,
            1f to colorScheme.primary,
            start = Offset.Zero,
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
          )

        Box(
          modifier =
            Modifier.requiredSize(72.dp)
              .graphicsLayer {
                val p = entranceProgress.value
                val scale = 0.88f + 0.12f * p
                scaleX = scale
                scaleY = scale
                alpha = p
                translationY = (1f - p) * slideOffsetPx * 0.6f
              }
              .clip(iconShape)
              .background(iconBackgroundBrush, iconShape)
              .border(
                width = 1.dp,
                color = colorScheme.onPrimary.copy(alpha = 0.22f),
                shape = iconShape,
              ),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            painter = painterResource(Res.drawable.ic_launcher_foreground),
            contentDescription = null,
            tint = colorScheme.onPrimary,
            modifier = Modifier.requiredSize(112.dp),
          )
        }

        Spacer(Modifier.height(28.dp))

        Text(
          text = stringResource(Res.string.appName),
          style = MaterialTheme.typography.displayLarge.copy(letterSpacing = (-1.5).sp),
          fontWeight = FontWeight.Bold,
          color = colorScheme.onSurface,
          modifier =
            Modifier.graphicsLayer {
              val p = entranceProgress.value
              alpha = p
              translationY = (1f - p) * slideOffsetPx
            },
        )

        Spacer(Modifier.height(2.dp))

        Text(
          text = stringResource(Res.string.onboardingSubtitle),
          style = MaterialTheme.typography.headlineSmall,
          fontWeight = FontWeight.Medium,
          color = colorScheme.primary,
          modifier =
            Modifier.graphicsLayer {
              val p = entranceProgress.value
              alpha = p
              translationY = (1f - p) * slideOffsetPx * 1.15f
            },
        )

        Spacer(Modifier.height(18.dp))

        Box(
          modifier =
            Modifier.width(36.dp)
              .height(2.dp)
              .clip(CircleShape)
              .background(colorScheme.primary.copy(alpha = 0.45f))
              .graphicsLayer { alpha = entranceProgress.value }
        )

        Spacer(Modifier.height(18.dp))

        Text(
          text = stringResource(Res.string.onboardingSubtitle2),
          style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp),
          color = colorScheme.onSurfaceVariant,
          modifier =
            Modifier.graphicsLayer {
              val p = entranceProgress.value
              alpha = p
              translationY = (1f - p) * slideOffsetPx * 1.3f
            },
        )

        Spacer(Modifier.height(40.dp))
      }
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun OnboardingPreview() {
  AppTheme(useDarkTheme = false) { OnboardingContent(onEvent = {}) }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun OnboardingDarkPreview() {
  AppTheme(useDarkTheme = true) { OnboardingContent(onEvent = {}) }
}
