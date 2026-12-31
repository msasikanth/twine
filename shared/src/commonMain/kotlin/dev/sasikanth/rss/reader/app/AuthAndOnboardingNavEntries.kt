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

import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import dev.sasikanth.rss.reader.accountselection.AccountSelectionViewModel
import dev.sasikanth.rss.reader.accountselection.ui.AccountSelectionScreen
import dev.sasikanth.rss.reader.bazqux.BazQuxLoginViewModel
import dev.sasikanth.rss.reader.bazqux.ui.BAZQUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.bazqux.ui.BazQuxLoginScreen
import dev.sasikanth.rss.reader.freshrss.FreshRssLoginViewModel
import dev.sasikanth.rss.reader.freshrss.ui.FRESH_RSS_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.freshrss.ui.FreshRssLoginScreen
import dev.sasikanth.rss.reader.miniflux.MinifluxLoginViewModel
import dev.sasikanth.rss.reader.miniflux.ui.MINIFLUX_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.miniflux.ui.MinifluxLoginScreen
import dev.sasikanth.rss.reader.nextcloudnews.NextcloudNewsLoginViewModel
import dev.sasikanth.rss.reader.nextcloudnews.ui.NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY
import dev.sasikanth.rss.reader.nextcloudnews.ui.NextcloudNewsLoginScreen
import dev.sasikanth.rss.reader.onboarding.OnboardingPlansViewModel
import dev.sasikanth.rss.reader.onboarding.OnboardingViewModel
import dev.sasikanth.rss.reader.onboarding.ui.OnboardingPlansScreen
import dev.sasikanth.rss.reader.onboarding.ui.OnboardingScreen
import dev.sasikanth.rss.reader.placeholder.PlaceholderScreen
import dev.sasikanth.rss.reader.placeholder.PlaceholderViewModel

fun EntryProviderScope<NavKey>.placeholderScreen(
  modifier: Modifier = Modifier,
  placeholderViewModel: () -> PlaceholderViewModel,
  navigator: AppNavigator,
) {
  entry<Screen.Placeholder> {
    val viewModel = viewModel { placeholderViewModel() }
    PlaceholderScreen(
      modifier = modifier,
      viewModel = viewModel,
      navigateHome = { navigator.navigateToMain() },
      navigateOnboarding = { navigator.navigateToOnboarding() },
    )
  }
}

fun EntryProviderScope<NavKey>.onboardingScreen(
  onboardingViewModel: () -> OnboardingViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.Onboarding> {
    val viewModel = viewModel { onboardingViewModel() }
    OnboardingScreen(
      modifier = modifier,
      viewModel = viewModel,
      onNavigateToPlans = { navigator.navigate(Screen.OnboardingPlans) },
      onNavigateToAccountSelection = { navigator.navigate(Screen.AccountSelection) },
    )
  }
}

fun EntryProviderScope<NavKey>.onboardingPlansScreen(
  onboardingPlansViewModel: () -> OnboardingPlansViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.OnboardingPlans> {
    val viewModel = viewModel { onboardingPlansViewModel() }
    OnboardingPlansScreen(
      modifier = modifier,
      viewModel = viewModel,
      onContinueFree = { navigator.navigate(Screen.AccountSelection) },
      onExplorePro = { navigator.navigate(Screen.Paywall) },
      onSubscribedContinue = {
        navigator.goBack()
        navigator.navigate(Screen.AccountSelection)
      },
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.accountSelectionScreen(
  accountSelectionViewModel: () -> AccountSelectionViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.AccountSelection> {
    val viewModel = viewModel { accountSelectionViewModel() }

    AccountSelectionScreen(
      modifier = modifier,
      viewModel = viewModel,
      onNavigateToHome = { navigator.navigateToMain(triggerSync = true) },
      onNavigateToDiscovery = { navigator.navigate(Screen.Discovery(isFromOnboarding = true)) },
      openPaywall = { navigator.navigate(Screen.Paywall) },
      openFreshRssLogin = { navigator.navigate(Screen.FreshRssLogin) },
      openMinifluxLogin = { navigator.navigate(Screen.MinifluxLogin) },
      openBazQuxLogin = { navigator.navigate(Screen.BazQuxLogin) },
      openNextcloudNewsLogin = { navigator.navigate(Screen.NextcloudNewsLogin) },
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.freshRssLoginScreen(
  freshRssLoginViewModel: () -> FreshRssLoginViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.FreshRssLogin> {
    val viewModel = viewModel { freshRssLoginViewModel() }
    FreshRssLoginScreen(
      modifier = modifier,
      viewModel = viewModel,
      onLoginSuccess = {
        navigator.setResult(FRESH_RSS_LOGIN_SUCCESS_KEY, true)
        navigator.goBack()
      },
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.minifluxLoginScreen(
  minifluxLoginViewModel: () -> MinifluxLoginViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.MinifluxLogin> {
    val viewModel = viewModel { minifluxLoginViewModel() }
    MinifluxLoginScreen(
      modifier = modifier,
      viewModel = viewModel,
      onLoginSuccess = {
        navigator.setResult(MINIFLUX_LOGIN_SUCCESS_KEY, true)
        navigator.goBack()
      },
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.bazQuxLoginScreen(
  bazQuxLoginViewModel: () -> BazQuxLoginViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.BazQuxLogin> {
    val viewModel = viewModel { bazQuxLoginViewModel() }
    BazQuxLoginScreen(
      modifier = modifier,
      viewModel = viewModel,
      onLoginSuccess = {
        navigator.setResult(BAZQUX_LOGIN_SUCCESS_KEY, true)
        navigator.goBack()
      },
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.nextcloudNewsLoginScreen(
  nextcloudNewsLoginViewModel: () -> NextcloudNewsLoginViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.NextcloudNewsLogin> {
    val viewModel = viewModel { nextcloudNewsLoginViewModel() }
    NextcloudNewsLoginScreen(
      modifier = modifier,
      viewModel = viewModel,
      onLoginSuccess = {
        navigator.setResult(NEXTCLOUD_NEWS_LOGIN_SUCCESS_KEY, true)
        navigator.goBack()
      },
      goBack = { navigator.goBack() },
    )
  }
}
