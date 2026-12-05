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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.FontScaleSlider
import dev.sasikanth.rss.reader.components.ThemeVariantIconButton
import dev.sasikanth.rss.reader.components.TypefacePickerRow
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.data.repository.isDynamicThemeSupported
import dev.sasikanth.rss.reader.resources.icons.CustomTypography
import dev.sasikanth.rss.reader.resources.icons.FormatLineSpacing
import dev.sasikanth.rss.reader.resources.icons.Palette
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.readerCustomisationsTypeface
import twine.shared.generated.resources.themeVariantColorScheme

private val CustomizationsPillShape = RoundedCornerShape(50)
private val ThemeVariantRowPadding = PaddingValues(horizontal = 28.dp, vertical = 8.dp)
private val TypefaceRowPadding =
  PaddingValues(start = 28.dp, top = 8.dp, end = 28.dp, bottom = 16.dp)

@Composable
internal fun ReaderCustomizationsContent(
  selectedFont: AppFont?,
  appFont: AppFont,
  selectedThemeVariant: ThemeVariant,
  fontScaleFactor: Float,
  fontLineHeightFactor: Float,
  isSubscribed: Boolean,
  isParentThemeDark: Boolean,
  onFontChange: (AppFont?) -> Unit,
  onThemeVariantChange: (ThemeVariant) -> Unit,
  onFontScaleFactorChange: (Float) -> Unit,
  onFontLineHeightFactorChange: (Float) -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .drawBehind { drawRect(colorScheme.bottomSheet) }
        .padding(vertical = 16.dp)
  ) {
    ColorSchemeHeader()

    val availableThemeVariants = remember {
      ThemeVariant.entries.filter { it != ThemeVariant.Dynamic || isDynamicThemeSupported }
    }
    val themeVariantListState =
      rememberLazyListState(
        initialFirstVisibleItemIndex =
          availableThemeVariants.indexOf(selectedThemeVariant).coerceAtLeast(0)
      )

    LazyRow(
      state = themeVariantListState,
      contentPadding = ThemeVariantRowPadding,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.Top,
    ) {
      items(items = availableThemeVariants, key = { it.name }, contentType = { "theme-variant" }) {
        themeVariant ->
        ThemeVariantIconButton(
          themeVariant = themeVariant,
          selected = themeVariant == selectedThemeVariant,
          isSubscribed = isSubscribed,
          useDarkTheme = isParentThemeDark,
          showLabel = true,
          onClick = { onThemeVariantChange(themeVariant) },
        )
      }
    }

    CustomisationsTypefaceHeader()

    TypefacePickerRow(
      selectedFont = selectedFont,
      isSubscribed = isSubscribed,
      includeMatchApp = true,
      matchAppFont = appFont,
      contentPadding = TypefaceRowPadding,
      onFontSelected = onFontChange,
    )

    Spacer(Modifier.requiredHeight(8.dp))

    FontScaleSlider(
      value = fontScaleFactor,
      valueRange = 0.8f..2f,
      steps = 11,
      horizontalPadding = 28.dp,
      onValueChange = onFontScaleFactorChange,
    )

    FontLineHeightStepper(
      defaultValue = fontLineHeightFactor,
      onValueChange = { onFontLineHeightFactorChange(it) },
    )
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

    val sliderColors =
      SliderDefaults.colors(
        activeTrackColor = AppTheme.colorScheme.primary,
        inactiveTickColor = AppTheme.colorScheme.inverseSurface,
        inactiveTrackColor = AppTheme.colorScheme.surfaceContainerHigh,
      )
    val sliderState = rememberSliderState(value = defaultValue, steps = 9, trackRange = 1f..2f)
    sliderState.value = defaultValue

    Slider(
      modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 8.dp),
      state = sliderState,
      onValueChange = onValueChange,
      thumb = {
        Box(
          modifier =
            Modifier.requiredSize(24.dp)
              .shadow(elevation = 2.dp, shape = CustomizationsPillShape)
              .background(AppTheme.colorScheme.inverseSurface, CustomizationsPillShape)
              .border(1.dp, AppTheme.colorScheme.secondary, CustomizationsPillShape)
        )
      },
      track = {
        SliderDefaults.Track(sliderState = it, thumbTrackGapSize = 0.dp, colors = sliderColors)
      },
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
