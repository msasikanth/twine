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

import dev.sasikanth.rss.reader.app.AppIcon
import dev.sasikanth.rss.reader.core.model.local.DrawerNavigationItem
import dev.sasikanth.rss.reader.core.model.local.ServiceType
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.opml.OpmlFeed
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.data.repository.AppThemeMode
import dev.sasikanth.rss.reader.data.repository.AudioMarkAsReadThreshold
import dev.sasikanth.rss.reader.data.repository.BrowserType
import dev.sasikanth.rss.reader.data.repository.EInkHalftoneStyle
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.MarkAsReadOn
import dev.sasikanth.rss.reader.data.repository.Period
import dev.sasikanth.rss.reader.data.sync.CloudServiceProvider

sealed interface SettingsEvent {

  data class UpdateBrowserType(val browserType: BrowserType) : SettingsEvent

  data class ToggleShowUnreadPostsCount(val value: Boolean) : SettingsEvent

  data class ToggleShowReaderView(val value: Boolean) : SettingsEvent

  data class ToggleAlwaysFetchSourceArticle(val value: Boolean) : SettingsEvent

  data class ToggleAutoSync(val value: Boolean) : SettingsEvent

  data class ToggleSyncOnAppLaunch(val value: Boolean) : SettingsEvent

  data class ToggleCloseToTray(val value: Boolean) : SettingsEvent

  data class ToggleShowUnreadBadge(val value: Boolean) : SettingsEvent

  data class ToggleShowFeaturedSection(val value: Boolean) : SettingsEvent

  data class ToggleShowPinnedSources(val value: Boolean) : SettingsEvent

  data object ImportOpmlClicked : SettingsEvent

  data object ExportOpmlClicked : SettingsEvent

  data object CancelOpmlImportOrExport : SettingsEvent

  data class PostsDeletionPeriodChanged(val newPeriod: Period) : SettingsEvent

  data class OnAppThemeModeChanged(val appThemeMode: AppThemeMode) : SettingsEvent

  data class OnThemeVariantChanged(val themeVariant: ThemeVariant) : SettingsEvent

  data class OnAppFontChanged(val appFont: AppFont) : SettingsEvent

  data class OnAppFontScaleChanged(val scaleFactor: Float) : SettingsEvent

  data class ToggleAmoled(val value: Boolean) : SettingsEvent

  data class ToggleEInkMode(val value: Boolean) : SettingsEvent

  data class ToggleEInkTapToPage(val value: Boolean) : SettingsEvent

  data class ToggleEInkVolumeKeyPaging(val value: Boolean) : SettingsEvent

  data class OnEInkHalftoneStyleChanged(val style: EInkHalftoneStyle) : SettingsEvent

  data class MarkAsReadOnChanged(val newMarkAsReadOn: MarkAsReadOn) : SettingsEvent

  data class ToggleConfirmMarkAllAsRead(val value: Boolean) : SettingsEvent

  data class AudioMarkAsReadThresholdChanged(val threshold: AudioMarkAsReadThreshold) :
    SettingsEvent

  data object LoadSubscriptionStatus : SettingsEvent

  data object MarkOpenPaywallAsDone : SettingsEvent

  data class ChangeHomeViewMode(val homeViewMode: HomeViewMode) : SettingsEvent

  data class ToggleBlockImages(val value: Boolean) : SettingsEvent

  data class ToggleNotifications(val value: Boolean) : SettingsEvent

  data class ToggleGroupByFeedNotifications(val value: Boolean) : SettingsEvent

  data class ToggleDownloadFullContent(val value: Boolean) : SettingsEvent

  data class ToggleAutoDeletePlayedAudioDownloads(val value: Boolean) : SettingsEvent

  data class SyncClicked(val provider: CloudServiceProvider) : SettingsEvent

  data class ReauthenticateClicked(val serviceType: ServiceType) : SettingsEvent

  data object TriggerSync : SettingsEvent

  data object SignOutClicked : SettingsEvent

  data object ClearAuthUrl : SettingsEvent

  data class OnAppIconChanged(val appIcon: AppIcon) : SettingsEvent

  data object DeleteAppData : SettingsEvent

  data class OnOpmlFeedsSelected(val feeds: List<OpmlFeed>) : SettingsEvent

  data object ClearOpmlFeedsToSelect : SettingsEvent

  data object MarkFreeFeedLimitWarningAsDone : SettingsEvent

  data class OnDefaultSourceChanged(val sourceId: String?) : SettingsEvent

  data object ShowLocalNetworkPermissionPrompt : SettingsEvent

  data object RequestLocalNetworkPermission : SettingsEvent

  data object OpenLocalNetworkSettings : SettingsEvent

  data object DismissLocalNetworkPermission : SettingsEvent

  data class UpdateNavigationDrawerOrder(val order: List<DrawerNavigationItem>) : SettingsEvent

  data class ToggleNavigationDrawerItemVisibility(
    val item: DrawerNavigationItem,
    val visible: Boolean,
  ) : SettingsEvent

  data object ResetNavigationDrawerConfig : SettingsEvent

  data object DownloadArticleTtsModel : SettingsEvent

  data object CancelArticleTtsModelDownload : SettingsEvent

  data object DeleteArticleTtsModel : SettingsEvent
}
