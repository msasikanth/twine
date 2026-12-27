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

package dev.sasikanth.rss.reader.changelog.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownPadding
import com.mikepenz.markdown.compose.LocalMarkdownTypography
import com.mikepenz.markdown.compose.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.markdownPadding
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.changelog.ChangelogLoader
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.shaders.HalftoneBackdrop
import dev.sasikanth.rss.reader.components.shaders.HalftoneConfig
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.verticalAlphaEdgeFade
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.changelogRegionalPricingAction
import twine.shared.generated.resources.changelogRegionalPricingDesc
import twine.shared.generated.resources.changelogRegionalPricingTitle
import twine.shared.generated.resources.changelogTitle
import twine.shared.generated.resources.changelogVersion

@Composable
internal fun ChangelogSheet(
  versionName: String,
  platform: AppPlatform,
  showRegionalPricingBanner: Boolean,
  onOpenPaywall: () -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var changelogContent by remember { mutableStateOf<String?>(null) }

  LaunchedEffect(platform) { changelogContent = ChangelogLoader.load(platform) }

  ModalSheet(
    modifier = modifier,
    onDismissRequest = onDismiss,
    containerColor = AppTheme.colorScheme.surfaceContainerHighest,
    contentColor = AppTheme.colorScheme.onSurface,
    contentWindowInsets = { WindowInsets.safeDrawing.only(WindowInsetsSides.Top) },
  ) {
    val sheetColor = AppTheme.colorScheme.surfaceContainerHighest
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val navBarBottomPx = WindowInsets.navigationBars.getBottom(density).toFloat()
    val topFadeDistancePx = remember(density) { with(density) { 24.dp.toPx() } }
    val bottomFadeHeightPx = navBarBottomPx + remember(density) { with(density) { 32.dp.toPx() } }

    Column(
      modifier =
        Modifier.fillMaxWidth()
          .verticalAlphaEdgeFade(
            topFadeDistancePx = topFadeDistancePx,
            topAlphaProvider = { (scrollState.value / 100f).coerceIn(0f, 1f) },
            bottomFadeHeightPx = bottomFadeHeightPx,
            bottomAlphaProvider = { if (scrollState.canScrollForward) 1f else 0f },
            fadeColor = sheetColor,
          )
          .verticalScroll(scrollState)
          .padding(horizontal = 24.dp)
          .padding(top = 24.dp, bottom = 56.dp)
          .navigationBarsPadding()
    ) {
      Text(
        text = stringResource(Res.string.changelogTitle),
        style = MaterialTheme.typography.headlineMedium,
        color = AppTheme.colorScheme.onSurface,
        fontWeight = FontWeight.SemiBold,
      )

      Text(
        text = stringResource(Res.string.changelogVersion, versionName),
        style = MaterialTheme.typography.labelLarge,
        color = AppTheme.colorScheme.onSurfaceVariant,
      )

      AnimatedVisibility(visible = showRegionalPricingBanner) {
        Column {
          Spacer(Modifier.requiredHeight(16.dp))
          RegionalPricingBanner(onClick = onOpenPaywall)
          Spacer(Modifier.requiredHeight(8.dp))
        }
      }

      Spacer(Modifier.requiredHeight(24.dp))

      changelogContent
        ?.takeIf { it.isNotBlank() }
        ?.let { content ->
          val markdownColors =
            markdownColor(
              text = AppTheme.colorScheme.onSurface,
              codeBackground = AppTheme.colorScheme.onSurface.copy(alpha = 0.1f),
            )
          val markdownTypography =
            markdownTypography(
              h1 = MaterialTheme.typography.headlineMedium,
              h2 = MaterialTheme.typography.titleLarge,
              h3 = MaterialTheme.typography.titleMedium,
            )

          CompositionLocalProvider(
            LocalMarkdownPadding provides markdownPadding(block = 8.dp),
            LocalMarkdownColors provides markdownColors,
            LocalMarkdownTypography provides markdownTypography,
          ) {
            Markdown(
              content = content,
              colors = markdownColors,
              typography = markdownTypography,
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
    }
  }
}

@Composable
private fun RegionalPricingBanner(onClick: () -> Unit, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val cardShape = MaterialTheme.shapes.largeIncreased

  Box(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(cardShape)
        .border(1.dp, colorScheme.outlineVariant, cardShape)
        .clickable(role = Role.Button, onClick = onClick)
  ) {
    HalftoneBackdrop(
      modifier = Modifier.matchParentSize(),
      config = remember { HalftoneConfig.UpgradeCard.copy(inkAlpha = 0.28f) },
      surfaceColor = colorScheme.surfaceContainerLow,
    )

    Column(
      modifier = Modifier.fillMaxWidth().padding(16.dp),
      verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          modifier = Modifier.requiredSize(20.dp),
          imageVector = TwineIcons.StarShine,
          contentDescription = null,
          tint = colorScheme.primary,
        )

        Text(
          text = stringResource(Res.string.changelogRegionalPricingTitle),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
          color = colorScheme.onSurface,
        )
      }

      Text(
        text = stringResource(Res.string.changelogRegionalPricingDesc),
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
      )

      Text(
        text = stringResource(Res.string.changelogRegionalPricingAction),
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
      )
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=280dp,dpi=420")
@Composable
private fun RegionalPricingBannerPreview() {
  AppTheme(useDarkTheme = false) {
    Box(
      modifier =
        Modifier.fillMaxWidth()
          .background(AppTheme.colorScheme.surfaceContainerHighest)
          .padding(24.dp)
    ) {
      RegionalPricingBanner(onClick = {})
    }
  }
}
