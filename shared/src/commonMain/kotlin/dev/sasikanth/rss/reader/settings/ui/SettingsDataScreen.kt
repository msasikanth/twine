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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.components.AlertDialog
import dev.sasikanth.rss.reader.components.AnnotationsExportSheet
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadsSummary
import dev.sasikanth.rss.reader.data.opml.OpmlResult
import dev.sasikanth.rss.reader.data.repository.Period
import dev.sasikanth.rss.reader.media.tts.ArticleTtsModelState
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.items.DeleteAppDataConfirmationDialog
import dev.sasikanth.rss.reader.settings.ui.items.DeleteAppDataSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.OPMLSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.OpmlFeedSelectionSheet
import dev.sasikanth.rss.reader.settings.ui.items.PostsDeletionPeriodSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.SettingItem
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.utils.formatFileSize
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.articleTtsDownloadAction
import twine.shared.generated.resources.articleTtsDownloadFailed
import twine.shared.generated.resources.articleTtsDownloading
import twine.shared.generated.resources.articleTtsExtracting
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.downloadsEpisodeCount
import twine.shared.generated.resources.downloadsSectionActive
import twine.shared.generated.resources.highlightsArticleCount
import twine.shared.generated.resources.highlightsExport
import twine.shared.generated.resources.highlightsExportFailed
import twine.shared.generated.resources.highlightsExportSuccess
import twine.shared.generated.resources.remove
import twine.shared.generated.resources.retryDownload
import twine.shared.generated.resources.settingsArticleVoiceNotDownloaded
import twine.shared.generated.resources.settingsArticleVoiceReady
import twine.shared.generated.resources.settingsArticleVoiceRemoveMessage
import twine.shared.generated.resources.settingsArticleVoiceRemoveTitle
import twine.shared.generated.resources.settingsArticleVoiceTitle
import twine.shared.generated.resources.settingsAutoDeletePlayedDownloadsTitle
import twine.shared.generated.resources.settingsBlockImagesSubtitle
import twine.shared.generated.resources.settingsBlockImagesTitle
import twine.shared.generated.resources.settingsDangerZone
import twine.shared.generated.resources.settingsDataAndStorage
import twine.shared.generated.resources.settingsDownloadFullContentSubtitle
import twine.shared.generated.resources.settingsDownloadFullContentTitle
import twine.shared.generated.resources.settingsDownloadedAudioEmpty
import twine.shared.generated.resources.settingsDownloadedAudioSummary
import twine.shared.generated.resources.settingsDownloadedAudioTitle
import twine.shared.generated.resources.settingsFreeFeedLimitReached
import twine.shared.generated.resources.settingsHeaderBackupAndImport
import twine.shared.generated.resources.settingsHeaderOfflineAndData
import twine.shared.generated.resources.settingsHeaderStorage
import twine.shared.generated.resources.settingsHighlightsExportTitle
import twine.shared.generated.resources.settingsUpgradeToPremium

@Composable
internal fun SettingsDataScreen(
  viewModel: SettingsViewModel,
  goBack: () -> Unit,
  openPaywall: () -> Unit,
  openDownloads: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val freeFeedLimitReachedString = stringResource(Res.string.settingsFreeFeedLimitReached)
  val upgradeToPremiumString = stringResource(Res.string.settingsUpgradeToPremium)
  val highlightsExportSuccessString = stringResource(Res.string.highlightsExportSuccess)
  val highlightsExportFailedString = stringResource(Res.string.highlightsExportFailed)

  LaunchedEffect(state.highlightsExportSucceeded) {
    val succeeded = state.highlightsExportSucceeded ?: return@LaunchedEffect
    viewModel.dispatch(SettingsEvent.MarkHighlightsExportFeedbackDone)
    snackbarHostState.showSnackbar(
      if (succeeded) highlightsExportSuccessString else highlightsExportFailedString
    )
  }

  LaunchedEffect(state.openPaywall) {
    if (state.openPaywall) {
      openPaywall()
      viewModel.dispatch(SettingsEvent.MarkOpenPaywallAsDone)
    }
  }

  LaunchedEffect(state.showFreeFeedLimitWarning) {
    if (state.showFreeFeedLimitWarning) {
      viewModel.dispatch(SettingsEvent.MarkFreeFeedLimitWarningAsDone)
      val result =
        snackbarHostState.showSnackbar(
          message = freeFeedLimitReachedString,
          actionLabel = upgradeToPremiumString,
        )
      if (result == SnackbarResult.ActionPerformed) {
        openPaywall()
      }
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.dispatch(SettingsEvent.LoadSubscriptionStatus)
  }

  SettingsDataContent(
    state = state,
    dispatch = viewModel::dispatch,
    snackbarHostState = snackbarHostState,
    goBack = goBack,
    openPaywall = openPaywall,
    openDownloads = openDownloads,
    modifier = modifier,
    showNavigationIcon = showNavigationIcon,
  )
}

@Composable
private fun SettingsDataContent(
  state: SettingsState,
  dispatch: (SettingsEvent) -> Unit,
  snackbarHostState: SnackbarHostState,
  goBack: () -> Unit,
  openPaywall: () -> Unit,
  openDownloads: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val layoutDirection = LocalLayoutDirection.current
  var showRemoveArticleVoiceDialog by remember { mutableStateOf(false) }
  var showDeleteAppDataConfirmation by remember { mutableStateOf(false) }
  var showHighlightsExportSheet by remember { mutableStateOf(false) }

  if (showHighlightsExportSheet) {
    AnnotationsExportSheet(
      selectedFormat = state.markdownExportFormat,
      onFormatChange = { dispatch(SettingsEvent.UpdateMarkdownExportFormat(it)) },
      onExport = { format, asZip ->
        dispatch(SettingsEvent.ExportAllHighlights(format = format, asZip = asZip))
      },
      onDismiss = { showHighlightsExportSheet = false },
    )
  }

  if (showRemoveArticleVoiceDialog) {
    AlertDialog(
      title = stringResource(Res.string.settingsArticleVoiceRemoveTitle),
      text = stringResource(Res.string.settingsArticleVoiceRemoveMessage),
      confirmText = stringResource(Res.string.remove),
      dismissText = stringResource(Res.string.buttonCancel),
      onConfirm = {
        showRemoveArticleVoiceDialog = false
        dispatch(SettingsEvent.DeleteArticleTtsModel)
      },
      onDismiss = { showRemoveArticleVoiceDialog = false },
    )
  }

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
        title = stringResource(Res.string.settingsDataAndStorage),
        onBackClick = goBack,
        showNavigationIcon = showNavigationIcon,
      )
    },
    snackbarHost = {
      SnackbarHost(hostState = snackbarHostState) { snackbarData ->
        Snackbar(
          modifier = Modifier.padding(12.dp),
          content = {
            Text(
              text = snackbarData.visuals.message,
              maxLines = 4,
              overflow = TextOverflow.Ellipsis,
            )
          },
          action = {
            snackbarData.visuals.actionLabel?.let { actionLabel ->
              TextButton(
                onClick = { snackbarHostState.currentSnackbarData?.performAction() },
                colors =
                  ButtonDefaults.textButtonColors(contentColor = AppTheme.colorScheme.primary),
                shape = MaterialTheme.shapes.medium,
              ) {
                Text(text = actionLabel, style = MaterialTheme.typography.labelLarge)
              }
            }
          },
          containerColor = AppTheme.colorScheme.inverseSurface,
          contentColor = AppTheme.colorScheme.inverseOnSurface,
        )
      }
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
    content = { padding ->
      if (state.opmlFeedsToSelect != null) {
        OpmlFeedSelectionSheet(
          feeds = state.opmlFeedsToSelect,
          selectionLimit = state.opmlFeedSelectionLimit,
          onFeedsSelected = { dispatch(SettingsEvent.OnOpmlFeedsSelected(it)) },
          onDismiss = { dispatch(SettingsEvent.ClearOpmlFeedsToSelect) },
          onUpgradeClick = openPaywall,
        )
      }

      val listState = rememberLazyListState()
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
          item { SubHeader(text = stringResource(Res.string.settingsHeaderBackupAndImport)) }

          item {
            OPMLSettingItem(
              opmlResult = state.opmlResult,
              onImportClicked = { dispatch(SettingsEvent.ImportOpmlClicked) },
              onExportClicked = { dispatch(SettingsEvent.ExportOpmlClicked) },
              onCancelClicked = { dispatch(SettingsEvent.CancelOpmlImportOrExport) },
            )
          }

          item {
            val hasAnnotations = state.annotatedPostsCount > 0
            SettingItem(
              title = stringResource(Res.string.settingsHighlightsExportTitle),
              subtitle =
                if (hasAnnotations) {
                  pluralStringResource(
                    Res.plurals.highlightsArticleCount,
                    state.annotatedPostsCount,
                    state.annotatedPostsCount,
                  )
                } else {
                  null
                },
              enabled = hasAnnotations,
              action = {
                TranslucentButton(
                  text = stringResource(Res.string.highlightsExport),
                  enabled = hasAnnotations,
                  onClick = { showHighlightsExportSheet = true },
                )
              },
              onClick = { showHighlightsExportSheet = true },
            )
          }

          item { SubHeader(text = stringResource(Res.string.settingsHeaderOfflineAndData)) }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsDownloadFullContentTitle),
              subtitle = stringResource(Res.string.settingsDownloadFullContentSubtitle),
              checked = state.downloadFullContent,
              onValueChanged = { newValue ->
                dispatch(SettingsEvent.ToggleDownloadFullContent(newValue))
              },
            )
          }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsBlockImagesTitle),
              subtitle = stringResource(Res.string.settingsBlockImagesSubtitle),
              checked = state.blockImages,
              onValueChanged = { newValue -> dispatch(SettingsEvent.ToggleBlockImages(newValue)) },
            )
          }

          item { SubHeader(text = stringResource(Res.string.settingsHeaderStorage)) }

          item {
            PostsDeletionPeriodSettingItem(
              postsDeletionPeriod = state.postsDeletionPeriod,
              onValueChanged = { newValue ->
                dispatch(SettingsEvent.PostsDeletionPeriodChanged(newValue))
              },
            )
          }

          item {
            val summary = state.audioDownloadsSummary
            val subtitle =
              when {
                summary.completedCount > 0 ->
                  stringResource(
                    Res.string.settingsDownloadedAudioSummary,
                    pluralStringResource(
                      Res.plurals.downloadsEpisodeCount,
                      summary.completedCount,
                      summary.completedCount,
                    ),
                    formatFileSize(summary.totalBytes),
                  )
                summary.activeCount > 0 -> stringResource(Res.string.downloadsSectionActive)
                else -> stringResource(Res.string.settingsDownloadedAudioEmpty)
              }
            SettingItem(
              title = stringResource(Res.string.settingsDownloadedAudioTitle),
              subtitle = subtitle,
              action = {
                Icon(
                  imageVector = TwineIcons.ArrowDown,
                  contentDescription = null,
                  tint = AppTheme.colorScheme.onSurfaceVariant,
                  modifier =
                    Modifier.size(20.dp).graphicsLayer {
                      rotationZ = if (layoutDirection == LayoutDirection.Rtl) 90f else -90f
                    },
                )
              },
              onClick = openDownloads,
            )
          }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsAutoDeletePlayedDownloadsTitle),
              checked = state.autoDeletePlayedAudioDownloads,
              onValueChanged = { newValue ->
                dispatch(SettingsEvent.ToggleAutoDeletePlayedAudioDownloads(newValue))
              },
            )
          }

          if (state.isArticleTtsSupported) {
            item {
              val modelState = state.articleTtsModelState
              val subtitle =
                when (modelState) {
                  is ArticleTtsModelState.Ready ->
                    stringResource(
                      Res.string.settingsArticleVoiceReady,
                      state.articleTtsModelDisplayName,
                      formatFileSize(modelState.sizeBytes),
                    )
                  is ArticleTtsModelState.Downloading ->
                    if (modelState.isExtracting) {
                      stringResource(Res.string.articleTtsExtracting)
                    } else {
                      stringResource(
                        Res.string.articleTtsDownloading,
                        formatFileSize(modelState.downloadedBytes),
                        formatFileSize(
                          modelState.totalBytes ?: state.articleTtsEstimatedDownloadBytes
                        ),
                      )
                    }
                  is ArticleTtsModelState.Error ->
                    modelState.message ?: stringResource(Res.string.articleTtsDownloadFailed)
                  else -> stringResource(Res.string.settingsArticleVoiceNotDownloaded)
                }

              SettingItem(
                title = stringResource(Res.string.settingsArticleVoiceTitle),
                subtitle = subtitle,
                action = {
                  when (modelState) {
                    is ArticleTtsModelState.Ready -> {
                      TextButton(onClick = { showRemoveArticleVoiceDialog = true }) {
                        Text(
                          text = stringResource(Res.string.remove),
                          color = AppTheme.colorScheme.error,
                        )
                      }
                    }
                    is ArticleTtsModelState.Downloading -> {
                      TextButton(
                        onClick = { dispatch(SettingsEvent.CancelArticleTtsModelDownload) }
                      ) {
                        Text(text = stringResource(Res.string.buttonCancel))
                      }
                    }
                    is ArticleTtsModelState.Error -> {
                      TextButton(onClick = { dispatch(SettingsEvent.DownloadArticleTtsModel) }) {
                        Text(text = stringResource(Res.string.retryDownload))
                      }
                    }
                    else -> {
                      TextButton(onClick = { dispatch(SettingsEvent.DownloadArticleTtsModel) }) {
                        Text(text = stringResource(Res.string.articleTtsDownloadAction))
                      }
                    }
                  }
                },
                onClick =
                  when (modelState) {
                    is ArticleTtsModelState.Ready -> {
                      { showRemoveArticleVoiceDialog = true }
                    }
                    is ArticleTtsModelState.Downloading -> {
                      { dispatch(SettingsEvent.CancelArticleTtsModelDownload) }
                    }
                    else -> {
                      { dispatch(SettingsEvent.DownloadArticleTtsModel) }
                    }
                  },
              )
            }
          }

          item { SubHeader(text = stringResource(Res.string.settingsDangerZone)) }

          item { DeleteAppDataSettingItem(onClick = { showDeleteAppDataConfirmation = true }) }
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
private fun SettingsDataPreview() {
  AppTheme {
    Surface(color = AppTheme.colorScheme.backdrop) {
      SettingsDataContent(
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
            .copy(
              opmlResult = OpmlResult.Idle,
              postsDeletionPeriod = Period.ONE_MONTH,
              audioDownloadsSummary =
                AudioDownloadsSummary(completedCount = 3, totalBytes = 128_000_000L),
              isArticleTtsSupported = true,
              articleTtsModelState = ArticleTtsModelState.NotDownloaded,
            ),
        dispatch = {},
        snackbarHostState = remember { SnackbarHostState() },
        goBack = {},
        openPaywall = {},
        openDownloads = {},
      )
    }
  }
}
