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
package dev.sasikanth.rss.reader.settings.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.billing.SubscriptionResult
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.resources.icons.Appearance
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Behaviors
import dev.sasikanth.rss.reader.resources.icons.Info
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.Storage
import dev.sasikanth.rss.reader.resources.icons.Sync
import dev.sasikanth.rss.reader.resources.icons.Tune
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.items.SettingsNavigationItem
import dev.sasikanth.rss.reader.settings.ui.items.TwinePremiumBanner
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.settings
import twine.shared.generated.resources.settingsAboutScreenSubtitle
import twine.shared.generated.resources.settingsAboutTitle
import twine.shared.generated.resources.settingsAppearanceAndLayout
import twine.shared.generated.resources.settingsAppearanceSubtitle
import twine.shared.generated.resources.settingsDataAndStorage
import twine.shared.generated.resources.settingsDataAndStorageSubtitle
import twine.shared.generated.resources.settingsReadingAndBehavior
import twine.shared.generated.resources.settingsReadingAndBehaviorSubtitle
import twine.shared.generated.resources.settingsSyncAndNotifications
import twine.shared.generated.resources.settingsSyncAndNotificationsSubtitle

@Composable
internal fun SettingsScreen(
  viewModel: SettingsViewModel,
  goBack: () -> Unit,
  openAppearanceSettings: () -> Unit,
  openBehaviorSettings: () -> Unit,
  openServicesSettings: () -> Unit,
  openDataSettings: () -> Unit,
  openAppInfoSettings: () -> Unit,
  openDebugSettings: () -> Unit,
  openPaywall: () -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  selectedSection: SettingsSection? = null,
  isTwoPane: Boolean = false,
  canAutoSelectInitialSection: Boolean = false,
  onAutoSelectInitialSection: () -> Unit = {},
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val currentOpenPaywall by rememberUpdatedState(openPaywall)

  LaunchedEffect(state.openPaywall) {
    if (state.openPaywall) {
      currentOpenPaywall()
      viewModel.dispatch(SettingsEvent.MarkOpenPaywallAsDone)
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.dispatch(SettingsEvent.LoadSubscriptionStatus)
  }

  SettingsContent(
    state = state,
    goBack = goBack,
    openAppearanceSettings = openAppearanceSettings,
    openBehaviorSettings = openBehaviorSettings,
    openServicesSettings = openServicesSettings,
    openDataSettings = openDataSettings,
    openAppInfoSettings = openAppInfoSettings,
    openDebugSettings = openDebugSettings,
    openPaywall = openPaywall,
    modifier = modifier,
    useMenuIcon = useMenuIcon,
    isDrawerOpen = isDrawerOpen,
    selectedSection = selectedSection,
    isTwoPane = isTwoPane,
    canAutoSelectInitialSection = canAutoSelectInitialSection,
    onAutoSelectInitialSection = onAutoSelectInitialSection,
  )
}

@Composable
private fun SettingsContent(
  state: SettingsState,
  goBack: () -> Unit,
  openAppearanceSettings: () -> Unit,
  openBehaviorSettings: () -> Unit,
  openServicesSettings: () -> Unit,
  openDataSettings: () -> Unit,
  openAppInfoSettings: () -> Unit,
  openDebugSettings: () -> Unit,
  openPaywall: () -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  selectedSection: SettingsSection? = null,
  isTwoPane: Boolean = false,
  canAutoSelectInitialSection: Boolean = false,
  onAutoSelectInitialSection: () -> Unit = {},
) {
  val layoutDirection = LocalLayoutDirection.current
  val listState = rememberLazyListState()
  val horizontalPadding = if (isTwoPane) 0.dp else settingsItemHorizontalPadding
  val currentOnAutoSelectInitialSection by rememberUpdatedState(onAutoSelectInitialSection)

  LaunchedEffect(canAutoSelectInitialSection) {
    if (canAutoSelectInitialSection) {
      currentOnAutoSelectInitialSection()
    }
  }
  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.settings),
        onBackClick = goBack,
        navigationIcon =
          when {
            !useMenuIcon -> TwineIcons.ArrowBack
            isDrawerOpen -> TwineIcons.MenuOpen
            else -> TwineIcons.Menu
          },
        navigationIconLabel =
          stringResource(if (useMenuIcon) Res.string.moreMenuOptions else Res.string.buttonGoBack),
      )
    },
    content = { padding ->
      val scrollbarHoverState = rememberScrollbarHoverState()
      Box(modifier = Modifier.fillMaxSize().trackScrollbarHover(scrollbarHoverState)) {
        LazyColumn(
          state = listState,
          modifier =
            Modifier.fillMaxSize()
              .padding(top = padding.calculateTopPadding())
              .edgeToEdgeBottomFade(scrollableState = listState),
          contentPadding =
            PaddingValues(
              start = padding.calculateStartPadding(layoutDirection) + horizontalPadding,
              top = 8.dp,
              end = padding.calculateEndPadding(layoutDirection) + horizontalPadding,
              bottom = padding.calculateBottomPadding() + 80.dp,
            ),
        ) {
          item {
            SettingsNavigationItem(
              title = stringResource(Res.string.settingsAppearanceAndLayout),
              subtitle = stringResource(Res.string.settingsAppearanceSubtitle),
              icon = TwineIcons.Appearance,
              selected = isTwoPane && selectedSection == SettingsSection.Appearance,
              onClick = openAppearanceSettings,
            )
          }

          item {
            SettingsNavigationItem(
              title = stringResource(Res.string.settingsReadingAndBehavior),
              subtitle = stringResource(Res.string.settingsReadingAndBehaviorSubtitle),
              icon = TwineIcons.Behaviors,
              selected = isTwoPane && selectedSection == SettingsSection.Behavior,
              onClick = openBehaviorSettings,
            )
          }

          item {
            SettingsNavigationItem(
              title = stringResource(Res.string.settingsSyncAndNotifications),
              subtitle = stringResource(Res.string.settingsSyncAndNotificationsSubtitle),
              icon = TwineIcons.Sync,
              selected = isTwoPane && selectedSection == SettingsSection.Services,
              onClick = openServicesSettings,
            )
          }

          item {
            SettingsNavigationItem(
              title = stringResource(Res.string.settingsDataAndStorage),
              subtitle = stringResource(Res.string.settingsDataAndStorageSubtitle),
              icon = TwineIcons.Storage,
              selected = isTwoPane && selectedSection == SettingsSection.Data,
              onClick = openDataSettings,
            )
          }

          item {
            SettingsNavigationItem(
              title = stringResource(Res.string.settingsAboutTitle),
              subtitle = stringResource(Res.string.settingsAboutScreenSubtitle),
              icon = TwineIcons.Info,
              selected = isTwoPane && selectedSection == SettingsSection.AppInfo,
              onClick = openAppInfoSettings,
            )
          }

          if (state.appInfo.isDebugBuild) {
            item {
              SettingsNavigationItem(
                title = "Developer Settings",
                subtitle = "FPS overlay, caches, sync & diagnostics",
                icon = TwineIcons.Tune,
                selected = isTwoPane && selectedSection == SettingsSection.Debug,
                onClick = openDebugSettings,
              )
            }
          }

          item {
            if (!state.appInfo.isFoss && state.subscriptionResult != null) {
              SettingsDivider(horizontalInsets = 24.dp)
            }
          }

          item {
            AnimatedVisibility(
              visible = !state.appInfo.isFoss && state.subscriptionResult != null,
              enter =
                fadeIn(animationSpec = FloatingEnterEffectSpec) +
                  expandVertically(animationSpec = floatingSpatialSpring()),
              exit =
                fadeOut(animationSpec = FloatingExitEffectSpec) +
                  shrinkVertically(animationSpec = floatingSpatialSpring()),
            ) {
              TwinePremiumBanner(
                modifier = Modifier.animateItem(),
                subscriptionResult = state.subscriptionResult,
                onClick = { openPaywall() },
              )
            }
          }
        }

        VerticalScrollbar(
          listState = listState,
          hoverState = scrollbarHoverState,
          modifier =
            Modifier.align(Alignment.CenterEnd)
              .fillMaxHeight()
              .padding(
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 8.dp,
                end = 4.dp,
              ),
        )
      }
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  )
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun SettingsPreview() {
  AppTheme {
    Surface(color = AppTheme.colorScheme.backdrop) {
      SettingsContent(
        state =
          SettingsState.default(
              appInfo =
                AppInfo(
                  versionCode = 120,
                  versionName = "3.15.0",
                  isDebugBuild = false,
                  isFoss = false,
                  isGoogleDriveSupported = true,
                  cachePath = { "" },
                  platform = AppPlatform.Android,
                )
            )
            .copy(subscriptionResult = SubscriptionResult.NotSubscribed),
        goBack = {},
        openAppearanceSettings = {},
        openBehaviorSettings = {},
        openServicesSettings = {},
        openDataSettings = {},
        openAppInfoSettings = {},
        openDebugSettings = {},
        openPaywall = {},
      )
    }
  }
}
