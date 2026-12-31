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

package dev.sasikanth.rss.reader.reader.page

import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.mikepenz.markdown.model.State
import com.mikepenz.markdown.model.parseMarkdown
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.HighlightContentSource
import dev.sasikanth.rss.reader.core.model.local.MediaChapter
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.PostNote
import dev.sasikanth.rss.reader.core.model.local.ReadabilityResult
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.decodePostAuthors
import dev.sasikanth.rss.reader.core.model.local.filterDisplayAuthors
import dev.sasikanth.rss.reader.core.model.local.sanitizeReadabilityByline
import dev.sasikanth.rss.reader.core.network.FullArticleFetcher
import dev.sasikanth.rss.reader.core.network.FullArticleUnavailableException
import dev.sasikanth.rss.reader.data.repository.AnnotationsRepository
import dev.sasikanth.rss.reader.data.repository.PostContentRepository
import dev.sasikanth.rss.reader.data.sync.PodcastChaptersCoordinator
import dev.sasikanth.rss.reader.data.sync.PodcastCoverArtCoordinator
import dev.sasikanth.rss.reader.media.AudioPlayer
import dev.sasikanth.rss.reader.media.tts.ArticleSpeechSegment
import dev.sasikanth.rss.reader.media.tts.ArticleSpeechTextExtractor
import dev.sasikanth.rss.reader.reader.ReaderContentType
import dev.sasikanth.rss.reader.reader.canLoadFullArticle
import dev.sasikanth.rss.reader.reader.classifyReaderContent
import dev.sasikanth.rss.reader.reader.extractTimestampChapters
import dev.sasikanth.rss.reader.reader.redability.ReadabilityRunner
import dev.sasikanth.rss.reader.reader.redability.fallbackReadabilityResult
import dev.sasikanth.rss.reader.reader.resolvePodcastHeroArtworkUrl
import dev.sasikanth.rss.reader.reader.resolvePostListImageUrl
import dev.sasikanth.rss.reader.reader.shouldAutoFetchFullArticle
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Assisted
import me.tatarka.inject.annotations.Inject
import org.intellij.markdown.flavours.gfm.GFMFlavourDescriptor
import org.intellij.markdown.parser.CancellationToken
import org.intellij.markdown.parser.MarkdownParser

private val SharedGfmFlavour = GFMFlavourDescriptor()
private val SharedMarkdownParser =
  MarkdownParser(flavour = SharedGfmFlavour, cancellationToken = CancellationToken.NonCancellable)

@Stable
@Inject
class ReaderPageViewModel(
  private val dispatchersProvider: DispatchersProvider,
  private val postContentRepository: PostContentRepository,
  private val fullArticleFetcher: FullArticleFetcher,
  private val readabilityRunner: ReadabilityRunner,
  private val podcastCoverArtCoordinator: PodcastCoverArtCoordinator,
  private val podcastChaptersCoordinator: PodcastChaptersCoordinator,
  private val annotationsRepository: AnnotationsRepository,
  val audioPlayer: AudioPlayer,
  @Assisted private val readerPost: ResolvedPost,
) : ViewModel() {

  val contentType: ReaderContentType = readerPost.classifyReaderContent(audioPlayer.isAvailable)

  private val _resolvedCoverArtUrl = MutableStateFlow(readerPost.resolvePodcastHeroArtworkUrl())
  val resolvedCoverArtUrl: StateFlow<String?> = _resolvedCoverArtUrl

  private val _contentState = MutableStateFlow("")
  val contentState =
    _contentState
      .filter { it.isNotBlank() }
      .distinctUntilChanged()
      .mapLatest { content ->
        parseMarkdown(content = content, flavour = SharedGfmFlavour, parser = SharedMarkdownParser)
          .also { state ->
            if (state !is State.Loading) {
              isParsingContent.value = false
            }
          }
      }
      .flowOn(dispatchersProvider.default)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), State.Loading())

  val speechSegments: StateFlow<List<ArticleSpeechSegment>> =
    contentState
      .map { state ->
        val success = state as? State.Success
        ArticleSpeechTextExtractor.extractSpeechSegments(
          title = readerPost.title,
          markdownNode = success?.node,
          markdownContent = success?.content ?: "",
          fallbackDescription = readerPost.description,
        )
      }
      .flowOn(dispatchersProvider.default)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val _speechSourceContent = MutableStateFlow<String?>(null)
  val speechSourceContent: StateFlow<String?> = _speechSourceContent

  val chapters: StateFlow<List<MediaChapter>> =
    combine(_contentState, postContentRepository.postContent(readerPost.id)) { markdown, postContent
        ->
        if (contentType !is ReaderContentType.Podcast) {
          emptyList()
        } else {
          val structuredChapters =
            PodcastChaptersCoordinator.decodeChaptersJson(postContent?.chaptersJson)
          if (structuredChapters.isNotEmpty()) {
            structuredChapters
          } else {
            val descriptionChapters = extractTimestampChapters(readerPost.description)
            val markdownChapters =
              if (markdown.isNotBlank()) extractTimestampChapters(markdown) else emptyList()
            (markdownChapters + descriptionChapters)
              .distinctBy { it.timestampMs }
              .sortedBy { it.timestampMs }
          }
        }
      }
      .distinctUntilChanged()
      .flowOn(dispatchersProvider.default)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  private val isParsingContent = MutableStateFlow(true)
  private val isFetchingFullArticle = MutableStateFlow(false)
  private val readabilityByline = MutableStateFlow<List<String>>(emptyList())
  val authors: StateFlow<List<String>> =
    combine(
        postContentRepository
          .postContent(readerPost.id)
          .map { decodePostAuthors(it?.authors) }
          .distinctUntilChanged(),
        readabilityByline,
      ) { feedAuthors, fallbackByline ->
        val resolvedAuthors = feedAuthors.ifEmpty { fallbackByline }
        filterDisplayAuthors(resolvedAuthors, readerPost.feedName)
      }
      .distinctUntilChanged()
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
  val parsingProgress: StateFlow<ReaderProcessingProgress> =
    combine(isParsingContent, isFetchingFullArticle) { isParsing, isFetching ->
        if (isParsing || isFetching) {
          ReaderProcessingProgress.Loading
        } else {
          ReaderProcessingProgress.Idle
        }
      }
      .stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        ReaderProcessingProgress.Loading,
      )

  val canLoadFullArticle: Boolean = readerPost.canLoadFullArticle(contentType)

  private val shouldAutoFetchFullArticle: Boolean =
    readerPost.shouldAutoFetchFullArticle(contentType)

  private val _showFullArticle = MutableStateFlow(shouldAutoFetchFullArticle)
  val showFullArticle: StateFlow<Boolean> = _showFullArticle

  val highlights: StateFlow<List<PostHighlight>> =
    annotationsRepository
      .highlightsForPost(readerPost.id)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

  val postNote: StateFlow<PostNote?> =
    annotationsRepository
      .noteForPost(readerPost.id)
      .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

  private var loadFullArticleJob: Job? = null
  private var loadFullArticleToken = 0L

  init {
    loadPostContent()
    // Only prefetch the full article when it will actually be shown; fetching it
    // eagerly here costs a network request + DB write for every page the pager
    // preloads. toggleFullArticle() fetches it on demand otherwise.
    if (shouldAutoFetchFullArticle) {
      loadFullArticle(forceRetry = false)
    } else if (canLoadFullArticle) {
      viewModelScope.launch {
        if (
          annotationsRepository.hasFullArticleHighlights(readerPost.id) && !_showFullArticle.value
        ) {
          _showFullArticle.value = true
          loadFullArticle(forceRetry = false)
        }
      }
    }
    if (
      contentType is ReaderContentType.Podcast &&
        readerPost.feedCoverArtUrl.isNullOrBlank() &&
        readerPost.feedLink.isNotBlank()
    ) {
      viewModelScope.launch {
        val enriched =
          podcastCoverArtCoordinator.enrichFeedIfNeeded(
            feedId = readerPost.sourceId,
            feedLink = readerPost.feedLink,
          )
        if (!enriched.isNullOrBlank()) {
          _resolvedCoverArtUrl.value = readerPost.resolvePodcastHeroArtworkUrl(enriched)
        }
      }
    }
    if (contentType is ReaderContentType.Podcast) {
      viewModelScope.launch {
        podcastChaptersCoordinator.loadChaptersIfNeeded(
          postId = readerPost.id,
          createdAt = readerPost.createdAt,
          chaptersUrl = null,
          audioUrl = contentType.audioUrl,
        )
      }
    }
    audioPlayer.playbackState
      .map { it.playingPostId == readerPost.id && it.isSpeech }
      .distinctUntilChanged()
      .onEach { isSpeechForPost ->
        if (!isSpeechForPost) {
          _speechSourceContent.value = null
        }
      }
      .launchIn(viewModelScope)
  }

  fun playChapter(chapter: MediaChapter) {
    playAudioAt(chapter.timestampMs)
  }

  fun toggleFullArticle() {
    if (!canLoadFullArticle) return

    val nextShowFullArticle = !_showFullArticle.value
    _showFullArticle.value = nextShowFullArticle
    if (nextShowFullArticle) {
      loadFullArticle(forceRetry = true)
    } else {
      ++loadFullArticleToken
      loadFullArticleJob?.cancel()
      loadFullArticleJob = null
      isFetchingFullArticle.value = false
    }
  }

  fun showFullArticleIfNeeded() {
    if (!canLoadFullArticle || _showFullArticle.value) return
    _showFullArticle.value = true
    loadFullArticle(forceRetry = true)
  }

  suspend fun saveHighlight(
    exactText: String,
    markdownQuote: String,
    prefix: String,
    suffix: String,
    positionRatio: Float,
    color: HighlightColor,
    note: String? = null,
    overlappingIdsToMerge: List<String> = emptyList(),
  ): PostHighlight {
    val contentSource =
      if (_showFullArticle.value) HighlightContentSource.FullArticle
      else HighlightContentSource.FeedContent
    return annotationsRepository.saveHighlight(
      postId = readerPost.id,
      exactText = exactText,
      markdownQuote = markdownQuote,
      prefix = prefix,
      suffix = suffix,
      positionRatio = positionRatio,
      color = color,
      note = note,
      contentSource = contentSource,
      overlappingIdsToMerge = overlappingIdsToMerge,
    )
  }

  fun updateHighlightColor(id: String, color: HighlightColor) {
    viewModelScope.launch { annotationsRepository.updateHighlightColor(id = id, color = color) }
  }

  fun updateHighlightNote(id: String, note: String?) {
    viewModelScope.launch {
      annotationsRepository.updateHighlightNote(id = id, postId = readerPost.id, note = note)
    }
  }

  fun deleteHighlight(id: String) {
    viewModelScope.launch { annotationsRepository.deleteHighlight(id = id, postId = readerPost.id) }
  }

  fun savePostNote(note: String) {
    viewModelScope.launch {
      annotationsRepository.savePostNote(postId = readerPost.id, note = note)
    }
  }

  fun playAudio() {
    val podcast = contentType as? ReaderContentType.Podcast ?: return
    val currentState = audioPlayer.playbackState.value
    if (
      currentState.playingPostId == readerPost.id || currentState.playingUrl == podcast.audioUrl
    ) {
      audioPlayer.resume()
      return
    }

    audioPlayer.play(
      url = podcast.audioUrl,
      title = readerPost.title,
      artist = readerPost.feedName,
      coverUrl = resolvedCoverArtUrl.value,
      postId = readerPost.id,
      initialPosition = resumePosition(),
    )
  }

  fun playAudioAt(positionMs: Long) {
    val podcast = contentType as? ReaderContentType.Podcast ?: return
    val clampedPosition = positionMs.coerceAtLeast(0L)
    val currentState = audioPlayer.playbackState.value
    if (
      currentState.playingPostId == readerPost.id || currentState.playingUrl == podcast.audioUrl
    ) {
      audioPlayer.seekTo(clampedPosition)
      if (!currentState.isPlaying) {
        audioPlayer.resume()
      }
      return
    }

    audioPlayer.play(
      url = podcast.audioUrl,
      title = readerPost.title,
      artist = readerPost.feedName,
      coverUrl = resolvedCoverArtUrl.value,
      postId = readerPost.id,
      initialPosition = clampedPosition,
    )
  }

  fun playArticleSpeech(voiceId: Int): Boolean {
    val successState = contentState.value as? State.Success
    val segments =
      ArticleSpeechTextExtractor.extractSpeechSegments(
        title = readerPost.title,
        markdownNode = successState?.node,
        markdownContent = successState?.content ?: _contentState.value,
        fallbackDescription = readerPost.description,
      )
    if (segments.isEmpty()) return false

    _speechSourceContent.value = successState?.content
    audioPlayer.playSpeech(
      postId = readerPost.id,
      title = readerPost.title,
      artist = readerPost.feedName,
      coverUrl = readerPost.resolvePostListImageUrl(),
      segments = segments.map { it.text },
      voiceId = voiceId,
    )
    return true
  }

  private fun resumePosition(): Long {
    val progress = readerPost.audioProgress
    val duration = readerPost.audioDuration
    val isFinished = duration > 0 && progress >= duration - COMPLETION_TOLERANCE
    return if (isFinished) 0L else progress
  }

  private fun loadFullArticle(forceRetry: Boolean = false) {
    loadFullArticleJob?.cancel()
    val token = ++loadFullArticleToken
    loadFullArticleJob =
      viewModelScope.launch {
        val postContent = postContentRepository.postContent(readerPost.id).firstOrNull()
        if (postContent != null && !(postContent.articleContent.isNullOrBlank())) {
          return@launch
        }
        if (!forceRetry && postContent?.articleContentUnavailable == true) {
          _showFullArticle.value = false
          return@launch
        }

        isFetchingFullArticle.value = true
        try {
          val result = fullArticleFetcher.fetch(readerPost.link, readerPost.remoteId)
          val article = result.getOrNull()
          if (article.isNullOrBlank()) {
            if (result.exceptionOrNull() is FullArticleUnavailableException) {
              postContentRepository.markFullArticleUnavailable(
                postId = readerPost.id,
                feedContent = readerPost.description,
                createdAt = readerPost.createdAt,
              )
            }
            _showFullArticle.value = false
            return@launch
          }

          if (postContent == null) {
            postContentRepository.upsert(
              postId = readerPost.id,
              feedContent = readerPost.description,
              articleContent = article,
              createdAt = readerPost.createdAt,
              reconcileBlockedWords = false,
            )
          } else {
            postContentRepository.updateFullArticleContent(
              postId = readerPost.id,
              articleContent = article,
              reconcileBlockedWords = false,
            )
          }
        } finally {
          if (loadFullArticleToken == token) {
            isFetchingFullArticle.value = false
          }
        }
      }
  }

  private fun loadPostContent() {
    combine(postContentRepository.postContent(readerPost.id), showFullArticle) {
        postContent,
        alwaysFetchFullArticle ->
        val fullArticleContent = postContent?.articleContent?.takeUnless { it.isBlank() }
        if (alwaysFetchFullArticle && fullArticleContent != null) {
          fullArticleContent to true
        } else {
          val fallbackContent =
            postContent?.feedContent?.takeUnless { it.isBlank() } ?: readerPost.description
          fallbackContent to false
        }
      }
      .distinctUntilChanged()
      .onEach { (content, isFullArticle) ->
        isParsingContent.value = true
        var parsedWithReadability = false
        val readabilityResult =
          if (content.isBlank()) {
            ReadabilityResult(content = "")
          } else {
            try {
              readabilityRunner
                .parseHtml(link = readerPost.link, content = content, image = readerPost.imageUrl)
                .also { parsedWithReadability = true }
            } catch (e: CancellationException) {
              throw e
            } catch (e: Exception) {
              Logger.e(e) { "Failed to parse reader content" }
              withContext(dispatchersProvider.default) { fallbackReadabilityResult(content) }
            }
          }

        if (isFullArticle && readabilityResult.content.isNullOrBlank()) {
          try {
            postContentRepository.invalidateFullArticleContent(
              postId = readerPost.id,
              feedContent = readerPost.description,
              createdAt = readerPost.createdAt,
            )
          } catch (e: CancellationException) {
            throw e
          } catch (e: Exception) {
            Logger.e(e) { "Failed to invalidate unreadable full article content" }
          }
          if (_showFullArticle.compareAndSet(true, false) || !_showFullArticle.value) {
            return@onEach
          }
        }

        onParsingComplete(readabilityResult)

        if (isFullArticle && parsedWithReadability) {
          val parsedMarkdown = readabilityResult.content
          if (!parsedMarkdown.isNullOrBlank()) {
            viewModelScope.launch {
              postContentRepository.updateParsedArticleIndex(
                postId = readerPost.id,
                markdownContent = parsedMarkdown,
              )
            }
          }
        }
      }
      .launchIn(viewModelScope)
  }

  private fun onParsingComplete(result: ReadabilityResult) {
    _contentState.update { result.content ?: it }
    readabilityByline.value = sanitizeReadabilityByline(result.byline)
    isParsingContent.value = false
  }
}

private val COMPLETION_TOLERANCE = 5.seconds.inWholeMilliseconds

enum class ReaderProcessingProgress {
  Loading,
  Idle,
}
