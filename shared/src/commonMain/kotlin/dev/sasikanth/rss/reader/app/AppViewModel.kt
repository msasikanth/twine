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

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.billing.BillingHandler
import dev.sasikanth.rss.reader.billing.SubscriptionResult
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.data.repository.AppThemeMode
import dev.sasikanth.rss.reader.data.repository.DebugSettingsRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.ObservableActiveSource
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.sync.auth.OAuthManager
import dev.sasikanth.rss.reader.data.sync.auth.OAuthResult
import dev.sasikanth.rss.reader.data.utils.PostsFilterUtils
import dev.sasikanth.rss.reader.debug.toKermitSeverity
import dev.sasikanth.rss.reader.media.AudioPlayer
import dev.sasikanth.rss.reader.platform.LinkHandler
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs.FromScreen
import dev.sasikanth.rss.reader.ui.EInkModeState
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import me.tatarka.inject.annotations.Inject

@Stable
@Inject
class AppViewModel(
  private val refreshPolicy: RefreshPolicy,
  private val feedRepository: FeedRepository,
  private val postRepository: PostRepository,
  private val settingsRepository: SettingsRepository,
  private val debugSettingsRepository: DebugSettingsRepository,
  private val observableActiveSource: ObservableActiveSource,
  private val syncCoordinator: SyncCoordinator,
  private val oAuthManager: OAuthManager,
  private val appInfo: AppInfo,
  private val appIconManager: AppIconManager,
  private val billingHandler: BillingHandler,
) : ViewModel() {

  private val _state =
    MutableStateFlow(
      AppState.DEFAULT.copy(versionName = appInfo.versionName, platform = appInfo.platform)
    )
  val state: StateFlow<AppState>
    get() = _state

  private val _navigateToReader = MutableSharedFlow<ReaderScreenArgs>()
  val navigateToReader: SharedFlow<ReaderScreenArgs> = _navigateToReader.asSharedFlow()

  private val _authError = MutableSharedFlow<OAuthResult.Failure>()
  val authError: SharedFlow<OAuthResult.Failure> = _authError.asSharedFlow()

  init {
    refreshFeedsOnLaunch()
    setupSessionTracking()
    migrateLegacyAppIcon()
    restoreAppIcon()
    backfillFeedFavIconDefaults()

    viewModelScope.launch { oAuthManager.loopbackRedirects.collect { uri -> completeSignIn(uri) } }

    viewModelScope.launch {
      val isOnboardingDone = settingsRepository.isOnboardingDone.first()
      val lastSeenChangelogVersion = settingsRepository.lastSeenChangelogVersion.first()
      if (isOnboardingDone && lastSeenChangelogVersion != appInfo.versionName) {
        _state.update { it.copy(showChangelog = true) }
        val showBanner = shouldShowChangelogPricingBanner()
        _state.update { it.copy(showChangelogPricingBanner = showBanner) }
      }
    }

    combine(
        combine(
          settingsRepository.appThemeMode,
          settingsRepository.useAmoled,
          settingsRepository.themeVariant,
          settingsRepository.appFontStyle,
          ::AppAppearanceSettings,
        ),
        combine(
          settingsRepository.appFontScaleFactor,
          settingsRepository.showReaderView,
          settingsRepository.blockImages,
          ::Triple,
        ),
        combine(
          settingsRepository.readerFontStyle,
          settingsRepository.readerFontScaleFactor,
          settingsRepository.readerLineHeightScaleFactor,
          settingsRepository.readerFocusReading,
          ::ReaderAppearanceSettings,
        ),
      ) { appearanceSettings, (appFontScaleFactor, showReaderView, blockImages), readerAppearance ->
        _state.update {
          it.copy(
            appThemeMode = appearanceSettings.appThemeMode,
            useAmoled = appearanceSettings.useAmoled,
            themeVariant = appearanceSettings.themeVariant,
            appFont = appearanceSettings.appFont,
            appFontScaleFactor = appFontScaleFactor,
            showReaderView = showReaderView,
            blockImages = blockImages,
            readerFont = readerAppearance.readerFont,
            readerFontScaleFactor = readerAppearance.fontScaleFactor,
            readerLineHeightScaleFactor = readerAppearance.lineHeightScaleFactor,
            readerFocusReadingEnabled = readerAppearance.focusReadingEnabled,
          )
        }
      }
      .launchIn(viewModelScope)

    combine(
        settingsRepository.eInkModeEnabled,
        settingsRepository.eInkHalftoneStyle,
        settingsRepository.eInkListPaginationBarEnabled,
        ::EInkModeState,
      )
      .onEach { eInkMode -> _state.update { it.copy(eInkMode = eInkMode) } }
      .launchIn(viewModelScope)

    if (appInfo.isDebugBuild) {
      combine(
          debugSettingsRepository.showFpsOverlay,
          debugSettingsRepository.showWindowSizeOverlay,
          ::Pair,
        )
        .onEach { (showFpsOverlay, showWindowSizeOverlay) ->
          _state.update {
            it.copy(showFpsOverlay = showFpsOverlay, showWindowSizeOverlay = showWindowSizeOverlay)
          }
        }
        .launchIn(viewModelScope)

      debugSettingsRepository.logSeverity
        .onEach { severity -> Logger.setMinSeverity(severity.toKermitSeverity()) }
        .launchIn(viewModelScope)
    }
  }

  fun onPostOpened(postId: String) {
    markPostAsRead(postId)
  }

  fun markPostAsRead(id: String) {
    viewModelScope.launch { postRepository.updatePostReadStatus(read = true, id = id) }
  }

  fun refreshFeeds() {
    viewModelScope.launch {
      when (val activeSource = observableActiveSource.currentActiveSource) {
        is FeedGroup -> syncCoordinator.triggerPull(activeSource.feedIds)
        is Feed -> syncCoordinator.triggerPull(activeSource.id)
        else -> syncCoordinator.triggerPull(isManual = true)
      }
    }
  }

  fun cycleThemeMode() {
    viewModelScope.launch {
      val current = settingsRepository.appThemeMode.first()
      val next =
        when (current) {
          AppThemeMode.Auto -> AppThemeMode.Light
          AppThemeMode.Light -> AppThemeMode.Dark
          AppThemeMode.Dark -> AppThemeMode.Auto
        }
      settingsRepository.updateAppTheme(next)
    }
  }

  fun toggleEInkMode() {
    viewModelScope.launch {
      val current = settingsRepository.eInkModeEnabled.first()
      settingsRepository.toggleEInkMode(!current)
    }
  }

  fun toggleReaderFocusReading() {
    viewModelScope.launch {
      val current = settingsRepository.readerFocusReading.first()
      settingsRepository.toggleReaderFocusReading(!current)
    }
  }

  fun seekAudio(audioPlayer: AudioPlayer, forward: Boolean) {
    viewModelScope.launch {
      val playback = audioPlayer.playbackState.value
      if (playback.playingPostId == null) return@launch
      val delta =
        if (forward) {
          settingsRepository.audioSeekForwardDuration.first().millis
        } else {
          -settingsRepository.audioSeekBackwardDuration.first().millis
        }
      val rawTarget = playback.currentPosition + delta
      val target =
        if (playback.duration > 0L) {
          rawTarget.coerceIn(0L, playback.duration)
        } else {
          rawTarget.coerceAtLeast(0L)
        }
      audioPlayer.seekTo(target)
    }
  }

  suspend fun isOnboardingDone(): Boolean {
    if (settingsRepository.isOnboardingDone.first()) return true
    return (feedRepository.numberOfFeeds().firstOrNull() ?: 0L) > 0L
  }

  fun onChangelogDismissed() {
    viewModelScope.launch {
      settingsRepository.updateLastSeenChangelogVersion(appInfo.versionName)
      _state.update { it.copy(showChangelog = false, showChangelogPricingBanner = false) }
    }
  }

  fun onCurrentlyPlayingDeepLink(playingPostId: String) {
    viewModelScope.launch {
      val post = postRepository.resolvedPostById(playingPostId) ?: return@launch

      val activeSource = observableActiveSource.currentActiveSource
      val postsType = settingsRepository.postsType.first()

      val isInActiveSource =
        when (activeSource) {
          is Feed -> activeSource.id == post.sourceId
          is FeedGroup -> activeSource.feedIds.contains(post.sourceId)
          null -> true
          else -> false
        }

      val unreadOnly = PostsFilterUtils.shouldGetUnreadPostsOnly(postsType)
      val isReadStatusCompatible = unreadOnly == null || (unreadOnly == !post.read)

      val lastRefreshedAt = refreshPolicy.fetchLastRefreshedAt()
      val postsAfter =
        if (lastRefreshedAt != null) {
          PostsFilterUtils.postsThresholdTime(
            postsType,
            lastRefreshedAt.toLocalDateTime(TimeZone.currentSystemDefault()),
          )
        } else {
          Instant.DISTANT_PAST
        }
      val isDateCompatible = post.date > postsAfter

      if (!isInActiveSource || !isReadStatusCompatible || !isDateCompatible) {
        observableActiveSource.clearSelection()
        settingsRepository.updatePostsType(PostsType.ALL)
        settingsRepository.postsType.filter { it == PostsType.ALL }.first()
      }

      val finalActiveSource = observableActiveSource.currentActiveSource
      val finalPostsType = settingsRepository.postsType.first()
      val finalPostsSortOrder = settingsRepository.postsSortOrder.first()
      val finalLastRefreshedAt = refreshPolicy.fetchLastRefreshedAt()
      val finalPostsAfter =
        if (finalLastRefreshedAt != null) {
          PostsFilterUtils.postsThresholdTime(
            finalPostsType,
            finalLastRefreshedAt.toLocalDateTime(TimeZone.currentSystemDefault()),
          )
        } else {
          Instant.DISTANT_PAST
        }

      val finalActiveSourceIds =
        when (finalActiveSource) {
          is Feed -> listOf(finalActiveSource.id)
          is FeedGroup -> finalActiveSource.feedIds
          else -> emptyList()
        }
      val finalUnreadOnly = PostsFilterUtils.shouldGetUnreadPostsOnly(finalPostsType)
      val postsUpperBound = finalLastRefreshedAt ?: Clock.System.now()

      val position =
        postRepository.postPosition(
          postId = playingPostId,
          sourceId = post.sourceId,
          activeSourceIds = finalActiveSourceIds,
          postsSortOrder = finalPostsSortOrder,
          unreadOnly = finalUnreadOnly,
          after = finalPostsAfter,
          postsUpperBound = postsUpperBound,
        )

      if (position != null) {
        _navigateToReader.emit(
          ReaderScreenArgs(
            postIndex = position,
            postId = playingPostId,
            fromScreen = FromScreen.AudioPlayer,
          )
        )
      }
    }
  }

  fun onOAuthRedirect(uri: String, linkHandler: LinkHandler) {
    viewModelScope.launch {
      completeSignIn(uri)
      linkHandler.close()
    }
  }

  fun openPostInBrowser(postId: String, linkHandler: LinkHandler) {
    viewModelScope.launch {
      val post = postRepository.resolvedPostById(postId) ?: return@launch
      linkHandler.openLink(post.link)
      postRepository.updatePostReadStatus(read = true, id = post.id)
    }
  }

  private suspend fun completeSignIn(uri: String) {
    val wasOnboardingDone = settingsRepository.isOnboardingDone.first()
    when (val result = oAuthManager.handleRedirect(uri)) {
      OAuthResult.Success -> {
        if (wasOnboardingDone) {
          syncCoordinator.triggerPull()
        }
      }
      OAuthResult.Cancelled -> Unit
      is OAuthResult.Failure -> _authError.emit(result)
    }
  }

  fun openChangelog() {
    viewModelScope.launch {
      _state.update { it.copy(showChangelog = true) }
      val showBanner = shouldShowChangelogPricingBanner()
      _state.update { it.copy(showChangelogPricingBanner = showBanner) }
    }
  }

  private suspend fun shouldShowChangelogPricingBanner(): Boolean {
    if (appInfo.isFoss || !billingHandler.canSubscribe()) return false
    return billingHandler.customerResult() is SubscriptionResult.NotSubscribed
  }

  private fun backfillFeedFavIconDefaults() {
    viewModelScope.launch {
      settingsRepository.consumeFeedFavIconDefaultToBackfill()?.let { showFavIcon ->
        feedRepository.updateAllFeedsShowFavIcon(showFavIcon)
      }
    }
  }

  private fun migrateLegacyAppIcon() {
    viewModelScope.launch {
      val legacyIcon = settingsRepository.pendingLegacyAppIcon() ?: return@launch
      val migratedIcon = appIconManager.migrateLegacyIcon(legacyIcon) ?: return@launch
      settingsRepository.updateAppIcon(migratedIcon)
    }
  }

  private fun restoreAppIcon() {
    viewModelScope.launch { appIconManager.restoreIcon(settingsRepository.appIcon.first()) }
  }

  private fun refreshFeedsOnLaunch() {
    viewModelScope.launch {
      delay(1500.milliseconds)
      if (
        shouldTriggerLaunchSync(
          syncOnAppLaunch = settingsRepository.syncOnAppLaunch.first(),
          hasRefreshPolicyExpired = refreshPolicy::hasExpired,
          syncState = syncCoordinator.syncState.value,
        )
      ) {
        syncCoordinator.triggerPull()
      }
    }
  }

  private fun setupSessionTracking() {
    viewModelScope.launch {
      val currentTime = Clock.System.now()
      val installDate = settingsRepository.installDate.first()

      if (installDate == null) {
        settingsRepository.updateInstallDate(currentTime)
      }

      settingsRepository.incrementUserSessionCount()
    }
  }
}

private data class AppAppearanceSettings(
  val appThemeMode: AppThemeMode,
  val useAmoled: Boolean,
  val themeVariant: ThemeVariant,
  val appFont: AppFont,
)

private data class ReaderAppearanceSettings(
  val readerFont: AppFont?,
  val fontScaleFactor: Float,
  val lineHeightScaleFactor: Float,
  val focusReadingEnabled: Boolean,
)

internal suspend fun shouldTriggerLaunchSync(
  syncOnAppLaunch: Boolean,
  hasRefreshPolicyExpired: suspend () -> Boolean,
  syncState: SyncState,
): Boolean {
  if (syncState is SyncState.InProgress) return false
  return syncOnAppLaunch || hasRefreshPolicyExpired()
}
