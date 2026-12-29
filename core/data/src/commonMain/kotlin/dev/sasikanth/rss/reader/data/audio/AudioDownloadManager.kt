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

package dev.sasikanth.rss.reader.data.audio

import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.model.local.AudioDownload
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadStatus
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.network.AudioDownloadHttpClient
import dev.sasikanth.rss.reader.data.repository.AudioDownloadRepository
import dev.sasikanth.rss.reader.data.sync.PodcastChaptersCoordinator
import dev.sasikanth.rss.reader.data.sync.PodcastCoverArtCoordinator
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.contentLength
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@AppScope
class AudioDownloadManager
internal constructor(
  private val audioDownloadHttpClient: AudioDownloadHttpClient,
  private val audioDownloadRepository: AudioDownloadRepository,
  private val audioDownloadStorage: AudioDownloadStorage,
  private val dispatchersProvider: DispatchersProvider,
  private val prefetchChapters:
    suspend (postId: String, createdAt: Instant, audioUrl: String) -> Unit =
    { _, _, _ ->
    },
  private val resolveAndPrefetchArtwork:
    suspend (
      sourceId: String, feedLink: String, feedCoverArtUrl: String?, imageUrl: String?,
    ) -> Unit =
    { _, _, _, _ ->
    },
  private val clock: Clock = Clock.System,
  private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + dispatchersProvider.io),
) {

  @Inject
  constructor(
    audioDownloadHttpClient: AudioDownloadHttpClient,
    audioDownloadRepository: AudioDownloadRepository,
    audioDownloadStorage: AudioDownloadStorage,
    podcastChaptersCoordinator: PodcastChaptersCoordinator,
    podcastCoverArtCoordinator: PodcastCoverArtCoordinator,
    artworkPrefetcher: AudioDownloadArtworkPrefetcher,
    dispatchersProvider: DispatchersProvider,
  ) : this(
    audioDownloadHttpClient = audioDownloadHttpClient,
    audioDownloadRepository = audioDownloadRepository,
    audioDownloadStorage = audioDownloadStorage,
    dispatchersProvider = dispatchersProvider,
    prefetchChapters = { postId, createdAt, audioUrl ->
      podcastChaptersCoordinator.loadChaptersIfNeeded(
        postId = postId,
        createdAt = createdAt,
        chaptersUrl = null,
        audioUrl = audioUrl,
      )
    },
    resolveAndPrefetchArtwork = { sourceId, feedLink, feedCoverArtUrl, imageUrl ->
      val resolvedCoverUrl =
        when {
          !imageUrl.isNullOrBlank() -> imageUrl
          !feedCoverArtUrl.isNullOrBlank() -> feedCoverArtUrl
          feedLink.isNotBlank() ->
            podcastCoverArtCoordinator.enrichFeedIfNeeded(feedId = sourceId, feedLink = feedLink)
          else -> null
        }
      if (!resolvedCoverUrl.isNullOrBlank()) {
        artworkPrefetcher.prefetch(resolvedCoverUrl)
      }
    },
  )

  private val jobsMutex = Mutex()
  private val activeJobs = mutableMapOf<String, Job>()
  private val downloadSemaphore = Semaphore(MAX_CONCURRENT_DOWNLOADS)
  private val inMemoryProgress = MutableStateFlow<Map<String, Pair<Long, Long>>>(emptyMap())
  private var beforeDeleteHook: suspend (Set<String>) -> Unit = {}

  val downloadsByPostId: StateFlow<Map<String, AudioDownload>> =
    combine(audioDownloadRepository.observeAllDownloads(), inMemoryProgress) {
        downloads,
        progressMap ->
        downloads.associate { download ->
          val liveProgress = progressMap[download.postId]
          val merged =
            if (
              liveProgress != null &&
                (download.status == AudioDownloadStatus.DOWNLOADING ||
                  download.status == AudioDownloadStatus.QUEUED)
            ) {
              download.copy(
                downloadedBytes = liveProgress.first,
                totalBytes =
                  if (liveProgress.second > 0L) liveProgress.second else download.totalBytes,
              )
            } else {
              download
            }
          download.postId to merged
        }
      }
      .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = emptyMap())

  fun setBeforeDeleteHook(hook: suspend (Set<String>) -> Unit) {
    beforeDeleteHook = hook
  }

  fun observeDownload(postId: String): Flow<AudioDownload?> {
    return downloadsByPostId.map { it[postId] }.distinctUntilChanged()
  }

  fun observeDownloadStatus(postId: String): Flow<AudioDownloadStatus?> {
    return downloadsByPostId.map { it[postId]?.status }.distinctUntilChanged()
  }

  fun currentDownloadStatus(postId: String): AudioDownloadStatus? {
    return downloadsByPostId.value[postId]?.status
  }

  fun download(post: ResolvedPost) {
    val audioUrl = post.audioUrl?.takeIf { it.isNotBlank() } ?: return
    download(
      postId = post.id,
      audioUrl = audioUrl,
      createdAt = post.createdAt,
      sourceId = post.sourceId,
      feedLink = post.feedLink,
      feedCoverArtUrl = post.feedCoverArtUrl,
      imageUrl = post.imageUrl,
    )
  }

  fun download(
    postId: String,
    audioUrl: String,
    createdAt: Instant,
    sourceId: String = "",
    feedLink: String = "",
    feedCoverArtUrl: String? = null,
    imageUrl: String? = null,
  ) {
    if (postId.isBlank() || audioUrl.isBlank()) return

    scope.launch {
      jobsMutex.withLock {
        if (activeJobs[postId]?.isActive == true) return@launch

        val existing = audioDownloadRepository.getByPostId(postId)
        val existingFileName = existing?.localFileName
        if (
          existing != null &&
            existing.status == AudioDownloadStatus.COMPLETED &&
            !existingFileName.isNullOrBlank() &&
            audioDownloadStorage.exists(existingFileName)
        ) {
          return@launch
        }

        val tempFileName = tempFileNameFor(postId)
        val now = clock.now()
        audioDownloadRepository.upsert(
          postId = postId,
          audioUrl = audioUrl,
          status = AudioDownloadStatus.QUEUED,
          localFileName = null,
          totalBytes = 0L,
          downloadedBytes = 0L,
          createdAt = now,
          downloadedAt = null,
        )

        val job =
          scope.launch {
            val currentJob = coroutineContext[Job]
            try {
              downloadSemaphore.withPermit {
                executeDownload(
                  postId = postId,
                  audioUrl = audioUrl,
                  tempFileName = tempFileName,
                  createdAt = createdAt,
                  sourceId = sourceId,
                  feedLink = feedLink,
                  feedCoverArtUrl = feedCoverArtUrl,
                  imageUrl = imageUrl,
                )
              }
            } finally {
              withContext(NonCancellable) {
                jobsMutex.withLock {
                  if (activeJobs[postId] === currentJob) {
                    activeJobs.remove(postId)
                  }
                }
                inMemoryProgress.update { it - postId }
              }
            }
          }
        activeJobs[postId] = job
      }
    }
  }

  private suspend fun executeDownload(
    postId: String,
    audioUrl: String,
    tempFileName: String,
    createdAt: Instant,
    sourceId: String,
    feedLink: String,
    feedCoverArtUrl: String?,
    imageUrl: String?,
  ) {
    audioDownloadRepository.updateProgress(
      postId = postId,
      downloadedBytes = 0L,
      totalBytes = 0L,
      status = AudioDownloadStatus.DOWNLOADING,
    )

    val metadataJob =
      scope.launch {
        runCatching { prefetchChapters(postId, createdAt, audioUrl) }
          .onFailure { if (it is CancellationException) throw it }
        runCatching { resolveAndPrefetchArtwork(sourceId, feedLink, feedCoverArtUrl, imageUrl) }
          .onFailure { if (it is CancellationException) throw it }
      }

    try {
      audioDownloadHttpClient.httpClient.prepareGet(audioUrl).execute { response ->
        if (!response.status.isSuccess()) {
          throw IllegalStateException("Audio download failed with status ${response.status.value}")
        }

        val responseContentType = response.contentType()?.withoutParameters()
        if (responseContentType == ContentType.Text.Html) {
          throw IllegalStateException("Unexpected HTML response while downloading audio")
        }

        val expectedLength = response.contentLength() ?: -1L
        val finalUrl = response.call.request.url.toString()
        val extension = resolveAudioFileExtension(finalUrl, responseContentType)
        val finalFileName = finalFileNameFor(postId, extension)

        val channel = response.bodyAsChannel()
        val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
        var writtenBytes = 0L
        var lastMemoryEmitMs = 0L
        var lastDbEmitMs = 0L
        var lastDbPercent = -1

        inMemoryProgress.update { it + (postId to (0L to expectedLength.coerceAtLeast(0L))) }

        try {
          audioDownloadStorage.openTempWriter(tempFileName).use { writer ->
            while (!channel.isClosedForRead) {
              coroutineContext.ensureActive()
              val read = channel.readAvailable(buffer, 0, buffer.size)
              if (read < 0) break
              if (read == 0) continue

              writer.write(buffer, read)
              writtenBytes += read

              val nowMs = clock.now().toEpochMilliseconds()
              if (nowMs - lastMemoryEmitMs >= MEMORY_PROGRESS_INTERVAL_MS) {
                lastMemoryEmitMs = nowMs
                val total = expectedLength.coerceAtLeast(0L)
                inMemoryProgress.update { it + (postId to (writtenBytes to total)) }
              }
              val currentPercent =
                if (expectedLength > 0L) ((writtenBytes * 100L) / expectedLength).toInt() else -1
              val crossedPercentThreshold =
                expectedLength <= 0L ||
                  lastDbPercent < 0 ||
                  (currentPercent - lastDbPercent) >= DB_PROGRESS_PERCENT_STEP
              if (nowMs - lastDbEmitMs >= DB_PROGRESS_INTERVAL_MS && crossedPercentThreshold) {
                lastDbEmitMs = nowMs
                lastDbPercent = currentPercent
                audioDownloadRepository.updateProgress(
                  postId = postId,
                  downloadedBytes = writtenBytes,
                  totalBytes = expectedLength.coerceAtLeast(0L),
                  status = AudioDownloadStatus.DOWNLOADING,
                )
              }
            }
            writer.flush()
          }
        } catch (e: CancellationException) {
          channel.cancel()
          throw e
        }

        coroutineContext.ensureActive()
        if (writtenBytes <= 0L) {
          throw IllegalStateException("Downloaded audio file is empty")
        }
        if (expectedLength > 0L && writtenBytes < expectedLength) {
          throw IllegalStateException(
            "Audio download truncated: received $writtenBytes of $expectedLength bytes"
          )
        }

        val moved = audioDownloadStorage.moveTempToFinal(tempFileName, finalFileName)
        if (!moved) {
          throw IllegalStateException("Failed to finalize downloaded audio file: $finalFileName")
        }

        audioDownloadRepository.markCompleted(
          postId = postId,
          localFileName = finalFileName,
          totalBytes = writtenBytes,
          downloadedAt = clock.now(),
        )
      }
    } catch (e: CancellationException) {
      metadataJob.cancel()
      withContext(NonCancellable) {
        inMemoryProgress.update { it - postId }
        audioDownloadStorage.delete(tempFileName)
        audioDownloadRepository.deleteByPostId(postId)
      }
      throw e
    } catch (e: Exception) {
      metadataJob.cancel()
      Logger.e(e) { "Failed to download audio for post=$postId" }
      withContext(NonCancellable) {
        inMemoryProgress.update { it - postId }
        audioDownloadStorage.delete(tempFileName)
        audioDownloadRepository.markFailed(postId)
      }
    }
  }

  fun cancelDownload(postId: String) {
    scope.launch {
      val job = jobsMutex.withLock { activeJobs.remove(postId) }
      job?.cancel()
      job?.join()
      inMemoryProgress.update { it - postId }
      withContext(dispatchersProvider.io) { audioDownloadStorage.delete(tempFileNameFor(postId)) }
      audioDownloadRepository.deleteByPostId(postId)
    }
  }

  suspend fun removeDownload(postId: String) {
    beforeDeleteHook(setOf(postId))
    val job = jobsMutex.withLock { activeJobs.remove(postId) }
    job?.cancel()
    job?.join()
    inMemoryProgress.update { it - postId }

    val existing = audioDownloadRepository.getByPostId(postId)
    audioDownloadRepository.deleteByPostId(postId)
    withContext(dispatchersProvider.io) {
      existing?.localFileName?.let { audioDownloadStorage.delete(it) }
      audioDownloadStorage.delete(tempFileNameFor(postId))
    }
  }

  suspend fun clearAllDownloads() {
    val activePostIds =
      jobsMutex.withLock {
        val ids = activeJobs.keys.toSet()
        activeJobs.values.toList().also { activeJobs.clear() } to ids
      }
    val trackedPostIds =
      audioDownloadRepository.getAllDownloads().mapTo(mutableSetOf()) { it.postId } +
        activePostIds.second
    if (trackedPostIds.isNotEmpty()) {
      beforeDeleteHook(trackedPostIds)
    }
    activePostIds.first.forEach { it.cancel() }
    activePostIds.first.forEach { it.join() }
    inMemoryProgress.value = emptyMap()
    audioDownloadRepository.deleteAll()
    withContext(dispatchersProvider.io) { audioDownloadStorage.clearAll() }
  }

  suspend fun reconcileOnStartup() {
    audioDownloadRepository.resetIncompleteDownloads()
    pruneOrphanFiles()
  }

  suspend fun pruneOrphanFiles() {
    val downloads = audioDownloadRepository.getAllDownloads()
    withContext(dispatchersProvider.io) {
      downloads.forEach { download ->
        if (download.status == AudioDownloadStatus.COMPLETED) {
          val fileName = download.localFileName
          if (fileName.isNullOrBlank() || !audioDownloadStorage.exists(fileName)) {
            audioDownloadRepository.deleteByPostId(download.postId)
          }
        }
      }
    }

    val diskFiles = withContext(dispatchersProvider.io) { audioDownloadStorage.listFileNames() }
    val activeUuids =
      jobsMutex.withLock {
        activeJobs.keys.mapTo(mutableSetOf()) { nameBasedUuidOf(it).toString() }
      }
    val validFileNames = audioDownloadRepository.allLocalFileNames()

    withContext(dispatchersProvider.io) {
      diskFiles.forEach { fileName ->
        if (fileName !in validFileNames && fileName.substringBefore('.') !in activeUuids) {
          audioDownloadStorage.delete(fileName)
        }
      }
    }
  }

  internal suspend fun awaitActiveDownload(postId: String) {
    val job = jobsMutex.withLock { activeJobs[postId] }
    job?.join()
  }

  internal fun tempFileNameFor(postId: String): String = "${nameBasedUuidOf(postId)}.part"

  internal fun finalFileNameFor(postId: String, extension: String): String =
    "${nameBasedUuidOf(postId)}.$extension"

  companion object {
    private const val MAX_CONCURRENT_DOWNLOADS = 2
    private const val DOWNLOAD_BUFFER_BYTES = 32 * 1024
    private const val MEMORY_PROGRESS_INTERVAL_MS = 250L
    private const val DB_PROGRESS_INTERVAL_MS = 5_000L
    private const val DB_PROGRESS_PERCENT_STEP = 10

    private val SUPPORTED_EXTENSIONS =
      setOf("mp3", "m4a", "aac", "ogg", "opus", "wav", "flac", "mp4", "webm")

    internal fun resolveAudioFileExtension(url: String, contentType: ContentType?): String {
      val urlExtension =
        url
          .substringBefore('?')
          .substringBefore('#')
          .substringAfterLast('/', "")
          .substringAfterLast('.', "")
          .lowercase()
      if (urlExtension in SUPPORTED_EXTENSIONS) {
        return urlExtension
      }

      val subtype = contentType?.contentSubtype?.lowercase()
      return when (subtype) {
        "mpeg",
        "mp3" -> "mp3"
        "mp4",
        "x-m4a",
        "m4a" -> "m4a"
        "aac" -> "aac"
        "ogg",
        "vorbis" -> "ogg"
        "opus" -> "opus"
        "wav",
        "x-wav",
        "wave" -> "wav"
        "flac",
        "x-flac" -> "flac"
        "webm" -> "webm"
        else -> "mp3"
      }
    }
  }
}
