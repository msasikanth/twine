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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.components.AlertDialog
import dev.sasikanth.rss.reader.components.LocalNetworkPermissionDialog
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.network.localnetwork.isLocalNetworkPermissionRequired
import dev.sasikanth.rss.reader.data.sync.APIServiceProvider
import dev.sasikanth.rss.reader.data.sync.CloudServiceProvider
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.media.tts.ArticleTtsModelState
import dev.sasikanth.rss.reader.notifications.isNotificationsSupported
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.items.CloudSyncSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.OPMLSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.OpmlFeedSelectionSheet
import dev.sasikanth.rss.reader.settings.ui.items.SettingItem
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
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
import twine.shared.generated.resources.enableAutoSyncDesc
import twine.shared.generated.resources.enableAutoSyncTitle
import twine.shared.generated.resources.freshRssClearDataPositive
import twine.shared.generated.resources.freshRssErrorUnknown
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
import twine.shared.generated.resources.settingsDownloadFullContentSubtitle
import twine.shared.generated.resources.settingsDownloadFullContentTitle
import twine.shared.generated.resources.settingsDownloadedAudioEmpty
import twine.shared.generated.resources.settingsDownloadedAudioSummary
import twine.shared.generated.resources.settingsDownloadedAudioTitle
import twine.shared.generated.resources.settingsEnableNotificationsSubtitle
import twine.shared.generated.resources.settingsEnableNotificationsTitle
import twine.shared.generated.resources.settingsGroupByFeedNotificationsSubtitle
import twine.shared.generated.resources.settingsGroupByFeedNotificationsTitle
import twine.shared.generated.resources.settingsHeaderCloudStorage
import twine.shared.generated.resources.settingsHeaderData
import twine.shared.generated.resources.settingsHeaderFeedServices
import twine.shared.generated.resources.settingsServicesAndSync
import twine.shared.generated.resources.settingsSyncBazQux
import twine.shared.generated.resources.settingsSyncDropbox
import twine.shared.generated.resources.settingsSyncFreshRSS
import twine.shared.generated.resources.settingsSyncGoogleDrive
import twine.shared.generated.resources.settingsSyncMiniflux
import twine.shared.generated.resources.settingsSyncNextcloudNews
import twine.shared.generated.resources.settingsSyncOnAppLaunchSubtitle
import twine.shared.generated.resources.settingsSyncOnAppLaunchTitle
import twine.shared.generated.resources.settingsSyncSessionExpiredMessage
import twine.shared.generated.resources.settingsSyncSignIn
import twine.shared.generated.resources.settingsSyncStatusFailure
import twine.shared.generated.resources.settingsSyncStatusSessionExpired
import twine.shared.generated.resources.switchServiceDescription
import twine.shared.generated.resources.switchServiceTitle

@Composable
internal fun SettingsServicesScreen(
  viewModel: SettingsViewModel,
  goBack: () -> Unit,
  openPaywall: () -> Unit,
  openFreshRssLogin: () -> Unit,
  openMinifluxLogin: () -> Unit,
  openBazQuxLogin: () -> Unit,
  openNextcloudNewsLogin: () -> Unit,
  openDownloads: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val linkHandler = LocalLinkHandler.current

  LaunchedEffect(state.authUrlToOpen) {
    state.authUrlToOpen?.let { url ->
      linkHandler.openLink(url, useInAppBrowser = platform is Platform.Apple)
      viewModel.dispatch(SettingsEvent.ClearAuthUrl)
    }
  }

  LaunchedEffect(state.openPaywall) {
    if (state.openPaywall) {
      openPaywall()
      viewModel.dispatch(SettingsEvent.MarkOpenPaywallAsDone)
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.dispatch(SettingsEvent.LoadSubscriptionStatus)
  }

  SettingsServicesContent(
    state = state,
    dispatch = viewModel::dispatch,
    availableProviders = viewModel.availableProviders,
    goBack = goBack,
    openPaywall = openPaywall,
    openFreshRssLogin = openFreshRssLogin,
    openMinifluxLogin = openMinifluxLogin,
    openBazQuxLogin = openBazQuxLogin,
    openNextcloudNewsLogin = openNextcloudNewsLogin,
    openDownloads = openDownloads,
    modifier = modifier,
    showNavigationIcon = showNavigationIcon,
  )
}

@Composable
private fun SettingsServicesContent(
  state: SettingsState,
  dispatch: (SettingsEvent) -> Unit,
  availableProviders: Set<CloudServiceProvider>,
  goBack: () -> Unit,
  openPaywall: () -> Unit,
  openFreshRssLogin: () -> Unit,
  openMinifluxLogin: () -> Unit,
  openBazQuxLogin: () -> Unit,
  openNextcloudNewsLogin: () -> Unit,
  openDownloads: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val layoutDirection = LocalLayoutDirection.current

  var showSwitchServiceDialog by remember { mutableStateOf<CloudServiceProvider?>(null) }
  var showSyncErrorDialog by remember { mutableStateOf<Exception?>(null) }
  var showRemoveArticleVoiceDialog by remember { mutableStateOf(false) }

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

  val syncError = showSyncErrorDialog
  if (syncError is OAuthSessionExpiredException) {
    AlertDialog(
      title = stringResource(Res.string.settingsSyncStatusSessionExpired),
      text = stringResource(Res.string.settingsSyncSessionExpiredMessage),
      confirmText = stringResource(Res.string.settingsSyncSignIn),
      dismissText = stringResource(Res.string.buttonCancel),
      onConfirm = {
        showSyncErrorDialog = null
        dispatch(SettingsEvent.ReauthenticateClicked(syncError.serviceType))
      },
      onDismiss = { showSyncErrorDialog = null },
    )
  } else if (syncError != null) {
    AlertDialog(
      title = stringResource(Res.string.settingsSyncStatusFailure),
      text = syncError.message ?: stringResource(Res.string.freshRssErrorUnknown),
      confirmText = stringResource(Res.string.buttonCancel),
      onConfirm = { showSyncErrorDialog = null },
      onDismiss = { showSyncErrorDialog = null },
    )
  }

  LocalNetworkPermissionDialog(
    prompt = state.localNetworkPermissionPrompt,
    onConfirm = { dispatch(SettingsEvent.RequestLocalNetworkPermission) },
    onOpenSettings = { dispatch(SettingsEvent.OpenLocalNetworkSettings) },
    onDismiss = { dispatch(SettingsEvent.DismissLocalNetworkPermission) },
  )

  if (showSwitchServiceDialog != null) {
    val toProvider = showSwitchServiceDialog!!
    val signedInService = state.signedInService

    if (signedInService != null) {
      AlertDialog(
        title = stringResource(Res.string.switchServiceTitle, serviceName(toProvider.cloudService)),
        text = stringResource(Res.string.switchServiceDescription, serviceName(signedInService)),
        confirmText = stringResource(Res.string.freshRssClearDataPositive),
        dismissText = stringResource(Res.string.buttonCancel),
        onConfirm = {
          showSwitchServiceDialog = null

          if (toProvider is APIServiceProvider) {
            when (toProvider.cloudService) {
              ServiceType.FRESH_RSS -> openFreshRssLogin()
              ServiceType.MINIFLUX -> openMinifluxLogin()
              ServiceType.BAZQUX -> openBazQuxLogin()
              ServiceType.NEXTCLOUD_NEWS -> openNextcloudNewsLogin()
              else -> {
                // Unknown service type
              }
            }
          } else {
            dispatch(SettingsEvent.SyncClicked(toProvider))
          }
        },
        onDismiss = { showSwitchServiceDialog = null },
      )
    }
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.settingsServicesAndSync),
        onBackClick = goBack,
        showNavigationIcon = showNavigationIcon,
      )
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
          val cloudStorageProviders = availableProviders.filter { it !is APIServiceProvider }
          val feedServiceProviders = availableProviders.filterIsInstance<APIServiceProvider>()

          val onSyncClicked: (CloudServiceProvider) -> Unit = { provider ->
            if (provider.isPremium && !state.isSubscribed) {
              openPaywall()
            } else {
              if (state.hasCloudServiceSignedIn && state.signedInService != provider.cloudService) {
                showSwitchServiceDialog = provider
              } else {
                dispatch(SettingsEvent.SyncClicked(provider))
              }
            }
          }

          val onAPIServiceClicked: (APIServiceProvider) -> Unit = { provider ->
            if (provider.isPremium && !state.isSubscribed) {
              openPaywall()
            } else {
              if (state.hasCloudServiceSignedIn && state.signedInService != provider.cloudService) {
                showSwitchServiceDialog = provider
              } else {
                when (provider.cloudService) {
                  ServiceType.FRESH_RSS -> openFreshRssLogin()
                  ServiceType.MINIFLUX -> openMinifluxLogin()
                  ServiceType.BAZQUX -> openBazQuxLogin()
                  ServiceType.NEXTCLOUD_NEWS -> openNextcloudNewsLogin()
                  else -> {
                    throw IllegalStateException(
                      "Unknown cloud service type: ${provider.cloudService}"
                    )
                  }
                }
              }
            }
          }

          if (cloudStorageProviders.isNotEmpty()) {
            item {
              ServiceGroupHeader(title = stringResource(Res.string.settingsHeaderCloudStorage))
            }

            item {
              CloudSyncSettingItem(
                syncProgress = state.syncProgress,
                lastSyncedAt = state.lastSyncedAt,
                availableProviders = cloudStorageProviders,
                isSubscribed = state.isSubscribed,
                onSyncClicked = onSyncClicked,
                onAPIServiceClicked = onAPIServiceClicked,
                onSignOutClicked = { dispatch(SettingsEvent.SignOutClicked) },
                onSyncErrorClicked = { exception ->
                  if (exception.isLocalNetworkPermissionRequired()) {
                    dispatch(SettingsEvent.ShowLocalNetworkPermissionPrompt)
                  } else {
                    showSyncErrorDialog = exception
                  }
                },
              )
            }
          }

          if (feedServiceProviders.isNotEmpty()) {
            item {
              ServiceGroupHeader(title = stringResource(Res.string.settingsHeaderFeedServices))
            }

            item {
              CloudSyncSettingItem(
                syncProgress = state.syncProgress,
                lastSyncedAt = state.lastSyncedAt,
                availableProviders = feedServiceProviders,
                isSubscribed = state.isSubscribed,
                onSyncClicked = onSyncClicked,
                onAPIServiceClicked = onAPIServiceClicked,
                onSignOutClicked = { dispatch(SettingsEvent.SignOutClicked) },
                onSyncErrorClicked = { exception ->
                  if (exception.isLocalNetworkPermissionRequired()) {
                    dispatch(SettingsEvent.ShowLocalNetworkPermissionPrompt)
                  } else {
                    showSyncErrorDialog = exception
                  }
                },
              )
            }
          }

          item { SettingsDivider(24.dp) }

          item {
            OPMLSettingItem(
              opmlResult = state.opmlResult,
              onImportClicked = { dispatch(SettingsEvent.ImportOpmlClicked) },
              onExportClicked = { dispatch(SettingsEvent.ExportOpmlClicked) },
              onCancelClicked = { dispatch(SettingsEvent.CancelOpmlImportOrExport) },
            )
          }

          item { SubHeader(text = stringResource(Res.string.settingsHeaderData)) }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.enableAutoSyncTitle),
              subtitle = stringResource(Res.string.enableAutoSyncDesc),
              checked = state.enableAutoSync,
              onValueChanged = { newValue -> dispatch(SettingsEvent.ToggleAutoSync(newValue)) },
            )
          }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsSyncOnAppLaunchTitle),
              subtitle = stringResource(Res.string.settingsSyncOnAppLaunchSubtitle),
              checked = state.syncOnAppLaunch,
              onValueChanged = { newValue ->
                dispatch(SettingsEvent.ToggleSyncOnAppLaunch(newValue))
              },
            )
          }

          if (isNotificationsSupported) {
            item {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsEnableNotificationsTitle),
                subtitle = stringResource(Res.string.settingsEnableNotificationsSubtitle),
                checked = state.enableNotifications,
                onValueChanged = { newValue ->
                  dispatch(SettingsEvent.ToggleNotifications(newValue))
                },
              )
            }

            item {
              AnimatedVisibility(
                visible = state.enableNotifications,
                enter =
                  fadeIn(animationSpec = FloatingEnterEffectSpec) +
                    expandVertically(animationSpec = floatingSpatialSpring()),
                exit =
                  fadeOut(animationSpec = FloatingExitEffectSpec) +
                    shrinkVertically(animationSpec = floatingSpatialSpring()),
              ) {
                SettingsSwitchItem(
                  title = stringResource(Res.string.settingsGroupByFeedNotificationsTitle),
                  subtitle = stringResource(Res.string.settingsGroupByFeedNotificationsSubtitle),
                  checked = state.groupByFeedNotifications,
                  onValueChanged = { newValue ->
                    dispatch(SettingsEvent.ToggleGroupByFeedNotifications(newValue))
                  },
                )
              }
            }
          }

          item { SettingsDivider(horizontalInsets = 24.dp) }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsBlockImagesTitle),
              subtitle = stringResource(Res.string.settingsBlockImagesSubtitle),
              checked = state.blockImages,
              onValueChanged = { newValue -> dispatch(SettingsEvent.ToggleBlockImages(newValue)) },
            )
          }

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

          item { SettingsDivider(horizontalInsets = 24.dp) }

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
            item { SettingsDivider(horizontalInsets = 24.dp) }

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
  )
}

@Composable
private fun ServiceGroupHeader(title: String, modifier: Modifier = Modifier) {
  Column(modifier = modifier.padding(horizontal = 24.dp).padding(top = 24.dp, bottom = 12.dp)) {
    Text(
      text = title,
      style = MaterialTheme.typography.titleSmall,
      color = AppTheme.colorScheme.onSurfaceVariant,
    )
  }
}

@Composable
private fun serviceName(serviceType: ServiceType?): String {
  return when (serviceType) {
    ServiceType.DROPBOX -> stringResource(Res.string.settingsSyncDropbox)
    ServiceType.FRESH_RSS -> stringResource(Res.string.settingsSyncFreshRSS)
    ServiceType.MINIFLUX -> stringResource(Res.string.settingsSyncMiniflux)
    ServiceType.GOOGLE_DRIVE -> stringResource(Res.string.settingsSyncGoogleDrive)
    ServiceType.BAZQUX -> stringResource(Res.string.settingsSyncBazQux)
    ServiceType.NEXTCLOUD_NEWS -> stringResource(Res.string.settingsSyncNextcloudNews)
    null -> ""
  }
}

@Preview(locale = "en")
@Composable
private fun SettingsServicesPreview() {
  AppTheme {
    SettingsServicesContent(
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
      availableProviders = emptySet(),
      goBack = {},
      openPaywall = {},
      openFreshRssLogin = {},
      openMinifluxLogin = {},
      openBazQuxLogin = {},
      openNextcloudNewsLogin = {},
      openDownloads = {},
    )
  }
}
