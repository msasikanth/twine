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
package dev.sasikanth.rss.reader.settings

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.PagingData
import androidx.paging.cachedIn
import coil3.ImageLoader
import dev.sasikanth.rss.reader.app.AppIcon
import dev.sasikanth.rss.reader.app.AppIconManager
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.isAppIconBadgeSupported
import dev.sasikanth.rss.reader.app.isBackgroundRunningSupported
import dev.sasikanth.rss.reader.billing.BillingHandler
import dev.sasikanth.rss.reader.components.LocalNetworkPermissionPrompt
import dev.sasikanth.rss.reader.core.model.local.DrawerNavigationItem
import dev.sasikanth.rss.reader.core.model.local.NavigationDrawerConfig
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.core.model.local.User
import dev.sasikanth.rss.reader.core.network.localnetwork.LocalNetworkPermissionManager
import dev.sasikanth.rss.reader.core.network.localnetwork.LocalNetworkPermissionResult
import dev.sasikanth.rss.reader.data.audio.AudioDownloadManager
import dev.sasikanth.rss.reader.data.opml.OpmlFeed
import dev.sasikanth.rss.reader.data.opml.OpmlFeedGroup
import dev.sasikanth.rss.reader.data.opml.OpmlManager
import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.data.repository.AppThemeMode
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.data.repository.AudioMarkAsReadThreshold
import dev.sasikanth.rss.reader.data.repository.BlockedWordsRepository
import dev.sasikanth.rss.reader.data.repository.BrowserType
import dev.sasikanth.rss.reader.data.repository.DatabaseMaintenanceRepository
import dev.sasikanth.rss.reader.data.repository.DebugSettingsRepository
import dev.sasikanth.rss.reader.data.repository.EInkHalftoneStyle
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.FeedsOrderBy
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.MarkAsReadOn
import dev.sasikanth.rss.reader.data.repository.Period
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.sync.CloudServiceProvider
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.sync.auth.OAuthManager
import dev.sasikanth.rss.reader.media.tts.ArticleTtsManager
import dev.sasikanth.rss.reader.notifications.Notifier
import dev.sasikanth.rss.reader.utils.Constants
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

@OptIn(ExperimentalCoroutinesApi::class)
@Stable
@Inject
class SettingsViewModel(
  private val sourceRepository: SourceRepository,
  private val feedRepository: FeedRepository,
  private val databaseMaintenanceRepository: DatabaseMaintenanceRepository,
  val appInfo: AppInfo,
  private val settingsRepository: SettingsRepository,
  private val debugSettingsRepository: DebugSettingsRepository,
  private val userRepository: UserRepository,
  private val opmlManager: OpmlManager,
  private val billingHandler: BillingHandler,
  private val notifier: Notifier,
  private val syncCoordinator: SyncCoordinator,
  private val oAuthManager: OAuthManager,
  private val appIconManager: AppIconManager,
  private val refreshPolicy: RefreshPolicy,
  private val imageLoader: ImageLoader,
  private val blockedWordsRepository: BlockedWordsRepository,
  private val localNetworkPermissionManager: LocalNetworkPermissionManager,
  private val audioDownloadRepository: AudioDownloadRepository,
  private val audioDownloadManager: AudioDownloadManager,
  private val articleTtsManager: ArticleTtsManager,
  val availableProviders: Set<CloudServiceProvider>,
) : ViewModel() {

  val sources: Flow<PagingData<Source>> by lazy {
    Pager(config = PagingConfig(pageSize = 20)) {
        sourceRepository.sources(orderBy = FeedsOrderBy.Alphabetical)
      }
      .flow
      .cachedIn(viewModelScope)
  }

  private val _state =
    MutableStateFlow(
      SettingsState.default(appInfo)
        .copy(
          canChangeAppIcon = appIconManager.isSupported,
          canCloseToTray = isBackgroundRunningSupported,
          canShowUnreadBadge = isAppIconBadgeSupported,
          isArticleTtsSupported = articleTtsManager.isSupported,
          articleTtsModelState = articleTtsManager.modelState.value,
          articleTtsModelDisplayName = articleTtsManager.modelDisplayName,
          articleTtsEstimatedDownloadBytes = articleTtsManager.estimatedDownloadSizeBytes,
        )
    )
  val state: StateFlow<SettingsState>
    get() = _state

  init {
    combine(
        combine(
          combine(
            settingsRepository.showReaderView,
            settingsRepository.alwaysFetchSourceArticle,
            ::Pair,
          ),
          settingsRepository.browserType,
          settingsRepository.showUnreadPostsCount,
          settingsRepository.postsDeletionPeriod,
          settingsRepository.markAsReadOn,
        ) {
          (showReaderView, alwaysFetchSourceArticle),
          browserType,
          showUnreadPostsCount,
          postsDeletionPeriod,
          markAsReadOn ->
          SettingsGroup1(
            browserType = browserType,
            showUnreadPostsCount = showUnreadPostsCount,
            postsDeletionPeriod = postsDeletionPeriod,
            showReaderView = showReaderView,
            alwaysFetchSourceArticle = alwaysFetchSourceArticle,
            markAsReadOn = markAsReadOn,
          )
        },
        combine(
          combine(
            settingsRepository.appThemeMode,
            settingsRepository.useAmoled,
            settingsRepository.appFontStyle,
            settingsRepository.appFontScaleFactor,
            ::SettingsGroupAppearance,
          ),
          combine(
            settingsRepository.themeVariant,
            settingsRepository.showFeaturedSection,
            settingsRepository.appIcon,
            settingsRepository.showPinnedSources,
            ::SettingsGroup2,
          ),
        ) { appearance, group2 ->
          SettingsGroupCombined(
            appThemeMode = appearance.appThemeMode,
            useAmoled = appearance.useAmoled,
            appFont = appearance.appFont,
            appFontScaleFactor = appearance.appFontScaleFactor,
            themeVariant = group2.themeVariant,
            showFeaturedSection = group2.showFeaturedSection,
            appIcon = group2.appIcon,
            showPinnedSources = group2.showPinnedSources,
          )
        },
        combine(
          settingsRepository.homeViewMode,
          settingsRepository.blockImages,
          settingsRepository.downloadFullContent,
          settingsRepository.enableAutoSync,
          settingsRepository.audioMarkAsReadThreshold,
          ::SettingsGroup3,
        ),
        combine(
          settingsRepository.enableNotifications,
          settingsRepository.groupByFeedNotifications,
          settingsRepository.confirmMarkAllAsRead,
          refreshPolicy.lastSyncedAtFlow,
          userRepository.user(),
          ::SettingsGroup4,
        ),
      ) { group1, combinedGroup, group3, group4 ->
        Settings(
          browserType = group1.browserType,
          showUnreadPostsCount = group1.showUnreadPostsCount,
          postsDeletionPeriod = group1.postsDeletionPeriod,
          showReaderView = group1.showReaderView,
          alwaysFetchSourceArticle = group1.alwaysFetchSourceArticle,
          appThemeMode = combinedGroup.appThemeMode,
          themeVariant = combinedGroup.themeVariant,
          useAmoled = combinedGroup.useAmoled,
          appFont = combinedGroup.appFont,
          appFontScaleFactor = combinedGroup.appFontScaleFactor,
          enableAutoSync = group3.enableAutoSync,
          showFeaturedSection = combinedGroup.showFeaturedSection,
          showPinnedSources = combinedGroup.showPinnedSources,
          markAsReadOn = group1.markAsReadOn,
          audioMarkAsReadThreshold = group3.audioMarkAsReadThreshold,
          confirmMarkAllAsRead = group4.confirmMarkAllAsRead,
          homeViewMode = group3.homeViewMode,
          blockImages = group3.blockImages,
          enableNotifications = group4.enableNotifications,
          groupByFeedNotifications = group4.groupByFeedNotifications,
          downloadFullContent = group3.downloadFullContent,
          lastSyncedAt = group4.lastSyncedAt,
          hasCloudServiceSignedIn = group4.user != null,
          signedInService = group4.user?.serviceType,
          appIcon = combinedGroup.appIcon,
        )
      }
      .onEach { settings ->
        _state.update {
          it.copy(
            browserType = settings.browserType,
            showUnreadPostsCount = settings.showUnreadPostsCount,
            postsDeletionPeriod = settings.postsDeletionPeriod,
            showReaderView = settings.showReaderView,
            alwaysFetchSourceArticle = settings.alwaysFetchSourceArticle,
            appThemeMode = settings.appThemeMode,
            themeVariant = settings.themeVariant,
            useAmoled = settings.useAmoled,
            appFont = settings.appFont,
            appFontScaleFactor = settings.appFontScaleFactor,
            enableAutoSync = settings.enableAutoSync,
            showFeaturedSection = settings.showFeaturedSection,
            showPinnedSources = settings.showPinnedSources,
            markAsReadOn = settings.markAsReadOn,
            audioMarkAsReadThreshold = settings.audioMarkAsReadThreshold,
            confirmMarkAllAsRead = settings.confirmMarkAllAsRead,
            homeViewMode = settings.homeViewMode,
            blockImages = settings.blockImages,
            enableNotifications = settings.enableNotifications,
            groupByFeedNotifications = settings.groupByFeedNotifications,
            downloadFullContent = settings.downloadFullContent,
            lastSyncedAt = settings.lastSyncedAt,
            hasCloudServiceSignedIn = settings.hasCloudServiceSignedIn,
            signedInService = settings.signedInService,
            appIcon = settings.appIcon,
          )
        }
      }
      .launchIn(viewModelScope)

    syncCoordinator.syncState
      .onEach { syncState ->
        _state.update {
          it.copy(
            syncProgress =
              when (syncState) {
                SyncState.Idle -> SettingsState.SyncProgress.Idle
                is SyncState.InProgress -> SettingsState.SyncProgress.Syncing
                SyncState.Complete -> SettingsState.SyncProgress.Success
                is SyncState.Error -> SettingsState.SyncProgress.Failure(syncState.exception)
              }
          )
        }
      }
      .launchIn(viewModelScope)

    feedRepository
      .hasFeeds()
      .onEach { hasFeeds -> _state.update { it.copy(hasFeeds = hasFeeds) } }
      .launchIn(viewModelScope)

    blockedWordsRepository
      .words()
      .onEach { words -> _state.update { it.copy(blockedWordsCount = words.size) } }
      .launchIn(viewModelScope)

    audioDownloadRepository
      .observeSummary()
      .onEach { summary -> _state.update { it.copy(audioDownloadsSummary = summary) } }
      .launchIn(viewModelScope)

    settingsRepository.autoDeletePlayedAudioDownloads
      .onEach { enabled -> _state.update { it.copy(autoDeletePlayedAudioDownloads = enabled) } }
      .launchIn(viewModelScope)

    settingsRepository.syncOnAppLaunch
      .onEach { enabled -> _state.update { it.copy(syncOnAppLaunch = enabled) } }
      .launchIn(viewModelScope)

    settingsRepository.closeToTray
      .onEach { enabled -> _state.update { it.copy(closeToTray = enabled) } }
      .launchIn(viewModelScope)

    settingsRepository.showUnreadBadge
      .onEach { enabled -> _state.update { it.copy(showUnreadBadge = enabled) } }
      .launchIn(viewModelScope)

    settingsRepository.eInkModeEnabled
      .onEach { enabled -> _state.update { it.copy(eInkModeEnabled = enabled) } }
      .launchIn(viewModelScope)

    settingsRepository.eInkTapToPageEnabled
      .onEach { enabled -> _state.update { it.copy(eInkTapToPageEnabled = enabled) } }
      .launchIn(viewModelScope)

    settingsRepository.eInkVolumeKeyPagingEnabled
      .onEach { enabled -> _state.update { it.copy(eInkVolumeKeyPagingEnabled = enabled) } }
      .launchIn(viewModelScope)

    settingsRepository.eInkHalftoneStyle
      .onEach { style -> _state.update { it.copy(eInkHalftoneStyle = style) } }
      .launchIn(viewModelScope)

    settingsRepository.navigationDrawerConfig
      .onEach { config -> _state.update { it.copy(navigationDrawerConfig = config) } }
      .launchIn(viewModelScope)

    articleTtsManager.modelState
      .onEach { modelState -> _state.update { it.copy(articleTtsModelState = modelState) } }
      .launchIn(viewModelScope)

    opmlManager.result
      .onEach { result -> _state.update { it.copy(opmlResult = result) } }
      .launchIn(viewModelScope)

    settingsRepository.defaultSourceId
      .flatMapLatest { defaultSourceId ->
        if (defaultSourceId != null) {
          sourceRepository.source(id = defaultSourceId)
        } else {
          flowOf(null)
        }
      }
      .onEach { defaultSource -> _state.update { it.copy(defaultSource = defaultSource) } }
      .launchIn(viewModelScope)

    if (appInfo.isDebugBuild) {
      debugSettingsRepository.subscriptionOverride
        .drop(1)
        .onEach { loadSubscriptionStatus() }
        .launchIn(viewModelScope)
    }
  }

  fun dispatch(event: SettingsEvent) {
    when (event) {
      is SettingsEvent.UpdateBrowserType -> updateBrowserType(event.browserType)
      is SettingsEvent.ToggleShowUnreadPostsCount -> toggleShowUnreadPostsCount(event.value)
      is SettingsEvent.ToggleShowReaderView -> toggleShowReaderView(event.value)
      is SettingsEvent.ToggleAlwaysFetchSourceArticle -> toggleAlwaysFetchSourceArticle(event.value)
      is SettingsEvent.ToggleAutoSync -> toggleAutoSync(event.value)
      is SettingsEvent.ToggleSyncOnAppLaunch -> toggleSyncOnAppLaunch(event.value)
      is SettingsEvent.ToggleCloseToTray -> toggleCloseToTray(event.value)
      is SettingsEvent.ToggleShowUnreadBadge -> toggleShowUnreadBadge(event.value)
      is SettingsEvent.ToggleShowFeaturedSection -> toggleShowFeaturedSection(event.value)
      is SettingsEvent.ToggleShowPinnedSources -> toggleShowPinnedSources(event.value)
      SettingsEvent.ImportOpmlClicked -> importOpmlClicked()
      SettingsEvent.ExportOpmlClicked -> exportOpmlClicked()
      SettingsEvent.CancelOpmlImportOrExport -> cancelOpmlImportOrExport()
      is SettingsEvent.PostsDeletionPeriodChanged -> postsDeletionPeriodChanged(event.newPeriod)
      is SettingsEvent.OnAppThemeModeChanged -> onAppThemeModeChanged(event.appThemeMode)
      is SettingsEvent.OnThemeVariantChanged -> onThemeVariantChanged(event.themeVariant)
      is SettingsEvent.OnAppFontChanged -> onAppFontChanged(event.appFont)
      is SettingsEvent.OnAppFontScaleChanged -> onAppFontScaleChanged(event.scaleFactor)
      is SettingsEvent.ToggleAmoled -> toggleAmoled(event.value)
      is SettingsEvent.ToggleEInkMode -> toggleEInkMode(event.value)
      is SettingsEvent.ToggleEInkTapToPage -> toggleEInkTapToPage(event.value)
      is SettingsEvent.ToggleEInkVolumeKeyPaging -> toggleEInkVolumeKeyPaging(event.value)
      is SettingsEvent.OnEInkHalftoneStyleChanged -> updateEInkHalftoneStyle(event.style)
      is SettingsEvent.MarkAsReadOnChanged -> markAsReadOnChanged(event.newMarkAsReadOn)
      is SettingsEvent.ToggleConfirmMarkAllAsRead -> toggleConfirmMarkAllAsRead(event.value)
      is SettingsEvent.AudioMarkAsReadThresholdChanged ->
        audioMarkAsReadThresholdChanged(event.threshold)
      is SettingsEvent.LoadSubscriptionStatus -> loadSubscriptionStatus()
      is SettingsEvent.MarkOpenPaywallAsDone -> {
        _state.update { it.copy(openPaywall = false) }
      }
      is SettingsEvent.ChangeHomeViewMode -> changeHomeViewMode(event.homeViewMode)
      is SettingsEvent.ToggleBlockImages -> toggleBlockImages(event.value)
      is SettingsEvent.ToggleNotifications -> toggleNotifications(event.value)
      is SettingsEvent.ToggleGroupByFeedNotifications -> toggleGroupByFeedNotifications(event.value)
      is SettingsEvent.ToggleDownloadFullContent -> toggleDownloadFullContent(event.value)
      is SettingsEvent.ToggleAutoDeletePlayedAudioDownloads ->
        toggleAutoDeletePlayedAudioDownloads(event.value)
      is SettingsEvent.SyncClicked -> syncClicked(event.provider)
      is SettingsEvent.ReauthenticateClicked -> reauthenticateClicked(event.serviceType)
      SettingsEvent.TriggerSync -> triggerSync()
      is SettingsEvent.SignOutClicked -> signOutClicked()
      SettingsEvent.ClearAuthUrl -> _state.update { it.copy(authUrlToOpen = null) }
      is SettingsEvent.OnAppIconChanged -> onAppIconChanged(event.appIcon)
      SettingsEvent.DeleteAppData -> deleteAppData()
      is SettingsEvent.OnOpmlFeedsSelected -> onOpmlFeedsSelected(event.feeds)
      SettingsEvent.ClearOpmlFeedsToSelect -> {
        _state.update { it.copy(opmlFeedsToSelect = null) }
      }
      SettingsEvent.MarkFreeFeedLimitWarningAsDone -> {
        _state.update { it.copy(showFreeFeedLimitWarning = false) }
      }
      is SettingsEvent.OnDefaultSourceChanged -> onDefaultSourceChanged(event.sourceId)
      SettingsEvent.ShowLocalNetworkPermissionPrompt -> {
        _state.update {
          it.copy(localNetworkPermissionPrompt = LocalNetworkPermissionPrompt.Rationale)
        }
      }
      SettingsEvent.RequestLocalNetworkPermission -> requestLocalNetworkPermission()
      SettingsEvent.OpenLocalNetworkSettings -> {
        _state.update { it.copy(localNetworkPermissionPrompt = null) }
        localNetworkPermissionManager.openAppSettings()
      }
      SettingsEvent.DismissLocalNetworkPermission -> {
        _state.update { it.copy(localNetworkPermissionPrompt = null) }
      }
      is SettingsEvent.UpdateNavigationDrawerOrder -> updateNavigationDrawerOrder(event.order)
      is SettingsEvent.ToggleNavigationDrawerItemVisibility ->
        toggleNavigationDrawerItemVisibility(event.item, event.visible)
      SettingsEvent.ResetNavigationDrawerConfig -> resetNavigationDrawerConfig()
      SettingsEvent.DownloadArticleTtsModel -> articleTtsManager.downloadModel()
      SettingsEvent.CancelArticleTtsModelDownload -> articleTtsManager.cancelDownload()
      SettingsEvent.DeleteArticleTtsModel -> {
        viewModelScope.launch { articleTtsManager.deleteModel() }
      }
    }
  }

  private fun updateNavigationDrawerOrder(order: List<DrawerNavigationItem>) {
    _state.update {
      it.copy(navigationDrawerConfig = it.navigationDrawerConfig.copy(order = order).normalized())
    }
    viewModelScope.launch { settingsRepository.updateNavigationDrawerOrder(order) }
  }

  private fun toggleNavigationDrawerItemVisibility(item: DrawerNavigationItem, visible: Boolean) {
    _state.update {
      val current = it.navigationDrawerConfig.hiddenItems
      val updated = if (visible) current - item else current + item
      it.copy(navigationDrawerConfig = it.navigationDrawerConfig.copy(hiddenItems = updated))
    }
    viewModelScope.launch { settingsRepository.toggleNavigationDrawerItemVisibility(item, visible) }
  }

  private fun resetNavigationDrawerConfig() {
    _state.update { it.copy(navigationDrawerConfig = NavigationDrawerConfig.Default) }
    viewModelScope.launch { settingsRepository.resetNavigationDrawerConfig() }
  }

  private fun onDefaultSourceChanged(sourceId: String?) {
    viewModelScope.launch { settingsRepository.updateDefaultSourceId(sourceId) }
  }

  private fun onOpmlFeedsSelected(feeds: List<OpmlFeed>) {
    viewModelScope.launch {
      _state.update { it.copy(opmlFeedsToSelect = null) }
      if (feeds.isEmpty()) {
        return@launch
      }

      val feedsToImport =
        if (billingHandler.isSubscribed()) {
          feeds
        } else {
          feeds.take(remainingFreeFeeds())
        }

      if (feedsToImport.isEmpty()) {
        _state.update { it.copy(showFreeFeedLimitWarning = true) }
        return@launch
      }

      opmlManager.import(feedsToImport)
    }
  }

  private fun deleteAppData() {
    viewModelScope.launch {
      audioDownloadManager.clearAllDownloads()
      databaseMaintenanceRepository.deleteAllLocalData()
      userRepository.deleteUser()
      settingsRepository.clear()
      imageLoader.diskCache?.clear()
      imageLoader.memoryCache?.clear()
      refreshPolicy.clear()
      settingsRepository.completeOnboarding()
    }
  }

  private fun syncClicked(provider: CloudServiceProvider) {
    viewModelScope.launch {
      val isSignedIn = provider.isSignedIn().first()
      if (isSignedIn) {
        val serverUrl = userRepository.currentUser()?.serverUrl
        if (
          !serverUrl.isNullOrBlank() &&
            localNetworkPermissionManager.requiresPermissionForUrl(serverUrl)
        ) {
          _state.update {
            it.copy(localNetworkPermissionPrompt = LocalNetworkPermissionPrompt.Rationale)
          }
        } else {
          syncCoordinator.triggerPull()
        }
      } else {
        val authUrl = oAuthManager.getAuthUrl(provider.cloudService)
        _state.update { it.copy(authUrlToOpen = authUrl) }
      }
    }
  }

  private fun requestLocalNetworkPermission() {
    _state.update { it.copy(localNetworkPermissionPrompt = null) }
    viewModelScope.launch {
      when (localNetworkPermissionManager.requestPermission()) {
        LocalNetworkPermissionResult.Granted -> syncCoordinator.triggerPull()
        LocalNetworkPermissionResult.Denied -> Unit
        LocalNetworkPermissionResult.PermanentlyDenied -> {
          _state.update {
            it.copy(localNetworkPermissionPrompt = LocalNetworkPermissionPrompt.OpenSettings)
          }
        }
      }
    }
  }

  private fun reauthenticateClicked(serviceType: ServiceType) {
    viewModelScope.launch {
      val authUrl = oAuthManager.getAuthUrl(serviceType)
      if (authUrl.isNotBlank()) {
        _state.update { it.copy(authUrlToOpen = authUrl) }
      }
    }
  }

  private fun triggerSync() {
    syncCoordinator.triggerPull(isManual = true)
  }

  private fun signOutClicked() {
    viewModelScope.launch {
      availableProviders.forEach {
        if (it.isSignedInImmediate()) {
          it.signOut()
        }
      }
    }
  }

  private fun toggleDownloadFullContent(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleDownloadFullContent(value) }
  }

  private fun toggleAutoDeletePlayedAudioDownloads(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleAutoDeletePlayedAudioDownloads(value) }
  }

  private fun toggleNotifications(value: Boolean) {
    viewModelScope.launch {
      if (value) {
        val granted = notifier.requestPermission()
        settingsRepository.toggleNotifications(granted)
      } else {
        settingsRepository.toggleNotifications(false)
      }
    }
  }

  private fun toggleGroupByFeedNotifications(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleGroupByFeedNotifications(value) }
  }

  private fun toggleBlockImages(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleBlockImages(value) }
  }

  private fun changeHomeViewMode(homeViewMode: HomeViewMode) {
    viewModelScope.launch { settingsRepository.updateHomeViewMode(homeViewMode) }
  }

  private fun loadSubscriptionStatus() {
    viewModelScope.launch {
      val subscriptionResult = billingHandler.customerResult()
      val canSubscribe = billingHandler.canSubscribe()
      _state.update {
        it.copy(subscriptionResult = subscriptionResult, canSubscribe = canSubscribe)
      }
    }
  }

  private fun markAsReadOnChanged(markAsReadOn: MarkAsReadOn) {
    viewModelScope.launch { settingsRepository.updateMarkAsReadOn(markAsReadOn) }
  }

  private fun toggleConfirmMarkAllAsRead(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleConfirmMarkAllAsRead(value) }
  }

  private fun audioMarkAsReadThresholdChanged(threshold: AudioMarkAsReadThreshold) {
    viewModelScope.launch { settingsRepository.updateAudioMarkAsReadThreshold(threshold) }
  }

  private fun toggleShowFeaturedSection(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleShowFeaturedSection(value) }
  }

  private fun toggleShowPinnedSources(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleShowPinnedSources(value) }
  }

  private fun toggleAutoSync(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleAutoSync(value) }
  }

  private fun toggleSyncOnAppLaunch(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleSyncOnAppLaunch(value) }
  }

  private fun toggleCloseToTray(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleCloseToTray(value) }
  }

  private fun toggleShowUnreadBadge(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleShowUnreadBadge(value) }
  }

  private fun onAppThemeModeChanged(appThemeMode: AppThemeMode) {
    viewModelScope.launch { settingsRepository.updateAppTheme(appThemeMode) }
  }

  private fun onThemeVariantChanged(themeVariant: ThemeVariant) {
    viewModelScope.launch { settingsRepository.updateThemeVariant(themeVariant) }
  }

  private fun onAppFontChanged(appFont: AppFont) {
    viewModelScope.launch { settingsRepository.updateAppFont(appFont) }
  }

  private fun onAppFontScaleChanged(scaleFactor: Float) {
    viewModelScope.launch { settingsRepository.updateAppFontScaleFactor(scaleFactor) }
  }

  private fun toggleAmoled(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleAmoled(value) }
  }

  private fun toggleEInkMode(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleEInkMode(value) }
  }

  private fun toggleEInkTapToPage(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleEInkTapToPage(value) }
  }

  private fun toggleEInkVolumeKeyPaging(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleEInkVolumeKeyPaging(value) }
  }

  private fun updateEInkHalftoneStyle(style: EInkHalftoneStyle) {
    viewModelScope.launch { settingsRepository.updateEInkHalftoneStyle(style) }
  }

  private fun toggleShowReaderView(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleShowReaderView(value) }
  }

  private fun toggleAlwaysFetchSourceArticle(value: Boolean) {
    viewModelScope.launch {
      settingsRepository.toggleAlwaysFetchSourceArticle(value)
      feedRepository.updateAllFeedsAlwaysFetchSource(value)
    }
  }

  private fun postsDeletionPeriodChanged(newPeriod: Period) {
    viewModelScope.launch { settingsRepository.updatePostsDeletionPeriod(newPeriod) }
  }

  private fun toggleShowUnreadPostsCount(value: Boolean) {
    viewModelScope.launch { settingsRepository.toggleShowUnreadPostsCount(value) }
  }

  private fun cancelOpmlImportOrExport() {
    opmlManager.cancel()
  }

  private fun exportOpmlClicked() {
    viewModelScope.launch { opmlManager.export() }
  }

  private fun importOpmlClicked() {
    viewModelScope.launch {
      val isSubscribed = billingHandler.isSubscribed()
      val remainingFreeFeeds = remainingFreeFeeds()
      if (!isSubscribed && remainingFreeFeeds == 0) {
        _state.update { it.copy(showFreeFeedLimitWarning = true) }
        return@launch
      }

      val opmlSources = opmlManager.pickAndDecode()
      if (opmlSources.isNullOrEmpty()) {
        return@launch
      }

      if (isSubscribed) {
        opmlManager.import(opmlSources)
      } else {
        val feeds =
          opmlSources.flatMap { source ->
            when (source) {
              is OpmlFeed -> listOf(source)
              is OpmlFeedGroup -> source.feeds
            }
          }
        _state.update {
          it.copy(opmlFeedsToSelect = feeds, opmlFeedSelectionLimit = remainingFreeFeeds)
        }
      }
    }
  }

  private suspend fun remainingFreeFeeds(): Int {
    val feedsCount = feedRepository.numberOfFeeds().first()
    return (Constants.MAX_FREE_FEEDS - feedsCount).coerceAtLeast(0L).toInt()
  }

  private fun onAppIconChanged(appIcon: AppIcon) {
    viewModelScope.launch {
      if (appIconManager.setIcon(appIcon)) {
        settingsRepository.updateAppIcon(appIcon)
      }
    }
  }

  private fun updateBrowserType(browserType: BrowserType) {
    viewModelScope.launch { settingsRepository.updateBrowserType(browserType) }
  }
}

private data class Settings(
  val browserType: BrowserType,
  val showUnreadPostsCount: Boolean,
  val postsDeletionPeriod: Period,
  val showReaderView: Boolean,
  val alwaysFetchSourceArticle: Boolean,
  val appThemeMode: AppThemeMode,
  val themeVariant: ThemeVariant,
  val useAmoled: Boolean,
  val appFont: AppFont,
  val appFontScaleFactor: Float,
  val enableAutoSync: Boolean,
  val showFeaturedSection: Boolean,
  val showPinnedSources: Boolean,
  val markAsReadOn: MarkAsReadOn,
  val audioMarkAsReadThreshold: AudioMarkAsReadThreshold,
  val confirmMarkAllAsRead: Boolean,
  val homeViewMode: HomeViewMode,
  val blockImages: Boolean,
  val enableNotifications: Boolean,
  val groupByFeedNotifications: Boolean,
  val downloadFullContent: Boolean,
  val lastSyncedAt: Instant?,
  val hasCloudServiceSignedIn: Boolean,
  val signedInService: ServiceType?,
  val appIcon: AppIcon,
)

private data class SettingsGroup1(
  val browserType: BrowserType,
  val showUnreadPostsCount: Boolean,
  val postsDeletionPeriod: Period,
  val showReaderView: Boolean,
  val alwaysFetchSourceArticle: Boolean,
  val markAsReadOn: MarkAsReadOn,
)

private data class SettingsGroup2(
  val themeVariant: ThemeVariant,
  val showFeaturedSection: Boolean,
  val appIcon: AppIcon,
  val showPinnedSources: Boolean,
)

private data class SettingsGroupAppearance(
  val appThemeMode: AppThemeMode,
  val useAmoled: Boolean,
  val appFont: AppFont,
  val appFontScaleFactor: Float,
)

private data class SettingsGroupCombined(
  val appThemeMode: AppThemeMode,
  val useAmoled: Boolean,
  val appFont: AppFont,
  val appFontScaleFactor: Float,
  val themeVariant: ThemeVariant,
  val showFeaturedSection: Boolean,
  val appIcon: AppIcon,
  val showPinnedSources: Boolean,
)

private data class SettingsGroup3(
  val homeViewMode: HomeViewMode,
  val blockImages: Boolean,
  val downloadFullContent: Boolean,
  val enableAutoSync: Boolean,
  val audioMarkAsReadThreshold: AudioMarkAsReadThreshold,
)

private data class SettingsGroup4(
  val enableNotifications: Boolean,
  val groupByFeedNotifications: Boolean,
  val confirmMarkAllAsRead: Boolean,
  val lastSyncedAt: Instant?,
  val user: User?,
)
