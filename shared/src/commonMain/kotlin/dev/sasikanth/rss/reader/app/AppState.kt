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

package dev.sasikanth.rss.reader.app

import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.data.repository.AppThemeMode
import dev.sasikanth.rss.reader.ui.EInkModeState

data class AppState(
  val appThemeMode: AppThemeMode,
  val useAmoled: Boolean,
  val themeVariant: ThemeVariant,
  val showReaderView: Boolean,
  val blockImages: Boolean,
  val showChangelog: Boolean,
  val showChangelogPricingBanner: Boolean = false,
  val versionName: String,
  val platform: AppPlatform = AppPlatform.Android,
  val appFont: AppFont = AppFont.Outfit,
  val appFontScaleFactor: Float = 1f,
  val readerFont: AppFont? = null,
  val readerFontScaleFactor: Float = 1f,
  val readerLineHeightScaleFactor: Float = 1f,
  val readerFocusReadingEnabled: Boolean = false,
  val showFpsOverlay: Boolean = false,
  val showWindowSizeOverlay: Boolean = false,
  val eInkMode: EInkModeState = EInkModeState.Disabled,
) {

  companion object {
    val DEFAULT =
      AppState(
        appThemeMode = AppThemeMode.Auto,
        useAmoled = false,
        themeVariant = ThemeVariant.Dynamic,
        showReaderView = true,
        blockImages = false,
        showChangelog = false,
        versionName = "",
        showFpsOverlay = false,
        showWindowSizeOverlay = false,
      )
  }
}
