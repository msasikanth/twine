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
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.metadata
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.bazqux.ui.BAZQUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.debug.DebugSettingsViewModel
import dev.sasikanth.rss.reader.debug.ui.DebugSettingsScreen
import dev.sasikanth.rss.reader.freshrss.ui.FRESH_RSS_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.miniflux.ui.MINIFLUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.nextcloudnews.ui.NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.SettingsAppInfoScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsAppearanceScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsBehaviorScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsDataScreen
import dev.sasikanth.rss.reader.settings.ui.SettingsServicesScreen
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsAppearanceScreen(
  settingsViewModel: () -> SettingsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsAppearance>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsAppearanceScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openPaywall = { navigator.navigate(Screen.Paywall) },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsBehaviorScreen(
  settingsViewModel: () -> SettingsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsBehavior>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsBehaviorScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openBlockedWords = { navigator.navigate(Screen.BlockedWords()) },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsServicesScreen(
  settingsViewModel: () -> SettingsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsServices>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value

    LaunchedEffect(viewModel, navigator) {
      listOf(
          FRESH_RSS_LOGIN_SUCCESS_KEY,
          MINIFLUX_LOGIN_SUCCESS_KEY,
          BAZQUX_LOGIN_SUCCESS_KEY,
          NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY,
        )
        .forEach { key ->
          navigator
            .result(key)
            .filter { it }
            .onEach {
              navigator.consumeResult(key)
              viewModel.dispatch(SettingsEvent.TriggerSync)
            }
            .launchIn(this)
        }
    }

    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsServicesScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openPaywall = { navigator.navigate(Screen.Paywall) },
        openFreshRssLogin = { navigator.navigate(Screen.FreshRssLogin) },
        openMinifluxLogin = { navigator.navigate(Screen.MinifluxLogin) },
        openBazQuxLogin = { navigator.navigate(Screen.BazQuxLogin) },
        openNextcloudNewsLogin = { navigator.navigate(Screen.NextcloudNewsLogin) },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsDataScreen(
  settingsViewModel: () -> SettingsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsData>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsDataScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openPaywall = { navigator.navigate(Screen.Paywall) },
        openDownloads = { navigator.navigate(Screen.Downloads) },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsAppInfoScreen(
  settingsViewModel: () -> SettingsViewModel,
  openChangelog: () -> Unit,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsAppInfo>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { settingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      SettingsAppInfoScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openChangelog = openChangelog,
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.settingsDebugScreen(
  debugSettingsViewModel: () -> DebugSettingsViewModel,
  openChangelog: () -> Unit,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.SettingsDebug>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { debugSettingsViewModel() }
    val twoPaneActive = isTwoPane.value
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = twoPaneActive,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      DebugSettingsScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        openPaywall = { navigator.navigate(Screen.Paywall) },
        openChangelog = openChangelog,
        navigateToOnboarding = { navigator.navigateToOnboarding() },
        showNavigationIcon = !twoPaneActive,
      )
    }
  }
}
