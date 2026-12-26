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

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AppFont

@Immutable
internal data class ReaderCustomizationsState(
  val selectedFont: AppFont?,
  val appFont: AppFont,
  val selectedThemeVariant: ThemeVariant,
  val fontScaleFactor: Float,
  val fontLineHeightFactor: Float,
  val isSubscribed: Boolean,
)

@Immutable
internal data class ReaderCustomizationsActions(
  val onFontChange: (AppFont?) -> Unit,
  val onThemeVariantChange: (ThemeVariant) -> Unit,
  val onFontScaleFactorChange: (Float) -> Unit,
  val onFontLineHeightFactorChange: (Float) -> Unit,
)

@Immutable
internal data class ReaderPanelNavigationActions(
  val onOpenInBrowser: () -> Unit,
  val onToggleFullArticle: () -> Unit,
  val onWatchVideo: () -> Unit,
  val onOpenSettings: () -> Unit,
  val onOpenPlayer: (targetPostId: String) -> Unit,
  val onOpenSleepTimer: (targetPostId: String, openedFromPlayer: Boolean) -> Unit,
  val onCollapsePanel: () -> Unit,
)
