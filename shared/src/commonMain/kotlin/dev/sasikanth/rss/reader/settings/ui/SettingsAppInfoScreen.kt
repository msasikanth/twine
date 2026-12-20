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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.items.AboutItem
import dev.sasikanth.rss.reader.settings.ui.items.DeleteAppDataConfirmationDialog
import dev.sasikanth.rss.reader.settings.ui.items.DeleteAppDataSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.ReportIssueSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.SettingItem
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.changelogTitle
import twine.shared.generated.resources.settingsAppInfoAndFeedback
import twine.shared.generated.resources.settingsDangerZone
import twine.shared.generated.resources.settingsVersion

@Composable
internal fun SettingsAppInfoScreen(
  viewModel: SettingsViewModel,
  goBack: () -> Unit,
  openAbout: () -> Unit,
  openChangelog: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()

  SettingsAppInfoContent(
    state = state,
    dispatch = viewModel::dispatch,
    goBack = goBack,
    openAbout = openAbout,
    openChangelog = openChangelog,
    modifier = modifier,
    showNavigationIcon = showNavigationIcon,
  )
}

@Composable
private fun SettingsAppInfoContent(
  state: SettingsState,
  dispatch: (SettingsEvent) -> Unit,
  goBack: () -> Unit,
  openAbout: () -> Unit,
  openChangelog: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val coroutineScope = rememberCoroutineScope()
  val layoutDirection = LocalLayoutDirection.current
  val linkHandler = LocalLinkHandler.current
  var showDeleteAppDataConfirmation by remember { mutableStateOf(false) }

  if (showDeleteAppDataConfirmation) {
    DeleteAppDataConfirmationDialog(
      onConfirm = {
        showDeleteAppDataConfirmation = false
        dispatch(SettingsEvent.DeleteAppData)
      },
      onDismiss = { showDeleteAppDataConfirmation = false },
    )
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.settingsAppInfoAndFeedback),
        onBackClick = goBack,
        showNavigationIcon = showNavigationIcon,
      )
    },
    content = { padding ->
      val listState = rememberLazyListState()
      Box(modifier = Modifier.fillMaxSize()) {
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
          item {
            SettingItem(
              title = stringResource(Res.string.changelogTitle),
              subtitle =
                stringResource(
                  Res.string.settingsVersion,
                  state.appInfo.versionName,
                  state.appInfo.versionCode,
                ),
              onClick = openChangelog,
            )
          }

          item {
            ReportIssueSettingItem(
              appInfo = state.appInfo,
              onClick = {
                coroutineScope.launch { linkHandler.openLink(Constants.REPORT_ISSUE_LINK) }
              },
            )
          }

          item { SettingsDivider() }

          item { AboutItem { openAbout() } }

          item { SubHeader(stringResource(Res.string.settingsDangerZone)) }

          item { DeleteAppDataSettingItem(onClick = { showDeleteAppDataConfirmation = true }) }
        }

        VerticalScrollbar(
          listState = listState,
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

@Preview(locale = "en")
@Composable
private fun SettingsAppInfoPreview() {
  AppTheme {
    SettingsAppInfoContent(
      state =
        SettingsState.default(
          appInfo =
            AppInfo(
              versionCode = 1,
              versionName = "1.0.0",
              isDebugBuild = true,
              isFoss = false,
              isGoogleDriveSupported = true,
              cachePath = { "" },
              platform = AppPlatform.Android,
            )
        ),
      dispatch = {},
      goBack = {},
      openAbout = {},
      openChangelog = {},
    )
  }
}
