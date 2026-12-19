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

import androidx.paging.PagingSource
import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import dev.sasikanth.rss.reader.core.model.local.ActiveAudioDownloadItem
import dev.sasikanth.rss.reader.core.model.local.AudioDownload
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadStatus
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadsSummary
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.audio.AudioDownloadStorage
import dev.sasikanth.rss.reader.data.database.AudioDownloadQueries
import dev.sasikanth.rss.reader.data.database.ReadOnlyQueryPagingSource
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class AudioDownloadRepository(
  private val audioDownloadQueries: AudioDownloadQueries,
  private val audioDownloadStorage: AudioDownloadStorage,
  private val dispatchersProvider: DispatchersProvider,
) {

  fun observeAllDownloads(): Flow<List<AudioDownload>> {
    return audioDownloadQueries
      .allDownloads(mapper = ::mapToAudioDownload)
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
  }

  fun observeDownload(postId: String): Flow<AudioDownload?> {
    return audioDownloadQueries
      .getByPostId(postId = postId, mapper = ::mapToAudioDownload)
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
      .map { it.firstOrNull() }
      .distinctUntilChanged()
  }

  fun observeSummary(): Flow<AudioDownloadsSummary> {
    return observeAllDownloads()
      .map { downloads ->
        var completedCount = 0
        var activeCount = 0
        var failedCount = 0
        var totalBytes = 0L

        downloads.forEach { download ->
          when (download.status) {
            AudioDownloadStatus.COMPLETED -> {
              completedCount++
              totalBytes += download.totalBytes.coerceAtLeast(0L)
            }
            AudioDownloadStatus.QUEUED,
            AudioDownloadStatus.DOWNLOADING -> activeCount++
            AudioDownloadStatus.FAILED -> failedCount++
          }
        }

        AudioDownloadsSummary(
          completedCount = completedCount,
          activeCount = activeCount,
          failedCount = failedCount,
          totalBytes = totalBytes,
        )
      }
      .distinctUntilChanged()
  }

  fun observeActiveAndFailedItems(): Flow<List<ActiveAudioDownloadItem>> {
    return audioDownloadQueries
      .activeAndFailedDownloadPosts(mapper = ::mapToActiveAudioDownloadItem)
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
  }

  fun observeAllLocalFileNames(): Flow<Set<String>> {
    return audioDownloadQueries
      .allLocalFileNames()
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
      .map { it.toSet() }
      .distinctUntilChanged()
  }

  fun downloadedPosts(): PagingSource<Int, ResolvedPost> {
    return ReadOnlyQueryPagingSource(
      countQuery = audioDownloadQueries.countDownloadedPosts(),
      context = dispatchersProvider.databaseRead,
      queryProvider = { limit, offset ->
        audioDownloadQueries.downloadedPosts(
          limit = limit,
          offset = offset,
          mapper = ::mapToResolvedPost,
        )
      },
    )
  }

  fun downloadedPostsForReader(sessionPostIds: List<String>): PagingSource<Int, ResolvedPost> {
    return ReadOnlyQueryPagingSource(
      countQuery = audioDownloadQueries.countDownloadedPostsForReader(sessionPostIds),
      context = dispatchersProvider.databaseRead,
      queryProvider = { limit, offset ->
        audioDownloadQueries.downloadedPostsForReader(
          sessionPostIds = sessionPostIds,
          limit = limit,
          offset = offset,
          mapper = ::mapToResolvedPost,
        )
      },
    )
  }

  suspend fun getByPostId(postId: String): AudioDownload? {
    return withContext(dispatchersProvider.databaseRead) {
      audioDownloadQueries
        .getByPostId(postId = postId, mapper = ::mapToAudioDownload)
        .executeAsOneOrNull()
    }
  }

  suspend fun getAllDownloads(): List<AudioDownload> {
    return withContext(dispatchersProvider.databaseRead) {
      audioDownloadQueries.allDownloads(mapper = ::mapToAudioDownload).executeAsList()
    }
  }

  suspend fun allLocalFileNames(): Set<String> {
    return withContext(dispatchersProvider.databaseRead) {
      audioDownloadQueries.allLocalFileNames().executeAsList().toSet()
    }
  }

  suspend fun completedLocalFilePath(postId: String?, audioUrl: String): String? {
    val match =
      withContext(dispatchersProvider.databaseRead) {
        val byPost =
          postId
            ?.takeIf { it.isNotBlank() }
            ?.let { id ->
              audioDownloadQueries
                .getByPostId(postId = id, mapper = ::mapToAudioDownload)
                .executeAsOneOrNull()
                ?.takeIf {
                  it.status == AudioDownloadStatus.COMPLETED && !it.localFileName.isNullOrBlank()
                }
            }
        byPost
          ?: audioDownloadQueries
            .getCompletedByAudioUrl(audioUrl = audioUrl, mapper = ::mapToAudioDownload)
            .executeAsOneOrNull()
      } ?: return null

    val fileName = match.localFileName ?: return null
    if (!audioDownloadStorage.exists(fileName)) {
      deleteByPostId(match.postId)
      return null
    }
    return audioDownloadStorage.resolveAbsolutePath(fileName)
  }

  suspend fun upsert(
    postId: String,
    audioUrl: String,
    status: AudioDownloadStatus,
    localFileName: String? = null,
    totalBytes: Long = 0L,
    downloadedBytes: Long = 0L,
    createdAt: Instant,
    downloadedAt: Instant? = null,
  ) {
    withContext(dispatchersProvider.databaseWrite) {
      audioDownloadQueries.upsert(
        postId = postId,
        audioUrl = audioUrl,
        status = status.name,
        localFileName = localFileName,
        totalBytes = totalBytes,
        downloadedBytes = downloadedBytes,
        createdAt = createdAt.toEpochMilliseconds(),
        downloadedAt = downloadedAt?.toEpochMilliseconds(),
      )
    }
  }

  suspend fun updateProgress(
    postId: String,
    downloadedBytes: Long,
    totalBytes: Long,
    status: AudioDownloadStatus = AudioDownloadStatus.DOWNLOADING,
  ) {
    withContext(dispatchersProvider.databaseWrite) {
      audioDownloadQueries.updateProgress(
        postId = postId,
        downloadedBytes = downloadedBytes,
        totalBytes = totalBytes,
        status = status.name,
      )
    }
  }

  suspend fun markCompleted(
    postId: String,
    localFileName: String,
    totalBytes: Long,
    downloadedAt: Instant,
  ) {
    withContext(dispatchersProvider.databaseWrite) {
      audioDownloadQueries.markCompleted(
        postId = postId,
        localFileName = localFileName,
        totalBytes = totalBytes,
        downloadedAt = downloadedAt.toEpochMilliseconds(),
      )
    }
  }

  suspend fun markFailed(postId: String) {
    withContext(dispatchersProvider.databaseWrite) { audioDownloadQueries.markFailed(postId) }
  }

  suspend fun resetIncompleteDownloads() {
    withContext(dispatchersProvider.databaseWrite) {
      audioDownloadQueries.resetIncompleteToFailed()
    }
  }

  suspend fun deleteByPostId(postId: String) {
    withContext(dispatchersProvider.databaseWrite) { audioDownloadQueries.deleteByPostId(postId) }
  }

  suspend fun deleteAll() {
    withContext(dispatchersProvider.databaseWrite) { audioDownloadQueries.deleteAll() }
  }

  private fun mapToAudioDownload(
    postId: String,
    audioUrl: String,
    status: String,
    localFileName: String?,
    totalBytes: Long,
    downloadedBytes: Long,
    createdAt: Long,
    downloadedAt: Long?,
  ): AudioDownload {
    return AudioDownload(
      postId = postId,
      audioUrl = audioUrl,
      status = AudioDownloadStatus.fromRaw(status),
      localFileName = localFileName,
      totalBytes = totalBytes,
      downloadedBytes = downloadedBytes,
      createdAt = Instant.fromEpochMilliseconds(createdAt),
      downloadedAt = downloadedAt?.let(Instant::fromEpochMilliseconds),
    )
  }

  private fun mapToResolvedPost(
    id: String,
    sourceId: String,
    title: String,
    description: String,
    imageUrl: String?,
    audioUrl: String?,
    date: Instant,
    createdAt: Instant,
    link: String,
    commentsLink: String?,
    flags: Set<PostFlag>,
    feedName: String,
    feedIcon: String,
    feedHomepageLink: String,
    alwaysFetchSourceArticle: Boolean,
    showFeedFavIcon: Boolean,
    feedContentReadingTime: Long?,
    articleContentReadingTime: Long?,
    seedColor: Long?,
    remoteId: String?,
    audioProgress: Long,
    audioDuration: Long,
    feedCoverArtUrl: String?,
    feedLink: String,
  ): ResolvedPost {
    return ResolvedPost(
      id = id,
      sourceId = sourceId,
      title = title,
      description = description,
      imageUrl = imageUrl,
      audioUrl = audioUrl,
      date = date,
      createdAt = createdAt,
      link = link,
      commentsLink = commentsLink,
      flags = flags,
      feedName = feedName,
      feedIcon = feedIcon,
      feedHomepageLink = feedHomepageLink,
      alwaysFetchFullArticle = alwaysFetchSourceArticle,
      showFeedFavIcon = showFeedFavIcon,
      feedContentReadingTime = feedContentReadingTime?.toInt(),
      articleContentReadingTime = articleContentReadingTime?.toInt(),
      seedColor = seedColor?.toInt(),
      remoteId = remoteId,
      audioProgress = audioProgress,
      audioDuration = audioDuration,
      feedCoverArtUrl = feedCoverArtUrl,
      feedLink = feedLink,
    )
  }

  private fun mapToActiveAudioDownloadItem(
    adPostId: String,
    adAudioUrl: String,
    adStatus: String,
    adLocalFileName: String?,
    adTotalBytes: Long,
    adDownloadedBytes: Long,
    adCreatedAt: Long,
    adDownloadedAt: Long?,
    id: String,
    sourceId: String,
    title: String,
    description: String,
    imageUrl: String?,
    audioUrl: String?,
    date: Instant,
    createdAt: Instant,
    link: String,
    commentsLink: String?,
    flags: Set<PostFlag>,
    feedName: String,
    feedIcon: String,
    feedHomepageLink: String,
    alwaysFetchSourceArticle: Boolean,
    showFeedFavIcon: Boolean,
    feedContentReadingTime: Long?,
    articleContentReadingTime: Long?,
    seedColor: Long?,
    remoteId: String?,
    audioProgress: Long,
    audioDuration: Long,
    feedCoverArtUrl: String?,
    feedLink: String,
  ): ActiveAudioDownloadItem {
    return ActiveAudioDownloadItem(
      download =
        mapToAudioDownload(
          postId = adPostId,
          audioUrl = adAudioUrl,
          status = adStatus,
          localFileName = adLocalFileName,
          totalBytes = adTotalBytes,
          downloadedBytes = adDownloadedBytes,
          createdAt = adCreatedAt,
          downloadedAt = adDownloadedAt,
        ),
      post =
        mapToResolvedPost(
          id = id,
          sourceId = sourceId,
          title = title,
          description = description,
          imageUrl = imageUrl,
          audioUrl = audioUrl,
          date = date,
          createdAt = createdAt,
          link = link,
          commentsLink = commentsLink,
          flags = flags,
          feedName = feedName,
          feedIcon = feedIcon,
          feedHomepageLink = feedHomepageLink,
          alwaysFetchSourceArticle = alwaysFetchSourceArticle,
          showFeedFavIcon = showFeedFavIcon,
          feedContentReadingTime = feedContentReadingTime,
          articleContentReadingTime = articleContentReadingTime,
          seedColor = seedColor,
          remoteId = remoteId,
          audioProgress = audioProgress,
          audioDuration = audioDuration,
          feedCoverArtUrl = feedCoverArtUrl,
          feedLink = feedLink,
        ),
    )
  }
}
