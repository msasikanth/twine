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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.FontScaleSlider
import dev.sasikanth.rss.reader.components.HorizontalScrollbar
import dev.sasikanth.rss.reader.components.LocalPreviewSystemDynamicColorScheme
import dev.sasikanth.rss.reader.components.Slider
import dev.sasikanth.rss.reader.components.Switch
import dev.sasikanth.rss.reader.components.ThemeVariantIconButton
import dev.sasikanth.rss.reader.components.TypefacePickerRow
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.resources.icons.CustomTypography
import dev.sasikanth.rss.reader.resources.icons.FormatLineSpacing
import dev.sasikanth.rss.reader.resources.icons.Palette
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Visibility
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.TwineDynamicColors
import dev.sasikanth.rss.reader.ui.availableThemeVariants
import dev.sasikanth.rss.reader.ui.isAdaptiveSource
import dev.sasikanth.rss.reader.ui.themeVariantListIndex
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.readerCustomisationsFocusReading
import twine.shared.generated.resources.readerCustomisationsTypeface
import twine.shared.generated.resources.themeVariantColorScheme

@Composable
internal fun ReaderCustomizationsContent(
  state: ReaderCustomizationsState,
  actions: ReaderCustomizationsActions,
  isParentThemeDark: Boolean,
  modifier: Modifier = Modifier,
  availableVariants: List<ThemeVariant> = remember { availableThemeVariants() },
) {
  val colorScheme = AppTheme.colorScheme
  val isEInkMode = LocalEInkMode.current.enabled
  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .drawBehind { drawRect(colorScheme.bottomSheet) }
        .padding(vertical = 16.dp)
  ) {
    if (!isEInkMode) {
      ColorSchemeHeader()

      val adaptiveVariants =
        remember(availableVariants) { availableVariants.filter { it.isAdaptiveSource() } }
      val presetVariants =
        remember(availableVariants) { availableVariants.filterNot { it.isAdaptiveSource() } }
      val themeVariantListState =
        rememberLazyListState(
          initialFirstVisibleItemIndex =
            themeVariantListIndex(availableVariants, state.selectedThemeVariant).coerceAtLeast(0)
        )

      val themeVariantScrollbarHoverState = rememberScrollbarHoverState()
      Column(
        modifier = Modifier.fillMaxWidth().trackScrollbarHover(themeVariantScrollbarHoverState)
      ) {
        LazyRow(
          state = themeVariantListState,
          modifier = Modifier.fillMaxWidth().scrollOnMouseWheel(themeVariantListState),
          contentPadding = ThemeVariantRowPadding,
          horizontalArrangement = Arrangement.spacedBy(16.dp),
          verticalAlignment = Alignment.Top,
        ) {
          items(items = adaptiveVariants, key = { it.name }, contentType = { "theme-variant" }) {
            themeVariant ->
            ThemeVariantIconButton(
              themeVariant = themeVariant,
              selected = themeVariant == state.selectedThemeVariant,
              isSubscribed = state.isSubscribed,
              useDarkTheme = isParentThemeDark,
              showLabel = true,
              onClick = { actions.onThemeVariantChange(themeVariant) },
            )
          }

          if (adaptiveVariants.isNotEmpty() && presetVariants.isNotEmpty()) {
            item(key = "theme-variant-divider", contentType = "theme-variant-divider") {
              Box(modifier = Modifier.height(96.dp), contentAlignment = Alignment.Center) {
                VerticalDivider(
                  modifier = Modifier.height(56.dp),
                  thickness = 1.dp,
                  color = AppTheme.colorScheme.outlineVariant,
                )
              }
            }
          }

          items(items = presetVariants, key = { it.name }, contentType = { "theme-variant" }) {
            themeVariant ->
            ThemeVariantIconButton(
              themeVariant = themeVariant,
              selected = themeVariant == state.selectedThemeVariant,
              isSubscribed = state.isSubscribed,
              useDarkTheme = isParentThemeDark,
              showLabel = true,
              onClick = { actions.onThemeVariantChange(themeVariant) },
            )
          }
        }

        HorizontalScrollbar(
          listState = themeVariantListState,
          hoverState = themeVariantScrollbarHoverState,
          modifier = Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, bottom = 8.dp),
        )
      }
    }

    CustomisationsTypefaceHeader()

    TypefacePickerRow(
      selectedFont = state.selectedFont,
      includeMatchApp = true,
      matchAppFont = state.appFont,
      contentPadding = TypefaceRowPadding,
      onFontSelect = actions.onFontChange,
    )

    Spacer(Modifier.requiredHeight(8.dp))

    FontScaleSlider(
      value = state.fontScaleFactor,
      valueRange = 0.8f..2f,
      steps = 11,
      horizontalPadding = 28.dp,
      onValueChange = actions.onFontScaleFactorChange,
    )

    FontLineHeightStepper(
      defaultValue = state.fontLineHeightFactor,
      onValueChange = actions.onFontLineHeightFactorChange,
    )

    FocusReadingToggleRow(
      checked = state.focusReadingEnabled,
      onCheckedChange = actions.onFocusReadingChange,
    )
  }
}

@Composable
private fun FocusReadingToggleRow(
  checked: Boolean,
  onCheckedChange: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable { onCheckedChange(!checked) }
        .padding(horizontal = 28.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      modifier = Modifier.requiredSize(20.dp),
      imageVector = TwineIcons.Visibility,
      contentDescription = null,
      tint = AppTheme.colorScheme.onSurface,
    )

    Text(
      text = stringResource(Res.string.readerCustomisationsFocusReading),
      style = MaterialTheme.typography.titleMedium,
      color = AppTheme.colorScheme.onSurface,
      modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
    )

    Switch(checked = checked, onCheckedChange = onCheckedChange)
  }
}

@Composable
private fun FontLineHeightStepper(
  defaultValue: Float,
  modifier: Modifier = Modifier,
  onValueChange: (Float) -> Unit,
) {
  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 28.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      modifier = Modifier.requiredSize(20.dp),
      imageVector = TwineIcons.FormatLineSpacing,
      contentDescription = null,
      tint = AppTheme.colorScheme.onSurface,
    )

    Slider(
      modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp),
      value = defaultValue,
      valueRange = 1f..2f,
      steps = 9,
      onValueChange = onValueChange,
    )

    Text(
      modifier = Modifier.requiredWidthIn(min = 40.dp),
      text = defaultValue.roundToDecimals(1).toString(),
      maxLines = 1,
      textAlign = TextAlign.End,
      style = MaterialTheme.typography.labelLarge,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun CustomisationsTypefaceHeader() {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      modifier = Modifier.requiredSize(20.dp),
      imageVector = TwineIcons.CustomTypography,
      contentDescription = null,
      tint = AppTheme.colorScheme.onSurface,
    )

    Text(
      text = stringResource(Res.string.readerCustomisationsTypeface),
      style = MaterialTheme.typography.titleMedium,
      color = AppTheme.colorScheme.onSurface,
      modifier = Modifier.padding(16.dp),
    )
  }
}

@Composable
private fun ColorSchemeHeader() {
  Row(
    modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Icon(
      modifier = Modifier.requiredSize(20.dp),
      imageVector = TwineIcons.Palette,
      contentDescription = null,
      tint = AppTheme.colorScheme.onSurface,
    )

    Text(
      text = stringResource(Res.string.themeVariantColorScheme),
      style = MaterialTheme.typography.titleMedium,
      color = AppTheme.colorScheme.onSurface,
      modifier = Modifier.padding(16.dp),
    )
  }
}

private fun Float.roundToDecimals(decimals: Int): Float {
  var dotAt = 1
  repeat(decimals) { dotAt *= 10 }
  val roundedValue = (this * dotAt).roundToInt()
  return (roundedValue / dotAt) + (roundedValue % dotAt).toFloat() / dotAt
}

private val ThemeVariantRowPadding = PaddingValues(horizontal = 28.dp, vertical = 8.dp)
private val TypefaceRowPadding =
  PaddingValues(start = 28.dp, top = 8.dp, end = 28.dp, bottom = 16.dp)

@Preview(locale = "en", device = "spec:width=412dp,height=500dp,dpi=420")
@Composable
private fun ReaderCustomizationsThemePickerPreview() {
  val previewSystemScheme: (Boolean) -> AppColorScheme = remember {
    val light =
      AppColorScheme(
        TwineDynamicColors.calculateColorScheme(
          seedColor = Color(0xFF4C7EEB),
          useDarkTheme = false,
          scheme = TwineDynamicColors.Scheme.TonalSpot,
        )
      )
    val dark =
      AppColorScheme(
        TwineDynamicColors.calculateColorScheme(
          seedColor = Color(0xFF4C7EEB),
          useDarkTheme = true,
          scheme = TwineDynamicColors.Scheme.TonalSpot,
        )
      )
    val provider: (Boolean) -> AppColorScheme = { isDark -> if (isDark) dark else light }
    provider
  }

  CompositionLocalProvider(LocalPreviewSystemDynamicColorScheme provides previewSystemScheme) {
    AppTheme(useDarkTheme = true) {
      ReaderCustomizationsContent(
        state =
          ReaderCustomizationsState(
            selectedFont = null,
            appFont = AppFont.Outfit,
            selectedThemeVariant = ThemeVariant.Dynamic,
            fontScaleFactor = 1f,
            fontLineHeightFactor = 1.2f,
            focusReadingEnabled = false,
            isSubscribed = false,
          ),
        actions =
          ReaderCustomizationsActions(
            onFontChange = {},
            onThemeVariantChange = {},
            onFontScaleFactorChange = {},
            onFontLineHeightFactorChange = {},
            onFocusReadingChange = {},
          ),
        isParentThemeDark = true,
        availableVariants = ThemeVariant.entries,
      )
    }
  }
}
