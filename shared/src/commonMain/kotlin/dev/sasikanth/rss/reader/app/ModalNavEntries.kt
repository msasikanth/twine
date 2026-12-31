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

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.navigation3.ListDetailSceneStrategy
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.metadata
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.addfeed.AddFeedViewModel
import dev.sasikanth.rss.reader.addfeed.ui.AddFeedScreen
import dev.sasikanth.rss.reader.blockedwords.BlockedWordsScreen
import dev.sasikanth.rss.reader.blockedwords.BlockedWordsViewModel
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.discovery.DiscoveryViewModel
import dev.sasikanth.rss.reader.discovery.ui.DiscoveryScreen
import dev.sasikanth.rss.reader.downloads.DownloadsViewModel
import dev.sasikanth.rss.reader.downloads.ui.DownloadsScreen
import dev.sasikanth.rss.reader.feed.FeedViewModel
import dev.sasikanth.rss.reader.feed.ui.FeedInfoBottomSheet
import dev.sasikanth.rss.reader.feedhealth.FeedHealthViewModel
import dev.sasikanth.rss.reader.feedhealth.ui.FeedHealthScreen
import dev.sasikanth.rss.reader.groupselection.GroupSelectionViewModel
import dev.sasikanth.rss.reader.groupselection.ui.GroupSelectionSheet
import dev.sasikanth.rss.reader.opmlimport.OpmlImportViewModel
import dev.sasikanth.rss.reader.opmlimport.ui.OpmlImportScreen
import dev.sasikanth.rss.reader.premium.PremiumPaywallScreen
import dev.sasikanth.rss.reader.premium.PremiumPaywallViewModel
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.reader.ui.ImageViewerScreen
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay

fun EntryProviderScope<NavKey>.addFeedScreen(
  addFeedViewModel: () -> AddFeedViewModel,
  navigator: AppNavigator,
) {
  entry<Screen.AddFeed>(metadata = BottomSheetSceneStrategy.bottomSheet()) {
    val viewModel = viewModel { addFeedViewModel() }

    AddFeedScreen(viewModel = viewModel, dismiss = { navigator.goBack() })
  }
}

fun EntryProviderScope<NavKey>.discoveryScreen(
  discoveryViewModel: () -> DiscoveryViewModel,
  navigator: AppNavigator,
  screenModifier: Modifier = Modifier,
) {
  entry<Screen.Discovery> { discoveryRoute ->
    val viewModel = viewModel { discoveryViewModel() }
    val isFromOnboarding = discoveryRoute.isFromOnboarding

    DiscoveryScreen(
      viewModel = viewModel,
      showDoneButton = isFromOnboarding,
      onDone = {
        if (isFromOnboarding) {
          viewModel.completeOnboarding()
          navigator.navigateToMain()
        } else {
          navigator.goBack()
        }
      },
      onImportOpml = { navigator.navigate(Screen.OpmlImport) },
      openPaywall = { navigator.navigate(Screen.Paywall) },
      goBack = { navigator.goBack() },
      modifier = screenModifier,
    )
  }
}

fun EntryProviderScope<NavKey>.opmlImportScreen(
  opmlImportViewModel: () -> OpmlImportViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.OpmlImport> {
    val viewModel = viewModel { opmlImportViewModel() }

    OpmlImportScreen(
      modifier = modifier,
      viewModel = viewModel,
      goBack = { navigator.goBack() },
      onImportComplete = { navigator.navigateToMain() },
      openPaywall = { navigator.navigate(Screen.Paywall) },
    )
  }
}

fun EntryProviderScope<NavKey>.feedHealthScreen(
  feedHealthViewModel: () -> FeedHealthViewModel,
  navigator: AppNavigator,
  modifier: Modifier = Modifier,
) {
  entry<Screen.FeedHealth> {
    val viewModel = viewModel { feedHealthViewModel() }

    FeedHealthScreen(
      viewModel = viewModel,
      openFeedInfoSheet = { feedId -> navigator.navigate(Modals.FeedInfo(feedId)) },
      goBack = { navigator.goBack() },
      modifier = modifier,
    )
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
fun EntryProviderScope<NavKey>.blockedWordsScreen(
  modifier: Modifier = Modifier,
  blockedWordsViewModel: () -> BlockedWordsViewModel,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
) {
  entry<Screen.BlockedWords>(metadata = ListDetailSceneStrategy.detailPane()) { route ->
    val viewModel = viewModel { blockedWordsViewModel() }
    val hasListPaneParent =
      navigator.backStack
        .dropLastWhile { it is Screen.BlockedWords || it.isBottomSheetOverlay() }
        .lastOrNull()
        ?.let { it is Screen.Main || it is Screen.Reader || it.isSettingsDetailRoute() } == true
    val effectiveTwoPane = isTwoPane.value && hasListPaneParent
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = effectiveTwoPane,
      detailPaneSizeClass =
        if (effectiveTwoPane) detailPaneSizeClass.value else LocalRootWindowSizeClass.current,
    ) {
      BlockedWordsScreen(
        modifier = modifier,
        viewModel = viewModel,
        goBack = { navigator.goBack() },
        preselectedFeedId = route.preselectedFeedId,
        openAddSheet = route.openAddSheet,
        launchToken = route.launchToken,
      )
    }
  }
}

@OptIn(ExperimentalMaterial3AdaptiveApi::class)
internal fun EntryProviderScope<NavKey>.downloadsScreen(
  modifier: Modifier = Modifier,
  downloadsViewModel: () -> DownloadsViewModel,
  openPost: (Int, ResolvedPost, FromScreen) -> Unit,
  navigator: AppNavigator,
  isFoldablePaneLayout: State<Boolean>,
  isTwoPane: State<Boolean>,
  detailPaneSizeClass: State<WindowSizeClass>,
) {
  entry<Screen.Downloads>(metadata = ListDetailSceneStrategy.detailPane()) {
    val viewModel = viewModel { downloadsViewModel() }
    DetailFloatingPane(
      enabled = isFoldablePaneLayout.value,
      isTwoPane = isTwoPane.value,
      detailPaneSizeClass = detailPaneSizeClass.value,
    ) {
      DownloadsScreen(
        downloadsViewModel = viewModel,
        goBack = { navigator.goBack() },
        openPost = { index, post -> openPost(index, post, FromScreen.Downloads) },
        modifier = modifier,
      )
    }
  }
}

fun EntryProviderScope<NavKey>.paywallScreen(
  modifier: Modifier = Modifier,
  premiumPaywallViewModel: () -> PremiumPaywallViewModel,
  navigator: AppNavigator,
) {
  entry<Screen.Paywall> {
    val viewModel = viewModel { premiumPaywallViewModel() }
    val hasPremium by viewModel.hasPremium.collectAsStateWithLifecycle()
    val packages by viewModel.packages.collectAsStateWithLifecycle()
    val inProgress by viewModel.inProgress.collectAsStateWithLifecycle()

    LaunchedEffect(hasPremium) {
      if (hasPremium) {
        delay(1000.milliseconds)
        navigator.goBack()
      }
    }

    PremiumPaywallScreen(
      modifier = modifier,
      packages = packages,
      inProgress = inProgress,
      hasPremium = hasPremium,
      onPurchase = viewModel::purchasePackage,
      onRestore = viewModel::restorePurchases,
      goBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.imageViewerScreen(
  navigator: AppNavigator,
  isEInkMode: State<Boolean>,
  modifier: Modifier = Modifier,
) {
  entry<Screen.ImageViewer>(
    metadata =
      metadata {
        put(NavDisplay.TransitionKey) {
          if (isEInkMode.value) {
            instantCutTransitionSpec()
          } else {
            fadeIn(animationSpec = tween(durationMillis = 360)) togetherWith
              ExitTransition.KeepUntilTransitionsFinished
          }
        }
        put(NavDisplay.PopTransitionKey) {
          if (isEInkMode.value) {
            instantCutTransitionSpec()
          } else {
            EnterTransition.None togetherWith fadeOut(animationSpec = tween(durationMillis = 280))
          }
        }
        put(NavDisplay.PredictivePopTransitionKey) {
          if (isEInkMode.value) {
            instantCutPredictivePopTransitionSpec()
          } else {
            EnterTransition.None togetherWith fadeOut(animationSpec = tween(durationMillis = 280))
          }
        }
      }
  ) { imageViewerRoute ->
    ImageViewerScreen(
      modifier = modifier,
      imageUrl = imageViewerRoute.imageUrl,
      sharedElementKey = imageViewerRoute.sharedElementKey,
      memoryCacheKey = imageViewerRoute.memoryCacheKey,
      sourceCornerRadiusDp = imageViewerRoute.sourceCornerRadiusDp,
      sourceAspectRatio = imageViewerRoute.sourceAspectRatio,
      onBack = { navigator.goBack() },
    )
  }
}

fun EntryProviderScope<NavKey>.feedInfoDialog(
  feedViewModel: (SavedStateHandle) -> FeedViewModel,
  navigator: AppNavigator,
) {
  entry<Modals.FeedInfo>(metadata = BottomSheetSceneStrategy.bottomSheet()) { modalRoute ->
    val viewModel = viewModel {
      feedViewModel(SavedStateHandle(mapOf("feedId" to modalRoute.feedId)))
    }
    val isFromFeedHealth =
      navigator.backStack.lastOrNull { !it.isBottomSheetOverlay() } is Screen.FeedHealth
    FeedInfoBottomSheet(
      feedViewModel = viewModel,
      dismiss = { navigator.goBack() },
      openFeedHealth =
        if (!isFromFeedHealth) {
          {
            navigator.goBack()
            navigator.navigate(Screen.FeedHealth)
          }
        } else {
          null
        },
      openBlockedWords = { feedId, openAddSheet ->
        navigator.goBack()
        if (navigator.backStack.lastOrNull() is Screen.BlockedWords) {
          navigator.goBack()
        }
        navigator.navigate(
          Screen.BlockedWords(
            preselectedFeedId = feedId,
            openAddSheet = openAddSheet,
            launchToken = ++nextBlockedWordsLaunchToken,
          )
        )
      },
    )
  }
}

fun EntryProviderScope<NavKey>.groupSelectionDialog(
  groupSelectionViewModel: (SavedStateHandle) -> GroupSelectionViewModel,
  navigator: AppNavigator,
) {
  entry<Modals.GroupSelection>(metadata = BottomSheetSceneStrategy.bottomSheet()) { modalRoute ->
    val viewModel = viewModel {
      groupSelectionViewModel(
        SavedStateHandle(mapOf("selectedGroupIds" to modalRoute.selectedGroupIds))
      )
    }
    GroupSelectionSheet(
      viewModel = viewModel,
      dismiss = { navigator.goBack() },
      onGroupsSelect = { selectedGroupIds ->
        navigator.setResult(NavResultKey(modalRoute.resultKey), selectedGroupIds)
        navigator.goBack()
      },
    )
  }
}
