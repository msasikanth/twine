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
package dev.sasikanth.rss.reader.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import dev.sasikanth.rss.reader.app.AppIcon
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.LegacyAppIcon
import dev.sasikanth.rss.reader.core.model.local.DrawerNavigationItem
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.NavigationDrawerConfig
import dev.sasikanth.rss.reader.core.model.local.PostsSortOrder
import dev.sasikanth.rss.reader.core.model.local.PostsType
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.di.scopes.AppScope
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class SettingsRepository(
  private val dataStore: DataStore<Preferences>,
  private val appInfo: AppInfo,
) {

  private val browserTypeKey = stringPreferencesKey("pref_browser_type")
  private val showUnreadPostsCountKey = booleanPreferencesKey("show_unread_posts_count")
  private val postsDeletionPeriodKey = stringPreferencesKey("posts_cleanup_frequency")
  private val postsTypeKey = stringPreferencesKey("posts_type")
  private val postsSortOrderKey = stringPreferencesKey("posts_sort_order")
  private val showReaderViewKey = booleanPreferencesKey("pref_show_reader_view")
  private val alwaysFetchSourceArticleKey = booleanPreferencesKey("always_fetch_source_article")
  private val feedsSortOrderKey = stringPreferencesKey("pref_feeds_sort_order")
  private val hideFeedsWithoutUnreadPostsKey =
    booleanPreferencesKey("pref_hide_feeds_without_unread_posts")
  private val hideGroupedFeedsKey = booleanPreferencesKey("pref_hide_grouped_feeds")
  private val appThemeModeKey = stringPreferencesKey("pref_app_theme_mode_v2")
  private val useAmoledKey = booleanPreferencesKey("use_amoled")
  private val eInkModeEnabledKey = booleanPreferencesKey("pref_e_ink_mode_enabled")
  private val eInkHalftoneImagesEnabledKey =
    booleanPreferencesKey("pref_e_ink_halftone_images_enabled")
  private val eInkHalftoneStyleKey = stringPreferencesKey("pref_e_ink_halftone_style")
  private val eInkListPaginationBarEnabledKey =
    booleanPreferencesKey("pref_e_ink_list_pagination_bar_enabled")
  private val enableAutoSyncKey = booleanPreferencesKey("enable_auto_sync")
  private val syncOnAppLaunchKey = booleanPreferencesKey("sync_on_app_launch")
  private val showFeedFavIconKey = booleanPreferencesKey("show_feed_fav_icon")
  private val feedFavIconDefaultsAppliedKey =
    booleanPreferencesKey("feed_fav_icon_defaults_applied")
  private val markPostsAsReadOnKey = stringPreferencesKey("mark_posts_as_read_on")
  private val confirmMarkAllAsReadKey = booleanPreferencesKey("confirm_mark_all_as_read")
  private val audioMarkAsReadThresholdKey = stringPreferencesKey("audio_mark_as_read_threshold")
  private val audioSeekForwardSecondsKey = intPreferencesKey("audio_seek_forward_seconds")
  private val audioSeekBackwardSecondsKey = intPreferencesKey("audio_seek_backward_seconds")
  private val articleTtsVoiceIdKey = intPreferencesKey("article_tts_voice_id")
  private val homeViewModeKey = stringPreferencesKey("home_view_mode")
  private val readerFontScaleFactorKey = floatPreferencesKey("reader_font_scale")
  private val readerLineHeightScaleFactorKey = floatPreferencesKey("reader_line_height_scale")
  private val readerFontStyleKey = stringPreferencesKey("reader_font_style")
  private val readerFocusReadingKey = booleanPreferencesKey("reader_focus_reading")
  private val appFontStyleKey = stringPreferencesKey("app_font_style")
  private val appFontScaleFactorKey = floatPreferencesKey("app_font_scale")
  private val themeVariantKey = stringPreferencesKey("pref_theme_variant")
  private val blockImagesKey = booleanPreferencesKey("block_images")
  private val enableNotificationsKey = booleanPreferencesKey("enable_notifications")
  private val groupByFeedNotificationsKey = booleanPreferencesKey("group_by_feed_notifications")
  private val downloadFullContentKey = booleanPreferencesKey("download_full_content")
  private val autoDeletePlayedAudioDownloadsKey =
    booleanPreferencesKey("auto_delete_played_audio_downloads")
  private val lastReviewPromptDateKey = longPreferencesKey("last_review_prompt_date")
  private val installDateKey = longPreferencesKey("install_date")
  private val userSessionCountKey = intPreferencesKey("user_session_count")
  private val appIconKey = stringPreferencesKey("app_icon")
  private val isOnboardingDoneKey = booleanPreferencesKey("is_onboarding_done_v2")
  private val discoveryFeedsLastFetchTimeKey = longPreferencesKey("discovery_feeds_last_fetch_time")
  private val discoveryFeedsCacheKey = stringPreferencesKey("discovery_feeds_cache")
  private val discoveryCollectionsLastFetchTimeKey =
    longPreferencesKey("discovery_collections_last_fetch_time")
  private val discoveryCollectionsCacheKey = stringPreferencesKey("discovery_collections_cache")
  private val showPinnedSourcesKey = booleanPreferencesKey("show_pinned_sources")
  private val showFeaturedSectionKey = booleanPreferencesKey("show_featured_section")
  private val lastSeenChangelogVersionKey = stringPreferencesKey("last_seen_changelog_version")
  private val defaultSourceIdKey = stringPreferencesKey("default_source_id")
  private val dailyReadingGoalKey = intPreferencesKey("daily_reading_goal")
  private val navigationDrawerOrderKey = stringPreferencesKey("pref_navigation_drawer_order")
  private val navigationDrawerHiddenItemsKey =
    stringPreferencesKey("pref_navigation_drawer_hidden_items")
  private val lastUsedHighlightColorKey = stringPreferencesKey("last_used_highlight_color")
  private val markdownExportFormatKey = stringPreferencesKey("markdown_export_format")
  private val closeToTrayKey = booleanPreferencesKey("desktop_close_to_tray")
  private val showUnreadBadgeKey = booleanPreferencesKey("desktop_show_unread_badge")

  val browserType: Flow<BrowserType> =
    dataStore.data
      .map { preferences -> mapToBrowserType(preferences[browserTypeKey]) ?: BrowserType.Default }
      .distinctUntilChanged()

  val showUnreadPostsCount: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[showUnreadPostsCountKey] ?: true }
      .distinctUntilChanged()

  val postsDeletionPeriod: Flow<Period> =
    dataStore.data
      .map { preferences ->
        mapToPostsDeletionPeriod(preferences[postsDeletionPeriodKey]) ?: Period.ONE_MONTH
      }
      .distinctUntilChanged()

  val showReaderView: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[showReaderViewKey] ?: true }
      .distinctUntilChanged()

  val alwaysFetchSourceArticle: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[alwaysFetchSourceArticleKey] ?: false }
      .distinctUntilChanged()

  val postsType: Flow<PostsType> =
    dataStore.data
      .map { preferences -> mapToPostsType(preferences[postsTypeKey]) ?: PostsType.ALL }
      .distinctUntilChanged()

  val postsSortOrder: Flow<PostsSortOrder> =
    dataStore.data
      .map { preferences ->
        mapToPostsSortOrder(preferences[postsSortOrderKey]) ?: PostsSortOrder.Latest
      }
      .distinctUntilChanged()

  val feedsSortOrder: Flow<FeedsOrderBy> =
    dataStore.data
      .map { preferences ->
        mapToFeedsOrderBy(preferences[feedsSortOrderKey]) ?: FeedsOrderBy.Latest
      }
      .distinctUntilChanged()

  val hideFeedsWithoutUnreadPosts: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[hideFeedsWithoutUnreadPostsKey] ?: false }
      .distinctUntilChanged()

  val hideGroupedFeeds: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[hideGroupedFeedsKey] ?: false }
      .distinctUntilChanged()

  val appThemeMode: Flow<AppThemeMode> =
    dataStore.data
      .map { preferences -> mapToAppThemeMode(preferences[appThemeModeKey]) ?: AppThemeMode.Auto }
      .distinctUntilChanged()

  val useAmoled: Flow<Boolean> =
    dataStore.data.map { preferences -> preferences[useAmoledKey] ?: false }.distinctUntilChanged()

  val eInkModeEnabled: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[eInkModeEnabledKey] ?: false }
      .distinctUntilChanged()

  val eInkHalftoneStyle: Flow<EInkHalftoneStyle> =
    dataStore.data
      .map { preferences ->
        val rawStyle = preferences[eInkHalftoneStyleKey]
        if (!rawStyle.isNullOrBlank()) {
          runCatching { EInkHalftoneStyle.valueOf(rawStyle) }
            .getOrDefault(EInkHalftoneStyle.Monochrome)
        } else if (preferences[eInkHalftoneImagesEnabledKey] == false) {
          EInkHalftoneStyle.Off
        } else {
          EInkHalftoneStyle.Monochrome
        }
      }
      .distinctUntilChanged()

  val eInkListPaginationBarEnabled: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[eInkListPaginationBarEnabledKey] ?: true }
      .distinctUntilChanged()

  val isOnboardingDone: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[isOnboardingDoneKey] ?: false }
      .distinctUntilChanged()

  val enableAutoSync: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[enableAutoSyncKey] ?: true }
      .distinctUntilChanged()

  val syncOnAppLaunch: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[syncOnAppLaunchKey] ?: false }
      .distinctUntilChanged()

  val showPinnedSources: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[showPinnedSourcesKey] ?: true }
      .distinctUntilChanged()

  val showFeaturedSection: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[showFeaturedSectionKey] ?: true }
      .distinctUntilChanged()

  val markAsReadOn: Flow<MarkAsReadOn> =
    dataStore.data
      .map { preferences -> mapToMarkAsReadOnType(preferences[markPostsAsReadOnKey]) }
      .distinctUntilChanged()

  val confirmMarkAllAsRead: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[confirmMarkAllAsReadKey] ?: true }
      .distinctUntilChanged()

  val audioMarkAsReadThreshold: Flow<AudioMarkAsReadThreshold> =
    dataStore.data
      .map { preferences ->
        mapToAudioMarkAsReadThreshold(preferences[audioMarkAsReadThresholdKey])
      }
      .distinctUntilChanged()

  val audioSeekForwardDuration: Flow<AudioSeekDuration> =
    dataStore.data
      .map { preferences -> AudioSeekDuration.fromSeconds(preferences[audioSeekForwardSecondsKey]) }
      .distinctUntilChanged()

  val audioSeekBackwardDuration: Flow<AudioSeekDuration> =
    dataStore.data
      .map { preferences ->
        AudioSeekDuration.fromSeconds(preferences[audioSeekBackwardSecondsKey])
      }
      .distinctUntilChanged()

  val articleTtsVoiceId: Flow<Int> =
    dataStore.data
      .map { preferences -> preferences[articleTtsVoiceIdKey] ?: 0 }
      .distinctUntilChanged()

  val homeViewMode: Flow<HomeViewMode> =
    dataStore.data
      .map { preferences -> mapToHomeViewMode(preferences[homeViewModeKey]) }
      .distinctUntilChanged()

  val readerFontScaleFactor: Flow<Float> =
    dataStore.data
      .map { preferences -> preferences[readerFontScaleFactorKey] ?: 1f }
      .distinctUntilChanged()

  val readerLineHeightScaleFactor: Flow<Float> =
    dataStore.data
      .map { preferences -> preferences[readerLineHeightScaleFactorKey] ?: 1f }
      .distinctUntilChanged()

  val readerFontStyle: Flow<AppFont?> =
    dataStore.data
      .map { preferences -> mapToReaderFont(preferences[readerFontStyleKey]) }
      .distinctUntilChanged()

  val readerFocusReading: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[readerFocusReadingKey] ?: false }
      .distinctUntilChanged()

  val appFontStyle: Flow<AppFont> =
    dataStore.data
      .map { preferences -> mapToAppFont(preferences[appFontStyleKey]) }
      .distinctUntilChanged()

  val appFontScaleFactor: Flow<Float> =
    dataStore.data
      .map { preferences ->
        (preferences[appFontScaleFactorKey] ?: 1f).coerceIn(APP_FONT_SCALE_MIN, APP_FONT_SCALE_MAX)
      }
      .distinctUntilChanged()

  val themeVariant: Flow<ThemeVariant> =
    dataStore.data
      .map { preferences -> mapToThemeVariant(preferences[themeVariantKey]) }
      .distinctUntilChanged()

  val blockImages: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[blockImagesKey] ?: false }
      .distinctUntilChanged()

  val enableNotifications: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[enableNotificationsKey] ?: false }
      .distinctUntilChanged()

  val groupByFeedNotifications: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[groupByFeedNotificationsKey] ?: false }
      .distinctUntilChanged()

  val downloadFullContent: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[downloadFullContentKey] ?: false }
      .distinctUntilChanged()

  val autoDeletePlayedAudioDownloads: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[autoDeletePlayedAudioDownloadsKey] ?: true }
      .distinctUntilChanged()

  val lastReviewPromptDate: Flow<Instant?> =
    dataStore.data
      .map { preferences ->
        preferences[lastReviewPromptDateKey]?.let(Instant::fromEpochMilliseconds)
      }
      .distinctUntilChanged()

  val installDate: Flow<Instant?> =
    dataStore.data
      .map { preferences -> preferences[installDateKey]?.let(Instant::fromEpochMilliseconds) }
      .distinctUntilChanged()

  val userSessionCount: Flow<Int> =
    dataStore.data
      .map { preferences -> preferences[userSessionCountKey] ?: 0 }
      .distinctUntilChanged()

  val appIcon: Flow<AppIcon> =
    dataStore.data
      .map { preferences -> mapToAppIcon(preferences[appIconKey]) }
      .distinctUntilChanged()

  val discoveryFeedsCache: Flow<Pair<Instant?, String?>> =
    dataStore.data
      .map { preferences ->
        val lastFetchTime =
          preferences[discoveryFeedsLastFetchTimeKey]?.let(Instant::fromEpochMilliseconds)
        val cache = preferences[discoveryFeedsCacheKey]
        lastFetchTime to cache
      }
      .distinctUntilChanged()

  val discoveryCollectionsCache: Flow<Pair<Instant?, String?>> =
    dataStore.data
      .map { preferences ->
        val lastFetchTime =
          preferences[discoveryCollectionsLastFetchTimeKey]?.let(Instant::fromEpochMilliseconds)
        val cache = preferences[discoveryCollectionsCacheKey]
        lastFetchTime to cache
      }
      .distinctUntilChanged()

  val lastSeenChangelogVersion: Flow<String?> =
    dataStore.data
      .map { preferences -> preferences[lastSeenChangelogVersionKey] }
      .distinctUntilChanged()

  val defaultSourceId: Flow<String?> =
    dataStore.data.map { preferences -> preferences[defaultSourceIdKey] }.distinctUntilChanged()

  val dailyReadingGoal: Flow<Int> =
    dataStore.data
      .map { preferences -> preferences[dailyReadingGoalKey] ?: 0 }
      .distinctUntilChanged()

  val navigationDrawerConfig: Flow<NavigationDrawerConfig> =
    dataStore.data
      .map { preferences ->
        mapToNavigationDrawerConfig(
          orderPref = preferences[navigationDrawerOrderKey],
          hiddenPref = preferences[navigationDrawerHiddenItemsKey],
        )
      }
      .distinctUntilChanged()

  val lastUsedHighlightColor: Flow<HighlightColor> =
    dataStore.data
      .map { preferences ->
        preferences[lastUsedHighlightColorKey]?.let {
          runCatching { HighlightColor.valueOf(it) }.getOrNull()
        } ?: HighlightColor.Amber
      }
      .distinctUntilChanged()

  val markdownExportFormat: Flow<MarkdownExportFormat> =
    dataStore.data
      .map { preferences ->
        preferences[markdownExportFormatKey]?.let {
          runCatching { MarkdownExportFormat.valueOf(it) }.getOrNull()
        } ?: MarkdownExportFormat.Obsidian
      }
      .distinctUntilChanged()

  val closeToTray: Flow<Boolean> =
    dataStore.data.map { preferences -> preferences[closeToTrayKey] ?: true }.distinctUntilChanged()

  val showUnreadBadge: Flow<Boolean> =
    dataStore.data
      .map { preferences -> preferences[showUnreadBadgeKey] ?: true }
      .distinctUntilChanged()

  suspend fun toggleCloseToTray(value: Boolean) {
    dataStore.edit { preferences -> preferences[closeToTrayKey] = value }
  }

  suspend fun toggleShowUnreadBadge(value: Boolean) {
    dataStore.edit { preferences -> preferences[showUnreadBadgeKey] = value }
  }

  suspend fun updateLastUsedHighlightColor(color: HighlightColor) {
    dataStore.edit { preferences -> preferences[lastUsedHighlightColorKey] = color.name }
  }

  suspend fun updateMarkdownExportFormat(format: MarkdownExportFormat) {
    dataStore.edit { preferences -> preferences[markdownExportFormatKey] = format.name }
  }

  suspend fun enableAutoSyncImmediate(): Boolean {
    return enableAutoSync.first()
  }

  suspend fun updateFeedsSortOrder(value: FeedsOrderBy) {
    dataStore.edit { preferences -> preferences[feedsSortOrderKey] = value.name }
  }

  suspend fun toggleHideFeedsWithoutUnreadPosts(value: Boolean) {
    dataStore.edit { preferences -> preferences[hideFeedsWithoutUnreadPostsKey] = value }
  }

  suspend fun toggleHideGroupedFeeds(value: Boolean) {
    dataStore.edit { preferences -> preferences[hideGroupedFeedsKey] = value }
  }

  suspend fun postsDeletionPeriodImmediate(): Period {
    return postsDeletionPeriod.first()
  }

  suspend fun updateBrowserType(browserType: BrowserType) {
    dataStore.edit { preferences -> preferences[browserTypeKey] = browserType.name }
  }

  suspend fun toggleShowUnreadPostsCount(value: Boolean) {
    dataStore.edit { preferences -> preferences[showUnreadPostsCountKey] = value }
  }

  suspend fun updatePostsDeletionPeriod(postsDeletionPeriod: Period) {
    dataStore.edit { preferences -> preferences[postsDeletionPeriodKey] = postsDeletionPeriod.name }
  }

  suspend fun updatePostsType(postsType: PostsType) {
    dataStore.edit { preferences -> preferences[postsTypeKey] = postsType.name }
  }

  suspend fun updatePostsSortOrder(postsSortOrder: PostsSortOrder) {
    dataStore.edit { preferences -> preferences[postsSortOrderKey] = postsSortOrder.name }
  }

  suspend fun toggleShowReaderView(value: Boolean) {
    dataStore.edit { preferences -> preferences[showReaderViewKey] = value }
  }

  suspend fun toggleAlwaysFetchSourceArticle(value: Boolean) {
    dataStore.edit { preferences -> preferences[alwaysFetchSourceArticleKey] = value }
  }

  suspend fun updateAppTheme(value: AppThemeMode) {
    dataStore.edit { preferences -> preferences[appThemeModeKey] = value.name }
  }

  suspend fun updateAppIcon(value: AppIcon) {
    dataStore.edit { preferences -> preferences[appIconKey] = value.name }
  }

  suspend fun toggleAmoled(value: Boolean) {
    dataStore.edit { preferences -> preferences[useAmoledKey] = value }
  }

  suspend fun toggleEInkMode(value: Boolean) {
    dataStore.edit { preferences -> preferences[eInkModeEnabledKey] = value }
  }

  suspend fun updateEInkHalftoneStyle(value: EInkHalftoneStyle) {
    dataStore.edit { preferences ->
      preferences[eInkHalftoneStyleKey] = value.name
      preferences.remove(eInkHalftoneImagesEnabledKey)
    }
  }

  suspend fun toggleEInkListPaginationBar(value: Boolean) {
    dataStore.edit { preferences -> preferences[eInkListPaginationBarEnabledKey] = value }
  }

  suspend fun completeOnboarding() {
    dataStore.edit { preferences ->
      preferences[isOnboardingDoneKey] = true
      preferences[lastSeenChangelogVersionKey] = appInfo.versionName
    }
  }

  suspend fun toggleAutoSync(value: Boolean) {
    dataStore.edit { preferences -> preferences[enableAutoSyncKey] = value }
  }

  suspend fun toggleSyncOnAppLaunch(value: Boolean) {
    dataStore.edit { preferences -> preferences[syncOnAppLaunchKey] = value }
  }

  suspend fun toggleShowPinnedSources(value: Boolean) {
    dataStore.edit { preferences -> preferences[showPinnedSourcesKey] = value }
  }

  suspend fun toggleShowFeaturedSection(value: Boolean) {
    dataStore.edit { preferences -> preferences[showFeaturedSectionKey] = value }
  }

  suspend fun updateMarkAsReadOn(value: MarkAsReadOn) {
    dataStore.edit { preferences -> preferences[markPostsAsReadOnKey] = value.name }
  }

  suspend fun toggleConfirmMarkAllAsRead(value: Boolean) {
    dataStore.edit { preferences -> preferences[confirmMarkAllAsReadKey] = value }
  }

  suspend fun updateAudioMarkAsReadThreshold(value: AudioMarkAsReadThreshold) {
    dataStore.edit { preferences -> preferences[audioMarkAsReadThresholdKey] = value.name }
  }

  suspend fun updateAudioSeekForwardDuration(value: AudioSeekDuration) {
    dataStore.edit { preferences -> preferences[audioSeekForwardSecondsKey] = value.seconds }
  }

  suspend fun updateAudioSeekBackwardDuration(value: AudioSeekDuration) {
    dataStore.edit { preferences -> preferences[audioSeekBackwardSecondsKey] = value.seconds }
  }

  suspend fun updateArticleTtsVoiceId(voiceId: Int) {
    dataStore.edit { preferences -> preferences[articleTtsVoiceIdKey] = voiceId }
  }

  suspend fun updateHomeViewMode(value: HomeViewMode) {
    dataStore.edit { preferences -> preferences[homeViewModeKey] = value.name }
  }

  suspend fun updateReaderFontScaleFactor(value: Float) {
    dataStore.edit { preferences -> preferences[readerFontScaleFactorKey] = value }
  }

  suspend fun updateReaderLineHeightScaleFactor(value: Float) {
    dataStore.edit { preferences -> preferences[readerLineHeightScaleFactorKey] = value }
  }

  suspend fun updateReaderFont(value: AppFont?) {
    dataStore.edit { preferences ->
      if (value == null) {
        preferences.remove(readerFontStyleKey)
      } else {
        preferences[readerFontStyleKey] = value.name
      }
    }
  }

  suspend fun toggleReaderFocusReading(value: Boolean) {
    dataStore.edit { preferences -> preferences[readerFocusReadingKey] = value }
  }

  suspend fun updateAppFont(value: AppFont) {
    dataStore.edit { preferences -> preferences[appFontStyleKey] = value.name }
  }

  suspend fun updateAppFontScaleFactor(value: Float) {
    dataStore.edit { preferences ->
      preferences[appFontScaleFactorKey] = value.coerceIn(APP_FONT_SCALE_MIN, APP_FONT_SCALE_MAX)
    }
  }

  suspend fun updateThemeVariant(value: ThemeVariant) {
    dataStore.edit { preferences -> preferences[themeVariantKey] = value.name }
  }

  suspend fun toggleBlockImages(value: Boolean) {
    dataStore.edit { preferences -> preferences[blockImagesKey] = value }
  }

  suspend fun toggleNotifications(value: Boolean) {
    dataStore.edit { preferences -> preferences[enableNotificationsKey] = value }
  }

  suspend fun toggleGroupByFeedNotifications(value: Boolean) {
    dataStore.edit { preferences -> preferences[groupByFeedNotificationsKey] = value }
  }

  suspend fun toggleDownloadFullContent(value: Boolean) {
    dataStore.edit { preferences -> preferences[downloadFullContentKey] = value }
  }

  suspend fun toggleAutoDeletePlayedAudioDownloads(value: Boolean) {
    dataStore.edit { preferences -> preferences[autoDeletePlayedAudioDownloadsKey] = value }
  }

  suspend fun updateLastReviewPromptDate(value: Instant) {
    dataStore.edit { preferences ->
      preferences[lastReviewPromptDateKey] = value.toEpochMilliseconds()
    }
  }

  suspend fun updateInstallDate(value: Instant) {
    dataStore.edit { preferences -> preferences[installDateKey] = value.toEpochMilliseconds() }
  }

  suspend fun incrementUserSessionCount() {
    dataStore.edit { preferences ->
      val currentSessionCount = preferences[userSessionCountKey] ?: 0
      preferences[userSessionCountKey] = currentSessionCount + 1
    }
  }

  suspend fun updateDiscoveryFeedsCache(cache: String, lastFetchTime: Instant) {
    dataStore.edit { preferences ->
      preferences[discoveryFeedsCacheKey] = cache
      preferences[discoveryFeedsLastFetchTimeKey] = lastFetchTime.toEpochMilliseconds()
    }
  }

  suspend fun updateDiscoveryCollectionsCache(cache: String, lastFetchTime: Instant) {
    dataStore.edit { preferences ->
      preferences[discoveryCollectionsCacheKey] = cache
      preferences[discoveryCollectionsLastFetchTimeKey] = lastFetchTime.toEpochMilliseconds()
    }
  }

  suspend fun updateLastSeenChangelogVersion(versionName: String) {
    dataStore.edit { preferences -> preferences[lastSeenChangelogVersionKey] = versionName }
  }

  suspend fun updateDefaultSourceId(sourceId: String?) {
    dataStore.edit { preferences ->
      if (sourceId != null) {
        preferences[defaultSourceIdKey] = sourceId
      } else {
        preferences.remove(defaultSourceIdKey)
      }
    }
  }

  suspend fun updateDailyReadingGoal(goal: Int) {
    dataStore.edit { preferences -> preferences[dailyReadingGoalKey] = goal.coerceIn(0, 100) }
  }

  suspend fun updateNavigationDrawerOrder(order: List<DrawerNavigationItem>) {
    val normalized = NavigationDrawerConfig(order = order).normalized()
    dataStore.edit { preferences ->
      preferences[navigationDrawerOrderKey] = normalized.order.joinToString(",") { it.name }
    }
  }

  suspend fun updateNavigationDrawerConfig(config: NavigationDrawerConfig) {
    val normalized = config.normalized()
    val validHidden = normalized.hiddenItems.intersect(DrawerNavigationItem.entries.toSet())
    dataStore.edit { preferences ->
      if (normalized.order == NavigationDrawerConfig.DefaultOrder) {
        preferences.remove(navigationDrawerOrderKey)
      } else {
        preferences[navigationDrawerOrderKey] = normalized.order.joinToString(",") { it.name }
      }
      if (validHidden.isEmpty()) {
        preferences.remove(navigationDrawerHiddenItemsKey)
      } else {
        preferences[navigationDrawerHiddenItemsKey] = validHidden.joinToString(",") { it.name }
      }
    }
  }

  suspend fun toggleNavigationDrawerItemVisibility(item: DrawerNavigationItem, visible: Boolean) {
    dataStore.edit { preferences ->
      val current =
        mapToNavigationDrawerConfig(
            orderPref = preferences[navigationDrawerOrderKey],
            hiddenPref = preferences[navigationDrawerHiddenItemsKey],
          )
          .hiddenItems
      val updated = if (visible) current - item else current + item
      if (updated.isEmpty()) {
        preferences.remove(navigationDrawerHiddenItemsKey)
      } else {
        preferences[navigationDrawerHiddenItemsKey] = updated.joinToString(",") { it.name }
      }
    }
  }

  suspend fun resetNavigationDrawerConfig() {
    dataStore.edit { preferences ->
      preferences.remove(navigationDrawerOrderKey)
      preferences.remove(navigationDrawerHiddenItemsKey)
    }
  }

  suspend fun clear() {
    dataStore.edit { it.clear() }
  }

  suspend fun resetOnboarding() {
    dataStore.edit { preferences -> preferences[isOnboardingDoneKey] = false }
  }

  suspend fun clearLastSeenChangelogVersion() {
    dataStore.edit { preferences -> preferences.remove(lastSeenChangelogVersionKey) }
  }

  suspend fun clearDiscoveryFeedsCache() {
    dataStore.edit { preferences ->
      preferences.remove(discoveryFeedsCacheKey)
      preferences.remove(discoveryFeedsLastFetchTimeKey)
      preferences.remove(discoveryCollectionsCacheKey)
      preferences.remove(discoveryCollectionsLastFetchTimeKey)
    }
  }

  suspend fun resetInAppRatingState() {
    dataStore.edit { preferences ->
      preferences.remove(lastReviewPromptDateKey)
      preferences[installDateKey] = (Clock.System.now() - 3.days).toEpochMilliseconds()
      preferences[userSessionCountKey] = 5
    }
  }

  private fun mapToAppThemeMode(pref: String?): AppThemeMode? {
    if (pref.isNullOrBlank()) return null
    return runCatching { AppThemeMode.valueOf(pref) }.getOrNull()
  }

  private fun mapToFeedsOrderBy(pref: String?): FeedsOrderBy? {
    if (pref.isNullOrBlank()) return null
    return FeedsOrderBy.valueOf(pref)
  }

  private fun mapToBrowserType(pref: String?): BrowserType? {
    if (pref.isNullOrBlank()) return null
    return BrowserType.valueOf(pref)
  }

  private fun mapToPostsDeletionPeriod(pref: String?): Period? {
    if (pref.isNullOrBlank()) return null
    return Period.valueOf(pref)
  }

  private fun mapToPostsType(pref: String?): PostsType? {
    if (pref.isNullOrBlank()) return null
    return PostsType.valueOf(pref)
  }

  private fun mapToPostsSortOrder(pref: String?): PostsSortOrder? {
    if (pref.isNullOrBlank()) return null
    return try {
      when (pref) {
        "UploadedLatest" -> PostsSortOrder.AddedLatest
        "UploadedOldest" -> PostsSortOrder.AddedOldest
        else -> PostsSortOrder.valueOf(pref)
      }
    } catch (e: Exception) {
      null
    }
  }

  private fun mapToMarkAsReadOnType(pref: String?): MarkAsReadOn {
    if (pref.isNullOrBlank()) return MarkAsReadOn.Open
    return MarkAsReadOn.valueOf(pref)
  }

  private fun mapToAudioMarkAsReadThreshold(pref: String?): AudioMarkAsReadThreshold {
    if (pref.isNullOrBlank()) return AudioMarkAsReadThreshold.Fifty
    return try {
      AudioMarkAsReadThreshold.valueOf(pref)
    } catch (e: Exception) {
      AudioMarkAsReadThreshold.Fifty
    }
  }

  private fun mapToHomeViewMode(pref: String?): HomeViewMode {
    if (pref.isNullOrBlank()) return HomeViewMode.Default
    return runCatching { HomeViewMode.valueOf(pref) }.getOrDefault(HomeViewMode.Default)
  }

  private fun mapToAppFont(pref: String?): AppFont {
    if (pref.isNullOrBlank()) return AppFont.Outfit
    return runCatching { AppFont.valueOf(pref) }.getOrDefault(AppFont.Outfit)
  }

  private fun mapToReaderFont(pref: String?): AppFont? {
    if (pref.isNullOrBlank()) return null
    return runCatching { AppFont.valueOf(pref) }.getOrNull()
  }

  private fun mapToThemeVariant(pref: String?): ThemeVariant {
    val defaultThemeVariant =
      if (isDynamicThemeSupported) ThemeVariant.Dynamic else ThemeVariant.Forest
    if (pref.isNullOrBlank()) return defaultThemeVariant
    val themeVariant =
      try {
        ThemeVariant.valueOf(pref)
      } catch (e: Exception) {
        defaultThemeVariant
      }
    val isDynamicVariant =
      themeVariant == ThemeVariant.Dynamic || themeVariant == ThemeVariant.SystemDynamic
    return if (isDynamicVariant && !isDynamicThemeSupported) {
      ThemeVariant.Forest
    } else {
      themeVariant
    }
  }

  /**
   * The global fav icon setting has been removed in favor of per-feed choices. Any previously
   * stored value is written to existing feeds once.
   */
  suspend fun consumeFeedFavIconDefaultToBackfill(): Boolean? {
    val preferences = dataStore.data.first()
    if (preferences[feedFavIconDefaultsAppliedKey] == true) return null

    dataStore.edit { it[feedFavIconDefaultsAppliedKey] = true }
    return preferences[showFeedFavIconKey] ?: true
  }

  suspend fun pendingLegacyAppIcon(): LegacyAppIcon? {
    val stored = dataStore.data.first()[appIconKey] ?: return null
    return runCatching { LegacyAppIcon.valueOf(stored) }.getOrNull()
  }

  private fun mapToAppIcon(pref: String?): AppIcon {
    if (pref.isNullOrBlank()) return AppIcon.Default
    return runCatching { AppIcon.valueOf(pref) }
      .recoverCatching { LegacyAppIcon.valueOf(pref).replacement }
      .getOrDefault(AppIcon.Default)
  }

  private fun mapToNavigationDrawerConfig(
    orderPref: String?,
    hiddenPref: String?,
  ): NavigationDrawerConfig {
    val parsedOrder =
      orderPref
        ?.split(",")
        ?.mapNotNull { token ->
          val trimmed = token.trim()
          if (trimmed.isEmpty()) null
          else runCatching { DrawerNavigationItem.valueOf(trimmed) }.getOrNull()
        }
        ?.takeIf { it.isNotEmpty() } ?: NavigationDrawerConfig.DefaultOrder

    val parsedHidden =
      hiddenPref
        ?.split(",")
        ?.mapNotNull { token ->
          val trimmed = token.trim()
          if (trimmed.isEmpty()) null
          else runCatching { DrawerNavigationItem.valueOf(trimmed) }.getOrNull()
        }
        ?.toSet() ?: emptySet()

    return NavigationDrawerConfig(order = parsedOrder, hiddenItems = parsedHidden).normalized()
  }
}

enum class AppThemeMode {
  Auto,
  Light,
  Dark,
}

enum class BrowserType {
  Default,
  InApp,
}

enum class Period {
  ONE_WEEK,
  ONE_MONTH,
  THREE_MONTHS,
  SIX_MONTHS,
  ONE_YEAR,
  NEVER,
}

enum class MarkAsReadOn {
  Open,
  Scroll,
}

enum class AudioMarkAsReadThreshold(val value: Float) {
  TwentyFive(0.25f),
  Fifty(0.50f),
  SeventyFive(0.75f),
  Ninety(0.90f),
  Hundred(1f),
}

enum class AudioSeekDuration(val seconds: Int) {
  Five(5),
  Ten(10),
  Fifteen(15),
  Twenty(20),
  Thirty(30);

  val millis: Long
    get() = seconds * 1_000L

  companion object {
    val Default: AudioSeekDuration = Thirty

    fun fromSeconds(seconds: Int?): AudioSeekDuration =
      entries.firstOrNull { it.seconds == seconds } ?: Default
  }
}

enum class HomeViewMode {
  Expanded,
  Default,
  Simple,
  Compact,
}

enum class EInkHalftoneStyle {
  Off,
  Monochrome,
  ColorPrint,
}

const val APP_FONT_SCALE_MIN = 0.8f
const val APP_FONT_SCALE_MAX = 1.3f

enum class AppFont(val value: String) {
  System("System"),
  Outfit("Outfit"),
  Golos("Golos Text"),
  ComicNeue("Comic Neue"),
  RobotoSerif("Roboto Serif"),
  GoogleSans("Google Sans"),
  Lora("Lora"),
  Merriweather("Merriweather"),
}
