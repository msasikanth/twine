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

package dev.sasikanth.rss.reader.settings.ui.items

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.billing.SubscriptionResult
import dev.sasikanth.rss.reader.components.shaders.HalftoneBackdrop
import dev.sasikanth.rss.reader.components.shaders.HalftoneConfig
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.premiumPaywallYouArePro
import twine.shared.generated.resources.twinePremium
import twine.shared.generated.resources.twinePremiumDesc
import twine.shared.generated.resources.twinePremiumSubscribedDesc

private val BannerCardShape = SmoothRoundedCornerShape(24.dp)

@Composable
internal fun TwinePremiumBanner(
  subscriptionResult: SubscriptionResult?,
  modifier: Modifier = Modifier,
  onClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val isSubscribed = subscriptionResult == SubscriptionResult.Subscribed
  val cardShape = BannerCardShape
  val cardSurface = colorScheme.surfaceContainerLow
  val borderColor =
    if (isSubscribed) {
      colorScheme.primary.copy(alpha = 0.35f)
    } else {
      colorScheme.outlineVariant
    }

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 12.dp)
        .clip(cardShape)
        .border(1.dp, borderColor, cardShape)
        .clickable(enabled = !isSubscribed) { onClick() }
  ) {
    HalftoneBackdrop(
      modifier = Modifier.matchParentSize(),
      config = if (isSubscribed) HalftoneConfig.SubscribedCard else HalftoneConfig.UpgradeCard,
      surfaceColor = cardSurface,
    )

    Column(
      modifier = Modifier.fillMaxWidth().padding(20.dp).padding(end = 56.dp),
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      val badgeShape = MaterialTheme.shapes.medium
      if (isSubscribed) {
        val badgeBrush =
          Brush.linearGradient(
            0f to colorScheme.primary.copy(alpha = 0.80f).compositeOver(Color.White),
            1f to colorScheme.primary,
            start = Offset.Zero,
            end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
          )
        Box(
          modifier =
            Modifier.requiredSize(40.dp)
              .clip(badgeShape)
              .background(badgeBrush, badgeShape)
              .border(1.dp, colorScheme.onPrimary.copy(alpha = 0.22f), badgeShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            modifier = Modifier.requiredSize(22.dp),
            imageVector = TwineIcons.StarShine,
            contentDescription = null,
            tint = colorScheme.onPrimary,
          )
        }
      } else {
        Box(
          modifier =
            Modifier.requiredSize(40.dp)
              .clip(badgeShape)
              .background(colorScheme.surfaceContainerHigh, badgeShape),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            modifier = Modifier.requiredSize(22.dp),
            imageVector = TwineIcons.StarShine,
            contentDescription = null,
            tint = colorScheme.primary,
          )
        }
      }

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
          text =
            if (isSubscribed) {
              stringResource(Res.string.premiumPaywallYouArePro)
            } else {
              stringResource(Res.string.twinePremium)
            },
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colorScheme.onSurface,
        )

        Text(
          text =
            if (isSubscribed) {
              stringResource(Res.string.twinePremiumSubscribedDesc)
            } else {
              stringResource(Res.string.twinePremiumDesc)
            },
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
      }
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=440dp,dpi=420")
@Composable
private fun TwinePremiumBannerPreview() {
  AppTheme(useDarkTheme = false) { TwinePremiumBannerPreviewContent() }
}

@Preview(locale = "en", device = "spec:width=412dp,height=440dp,dpi=420")
@Composable
private fun TwinePremiumBannerDarkPreview() {
  AppTheme(useDarkTheme = true) { TwinePremiumBannerPreviewContent() }
}

@Composable
private fun TwinePremiumBannerPreviewContent() {
  Column(
    modifier =
      Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop).padding(vertical = 24.dp),
    verticalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    Box(modifier = Modifier.size(0.dp).focusable())
    TwinePremiumBanner(subscriptionResult = SubscriptionResult.Subscribed, onClick = {})
    TwinePremiumBanner(subscriptionResult = SubscriptionResult.NotSubscribed, onClick = {})
  }
}
