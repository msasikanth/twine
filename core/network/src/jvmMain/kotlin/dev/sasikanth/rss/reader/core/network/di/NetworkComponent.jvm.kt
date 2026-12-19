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

package dev.sasikanth.rss.reader.core.network.di

import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.core.network.AudioDownloadHttpClient
import dev.sasikanth.rss.reader.core.network.audioDownloadHttpClient
import dev.sasikanth.rss.reader.core.network.localnetwork.LocalNetworkPermissionManager
import dev.sasikanth.rss.reader.core.network.localnetwork.NoOpLocalNetworkPermissionManager
import dev.sasikanth.rss.reader.di.scopes.AppScope
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.util.concurrent.TimeUnit
import me.tatarka.inject.annotations.Provides
import okhttp3.Protocol

actual interface NetworkComponent {

  @Provides
  @AppScope
  fun NoOpLocalNetworkPermissionManager.bind(): LocalNetworkPermissionManager = this

  @Provides
  @AppScope
  fun providesHttpClient(appInfo: AppInfo): HttpClient {
    return httpClient(
      engine = OkHttp,
      appInfo = appInfo,
      config = {
        config {
          connectTimeout(60_000, TimeUnit.MILLISECONDS)
          retryOnConnectionFailure(true)

          protocols(listOf(Protocol.HTTP_1_1, Protocol.HTTP_2))
        }
      },
    )
  }

  @Provides
  @AppScope
  fun providesAudioDownloadHttpClient(appInfo: AppInfo): AudioDownloadHttpClient {
    return AudioDownloadHttpClient(
      audioDownloadHttpClient(
        engine = OkHttp,
        appInfo = appInfo,
        config = {
          config {
            connectTimeout(30_000, TimeUnit.MILLISECONDS)
            readTimeout(60_000, TimeUnit.MILLISECONDS)
            callTimeout(0, TimeUnit.MILLISECONDS)
            retryOnConnectionFailure(true)
            protocols(listOf(Protocol.HTTP_1_1, Protocol.HTTP_2))
          }
        },
      )
    )
  }

  @Provides @AppScope fun providesPlatformPageSize(): Long = 4096
}
