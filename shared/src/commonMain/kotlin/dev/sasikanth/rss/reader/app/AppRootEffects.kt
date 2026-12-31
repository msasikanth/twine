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

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.sync.auth.OAuthResult
import dev.sasikanth.rss.reader.home.ui.isFeaturedSectionSupported
import dev.sasikanth.rss.reader.media.AudioPlayer
import dev.sasikanth.rss.reader.platform.LinkHandler
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppAmbientBackdropController
import dev.sasikanth.rss.reader.ui.DynamicColorState
import dev.sasikanth.rss.reader.ui.DynamicColorTarget
import dev.sasikanth.rss.reader.utils.ExternalUriHandler
import dev.sasikanth.rss.reader.utils.updateWindowBackdropColor
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.settingsSyncSignInFailed

@Composable
internal fun AppDeepLinkAndEventsEffect(
  navigator: AppNavigator,
  audioPlayer: AudioPlayer,
  linkHandler: LinkHandler,
  snackbarHostState: SnackbarHostState,
  navigateToReader: Flow<ReaderScreenArgs>,
  authError: Flow<OAuthResult.Failure>,
  onCollapseReaderPane: () -> Unit,
  onOAuthRedirect: (String, LinkHandler) -> Unit,
  onCurrentlyPlayingDeepLink: (String) -> Unit,
  isOnboardingDone: suspend () -> Boolean,
) {
  val backStack = navigator.backStack
  val currentOnCollapseReaderPane by rememberUpdatedState(onCollapseReaderPane)
  val currentOnOAuthRedirect by rememberUpdatedState(onOAuthRedirect)
  val currentOnCurrentlyPlayingDeepLink by rememberUpdatedState(onCurrentlyPlayingDeepLink)
  val currentIsOnboardingDone by rememberUpdatedState(isOnboardingDone)

  LaunchedEffect(Unit) {
    launch {
      snapshotFlow { backStack.none { it is Screen.Reader } }
        .collect { noReader ->
          if (noReader) {
            currentOnCollapseReaderPane()
          }
        }
    }

    navigateToReader.onEach { args -> navigator.navigateToReader(args) }.launchIn(this)

    authError
      .onEach { snackbarHostState.showSnackbar(getString(Res.string.settingsSyncSignInFailed)) }
      .launchIn(this)

    launch {
      ExternalUriHandler.uri.collect { uri ->
        if (uri != null) {
          if (uri.startsWith("twine://oauth") || uri.startsWith("com.googleusercontent.apps.")) {
            currentOnOAuthRedirect(uri, linkHandler)
          } else if (uri == "twine://bookmarks") {
            navigator.navigateToMain(startTab = Screen.Main.TAB_BOOKMARKS)
          } else if (uri == "twine://reader/currently-playing") {
            val playingPostId = audioPlayer.playbackState.value.playingPostId
            if (playingPostId != null) {
              currentOnCurrentlyPlayingDeepLink(playingPostId)
            }
          } else {
            val screen = DeepLinkParser.parse(uri)
            if (screen != null) {
              if (screen is Screen.Paywall && !currentIsOnboardingDone()) {
                if (
                  backStack.none {
                    it is Screen.Onboarding ||
                      it is Screen.OnboardingPlans ||
                      it is Screen.AccountSelection
                  }
                ) {
                  navigator.navigateToOnboarding()
                }
                navigator.navigate(screen)
              } else {
                if (!navigator.popUpTo(Screen.Main::class, inclusive = false)) {
                  navigator.navigateToMain()
                }
                navigator.navigate(screen)
              }
            }
          }
          ExternalUriHandler.consume()
        }
      }
    }
  }
}

@OptIn(FlowPreview::class)
@Composable
internal fun AppDynamicColorAndBackdropEffect(
  windowSizeClass: WindowSizeClass,
  themeVariant: ThemeVariant,
  blockImages: Boolean,
  showReaderView: Boolean,
  useDarkTheme: Boolean,
  dynamicColorState: DynamicColorState,
  ambientBackdropController: AppAmbientBackdropController,
  resolveRootCanvasColor: () -> Color,
  isEInkMode: Boolean = false,
) {
  val isFeaturedSupported =
    isFeaturedSectionSupported(platform = platform, rootWindowSizeClass = windowSizeClass)
  val isDynamicColorSyncEnabled =
    !isEInkMode &&
      themeVariant == ThemeVariant.Dynamic &&
      !blockImages &&
      (isFeaturedSupported || showReaderView)
  val preferReaderOnlyDynamicColor = !isFeaturedSupported

  LaunchedEffect(
    isDynamicColorSyncEnabled,
    preferReaderOnlyDynamicColor,
    useDarkTheme,
    dynamicColorState,
    ambientBackdropController,
  ) {
    if (!isDynamicColorSyncEnabled) {
      ambientBackdropController.resetReaderSeed()
      dynamicColorState.reset()
      return@LaunchedEffect
    }
    val includeLight = !useDarkTheme
    if (includeLight) {
      dynamicColorState.syncLightIfNeeded()
    }
    snapshotFlow {
        ambientBackdropController.resolveDynamicColorTarget(
          preferReaderOnly = preferReaderOnlyDynamicColor
        )
      }
      .distinctUntilChanged()
      .collectLatest { target ->
        when (target) {
          is DynamicColorTarget.Continuous ->
            dynamicColorState.animate(
              fromSeedColor = target.fromSeedColor,
              toSeedColor = target.toSeedColor,
              progress = target.progress,
              includeLight = includeLight,
            )
          is DynamicColorTarget.Animated ->
            dynamicColorState.animateTo(
              targetSeedColor = target.seedColor,
              includeLight = includeLight,
            )
          DynamicColorTarget.KeepCurrent -> Unit
        }
      }
  }

  if (platform is Platform.Desktop) {
    LaunchedEffect(resolveRootCanvasColor) {
      updateWindowBackdropColor(resolveRootCanvasColor())
      snapshotFlow { resolveRootCanvasColor() }
        .distinctUntilChanged()
        .debounce(100.milliseconds)
        .collect { color -> updateWindowBackdropColor(color) }
    }
  }
}
