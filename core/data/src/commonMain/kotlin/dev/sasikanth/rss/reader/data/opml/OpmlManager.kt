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
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetchResult
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetcher
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.repository.RssRepository
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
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
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class OpmlManager(
  private val dispatchersProvider: DispatchersProvider,
  private val sourcesOpml: SourcesOpml,
  private val rssRepository: RssRepository,
  private val feedFetcher: FeedFetcher,
  private val settingsRepository: SettingsRepository,
  private val widgetUpdater: WidgetUpdater,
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
    private const val IMPORT_CHUNKS = 6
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
                  rssRepository
                    .allFeedsBlocking()
                    .filterNot { it.isDeleted }
                    .map { it.link }
                    .toSet()
                val groupIds = rssRepository.allFeedGroupsBlocking().map { it.id }.toSet()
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
                val activeFeeds = rssRepository.allFeedsBlocking().filterNot { it.isDeleted }
                val activeGroups = rssRepository.allFeedGroupsBlocking().filterNot { it.isDeleted }
                activeFeeds to activeGroups
              }
            withContext(dispatchersProvider.default) {
              val opmlSources = mutableListOf<OpmlSource>()
              val feedsById = feeds.associateBy { it.id }

              feedGroups.forEach { feedGroup ->
                val feedsInGroup =
                  feedGroup.feedIds.mapNotNull { feedId ->
                    feedsById[feedId]?.let { feed -> OpmlFeed(title = feed.name, link = feed.link) }
                  }

                val opmlFeedGroup = OpmlFeedGroup(title = feedGroup.name, feeds = feedsInGroup)
                opmlSources.add(opmlFeedGroup)
              }

              feeds.forEach { feed ->
                if (feedGroups.none { it.feedIds.contains(feed.id) }) {
                  opmlSources.add(OpmlFeed(title = feed.name, link = feed.link))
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
            rssRepository.allFeedsBlocking().filterNot {
              it.isDeleted || feedLinksBeforeImport.contains(it.link)
            }
          val importedGroups =
            rssRepository.allFeedGroupsBlocking().filterNot { groupIdsBeforeImport.contains(it.id) }
          (importedFeeds + importedGroups).toSet()
        }

      if (importedSources.isNotEmpty()) {
        rssRepository.deleteSources(importedSources)
      }
    }

    widgetUpdater.updateUnreadWidget()
    _result.emit(OpmlResult.Idle)
  }

  private fun addOpmlSources(sources: List<OpmlSource>): Flow<Int> = channelFlow {
    val feeds = sources.filterIsInstance<OpmlFeed>()
    val groups = sources.filterIsInstance<OpmlFeedGroup>()
    val totalSourcesCount = feeds.size + groups.sumOf { it.feeds.size }
    val processedFeedsCount = AtomicInt(0)

    if (feeds.isNotEmpty()) {
      addFeeds(this, feeds, processedFeedsCount, totalSourcesCount)
    }

    if (groups.isNotEmpty()) {
      // Since groups can contain multiple feeds, we don't want to add them in parallel
      groups.forEach { group ->
        val feedIds =
          addFeeds(
            producerScope = this,
            feeds = group.feeds,
            processedFeedsCount,
            totalFeedsCount = totalSourcesCount,
          )
        val groupId = rssRepository.createGroup(group.title)

        rssRepository.addFeedIdsToGroups(groupIds = setOf(groupId), feedIds = feedIds)
      }
    }
  }

  private suspend fun addFeeds(
    producerScope: ProducerScope<Int>,
    feeds: List<OpmlFeed>,
    processedFeedsCount: AtomicInt,
    totalFeedsCount: Int,
  ): List<String> {
    return feeds.chunked(IMPORT_CHUNKS).fold(mutableListOf()) { acc, sourcesInChunk ->
      val results = sourcesInChunk.map { feed -> producerScope.async { addFeed(feed) } }.awaitAll()

      results.forEach { result ->
        val progressIndex = processedFeedsCount.incrementAndGet()
        producerScope.send(calculateProgress(progressIndex, totalFeedsCount))
        if (result != null) {
          if (result.isNotBlank()) {
            acc.add(result)
          }
        }
      }

      delay(1.seconds)

      acc
    }
  }

  private suspend fun addFeed(feed: OpmlFeed): String? {
    val feedFetcherResult = feedFetcher.fetch(feed.link)
    if (feedFetcherResult !is FeedFetchResult.Success) {
      val failureReason =
        feedFetcherResult.classifyError()?.let { (errorType, errorMessage) ->
          if (errorMessage != null) "$errorType: $errorMessage" else errorType.name
        } ?: feedFetcherResult::class.simpleName.orEmpty()
      Logger.w(tag = "OPMLImport") { "Failed to import: ${feed.link} ($failureReason)" }
      return null
    }

    return rssRepository.upsertFeedWithPosts(
      feedPayload = feedFetcherResult.feedPayload,
      title = feed.title,
      showWebsiteFavIcon = !UrlUtils.prefersFeedProvidedIcon(feedFetcherResult.feedPayload.link),
      alwaysFetchSourceArticle = settingsRepository.alwaysFetchSourceArticle.first(),
      updateWidgets = false,
    )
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
