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

import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.PaneScaffoldDirective
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigation3.runtime.NavKey

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal fun calculateReaderPaneScaffoldDirective(
  baseDirective: PaneScaffoldDirective,
  windowWidth: Dp,
  listPaneWidth: Dp,
  minReaderPaneWidth: Dp,
  isReaderExpanded: Boolean,
  forceSinglePane: Boolean = false,
  partitionSpacerSize: Dp = baseDirective.horizontalPartitionSpacerSize,
): PaneScaffoldDirective {
  val requiredTwoPaneWidth = listPaneWidth + partitionSpacerSize + minReaderPaneWidth
  return when {
    isReaderExpanded || forceSinglePane ->
      baseDirective.copy(
        maxHorizontalPartitions = 1,
        horizontalPartitionSpacerSize = 0.dp,
        excludedBounds = emptyList(),
      )
    windowWidth < requiredTwoPaneWidth -> baseDirective.copy(maxHorizontalPartitions = 1)
    else -> baseDirective.copy(horizontalPartitionSpacerSize = partitionSpacerSize)
  }
}

internal fun isFloatingCanvasRoute(route: NavKey?): Boolean =
  when (route) {
    is Screen.Main,
    is Screen.Reader,
    is Screen.SettingsAppearance,
    is Screen.SettingsBehavior,
    is Screen.SettingsServices,
    is Screen.SettingsData,
    is Screen.SettingsAppInfo,
    is Screen.SettingsDebug,
    is Screen.BlockedWords,
    is Screen.Downloads -> true
    else -> false
  }

internal fun shouldUseListDetailForSinglePane(
  isDesktop: Boolean,
  isSplitCapableWindow: Boolean,
  isReaderExpanded: Boolean,
): Boolean {
  return isDesktop || isSplitCapableWindow || isReaderExpanded
}

internal fun calculateDefaultListPaneContentWidth(
  usableWindowWidth: Dp,
  hasInlineNavigation: Boolean,
): Dp {
  if (hasInlineNavigation) return 420.dp
  return (usableWindowWidth * 0.43f).coerceIn(360.dp, 420.dp)
}

internal fun calculateListPaneWidthRange(
  windowWidth: Dp,
  startSystemInset: Dp,
  endSystemInset: Dp,
  navigationPaneWidth: Dp,
  partitionSpacerSize: Dp,
  minListPaneContentWidth: Dp,
  minReaderPaneWidth: Dp,
): ClosedRange<Dp> {
  val min = startSystemInset + navigationPaneWidth + minListPaneContentWidth
  val max =
    (windowWidth - endSystemInset - partitionSpacerSize - minReaderPaneWidth).coerceAtLeast(min)
  return min..max
}

internal fun calculateReaderPaneWidth(
  windowWidth: Dp,
  partitionSpacerWidth: Dp,
  listPaneWidth: Dp,
  minReaderPaneWidth: Dp,
): Dp {
  return (windowWidth - partitionSpacerWidth - listPaneWidth).coerceAtLeast(minReaderPaneWidth)
}

internal fun calculateAnimatedFirstPaneWidthPx(
  drawerSlotWidthPx: Int,
  listPaneContentWidthPx: Int,
  minFirstPaneWidthPx: Int,
  maxFirstPaneWidthPx: Int,
): Int {
  val clampedMax = maxFirstPaneWidthPx.coerceAtLeast(minFirstPaneWidthPx)
  return (drawerSlotWidthPx + listPaneContentWidthPx).coerceIn(minFirstPaneWidthPx, clampedMax)
}
