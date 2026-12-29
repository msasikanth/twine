/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 */
package dev.sasikanth.rss.reader.di

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.app.isFoss
import dev.sasikanth.rss.reader.app.isGoogleDriveSupported
import dev.sasikanth.rss.reader.billing.BillingHandler
import dev.sasikanth.rss.reader.core.base.widget.di.WidgetPlatformComponent
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.PostRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SyncRepository
import dev.sasikanth.rss.reader.data.repository.WidgetDataRepository
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.utils.NewArticleNotifier
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.initializers.Initializer
import dev.sasikanth.rss.reader.reader.readability.HtmlReadabilityRunner
import dev.sasikanth.rss.reader.reader.redability.ReadabilityRunner
import dev.sasikanth.rss.reader.refresh.FeedsRefreshInitializer
import java.io.File
import me.tatarka.inject.annotations.Component
import me.tatarka.inject.annotations.IntoSet
import me.tatarka.inject.annotations.Provides

@AppScope
@Component
abstract class ApplicationComponent : SharedApplicationComponent(), WidgetPlatformComponent {

  abstract val feedRepository: FeedRepository

  abstract val feedGroupRepository: FeedGroupRepository

  abstract val postRepository: PostRepository

  abstract val syncRepository: SyncRepository

  abstract val widgetDataRepository: WidgetDataRepository

  abstract val settingsRepository: SettingsRepository

  abstract val syncCoordinator: SyncCoordinator

  abstract val newArticleNotifier: NewArticleNotifier

  abstract val feedsRefreshInitializer: FeedsRefreshInitializer

  abstract val billingHandler: BillingHandler

  abstract val dataStore: DataStore<Preferences>

  @IntoSet
  @Provides
  @AppScope
  fun providesFeedsRefreshInitializer(bind: FeedsRefreshInitializer): Initializer = bind

  @Provides
  @AppScope
  fun providesReadabilityRunner(readabilityRunner: HtmlReadabilityRunner): ReadabilityRunner =
    readabilityRunner

  @Provides
  @AppScope
  fun providesAppInfo(): AppInfo =
    AppInfo(
      versionCode = DESKTOP_VERSION_CODE,
      versionName = DESKTOP_VERSION_NAME,
      isDebugBuild = isDesktopDebugBuild(),
      isFoss = isFoss,
      isGoogleDriveSupported = isGoogleDriveSupported,
      cachePath = {
        val cachePath = File(System.getProperty("user.home"), ".twine/cache")
        if (!cachePath.exists()) {
          cachePath.mkdirs()
        }
        cachePath.absolutePath
      },
      platform = AppPlatform.Desktop,
    )

  private fun isDesktopDebugBuild(): Boolean {
    System.getProperty("twine.debug")?.toBooleanStrictOrNull()?.let {
      return it
    }
    return System.getProperty("jpackage.app-path") == null
  }

  companion object
}
