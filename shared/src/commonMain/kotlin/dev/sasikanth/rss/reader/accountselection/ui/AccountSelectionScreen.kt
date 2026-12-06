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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
import dev.sasikanth.rss.reader.data.sync.CloudServiceProvider
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Bazqux
import dev.sasikanth.rss.reader.resources.icons.Dropbox
import dev.sasikanth.rss.reader.resources.icons.Freshrss
import dev.sasikanth.rss.reader.resources.icons.GoogleDrive
import dev.sasikanth.rss.reader.resources.icons.Home
import dev.sasikanth.rss.reader.resources.icons.Miniflux
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.accountSelectionCloudSync
import twine.shared.generated.resources.accountSelectionCloudSyncDesc
import twine.shared.generated.resources.accountSelectionDropboxFreeSubtitle
import twine.shared.generated.resources.accountSelectionLocal
import twine.shared.generated.resources.accountSelectionLocalAccount
import twine.shared.generated.resources.accountSelectionLocalDesc
import twine.shared.generated.resources.accountSelectionLocalFreeSubtitle
import twine.shared.generated.resources.accountSelectionProFooterAction
import twine.shared.generated.resources.accountSelectionProFooterTitle
import twine.shared.generated.resources.accountSelectionSubtitle
import twine.shared.generated.resources.accountSelectionTitle
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.settingsSyncBazQux
import twine.shared.generated.resources.settingsSyncDropbox
import twine.shared.generated.resources.settingsSyncFreshRSS
import twine.shared.generated.resources.settingsSyncGoogleDrive
import twine.shared.generated.resources.settingsSyncMiniflux

@Composable
internal fun AccountSelectionScreen(
  viewModel: AccountSelectionViewModel,
  onNavigateToHome: () -> Unit,
  onNavigateToDiscovery: () -> Unit,
  openPaywall: () -> Unit,
  openFreshRssLogin: () -> Unit,
  openMinifluxLogin: () -> Unit,
  openBazQuxLogin: () -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val linkHandler = LocalLinkHandler.current

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.dispatch(AccountSelectionEvent.Refresh)
  }

  LaunchedEffect(Unit) {
    viewModel.effects.collect { effect ->
      when (effect) {
        AccountSelectionEffect.NavigateToDiscovery -> onNavigateToDiscovery()
        AccountSelectionEffect.OpenPaywall -> openPaywall()
        AccountSelectionEffect.OpenFreshRssLogin -> openFreshRssLogin()
        AccountSelectionEffect.OpenMinifluxLogin -> openMinifluxLogin()
        AccountSelectionEffect.OpenBazQuxLogin -> openBazQuxLogin()
      }
    }
  }

  LaunchedEffect(state.authUrlToOpen) {
    state.authUrlToOpen?.let { url ->
      linkHandler.openLink(url, useInAppBrowser = true)
      viewModel.dispatch(AccountSelectionEvent.ClearAuthUrl)
    }
  }

  LaunchedEffect(state.user) {
    if (state.user != null) {
      onNavigateToHome()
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

        Spacer(Modifier.size(8.dp))

        Text(
          modifier = Modifier.padding(horizontal = 24.dp),
          text = stringResource(Res.string.accountSelectionSubtitle),
          style = MaterialTheme.typography.bodyMedium,
          color = AppTheme.colorScheme.onSurfaceVariant,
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

      item { SectionDescription(text = stringResource(Res.string.accountSelectionLocalDesc)) }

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

      item {
        HorizontalDivider(
          modifier = Modifier.padding(vertical = 8.dp),
          color = AppTheme.colorScheme.outlineVariant,
        )
      }

      item { SubHeader(text = stringResource(Res.string.accountSelectionCloudSync)) }

      item { SectionDescription(text = stringResource(Res.string.accountSelectionCloudSyncDesc)) }

      items(availableProviders.toList()) { provider ->
        val label =
          when (provider.cloudService) {
            ServiceType.DROPBOX -> stringResource(Res.string.settingsSyncDropbox)
            ServiceType.FRESH_RSS -> stringResource(Res.string.settingsSyncFreshRSS)
            ServiceType.MINIFLUX -> stringResource(Res.string.settingsSyncMiniflux)
            ServiceType.GOOGLE_DRIVE -> stringResource(Res.string.settingsSyncGoogleDrive)
            ServiceType.BAZQUX -> stringResource(Res.string.settingsSyncBazQux)
          }

        val subtitle =
          if (provider.cloudService == ServiceType.DROPBOX && !state.isSubscribed) {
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
          }

        AccountItem(
          label = label,
          subtitle = subtitle,
          icon = icon,
          isPremium = provider.isPremium,
          isSubscribed = state.isSubscribed,
          onClick = { dispatch(AccountSelectionEvent.CloudServiceClicked(provider)) },
        )
      }

      if (!state.isSubscribed) {
        item {
          val cardShape = RoundedCornerShape(16.dp)
          Column(
            modifier =
              Modifier.fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 16.dp)
                .clip(cardShape)
                .background(AppTheme.colorScheme.surfaceContainerLow, cardShape)
                .border(1.dp, AppTheme.colorScheme.outlineVariant, cardShape)
                .clickable(onClick = openPaywall)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Text(
              text = stringResource(Res.string.accountSelectionProFooterTitle),
              style = MaterialTheme.typography.bodyMedium,
              color = AppTheme.colorScheme.onSurfaceVariant,
            )

            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
              Icon(
                modifier = Modifier.size(16.dp),
                imageVector = TwineIcons.StarShine,
                contentDescription = null,
                tint = AppTheme.colorScheme.primary,
              )

              Text(
                text = stringResource(Res.string.accountSelectionProFooterAction),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = AppTheme.colorScheme.primary,
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun SectionDescription(text: String, modifier: Modifier = Modifier) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = AppTheme.colorScheme.onSurfaceVariant,
    modifier = modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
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

@Preview(locale = "en")
@Composable
private fun AccountSelectionPreview() {
  AppTheme {
    AccountSelectionContent(
      state = AccountSelectionState.DEFAULT,
      availableProviders = emptySet(),
      dispatch = {},
      openPaywall = {},
      goBack = {},
    )
  }
}
