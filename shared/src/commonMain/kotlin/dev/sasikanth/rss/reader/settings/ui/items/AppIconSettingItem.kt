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

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.app.AppIcon
import dev.sasikanth.rss.reader.components.AppIconButton
import dev.sasikanth.rss.reader.components.AppIconPreview
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.displayName
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.ic_launcher_foreground
import twine.shared.generated.resources.ic_launcher_foreground_classic
import twine.shared.generated.resources.settingsAppIconClassic
import twine.shared.generated.resources.settingsAppIconGroupHalftone
import twine.shared.generated.resources.settingsAppIconGroupWoven
import twine.shared.generated.resources.settingsAppIconTitle
import twine.shared.generated.resources.settingsAppIconVariantCranberry
import twine.shared.generated.resources.settingsAppIconVariantDark
import twine.shared.generated.resources.settingsAppIconVariantEmerald
import twine.shared.generated.resources.settingsAppIconVariantLight
import twine.shared.generated.resources.settingsAppIconVariantOrange
import twine.shared.generated.resources.settingsAppIconVariantOriginal
import twine.shared.generated.resources.themeVariantParchment
import twine.shared.generated.resources.themeVariantSolarized

@Composable
internal fun AppIconSettingItem(
  selectedAppIcon: AppIcon,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  SettingItem(
    modifier = modifier,
    title = stringResource(Res.string.settingsAppIconTitle),
    subtitle = selectedAppIcon.displayName(),
    onClick = onClick,
    action = { AppIconPreview(appIcon = selectedAppIcon, modifier = Modifier.requiredSize(48.dp)) },
  )
}

@Composable
internal fun AppIconPickerSheet(
  selectedAppIcon: AppIcon,
  isSubscribed: Boolean,
  onAppIconChanged: (AppIcon) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  ModalSheet(
    modifier = modifier,
    onDismissRequest = onDismiss,
    containerColor = AppTheme.colorScheme.surfaceContainerLow,
    contentColor = AppTheme.colorScheme.onSurface,
  ) {
    AppIconPickerContent(
      selectedAppIcon = selectedAppIcon,
      isSubscribed = isSubscribed,
      onAppIconChanged = onAppIconChanged,
    )
  }
}

@Composable
internal fun AppIconPickerContent(
  selectedAppIcon: AppIcon,
  isSubscribed: Boolean,
  onAppIconChanged: (AppIcon) -> Unit,
  modifier: Modifier = Modifier,
  gridState: LazyGridState = rememberLazyGridState(),
) {
  val foregroundPainter = painterResource(Res.drawable.ic_launcher_foreground)
  val classicForegroundPainter = painterResource(Res.drawable.ic_launcher_foreground_classic)
  val groupedIcons = remember { AppIcon.entries.groupBy { it.group() } }

  Column(modifier = modifier.fillMaxWidth()) {
    Text(
      modifier =
        Modifier.padding(horizontal = 24.dp)
          .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 16.dp),
      text = stringResource(Res.string.settingsAppIconTitle),
      color = AppTheme.colorScheme.onSurface,
      style = MaterialTheme.typography.titleLarge,
    )

    val scrollbarHoverState = rememberScrollbarHoverState()
    Box(
      modifier =
        Modifier.fillMaxWidth().weight(1f, fill = false).trackScrollbarHover(scrollbarHoverState)
    ) {
      LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = 76.dp),
        modifier =
          Modifier.fillMaxWidth()
            .edgeToEdgeBottomFade(
              scrollableState = gridState,
              includeNavigationBarInset = false,
              fadeColor = AppTheme.colorScheme.surfaceContainerLow,
            ),
        contentPadding = PaddingValues(start = 24.dp, top = 4.dp, end = 24.dp, bottom = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        AppIconGroup.entries.forEachIndexed { groupIndex, group ->
          val icons = groupedIcons[group].orEmpty()
          if (icons.isEmpty()) return@forEachIndexed

          val groupTitleRes = group.titleRes()
          val isAllPremiumGroup = groupTitleRes != null && icons.all { it.isPremium }
          if (groupTitleRes != null) {
            item(
              key = "group-header-${group.name}",
              span = { GridItemSpan(maxLineSpan) },
              contentType = "group-header",
            ) {
              Row(
                modifier = Modifier.padding(top = if (groupIndex == 0) 0.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
              ) {
                Text(
                  text = stringResource(groupTitleRes),
                  style = MaterialTheme.typography.titleSmall,
                  color = AppTheme.colorScheme.onSurfaceVariant,
                )

                if (isAllPremiumGroup && !isSubscribed) {
                  Icon(
                    imageVector = TwineIcons.StarShine,
                    contentDescription = null,
                    tint = AppTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                  )
                }
              }
            }
          }

          items(items = icons, key = { it.name }, contentType = { "app-icon" }) { appIcon ->
            AppIconButton(
              appIcon = appIcon,
              selected = appIcon == selectedAppIcon,
              isSubscribed = isSubscribed,
              showLabel = true,
              label = appIcon.gridLabel(),
              showPremiumIndicator = !isAllPremiumGroup && appIcon.isPremium && !isSubscribed,
              foregroundPainter = foregroundPainter,
              classicForegroundPainter = classicForegroundPainter,
              onClick = { onAppIconChanged(appIcon) },
              modifier = Modifier.fillMaxWidth(),
            )
          }
        }
      }

      VerticalScrollbar(
        gridState = gridState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
      )
    }
  }
}

private enum class AppIconGroup {
  Primary,
  Halftone,
  Woven,
  Classic,
}

private fun AppIcon.group(): AppIconGroup =
  when (this) {
    AppIcon.Default,
    AppIcon.Amber,
    AppIcon.Coral,
    AppIcon.Raspberry,
    AppIcon.Lavender,
    AppIcon.Skyline,
    AppIcon.Aqua,
    AppIcon.Parchment -> AppIconGroup.Primary

    AppIcon.HalftoneLight,
    AppIcon.HalftoneDark,
    AppIcon.HalftoneEmerald,
    AppIcon.HalftoneSolarized -> AppIconGroup.Halftone

    AppIcon.WovenEmerald,
    AppIcon.WovenClassic,
    AppIcon.WovenSolarized,
    AppIcon.WovenLight,
    AppIcon.WovenParchment -> AppIconGroup.Woven

    AppIcon.ClassicOriginal,
    AppIcon.ClassicEmerald,
    AppIcon.Classic,
    AppIcon.ClassicCranberry -> AppIconGroup.Classic
  }

private fun AppIconGroup.titleRes(): StringResource? =
  when (this) {
    AppIconGroup.Primary -> null
    AppIconGroup.Halftone -> Res.string.settingsAppIconGroupHalftone
    AppIconGroup.Woven -> Res.string.settingsAppIconGroupWoven
    AppIconGroup.Classic -> Res.string.settingsAppIconClassic
  }

@Composable
private fun AppIcon.gridLabel(): String =
  when (this) {
    AppIcon.HalftoneLight -> stringResource(Res.string.settingsAppIconVariantLight)
    AppIcon.HalftoneDark -> stringResource(Res.string.settingsAppIconVariantDark)
    AppIcon.HalftoneEmerald -> stringResource(Res.string.settingsAppIconVariantEmerald)
    AppIcon.HalftoneSolarized -> stringResource(Res.string.themeVariantSolarized)
    AppIcon.WovenEmerald -> stringResource(Res.string.settingsAppIconVariantEmerald)
    AppIcon.WovenClassic -> stringResource(Res.string.settingsAppIconClassic)
    AppIcon.WovenSolarized -> stringResource(Res.string.themeVariantSolarized)
    AppIcon.WovenLight -> stringResource(Res.string.settingsAppIconVariantLight)
    AppIcon.WovenParchment -> stringResource(Res.string.themeVariantParchment)
    AppIcon.ClassicOriginal -> stringResource(Res.string.settingsAppIconVariantOriginal)
    AppIcon.ClassicEmerald -> stringResource(Res.string.settingsAppIconVariantEmerald)
    AppIcon.Classic -> stringResource(Res.string.settingsAppIconVariantOrange)
    AppIcon.ClassicCranberry -> stringResource(Res.string.settingsAppIconVariantCranberry)
    AppIcon.Default,
    AppIcon.Amber,
    AppIcon.Coral,
    AppIcon.Raspberry,
    AppIcon.Lavender,
    AppIcon.Skyline,
    AppIcon.Aqua,
    AppIcon.Parchment -> displayName()
  }
