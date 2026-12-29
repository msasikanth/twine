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
package dev.sasikanth.rss.reader.di

import androidx.compose.ui.graphics.toArgb
import app.cash.sqldelight.db.SqlDriver
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.app.isFoss
import dev.sasikanth.rss.reader.app.isGoogleDriveSupported
import dev.sasikanth.rss.reader.billing.BillingHandler
import dev.sasikanth.rss.reader.core.base.widget.di.WidgetPlatformComponent
import dev.sasikanth.rss.reader.data.audio.AudioDownloadManager
import dev.sasikanth.rss.reader.data.repository.DatabaseMaintenanceRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.WidgetDataRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.utils.Constants
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.initializers.Initializer
import dev.sasikanth.rss.reader.notifications.IosUnreadBadgeInitializer
import dev.sasikanth.rss.reader.reader.readability.IosReadabilityRunner
import dev.sasikanth.rss.reader.reader.redability.ReadabilityRunner
import dev.sasikanth.rss.reader.refresh.BackgroundFeedsRefreshRunner
import dev.sasikanth.rss.reader.ui.SeedColorExtractor
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.experimental.ExperimentalNativeApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Component
import me.tatarka.inject.annotations.IntoSet
import me.tatarka.inject.annotations.Provides
import platform.Foundation.NSBundle
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSUserDomainMask
import platform.UIKit.UIViewController

@AppScope
@Component
abstract class ApplicationComponent(
  @get:Provides val uiViewControllerProvider: () -> UIViewController
) : SharedApplicationComponent(), WidgetPlatformComponent {

  abstract val databaseMaintenanceRepository: DatabaseMaintenanceRepository

  abstract val feedRepository: FeedRepository

  abstract val postRepository: PostRepository

  abstract val settingsRepository: SettingsRepository

  abstract val syncCoordinator: SyncCoordinator

  abstract val backgroundFeedsRefreshRunner: BackgroundFeedsRefreshRunner

  abstract val iosUnreadBadgeInitializer: IosUnreadBadgeInitializer

  abstract val widgetDataRepository: WidgetDataRepository

  abstract val billingHandler: BillingHandler

  abstract val seedColorExtractor: SeedColorExtractor

  abstract val dispatchersProvider: DispatchersProvider

  abstract val audioDownloadManager: AudioDownloadManager

  abstract val sqlDriver: SqlDriver

  suspend fun checkpointWalPassive() {
    withContext(dispatchersProvider.databaseWrite) {
      runCatching { sqlDriver.execute(null, "PRAGMA wal_checkpoint(PASSIVE);", 0) }
    }
  }

  suspend fun processSyncedPosts() {
    withContext(dispatchersProvider.io) {
      val posts =
        postRepository.postsWithImagesAndNoSeedColor(limit = Constants.NUMBER_OF_FEATURED_POSTS * 2)

      val seedColorUpdates = coroutineScope {
        posts
          .filter { it.seedColor == null && !it.imageUrl.isNullOrBlank() }
          .map { post ->
            async {
              val seedColor = seedColorExtractor.calculateSeedColor(post.imageUrl)
              if (seedColor != null) {
                post.id to seedColor.toArgb()
              } else {
                null
              }
            }
          }
          .awaitAll()
          .filterNotNull()
          .toMap()
      }

      if (seedColorUpdates.isNotEmpty()) {
        postRepository.updateSeedColors(seedColorUpdates)
      }
    }
  }

  @Provides
  @AppScope
  @OptIn(ExperimentalNativeApi::class)
  fun providesAppInfo(): AppInfo =
    AppInfo(
      versionCode =
        (NSBundle.mainBundle.infoDictionary?.get("CFBundleVersion") as? String)?.toIntOrNull() ?: 0,
      versionName =
        NSBundle.mainBundle.infoDictionary?.get("CFBundleShortVersionString") as? String ?: "",
      isDebugBuild = Platform.isDebugBinary,
      isFoss = isFoss,
      isGoogleDriveSupported = isGoogleDriveSupported,
      cachePath = { NSFileManager.defaultManager.cacheDir },
      platform = AppPlatform.iOS,
    )

  @IntoSet
  @Provides
  @AppScope
  fun providesIosUnreadBadgeInitializer(bind: IosUnreadBadgeInitializer): Initializer = bind

  @Provides
  @AppScope
  fun providesReadabilityRunner(readabilityRunner: IosReadabilityRunner): ReadabilityRunner =
    readabilityRunner

  @OptIn(ExperimentalForeignApi::class)
  private val NSFileManager.cacheDir: String
    get() =
      URLForDirectory(
          directory = NSCachesDirectory,
          inDomain = NSUserDomainMask,
          appropriateForURL = null,
          create = true,
          error = null,
        )
        ?.path
        .orEmpty()
}
