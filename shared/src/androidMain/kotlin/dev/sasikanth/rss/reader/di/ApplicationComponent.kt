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

import android.content.Context
import android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE
import android.content.pm.PackageManager
import android.os.Build
import dev.sasikanth.rss.reader.app.AndroidAppIconManager
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.app.isFoss
import dev.sasikanth.rss.reader.app.isGoogleDriveSupported
import dev.sasikanth.rss.reader.billing.BillingHandler
import dev.sasikanth.rss.reader.core.base.widget.di.WidgetPlatformComponent
import dev.sasikanth.rss.reader.data.audio.AudioDownloadManager
import dev.sasikanth.rss.reader.data.repository.DatabaseMaintenanceRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.data.repository.WidgetDataRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.utils.NewArticleNotifier
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.media.AndroidAudioCache
import dev.sasikanth.rss.reader.media.tts.AndroidArticleTtsManager
import dev.sasikanth.rss.reader.media.tts.SpeechSynthesizer
import dev.sasikanth.rss.reader.reader.readability.AndroidReadabilityRunner
import dev.sasikanth.rss.reader.reader.redability.ReadabilityRunner
import me.tatarka.inject.annotations.Component
import me.tatarka.inject.annotations.Provides

@AppScope
@Component
abstract class ApplicationComponent(@get:Provides val context: Context) :
  SharedApplicationComponent(), WidgetPlatformComponent {

  abstract val databaseMaintenanceRepository: DatabaseMaintenanceRepository

  abstract val feedRepository: FeedRepository

  abstract val settingsRepository: SettingsRepository

  abstract val userRepository: UserRepository

  abstract val syncCoordinator: SyncCoordinator

  abstract val newArticleNotifier: NewArticleNotifier

  abstract val widgetDataRepository: WidgetDataRepository

  abstract val billingHandler: BillingHandler

  abstract val audioCache: AndroidAudioCache

  abstract val audioDownloadManager: AudioDownloadManager

  abstract val speechSynthesizer: SpeechSynthesizer

  abstract val androidArticleTtsManager: AndroidArticleTtsManager

  abstract val androidAppIconManager: AndroidAppIconManager

  @Provides
  @AppScope
  fun providesAppInfo(context: Context): AppInfo {
    val packageManager = context.packageManager
    val packageInfo = packageManager.getPackageInfo(context.packageName, 0)
    val applicationInfo =
      packageManager.getApplicationInfo(context.packageName, PackageManager.GET_META_DATA)
    val isDebugSettingsEnabled =
      applicationInfo.metaData?.getBoolean(
        "dev.sasikanth.rss.reader.ENABLE_DEBUG_SETTINGS",
        false,
      ) == true

    val versionCode =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        (packageInfo.longVersionCode and 0xffffffffL).toInt()
      } else {
        @Suppress("DEPRECATION") packageInfo.versionCode
      }

    return AppInfo(
      versionName = packageInfo.versionName ?: "0.0.1",
      versionCode = versionCode,
      isDebugBuild = ((applicationInfo.flags and FLAG_DEBUGGABLE) != 0) || isDebugSettingsEnabled,
      isFoss = isFoss,
      isGoogleDriveSupported = isGoogleDriveSupported,
      cachePath = { context.cacheDir.absolutePath },
      platform = AppPlatform.Android,
    )
  }

  @Provides
  @AppScope
  fun providesReadabilityRunner(readabilityRunner: AndroidReadabilityRunner): ReadabilityRunner =
    readabilityRunner

  companion object
}
