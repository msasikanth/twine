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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import dev.sasikanth.rss.reader.components.AlertDialog
import dev.sasikanth.rss.reader.components.LocalNetworkPermissionDialog
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.network.localnetwork.isLocalNetworkPermissionRequired
import dev.sasikanth.rss.reader.data.sync.APIServiceProvider
import dev.sasikanth.rss.reader.data.sync.CloudServiceProvider
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.data.vault.EncryptedSync
import dev.sasikanth.rss.reader.notifications.isNotificationsSupported
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.items.CloudSyncSettingItem
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.enableAutoSyncDesc
import twine.shared.generated.resources.enableAutoSyncTitle
import twine.shared.generated.resources.freshRssClearDataPositive
import twine.shared.generated.resources.freshRssErrorUnknown
import twine.shared.generated.resources.settingsEnableNotificationsSubtitle
import twine.shared.generated.resources.settingsEnableNotificationsTitle
import twine.shared.generated.resources.settingsGroupByFeedNotificationsSubtitle
import twine.shared.generated.resources.settingsGroupByFeedNotificationsTitle
import twine.shared.generated.resources.settingsHeaderCloudStorage
import twine.shared.generated.resources.settingsHeaderFeedServices
import twine.shared.generated.resources.settingsHeaderNotifications
import twine.shared.generated.resources.settingsHeaderSync
import twine.shared.generated.resources.settingsSyncAndNotifications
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
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val linkHandler = LocalLinkHandler.current
  val currentOpenPaywall by rememberUpdatedState(openPaywall)

  LaunchedEffect(state.authUrlToOpen) {
    state.authUrlToOpen?.let { url ->
      linkHandler.openLink(url, useInAppBrowser = platform is Platform.Apple)
      viewModel.dispatch(SettingsEvent.ClearAuthUrl)
    }
  }

  LaunchedEffect(state.openPaywall) {
    if (state.openPaywall) {
      currentOpenPaywall()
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
    vault = viewModel.encryptedSync,
    goBack = goBack,
    openPaywall = openPaywall,
    openFreshRssLogin = openFreshRssLogin,
    openMinifluxLogin = openMinifluxLogin,
    openBazQuxLogin = openBazQuxLogin,
    openNextcloudNewsLogin = openNextcloudNewsLogin,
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
  modifier: Modifier = Modifier,
  vault: EncryptedSync? = null,
  showNavigationIcon: Boolean = true,
) {
  val vaultStatus = vault?.status?.collectAsStateWithLifecycle()?.value
  val allowOtherProviders = vaultStatus?.active != true && vaultStatus?.busy != true
  val layoutDirection = LocalLayoutDirection.current

  var showSwitchServiceDialog by remember { mutableStateOf<CloudServiceProvider?>(null) }
  var showSyncErrorDialog by remember { mutableStateOf<Exception?>(null) }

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
        title = stringResource(Res.string.settingsSyncAndNotifications),
        onBackClick = goBack,
        showNavigationIcon = showNavigationIcon,
      )
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
    content = { padding ->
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
          if (vault != null && vault.supported && vaultStatus != null) {
            item { VaultSettings(vault, vaultStatus, state.hasCloudServiceSignedIn) }
          }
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

          if (allowOtherProviders && cloudStorageProviders.isNotEmpty()) {
            item { SubHeader(text = stringResource(Res.string.settingsHeaderCloudStorage)) }

            item {
              CloudSyncSettingItem(
                syncProgress = state.syncProgress,
                lastSyncedAt = state.lastSyncedAt,
                signedInService = state.signedInService,
                availableProviders = cloudStorageProviders,
                isSubscribed = state.isSubscribed,
                onSyncClick = onSyncClicked,
                onApiServiceClick = onAPIServiceClicked,
                onSignOutClick = { dispatch(SettingsEvent.SignOutClicked) },
                onSyncErrorClick = { exception ->
                  if (exception.isLocalNetworkPermissionRequired()) {
                    dispatch(SettingsEvent.ShowLocalNetworkPermissionPrompt)
                  } else {
                    showSyncErrorDialog = exception
                  }
                },
              )
            }
          }

          if (allowOtherProviders && feedServiceProviders.isNotEmpty()) {
            item { SubHeader(text = stringResource(Res.string.settingsHeaderFeedServices)) }

            item {
              CloudSyncSettingItem(
                syncProgress = state.syncProgress,
                lastSyncedAt = state.lastSyncedAt,
                signedInService = state.signedInService,
                availableProviders = feedServiceProviders,
                isSubscribed = state.isSubscribed,
                onSyncClick = onSyncClicked,
                onApiServiceClick = onAPIServiceClicked,
                onSignOutClick = { dispatch(SettingsEvent.SignOutClicked) },
                onSyncErrorClick = { exception ->
                  if (exception.isLocalNetworkPermissionRequired()) {
                    dispatch(SettingsEvent.ShowLocalNetworkPermissionPrompt)
                  } else {
                    showSyncErrorDialog = exception
                  }
                },
              )
            }
          }

          item { SubHeader(text = stringResource(Res.string.settingsHeaderSync)) }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.enableAutoSyncTitle),
              subtitle = stringResource(Res.string.enableAutoSyncDesc),
              checked = state.enableAutoSync,
              onValueChange = { newValue -> dispatch(SettingsEvent.ToggleAutoSync(newValue)) },
            )
          }

          item {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsSyncOnAppLaunchTitle),
              subtitle = stringResource(Res.string.settingsSyncOnAppLaunchSubtitle),
              checked = state.syncOnAppLaunch,
              onValueChange = { newValue ->
                dispatch(SettingsEvent.ToggleSyncOnAppLaunch(newValue))
              },
            )
          }

          if (isNotificationsSupported) {
            item { SubHeader(text = stringResource(Res.string.settingsHeaderNotifications)) }

            item {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsEnableNotificationsTitle),
                subtitle = stringResource(Res.string.settingsEnableNotificationsSubtitle),
                checked = state.enableNotifications,
                onValueChange = { newValue ->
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
                  onValueChange = { newValue ->
                    dispatch(SettingsEvent.ToggleGroupByFeedNotifications(newValue))
                  },
                )
              }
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

private class PreviewCloudServiceProvider(
  override val cloudService: ServiceType,
  override val isPremium: Boolean = false,
) : CloudServiceProvider {
  override fun isSignedIn(): Flow<Boolean> = flowOf(false)

  override suspend fun isSignedInImmediate(): Boolean = false

  override suspend fun signOut() = Unit
}

private class PreviewApiServiceProvider(
  override val cloudService: ServiceType,
  override val isPremium: Boolean = true,
) : APIServiceProvider {
  override fun isSignedIn(): Flow<Boolean> = flowOf(false)

  override suspend fun isSignedInImmediate(): Boolean = false

  override suspend fun signOut() = Unit
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun SettingsServicesPreview() {
  val previewProviders = remember {
    linkedSetOf<CloudServiceProvider>(
      PreviewCloudServiceProvider(ServiceType.DROPBOX),
      PreviewCloudServiceProvider(ServiceType.GOOGLE_DRIVE),
      PreviewApiServiceProvider(ServiceType.FRESH_RSS),
      PreviewApiServiceProvider(ServiceType.MINIFLUX),
      PreviewApiServiceProvider(ServiceType.BAZQUX),
      PreviewApiServiceProvider(ServiceType.NEXTCLOUD_NEWS),
    )
  }
  AppTheme {
    Surface(color = AppTheme.colorScheme.backdrop) {
      SettingsServicesContent(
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
            .copy(enableAutoSync = true, syncOnAppLaunch = true, enableNotifications = true),
        dispatch = {},
        availableProviders = previewProviders,
        goBack = {},
        openPaywall = {},
        openFreshRssLogin = {},
        openMinifluxLogin = {},
        openBazQuxLogin = {},
        openNextcloudNewsLogin = {},
      )
    }
  }
}
