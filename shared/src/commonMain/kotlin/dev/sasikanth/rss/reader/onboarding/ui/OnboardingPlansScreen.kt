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

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.isGoogleDriveSupported
import dev.sasikanth.rss.reader.components.Button
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.OutlinedButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.onboarding.OnboardingPlansViewModel
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.verticalAlphaEdgeFade
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.onboardingPlansColumnFeature
import twine.shared.generated.resources.onboardingPlansColumnFree
import twine.shared.generated.resources.onboardingPlansColumnPro
import twine.shared.generated.resources.onboardingPlansContinueFree
import twine.shared.generated.resources.onboardingPlansExplorePro
import twine.shared.generated.resources.onboardingPlansFeatureCustomizationDesc
import twine.shared.generated.resources.onboardingPlansFeatureCustomizationFree
import twine.shared.generated.resources.onboardingPlansFeatureCustomizationPro
import twine.shared.generated.resources.onboardingPlansFeatureCustomizationTitle
import twine.shared.generated.resources.onboardingPlansFeatureFeedsFree
import twine.shared.generated.resources.onboardingPlansFeatureFeedsPro
import twine.shared.generated.resources.onboardingPlansFeatureFeedsTitle
import twine.shared.generated.resources.onboardingPlansFeatureReadingDesc
import twine.shared.generated.resources.onboardingPlansFeatureReadingTitle
import twine.shared.generated.resources.onboardingPlansFeatureSyncDesc
import twine.shared.generated.resources.onboardingPlansFeatureSyncFree
import twine.shared.generated.resources.onboardingPlansFeatureSyncPro
import twine.shared.generated.resources.onboardingPlansFeatureSyncTitle
import twine.shared.generated.resources.onboardingPlansFeatureWidgetsFree
import twine.shared.generated.resources.onboardingPlansFeatureWidgetsPro
import twine.shared.generated.resources.onboardingPlansFeatureWidgetsTitle
import twine.shared.generated.resources.onboardingPlansTitle
import twine.shared.generated.resources.settingsSyncDropbox

@Composable
internal fun OnboardingPlansScreen(
  viewModel: OnboardingPlansViewModel,
  onContinueFree: () -> Unit,
  onExplorePro: () -> Unit,
  onSubscribedContinue: () -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val isSubscribed by viewModel.isSubscribed.collectAsStateWithLifecycle()
  val currentOnSubscribedContinue by rememberUpdatedState(onSubscribedContinue)

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }

  LaunchedEffect(isSubscribed) {
    if (isSubscribed) {
      currentOnSubscribedContinue()
    }
  }

  OnboardingPlansContent(
    onContinueFree = onContinueFree,
    onExplorePro = onExplorePro,
    goBack = goBack,
    modifier = modifier,
  )
}

@Composable
private fun OnboardingPlansContent(
  onContinueFree: () -> Unit,
  onExplorePro: () -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val columnWidth = 72.dp

  Scaffold(
    modifier = modifier,
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
    topBar = {
      Column(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 16.dp)) {
        CircularIconButton(
          modifier = Modifier.padding(start = 12.dp, bottom = 16.dp),
          icon = TwineIcons.ArrowBack,
          label = stringResource(Res.string.buttonGoBack),
          onClick = goBack,
        )

        Text(
          modifier = Modifier.padding(horizontal = 24.dp),
          text = stringResource(Res.string.onboardingPlansTitle),
          style = MaterialTheme.typography.headlineSmall,
          color = colorScheme.onSurface,
        )
      }
    },
  ) { paddingValues ->
    val density = LocalDensity.current
    val scrollState = rememberScrollState()
    val bottomFadePx = remember(density) { with(density) { 32.dp.toPx() } }

    Column(modifier = Modifier.fillMaxSize().padding(paddingValues)) {
      val scrollbarHoverState = rememberScrollbarHoverState()
      Box(
        modifier =
          Modifier.weight(1f)
            .fillMaxWidth()
            .trackScrollbarHover(scrollbarHoverState)
            .verticalAlphaEdgeFade(
              bottomFadeHeightPx = bottomFadePx,
              bottomAlphaProvider = { if (scrollState.canScrollForward) 1f else 0f },
            )
      ) {
        Column(
          modifier =
            Modifier.restrictContentWidth()
              .verticalScroll(scrollState)
              .padding(horizontal = 24.dp)
              .padding(top = 4.dp, bottom = 24.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              modifier = Modifier.weight(1f),
              text = stringResource(Res.string.onboardingPlansColumnFeature),
              style = MaterialTheme.typography.labelMedium,
              fontWeight = FontWeight.SemiBold,
              color = colorScheme.onSurfaceVariant,
            )

            Box(modifier = Modifier.width(columnWidth), contentAlignment = Alignment.Center) {
              Text(
                text = stringResource(Res.string.onboardingPlansColumnFree),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
              )
            }

            Box(modifier = Modifier.width(columnWidth), contentAlignment = Alignment.Center) {
              Text(
                text = stringResource(Res.string.onboardingPlansColumnPro),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
              )
            }
          }

          HorizontalDivider(color = colorScheme.outlineVariant)

          PlanFeatureRow(
            title = stringResource(Res.string.onboardingPlansFeatureReadingTitle),
            description = stringResource(Res.string.onboardingPlansFeatureReadingDesc),
            freeSlot = { PlanIncludedCheck(tint = colorScheme.onSurface) },
            proSlot = { PlanIncludedCheck(tint = colorScheme.primary) },
            columnWidth = columnWidth,
          )

          HorizontalDivider(color = colorScheme.outlineVariant)

          PlanFeatureRow(
            title = stringResource(Res.string.onboardingPlansFeatureFeedsTitle),
            description = null,
            freeSlot = {
              Text(
                text =
                  stringResource(
                    Res.string.onboardingPlansFeatureFeedsFree,
                    Constants.MAX_FREE_FEEDS,
                  ),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
              )
            },
            proSlot = {
              Text(
                text = stringResource(Res.string.onboardingPlansFeatureFeedsPro),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
              )
            },
            columnWidth = columnWidth,
          )

          HorizontalDivider(color = colorScheme.outlineVariant)

          PlanFeatureRow(
            title = stringResource(Res.string.onboardingPlansFeatureSyncTitle),
            description = stringResource(Res.string.onboardingPlansFeatureSyncDesc),
            freeSlot = {
              Text(
                text =
                  if (isGoogleDriveSupported) {
                    stringResource(Res.string.onboardingPlansFeatureSyncFree)
                  } else {
                    stringResource(Res.string.settingsSyncDropbox)
                  },
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
              )
            },
            proSlot = {
              Text(
                text = stringResource(Res.string.onboardingPlansFeatureSyncPro),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
              )
            },
            columnWidth = columnWidth,
          )

          HorizontalDivider(color = colorScheme.outlineVariant)

          PlanFeatureRow(
            title = stringResource(Res.string.onboardingPlansFeatureCustomizationTitle),
            description = stringResource(Res.string.onboardingPlansFeatureCustomizationDesc),
            freeSlot = {
              Text(
                text = stringResource(Res.string.onboardingPlansFeatureCustomizationFree),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
              )
            },
            proSlot = {
              Text(
                text = stringResource(Res.string.onboardingPlansFeatureCustomizationPro),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
              )
            },
            columnWidth = columnWidth,
          )

          HorizontalDivider(color = colorScheme.outlineVariant)

          PlanFeatureRow(
            title = stringResource(Res.string.onboardingPlansFeatureWidgetsTitle),
            description = null,
            freeSlot = {
              Text(
                text = stringResource(Res.string.onboardingPlansFeatureWidgetsFree),
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurface,
                textAlign = TextAlign.Center,
              )
            },
            proSlot = {
              Text(
                text = stringResource(Res.string.onboardingPlansFeatureWidgetsPro),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = colorScheme.primary,
                textAlign = TextAlign.Center,
              )
            },
            columnWidth = columnWidth,
          )
        }

        VerticalScrollbar(
          scrollState = scrollState,
          hoverState = scrollbarHoverState,
          modifier =
            Modifier.align(Alignment.CenterEnd)
              .fillMaxHeight()
              .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
        )
      }

      Column(
        modifier =
          Modifier.widthIn(max = Constants.MAX_CONTENT_WIDTH)
            .align(Alignment.CenterHorizontally)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 16.dp)
      ) {
        Button(
          onClick = onContinueFree,
          modifier = Modifier.fillMaxWidth().height(56.dp),
          shape = MaterialTheme.shapes.extraLarge,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.primary,
              contentColor = colorScheme.onPrimary,
            ),
        ) {
          Text(
            text = stringResource(Res.string.onboardingPlansContinueFree),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }

        Spacer(Modifier.height(12.dp))

        OutlinedButton(
          onClick = onExplorePro,
          modifier = Modifier.fillMaxWidth().height(52.dp),
          shape = MaterialTheme.shapes.extraLarge,
          border = BorderStroke(1.dp, colorScheme.outlineVariant),
          colors =
            ButtonDefaults.outlinedButtonColors(
              containerColor = Color.Transparent,
              contentColor = colorScheme.onSurface,
            ),
        ) {
          Text(
            text = stringResource(Res.string.onboardingPlansExplorePro),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

@Composable
private fun PlanFeatureRow(
  title: String,
  description: String?,
  freeSlot: @Composable () -> Unit,
  proSlot: @Composable () -> Unit,
  columnWidth: androidx.compose.ui.unit.Dp,
) {
  Row(
    modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = AppTheme.colorScheme.onSurface,
      )

      if (description != null) {
        Spacer(Modifier.height(2.dp))

        Text(
          text = description,
          style = MaterialTheme.typography.bodySmall,
          color = AppTheme.colorScheme.onSurfaceVariant,
        )
      }
    }

    Box(modifier = Modifier.width(columnWidth), contentAlignment = Alignment.Center) { freeSlot() }

    Box(modifier = Modifier.width(columnWidth), contentAlignment = Alignment.Center) { proSlot() }
  }
}

@Composable
private fun PlanIncludedCheck(tint: Color) {
  Icon(
    modifier = Modifier.size(18.dp),
    imageVector = TwineIcons.Check,
    contentDescription = null,
    tint = tint,
  )
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun OnboardingPlansPreview() {
  AppTheme(useDarkTheme = false) {
    OnboardingPlansContent(onContinueFree = {}, onExplorePro = {}, goBack = {})
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun OnboardingPlansDarkPreview() {
  AppTheme(useDarkTheme = true) {
    OnboardingPlansContent(onContinueFree = {}, onExplorePro = {}, goBack = {})
  }
}
