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

package dev.sasikanth.rss.reader.data.opml

import co.touchlab.kermit.Logger
import co.touchlab.stately.concurrency.AtomicInt
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.SourceType
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetchResult
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.repository.FeedGroupRepository
import dev.sasikanth.rss.reader.data.repository.FeedRepository
import dev.sasikanth.rss.reader.data.repository.FeedSyncMetadataUpdate
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.repository.SourceRepository
import dev.sasikanth.rss.reader.data.sync.local.HostRateLimiter
import dev.sasikanth.rss.reader.data.utils.Constants.BACKUP_FILE_EXTENSION
import dev.sasikanth.rss.reader.data.utils.Constants.BACKUP_FILE_NAME
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.logging.CrashReporter
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.openFilePicker
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import kotlin.concurrent.Volatile
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class OpmlManager(
  private val dispatchersProvider: DispatchersProvider,
  private val sourcesOpml: SourcesOpml,
  private val feedRepository: FeedRepository,
  private val feedGroupRepository: FeedGroupRepository,
  private val sourceRepository: SourceRepository,
  private val feedFetcher: FeedFetcher,
  private val settingsRepository: SettingsRepository,
  private val widgetUpdater: WidgetUpdater,
  private val hostRateLimiter: HostRateLimiter = HostRateLimiter(),
) {

  private val job = SupervisorJob()
  private val coroutineScope = CoroutineScope(job + dispatchersProvider.io)

  private val _result = MutableSharedFlow<OpmlResult>(replay = 1)
  val result: SharedFlow<OpmlResult> = _result

  @Volatile private var activeImportJob: Job? = null
  @Volatile private var feedLinksBeforeImport = emptySet<String>()
  @Volatile private var groupIdsBeforeImport = emptySet<String>()
  @Volatile private var hasImportBaselineSnapshot = false

  companion object {
    private const val IMPORT_CONCURRENCY = 8
    private const val IMPORT_FEED_TIMEOUT_MILLIS = 12_000L
    private val TRANSIENT_IMPORT_ERRORS =
      setOf(
        FeedFetchErrorType.TIMEOUT,
        FeedFetchErrorType.NETWORK,
        FeedFetchErrorType.HTTP_RATE_LIMITED,
        FeedFetchErrorType.HTTP_SERVER_ERROR,
      )
  }

  init {
    _result.tryEmit(OpmlResult.Idle)
  }

  suspend fun pickAndDecode(): List<OpmlSource>? {
    return try {
      coroutineScope
        .async {
          val file =
            withContext(dispatchersProvider.main) {
              FileKit.openFilePicker(type = FileKitType.File())
            }

          val opmlXmlContent =
            withContext(dispatchersProvider.io) { file?.readBytes()?.decodeToString() }

          if (!opmlXmlContent.isNullOrBlank()) {
            withContext(dispatchersProvider.default) { sourcesOpml.decode(opmlXmlContent) }
          } else {
            null
          }
        }
        .await()
    } catch (e: Exception) {
      if (e is CancellationException) {
        return null
      }

      CrashReporter.log(e)
      _result.emit(OpmlResult.Error.UnknownFailure(e))
      null
    }
  }

  suspend fun import(sources: List<OpmlSource>) {
    try {
      hasImportBaselineSnapshot = false
      val importJob =
        coroutineScope.launch(dispatchersProvider.io) {
          try {
            _result.emit(OpmlResult.InProgress.Importing(0))

            val (initialFeedLinks, initialGroupIds) =
              withContext(dispatchersProvider.databaseRead) {
                val links =
                  feedRepository
                    .allFeedsBlocking()
                    .filterNot { it.isDeleted }
                    .map { it.link }
                    .toSet()
                val groupIds = feedGroupRepository.allFeedGroupsBlocking().map { it.id }.toSet()
                links to groupIds
              }
            feedLinksBeforeImport = initialFeedLinks
            groupIdsBeforeImport = initialGroupIds
            hasImportBaselineSnapshot = true

            addOpmlSources(sources)
              .onEach { progress -> _result.emit(OpmlResult.InProgress.Importing(progress)) }
              .collect()

            widgetUpdater.updateUnreadWidget()
            _result.emit(OpmlResult.Idle)
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            CrashReporter.log(e)
            _result.emit(OpmlResult.Error.UnknownFailure(e))
          }
        }
      activeImportJob = importJob
      try {
        importJob.join()
      } finally {
        if (activeImportJob === importJob) {
          activeImportJob = null
        }
      }
    } catch (e: Exception) {
      if (e is CancellationException) {
        return
      }

      CrashReporter.log(e)
      _result.emit(OpmlResult.Error.UnknownFailure(e))
    }
  }

  suspend fun export() {
    try {
      _result.emit(OpmlResult.InProgress.Exporting(0))

      val opmlString =
        coroutineScope
          .async(dispatchersProvider.io) {
            val (feeds, feedGroups) =
              withContext(dispatchersProvider.databaseRead) {
                val activeFeeds = feedRepository.allFeedsBlocking().filterNot { it.isDeleted }
                val activeGroups =
                  feedGroupRepository.allFeedGroupsBlocking().filterNot { it.isDeleted }
                activeFeeds to activeGroups
              }
            withContext(dispatchersProvider.default) {
              val opmlSources = mutableListOf<OpmlSource>()
              val feedsById = feeds.associateBy { it.id }
              val groupedFeedIds = feedGroups.flatMapTo(mutableSetOf()) { it.feedIds }

              val topLevelItems =
                (feedGroups.map { group -> Triple(group.position, group.createdAt, group as Any) } +
                    feeds
                      .filter { it.id !in groupedFeedIds }
                      .map { feed -> Triple(feed.position, feed.createdAt, feed as Any) })
                  .sortedWith(
                    compareBy<Triple<Double, kotlin.time.Instant, Any>> { it.first }
                      .thenByDescending { it.second }
                  )

              topLevelItems.forEach { (_, _, item) ->
                when (item) {
                  is dev.sasikanth.rss.reader.core.model.local.FeedGroup -> {
                    val feedsInGroup =
                      item.feedIds.mapNotNull { feedId ->
                        feedsById[feedId]?.let { feed ->
                          OpmlFeed(title = feed.name, link = feed.link)
                        }
                      }
                    opmlSources.add(OpmlFeedGroup(title = item.name, feeds = feedsInGroup))
                  }
                  is dev.sasikanth.rss.reader.core.model.local.Feed -> {
                    opmlSources.add(OpmlFeed(title = item.name, link = item.link))
                  }
                }
              }

              sourcesOpml.encode(opmlSources)
            }
          }
          .await()

      _result.emit(OpmlResult.InProgress.Exporting(50))

      coroutineScope
        .async {
          val file =
            withContext(dispatchersProvider.main) {
              FileKit.openFileSaver(
                suggestedName = BACKUP_FILE_NAME,
                defaultExtension = BACKUP_FILE_EXTENSION,
              )
            }
          if (file != null) {
            val bytes = withContext(dispatchersProvider.default) { opmlString.encodeToByteArray() }
            withContext(dispatchersProvider.io) { file.write(bytes) }
          }
        }
        .await()

      _result.emit(OpmlResult.Idle)
    } catch (e: Exception) {
      if (e is CancellationException) {
        return
      }

      CrashReporter.log(e)
      _result.emit(OpmlResult.Error.UnknownFailure(e))
    }
  }

  fun cancel() {
    activeImportJob = null
    job.cancelChildren()
    widgetUpdater.updateUnreadWidget()
    _result.tryEmit(OpmlResult.Idle)
  }

  suspend fun cancelAndRollbackImport() {
    val importJob = activeImportJob
    job.cancelChildren()
    importJob?.cancelAndJoin()

    if (hasImportBaselineSnapshot) {
      val importedSources =
        withContext(dispatchersProvider.databaseRead) {
          val importedFeeds =
            feedRepository.allFeedsBlocking().filterNot {
              it.isDeleted || feedLinksBeforeImport.contains(it.link)
            }
          val importedGroups =
            feedGroupRepository.allFeedGroupsBlocking().filterNot {
              groupIdsBeforeImport.contains(it.id)
            }
          (importedFeeds + importedGroups).toSet()
        }

      if (importedSources.isNotEmpty()) {
        sourceRepository.deleteSources(importedSources)
      }
    }

    widgetUpdater.updateUnreadWidget()
    _result.emit(OpmlResult.Idle)
  }

  private fun addOpmlSources(sources: List<OpmlSource>): Flow<Int> = channelFlow {
    val totalSourcesCount =
      sources.sumOf { source ->
        when (source) {
          is OpmlFeed -> 1
          is OpmlFeedGroup -> source.feeds.size
        }
      }
    val processedFeedsCount = AtomicInt(0)
    val topLevelByIndex = mutableMapOf<Int, Pair<SourceType, String>>()
    val orderedGroupFeeds = mutableMapOf<String, List<String>>()

    val indexedTopLevelFeeds =
      sources.withIndex().mapNotNull { (index, source) ->
        (source as? OpmlFeed)?.let { index to it }
      }
    if (indexedTopLevelFeeds.isNotEmpty()) {
      val importedFeedIds =
        addFeeds(
          producerScope = this,
          feeds = indexedTopLevelFeeds.map { it.second },
          processedFeedsCount = processedFeedsCount,
          totalFeedsCount = totalSourcesCount,
        )
      indexedTopLevelFeeds.forEachIndexed { resultIndex, (originalIndex, _) ->
        val feedId = importedFeedIds[resultIndex]
        if (feedId != null) {
          topLevelByIndex[originalIndex] = SourceType.Feed to feedId
        }
      }
    }

    sources.withIndex().forEach { (originalIndex, source) ->
      if (source is OpmlFeedGroup) {
        val feedIds =
          addFeeds(
              producerScope = this,
              feeds = source.feeds,
              processedFeedsCount = processedFeedsCount,
              totalFeedsCount = totalSourcesCount,
            )
            .filterNotNull()
        val groupId = feedGroupRepository.createGroup(source.title)
        topLevelByIndex[originalIndex] = SourceType.FeedGroup to groupId
        if (feedIds.isNotEmpty()) {
          feedGroupRepository.addFeedIdsToGroups(groupIds = setOf(groupId), feedIds = feedIds)
          orderedGroupFeeds[groupId] = feedIds
        }
      }
    }

    val orderedTopLevel = topLevelByIndex.entries.sortedBy { it.key }.map { it.value }
    if (orderedTopLevel.isNotEmpty() || orderedGroupFeeds.isNotEmpty()) {
      sourceRepository.applyImportedSourcesOrder(
        topLevelSources = orderedTopLevel,
        groupFeeds = orderedGroupFeeds,
      )
    }
  }

  private suspend fun addFeeds(
    producerScope: ProducerScope<Int>,
    feeds: List<OpmlFeed>,
    processedFeedsCount: AtomicInt,
    totalFeedsCount: Int,
  ): List<String?> {
    if (feeds.isEmpty()) return emptyList()
    val semaphore = Semaphore(IMPORT_CONCURRENCY)
    val resultsMutex = Mutex()
    val acc = arrayOfNulls<String>(feeds.size)
    val deferredMetadataUpdates = mutableListOf<FeedSyncMetadataUpdate>()

    coroutineScope {
      feeds.forEachIndexed { index, feed ->
        launch {
          val (feedId, stubMetadata) =
            semaphore.withPermit { hostRateLimiter.withHostPermit(feed.link) { addFeed(feed) } }
          val progressIndex = processedFeedsCount.incrementAndGet()
          resultsMutex.withLock {
            if (!feedId.isNullOrBlank()) {
              acc[index] = feedId
            }
            if (stubMetadata != null) {
              deferredMetadataUpdates.add(stubMetadata)
            }
          }
          producerScope.send(calculateProgress(progressIndex, totalFeedsCount))
        }
      }
    }

    if (deferredMetadataUpdates.isNotEmpty()) {
      feedRepository.applyFeedsSyncMetadata(deferredMetadataUpdates)
    }

    return acc.toList()
  }

  private suspend fun addFeed(feed: OpmlFeed): Pair<String?, FeedSyncMetadataUpdate?> {
    val feedFetcherResult =
      feedFetcher.fetch(url = feed.link, requestTimeoutMillis = IMPORT_FEED_TIMEOUT_MILLIS)
    if (feedFetcherResult !is FeedFetchResult.Success) {
      val classified = feedFetcherResult.classifyError()
      val errorType = classified?.first
      val errorMessage = classified?.second
      val failureReason =
        classified?.let { (type, msg) -> if (msg != null) "$type: $msg" else type.name }
          ?: feedFetcherResult::class.simpleName.orEmpty()
      Logger.w(tag = "OPMLImport") { "Failed to import: ${feed.link} ($failureReason)" }

      if (errorType != null && errorType in TRANSIENT_IMPORT_ERRORS) {
        val host = runCatching { UrlUtils.extractHost(feed.link) }.getOrDefault(feed.link)
        val stubPayload =
          FeedPayload(
            name = feed.title?.takeIf { it.isNotBlank() } ?: host,
            icon = UrlUtils.fallbackFeedIcon(host),
            description = "",
            homepageLink = feed.link,
            link = feed.link,
            posts = emptyFlow(),
          )
        val stubFeedId =
          feedRepository.upsertFeedWithPosts(
            feedPayload = stubPayload,
            title = feed.title,
            showWebsiteFavIcon = !UrlUtils.prefersFeedProvidedIcon(feed.link),
            alwaysFetchSourceArticle = settingsRepository.alwaysFetchSourceArticle.first(),
            updateWidgets = false,
            fetchedAt = null,
          )
        val metadataUpdate =
          FeedSyncMetadataUpdate(
            feedId = stubFeedId,
            fetchSucceeded = false,
            fetchErrorType = errorType,
            fetchErrorMessage = errorMessage,
          )
        return stubFeedId to metadataUpdate
      }

      return null to null
    }

    val feedId =
      feedRepository.upsertFeedWithPosts(
        feedPayload = feedFetcherResult.feedPayload,
        title = feed.title,
        showWebsiteFavIcon = !UrlUtils.prefersFeedProvidedIcon(feedFetcherResult.feedPayload.link),
        alwaysFetchSourceArticle = settingsRepository.alwaysFetchSourceArticle.first(),
        updateWidgets = false,
      )
    return feedId to null
  }

  private fun calculateProgress(progressIndex: Int, totalFeedCount: Int): Int {
    return ((progressIndex / totalFeedCount.toFloat()) * 100).roundToInt()
  }
}

sealed interface OpmlResult {
  data object Idle : OpmlResult

  sealed interface InProgress : OpmlResult {
    data class Importing(val progress: Int) : OpmlResult

    data class Exporting(val progress: Int) : OpmlResult
  }

  sealed interface Error : OpmlResult {
    data object NoContentInOpmlFile : OpmlResult

    data class UnknownFailure(val error: Exception) : OpmlResult
  }
}
