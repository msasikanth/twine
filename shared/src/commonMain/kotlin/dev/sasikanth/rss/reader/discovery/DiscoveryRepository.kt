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

package dev.sasikanth.rss.reader.discovery

import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.model.DiscoveryCollection
import dev.sasikanth.rss.reader.core.model.DiscoveryGroup
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.utils.currentMoment
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject
import twine.shared.generated.resources.Res

private const val DISCOVERY_FEEDS_URL =
  "https://raw.githubusercontent.com/msasikanth/twine/refs/heads/main/shared/src/commonMain/composeResources/files/discovery_feeds.json"

private const val DISCOVERY_COLLECTIONS_URL =
  "https://raw.githubusercontent.com/msasikanth/twine/refs/heads/main/shared/src/commonMain/composeResources/files/discovery_collections.json"

@Inject
@AppScope
class DiscoveryRepository(
  private val httpClient: HttpClient,
  private val settingsRepository: SettingsRepository,
) {

  private val json = Json { ignoreUnknownKeys = true }

  suspend fun groups(forceRefresh: Boolean = false): List<DiscoveryGroup> {
    return loadCachedOrRemote(
      forceRefresh = forceRefresh,
      cacheFlow = settingsRepository.discoveryFeedsCache,
      remoteUrl = DISCOVERY_FEEDS_URL,
      resourcePath = "files/discovery_feeds.json",
      updateCache = settingsRepository::updateDiscoveryFeedsCache,
      decode = { content -> json.decodeFromString<List<DiscoveryGroup>>(content) },
      emptyFallback = { emptyList() },
    )
  }

  suspend fun collections(forceRefresh: Boolean = false): List<DiscoveryCollection> {
    return runCatching {
        loadCachedOrRemote(
          forceRefresh = forceRefresh,
          cacheFlow = settingsRepository.discoveryCollectionsCache,
          remoteUrl = DISCOVERY_COLLECTIONS_URL,
          resourcePath = "files/discovery_collections.json",
          updateCache = settingsRepository::updateDiscoveryCollectionsCache,
          decode = { content -> json.decodeFromString<List<DiscoveryCollection>>(content) },
          emptyFallback = { emptyList() },
        )
      }
      .getOrElse { emptyList() }
  }

  private suspend fun <T> loadCachedOrRemote(
    forceRefresh: Boolean,
    cacheFlow: Flow<Pair<Instant?, String?>>,
    remoteUrl: String,
    resourcePath: String,
    updateCache: suspend (String, Instant) -> Unit,
    decode: (String) -> T,
    emptyFallback: () -> T,
  ): T {
    val (lastFetchTime, cache) = cacheFlow.first()
    val isCacheExpired =
      lastFetchTime == null ||
        (Instant.currentMoment() - lastFetchTime) >= 1.days ||
        cache.isNullOrBlank()

    if (!forceRefresh && !isCacheExpired && cache.isNotBlank()) {
      return try {
        decode(cache)
      } catch (e: Exception) {
        Logger.e(e) { "Failed to decode $resourcePath from cache" }
        fetchFromRemoteAndCache(
          cacheFlow = cacheFlow,
          remoteUrl = remoteUrl,
          resourcePath = resourcePath,
          updateCache = updateCache,
          decode = decode,
          emptyFallback = emptyFallback,
        )
      }
    }

    return fetchFromRemoteAndCache(
      cacheFlow = cacheFlow,
      remoteUrl = remoteUrl,
      resourcePath = resourcePath,
      updateCache = updateCache,
      decode = decode,
      emptyFallback = emptyFallback,
    )
  }

  private suspend fun <T> fetchFromRemoteAndCache(
    cacheFlow: Flow<Pair<Instant?, String?>>,
    remoteUrl: String,
    resourcePath: String,
    updateCache: suspend (String, Instant) -> Unit,
    decode: (String) -> T,
    emptyFallback: () -> T,
  ): T {
    return try {
      val response = httpClient.get(remoteUrl)
      val content = response.bodyAsText()
      val decoded = decode(content)
      updateCache(content, Instant.currentMoment())
      decoded
    } catch (e: CancellationException) {
      throw e
    } catch (e: Exception) {
      Logger.e(e) { "Failed to fetch $resourcePath from remote, falling back to cache or local" }
      val (_, cache) = cacheFlow.first()
      if (!cache.isNullOrBlank()) {
        try {
          return decode(cache)
        } catch (e: Exception) {
          Logger.e(e) { "Failed to decode $resourcePath from cache during fallback" }
        }
      }

      try {
        val bytes = Res.readBytes(resourcePath)
        decode(bytes.decodeToString())
      } catch (e: CancellationException) {
        throw e
      } catch (_: Exception) {
        emptyFallback()
      }
    }
  }
}
