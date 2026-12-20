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

import androidx.lifecycle.SavedStateHandle
import dev.sasikanth.rss.reader.accountselection.AccountSelectionViewModel
import dev.sasikanth.rss.reader.addfeed.AddFeedViewModel
import dev.sasikanth.rss.reader.app.App
import dev.sasikanth.rss.reader.core.network.nextcloudnews.NextcloudNewsSource
import dev.sasikanth.rss.reader.data.repository.UserRepository
import dev.sasikanth.rss.reader.di.scopes.ActivityScope
import dev.sasikanth.rss.reader.feed.FeedViewModel
import dev.sasikanth.rss.reader.feedhealth.FeedHealthViewModel
import dev.sasikanth.rss.reader.home.HomeViewModel
import dev.sasikanth.rss.reader.nextcloudnews.NextcloudNewsLoginViewModel
import dev.sasikanth.rss.reader.platform.PlatformComponent
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.share.ShareComponent
import me.tatarka.inject.annotations.Component

@ActivityScope
@Component
abstract class DesktopComponent(@Component val applicationComponent: ApplicationComponent) :
  PlatformComponent, ShareComponent {

  abstract val app: App

  internal abstract val accountSelectionViewModel: () -> AccountSelectionViewModel

  internal abstract val nextcloudNewsLoginViewModel: () -> NextcloudNewsLoginViewModel

  internal abstract val settingsViewModel: () -> SettingsViewModel

  internal abstract val homeViewModel: () -> HomeViewModel

  internal abstract val addFeedViewModel: () -> AddFeedViewModel

  internal abstract val feedViewModel: (SavedStateHandle) -> FeedViewModel

  internal abstract val feedHealthViewModel: () -> FeedHealthViewModel

  internal abstract val userRepository: UserRepository

  internal abstract val nextcloudNewsSource: NextcloudNewsSource

  companion object
}
