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

package dev.sasikanth.rss.reader.accountselection.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.accountselection.AccountSelectionEffect
import dev.sasikanth.rss.reader.accountselection.AccountSelectionEvent
import dev.sasikanth.rss.reader.accountselection.AccountSelectionState
import dev.sasikanth.rss.reader.accountselection.AccountSelectionViewModel
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.ProBadge
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.data.sync.APIServiceProvider
import dev.sasikanth.rss.reader.data.sync.CloudServiceProvider
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Bazqux
import dev.sasikanth.rss.reader.resources.icons.Dropbox
import dev.sasikanth.rss.reader.resources.icons.Freshrss
import dev.sasikanth.rss.reader.resources.icons.GoogleDrive
import dev.sasikanth.rss.reader.resources.icons.Home
import dev.sasikanth.rss.reader.resources.icons.Miniflux
import dev.sasikanth.rss.reader.resources.icons.NextcloudNews
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.accountSelectionDropboxFreeSubtitle
import twine.shared.generated.resources.accountSelectionLocal
import twine.shared.generated.resources.accountSelectionLocalAccount
import twine.shared.generated.resources.accountSelectionLocalFreeSubtitle
import twine.shared.generated.resources.accountSelectionProFooterAction
import twine.shared.generated.resources.accountSelectionTitle
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.settingsHeaderCloudStorage
import twine.shared.generated.resources.settingsHeaderFeedServices
import twine.shared.generated.resources.settingsSyncBazQux
import twine.shared.generated.resources.settingsSyncDropbox
import twine.shared.generated.resources.settingsSyncFreshRSS
import twine.shared.generated.resources.settingsSyncGoogleDrive
import twine.shared.generated.resources.settingsSyncMiniflux
import twine.shared.generated.resources.settingsSyncNextcloudNews

@Composable
internal fun AccountSelectionScreen(
  viewModel: AccountSelectionViewModel,
  onNavigateToHome: () -> Unit,
  onNavigateToDiscovery: () -> Unit,
  openPaywall: () -> Unit,
  openFreshRssLogin: () -> Unit,
  openMinifluxLogin: () -> Unit,
  openBazQuxLogin: () -> Unit,
  openNextcloudNewsLogin: () -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val linkHandler = LocalLinkHandler.current
  val currentOnNavigateToHome by rememberUpdatedState(onNavigateToHome)
  val currentOnNavigateToDiscovery by rememberUpdatedState(onNavigateToDiscovery)
  val currentOpenPaywall by rememberUpdatedState(openPaywall)
  val currentOpenFreshRssLogin by rememberUpdatedState(openFreshRssLogin)
  val currentOpenMinifluxLogin by rememberUpdatedState(openMinifluxLogin)
  val currentOpenBazQuxLogin by rememberUpdatedState(openBazQuxLogin)
  val currentOpenNextcloudNewsLogin by rememberUpdatedState(openNextcloudNewsLogin)

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.dispatch(AccountSelectionEvent.Refresh)
  }

  LaunchedEffect(Unit) {
    viewModel.effects.collect { effect ->
      when (effect) {
        AccountSelectionEffect.NavigateToDiscovery -> currentOnNavigateToDiscovery()
        AccountSelectionEffect.OpenPaywall -> currentOpenPaywall()
        AccountSelectionEffect.OpenFreshRssLogin -> currentOpenFreshRssLogin()
        AccountSelectionEffect.OpenMinifluxLogin -> currentOpenMinifluxLogin()
        AccountSelectionEffect.OpenBazQuxLogin -> currentOpenBazQuxLogin()
        AccountSelectionEffect.OpenNextcloudNewsLogin -> currentOpenNextcloudNewsLogin()
      }
    }
  }

  LaunchedEffect(state.authUrlToOpen) {
    state.authUrlToOpen?.let { url ->
      linkHandler.openLink(url, useInAppBrowser = platform is Platform.Apple)
      viewModel.dispatch(AccountSelectionEvent.ClearAuthUrl)
    }
  }

  LaunchedEffect(state.user) {
    if (state.user != null) {
      currentOnNavigateToHome()
    }
  }

  AccountSelectionContent(
    state = state,
    availableProviders = viewModel.availableProviders,
    dispatch = viewModel::dispatch,
    openPaywall = openPaywall,
    goBack = goBack,
    modifier = modifier,
  )
}

@Composable
private fun AccountSelectionContent(
  state: AccountSelectionState,
  availableProviders: Set<CloudServiceProvider>,
  dispatch: (AccountSelectionEvent) -> Unit,
  openPaywall: () -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Scaffold(
    modifier = modifier,
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
    topBar = {
      Column(modifier = Modifier.fillMaxWidth().statusBarsPadding().padding(vertical = 16.dp)) {
        CircularIconButton(
          modifier = Modifier.padding(start = 12.dp, bottom = 16.dp),
          icon = TwineIcons.ArrowBack,
          label = stringResource(Res.string.buttonGoBack),
          onClick = goBack,
        )

        Text(
          modifier = Modifier.padding(horizontal = 24.dp),
          text = stringResource(Res.string.accountSelectionTitle),
          style = MaterialTheme.typography.headlineSmall,
          color = AppTheme.colorScheme.onSurface,
        )
      }
    },
  ) { padding ->
    val listState = rememberLazyListState()
    val layoutDirection = LocalLayoutDirection.current

    LazyColumn(
      state = listState,
      modifier =
        Modifier.restrictContentWidth()
          .padding(top = padding.calculateTopPadding())
          .edgeToEdgeBottomFade(scrollableState = listState),
      contentPadding =
        PaddingValues(
          start = padding.calculateStartPadding(layoutDirection),
          end = padding.calculateEndPadding(layoutDirection),
          bottom = padding.calculateBottomPadding() + 48.dp,
        ),
    ) {
      item { SubHeader(text = stringResource(Res.string.accountSelectionLocal)) }

      item {
        AccountItem(
          label = stringResource(Res.string.accountSelectionLocalAccount),
          subtitle =
            if (!state.isSubscribed) {
              stringResource(Res.string.accountSelectionLocalFreeSubtitle, Constants.MAX_FREE_FEEDS)
            } else {
              null
            },
          icon = TwineIcons.Home,
          onClick = { dispatch(AccountSelectionEvent.LocalAccountClicked) },
        )
      }

      val cloudStorageProviders = availableProviders.filter { it !is APIServiceProvider }
      val feedServiceProviders = availableProviders.filterIsInstance<APIServiceProvider>()

      if (cloudStorageProviders.isNotEmpty()) {
        item {
          HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = AppTheme.colorScheme.outlineVariant,
          )
        }

        item { SubHeader(text = stringResource(Res.string.settingsHeaderCloudStorage)) }

        items(cloudStorageProviders) { provider ->
          ProviderAccountItem(
            provider = provider,
            isSubscribed = state.isSubscribed,
            onClick = { dispatch(AccountSelectionEvent.CloudServiceClicked(provider)) },
          )
        }
      }

      if (feedServiceProviders.isNotEmpty()) {
        item {
          HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = AppTheme.colorScheme.outlineVariant,
          )
        }

        item { SubHeader(text = stringResource(Res.string.settingsHeaderFeedServices)) }

        items(feedServiceProviders) { provider ->
          ProviderAccountItem(
            provider = provider,
            isSubscribed = state.isSubscribed,
            onClick = { dispatch(AccountSelectionEvent.CloudServiceClicked(provider)) },
          )
        }
      }

      if (!state.isSubscribed) {
        item {
          HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = AppTheme.colorScheme.outlineVariant,
          )
        }

        item {
          Box(
            modifier =
              Modifier.fillMaxWidth()
                .clickable(onClick = openPaywall)
                .padding(horizontal = 24.dp, vertical = 16.dp)
          ) {
            Text(
              text = stringResource(Res.string.accountSelectionProFooterAction),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = FontWeight.SemiBold,
              color = AppTheme.colorScheme.primary,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun ProviderAccountItem(
  provider: CloudServiceProvider,
  isSubscribed: Boolean,
  onClick: () -> Unit,
) {
  val label =
    when (provider.cloudService) {
      ServiceType.DROPBOX -> stringResource(Res.string.settingsSyncDropbox)
      ServiceType.FRESH_RSS -> stringResource(Res.string.settingsSyncFreshRSS)
      ServiceType.MINIFLUX -> stringResource(Res.string.settingsSyncMiniflux)
      ServiceType.GOOGLE_DRIVE -> stringResource(Res.string.settingsSyncGoogleDrive)
      ServiceType.BAZQUX -> stringResource(Res.string.settingsSyncBazQux)
      ServiceType.NEXTCLOUD_NEWS -> stringResource(Res.string.settingsSyncNextcloudNews)
    }

  val subtitle =
    if (!provider.isPremium && !isSubscribed) {
      stringResource(Res.string.accountSelectionDropboxFreeSubtitle, Constants.MAX_FREE_FEEDS)
    } else {
      null
    }

  val icon =
    when (provider.cloudService) {
      ServiceType.DROPBOX -> TwineIcons.Dropbox
      ServiceType.FRESH_RSS -> TwineIcons.Freshrss
      ServiceType.MINIFLUX -> TwineIcons.Miniflux
      ServiceType.GOOGLE_DRIVE -> TwineIcons.GoogleDrive
      ServiceType.BAZQUX -> TwineIcons.Bazqux
      ServiceType.NEXTCLOUD_NEWS -> TwineIcons.NextcloudNews
    }

  AccountItem(
    label = label,
    subtitle = subtitle,
    icon = icon,
    isPremium = provider.isPremium,
    isSubscribed = isSubscribed,
    onClick = onClick,
  )
}

@Composable
private fun AccountItem(
  label: String,
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  onClick: () -> Unit,
  subtitle: String? = null,
  isPremium: Boolean = false,
  isSubscribed: Boolean = false,
) {
  Box(
    modifier =
      Modifier.clickable(onClick = onClick)
        .fillMaxWidth()
        .padding(horizontal = 24.dp, vertical = 16.dp)
  ) {
    Row(
      horizontalArrangement = Arrangement.spacedBy(16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      Icon(imageVector = icon, contentDescription = null, tint = AppTheme.colorScheme.onSurface)

      Column(modifier = Modifier.weight(1f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Text(
            text = label,
            style = MaterialTheme.typography.titleMedium,
            color = AppTheme.colorScheme.onSurface,
          )

          if (isPremium && !isSubscribed) {
            Spacer(Modifier.width(8.dp))

            ProBadge()
          }
        }

        if (subtitle != null) {
          Spacer(Modifier.height(2.dp))

          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = AppTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun AccountSelectionPreview() {
  val previewProviders =
    setOf(
      previewProvider(ServiceType.GOOGLE_DRIVE, isPremium = false),
      previewProvider(ServiceType.DROPBOX, isPremium = false),
      previewApiProvider(ServiceType.FRESH_RSS, isPremium = true),
      previewApiProvider(ServiceType.MINIFLUX, isPremium = true),
      previewApiProvider(ServiceType.BAZQUX, isPremium = true),
      previewApiProvider(ServiceType.NEXTCLOUD_NEWS, isPremium = true),
    )
  AppTheme(useDarkTheme = false) {
    AccountSelectionContent(
      state = AccountSelectionState.DEFAULT,
      availableProviders = previewProviders,
      dispatch = {},
      openPaywall = {},
      goBack = {},
    )
  }
}

private fun previewProvider(service: ServiceType, isPremium: Boolean): CloudServiceProvider =
  object : CloudServiceProvider {
    override val cloudService: ServiceType = service
    override val isPremium: Boolean = isPremium

    override fun isSignedIn(): Flow<Boolean> = emptyFlow()

    override suspend fun isSignedInImmediate(): Boolean = false

    override suspend fun signOut() {}
  }

private fun previewApiProvider(service: ServiceType, isPremium: Boolean): APIServiceProvider =
  object : APIServiceProvider {
    override val cloudService: ServiceType = service
    override val isPremium: Boolean = isPremium

    override fun isSignedIn(): Flow<Boolean> = emptyFlow()

    override suspend fun isSignedInImmediate(): Boolean = false

    override suspend fun signOut() {}
  }
