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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.repository.BrowserType
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.items.AudioMarkAsReadThresholdSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.BlockedWordsSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.DefaultSourceSelectionSheet
import dev.sasikanth.rss.reader.settings.ui.items.DefaultSourceSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.MarkAsReadOnSettingItem
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.settingsAlwaysFetchSourceArticleSubtitle
import twine.shared.generated.resources.settingsAlwaysFetchSourceArticleTitle
import twine.shared.generated.resources.settingsBrowserTypeSubtitle
import twine.shared.generated.resources.settingsBrowserTypeTitle
import twine.shared.generated.resources.settingsConfirmMarkAllAsReadSubtitle
import twine.shared.generated.resources.settingsConfirmMarkAllAsReadTitle
import twine.shared.generated.resources.settingsHeaderBehaviour
import twine.shared.generated.resources.settingsHeaderFiltering
import twine.shared.generated.resources.settingsHeaderReadingAndBrowsing
import twine.shared.generated.resources.settingsKeepRunningInBackgroundSubtitle
import twine.shared.generated.resources.settingsKeepRunningInBackgroundTitle
import twine.shared.generated.resources.settingsPlayYouTubeInAppSubtitle
import twine.shared.generated.resources.settingsPlayYouTubeInAppTitle
import twine.shared.generated.resources.settingsReadingAndBehavior
import twine.shared.generated.resources.settingsShowReaderViewSubtitle
import twine.shared.generated.resources.settingsShowReaderViewTitle

@Composable
internal fun SettingsBehaviorScreen(
  viewModel: SettingsViewModel,
  goBack: () -> Unit,
  openBlockedWords: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()

  SettingsBehaviorContent(
    state = state,
    sources = { viewModel.sources },
    dispatch = viewModel::dispatch,
    goBack = goBack,
    openBlockedWords = openBlockedWords,
    modifier = modifier,
    showNavigationIcon = showNavigationIcon,
  )
}

@Composable
private fun SettingsBehaviorContent(
  state: SettingsState,
  sources: () -> Flow<PagingData<Source>>,
  dispatch: (SettingsEvent) -> Unit,
  goBack: () -> Unit,
  openBlockedWords: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val layoutDirection = LocalLayoutDirection.current
  var showDefaultSourcePicker by remember { mutableStateOf(false) }
  val sourceFlow = remember(sources) { sources() }
  val defaultSources = sourceFlow.collectAsLazyPagingItems()
  val defaultSourceListState = rememberLazyListState()
  val listState = rememberLazyListState()

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.settingsReadingAndBehavior),
        onBackClick = goBack,
        showNavigationIcon = showNavigationIcon,
      )
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
    content = { padding ->
      if (showDefaultSourcePicker) {
        DefaultSourceSelectionSheet(
          sources = sourceFlow,
          defaultSources = defaultSources,
          listState = defaultSourceListState,
          selectedSourceId = state.defaultSource?.id,
          onSourceSelect = { dispatch(SettingsEvent.OnDefaultSourceChanged(it)) },
          onDismiss = { showDefaultSourcePicker = false },
        )
      }

      val scrollbarHoverState = rememberScrollbarHoverState()
      Box(modifier = Modifier.fillMaxSize().trackScrollbarHover(scrollbarHoverState)) {
        LazyColumn(
          state = listState,
          modifier =
            Modifier.restrictContentWidth()
              .padding(top = padding.calculateTopPadding())
              .edgeToEdgeBottomFade(scrollableState = listState),
          contentPadding =
            PaddingValues(
              start = padding.calculateStartPadding(layoutDirection),
              top = 8.dp,
              end = padding.calculateEndPadding(layoutDirection),
              bottom = padding.calculateBottomPadding() + 80.dp,
            ),
        ) {
          item { SubHeader(text = stringResource(Res.string.settingsHeaderReadingAndBrowsing)) }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsShowReaderViewTitle),
              subtitle = stringResource(Res.string.settingsShowReaderViewSubtitle),
              checked = state.showReaderView,
              onValueChange = { newValue -> dispatch(SettingsEvent.ToggleShowReaderView(newValue)) },
            )
          }

          item {
            AnimatedVisibility(
              visible = state.showReaderView,
              enter =
                fadeIn(animationSpec = FloatingEnterEffectSpec) +
                  expandVertically(animationSpec = floatingSpatialSpring()),
              exit =
                fadeOut(animationSpec = FloatingExitEffectSpec) +
                  shrinkVertically(animationSpec = floatingSpatialSpring()),
            ) {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsAlwaysFetchSourceArticleTitle),
                subtitle = stringResource(Res.string.settingsAlwaysFetchSourceArticleSubtitle),
                checked = state.alwaysFetchSourceArticle,
                onValueChange = { newValue ->
                  dispatch(SettingsEvent.ToggleAlwaysFetchSourceArticle(newValue))
                },
              )
            }
          }

          if (platform !is Platform.Desktop) {
            item {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsBrowserTypeTitle),
                subtitle = stringResource(Res.string.settingsBrowserTypeSubtitle),
                checked = state.browserType == BrowserType.InApp,
                onValueChange = { useInAppBrowser ->
                  val newBrowserType =
                    if (useInAppBrowser) {
                      BrowserType.InApp
                    } else {
                      BrowserType.Default
                    }
                  dispatch(SettingsEvent.UpdateBrowserType(newBrowserType))
                },
              )
            }

            item {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsPlayYouTubeInAppTitle),
                subtitle = stringResource(Res.string.settingsPlayYouTubeInAppSubtitle),
                checked = state.playYouTubeVideosInApp,
                onValueChange = { newValue ->
                  dispatch(SettingsEvent.TogglePlayYouTubeVideosInApp(newValue))
                },
              )
            }
          }

          item { SubHeader(text = stringResource(Res.string.settingsHeaderBehaviour)) }

          item {
            DefaultSourceSettingItem(
              defaultSource = state.defaultSource,
              onClick = { showDefaultSourcePicker = true },
            )
          }

          item {
            MarkAsReadOnSettingItem(
              articleMarkAsReadOn = state.markAsReadOn,
              onMarkAsReadOnChange = { dispatch(SettingsEvent.MarkAsReadOnChanged(it)) },
            )
          }

          item {
            AudioMarkAsReadThresholdSettingItem(
              threshold = state.audioMarkAsReadThreshold,
              onThresholdChange = { dispatch(SettingsEvent.AudioMarkAsReadThresholdChanged(it)) },
            )
          }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsConfirmMarkAllAsReadTitle),
              subtitle = stringResource(Res.string.settingsConfirmMarkAllAsReadSubtitle),
              checked = state.confirmMarkAllAsRead,
              onValueChange = { newValue ->
                dispatch(SettingsEvent.ToggleConfirmMarkAllAsRead(newValue))
              },
            )
          }

          if (state.canCloseToTray) {
            item {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsKeepRunningInBackgroundTitle),
                subtitle = stringResource(Res.string.settingsKeepRunningInBackgroundSubtitle),
                checked = state.closeToTray,
                onValueChange = { newValue -> dispatch(SettingsEvent.ToggleCloseToTray(newValue)) },
              )
            }
          }

          item { SubHeader(text = stringResource(Res.string.settingsHeaderFiltering)) }

          item {
            BlockedWordsSettingItem(blockedWordsCount = state.blockedWordsCount) {
              openBlockedWords()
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
  )
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun SettingsBehaviorPreview() {
  AppTheme {
    Surface(color = AppTheme.colorScheme.backdrop) {
      SettingsBehaviorContent(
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
            .copy(blockedWordsCount = 3),
        sources = { emptyFlow() },
        dispatch = {},
        goBack = {},
        openBlockedWords = {},
      )
    }
  }
}
