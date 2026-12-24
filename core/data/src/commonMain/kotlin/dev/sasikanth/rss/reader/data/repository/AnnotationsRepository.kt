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
import app.cash.sqldelight.coroutines.mapToOneOrNull
import com.benasher44.uuid.uuid4
import dev.sasikanth.rss.reader.core.model.local.AnnotatedPost
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.HighlightContentSource
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.PostNote
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.data.database.PostAnnotationQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.ReadOnlyQueryPagingSource
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.sync.HighlightSyncEntity
import dev.sasikanth.rss.reader.data.sync.PostNoteSyncEntity
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class AnnotationsRepository(
  private val transactionRunner: TransactionRunner,
  private val postAnnotationQueries: PostAnnotationQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val dispatchersProvider: DispatchersProvider,
) {

  fun highlightsForPost(postId: String): Flow<List<PostHighlight>> {
    return postAnnotationQueries
      .highlightsForPost(postId, ::mapToHighlight)
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
  }

  fun noteForPost(postId: String): Flow<PostNote?> {
    return postAnnotationQueries
      .noteForPost(postId, ::mapToPostNote)
      .asFlow()
      .mapToOneOrNull(dispatchersProvider.databaseRead)
  }

  suspend fun hasFullArticleHighlights(postId: String): Boolean {
    return withContext(dispatchersProvider.databaseRead) {
      postAnnotationQueries.hasFullArticleHighlights(postId).executeAsOne()
    }
  }

  suspend fun saveHighlight(
    postId: String,
    exactText: String,
    markdownQuote: String,
    prefix: String,
    suffix: String,
    positionRatio: Float,
    color: HighlightColor,
    note: String? = null,
    contentSource: HighlightContentSource = HighlightContentSource.FeedContent,
    overlappingIdsToMerge: List<String> = emptyList(),
  ): PostHighlight {
    val now = Clock.System.now()
    val normalizedNewNote = note?.trim()?.takeIf { it.isNotEmpty() }

    return withContext(dispatchersProvider.databaseWrite) {
      lateinit var saved: PostHighlight
      transactionRunner.invoke {
        val existingOverlaps =
          if (overlappingIdsToMerge.isNotEmpty()) {
            postAnnotationQueries
              .highlightsByIds(overlappingIdsToMerge, ::mapToHighlight)
              .executeAsList()
              .filter { !it.isDeleted && it.postId == postId }
              .sortedWith(compareBy<PostHighlight> { it.positionRatio }.thenBy { it.createdAt })
          } else {
            emptyList()
          }

        val primary = existingOverlaps.firstOrNull()
        val mergedNotes = buildList {
          existingOverlaps.forEach { h ->
            h.note?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
          }
          if (normalizedNewNote != null && normalizedNewNote !in this) {
            add(normalizedNewNote)
          }
        }
        val finalNote = mergedNotes.joinToString("\n\n").takeIf { it.isNotEmpty() }
        val finalId = primary?.id ?: uuid4().toString()
        val createdAt = primary?.createdAt ?: now
        val finalContentSource =
          if (
            contentSource == HighlightContentSource.FullArticle ||
              existingOverlaps.any { it.contentSource == HighlightContentSource.FullArticle }
          ) {
            HighlightContentSource.FullArticle
          } else {
            HighlightContentSource.FeedContent
          }

        postAnnotationQueries.upsertHighlight(
          id = finalId,
          postId = postId,
          exactText = exactText,
          markdownQuote = markdownQuote,
          prefix = prefix,
          suffix = suffix,
          positionRatio = positionRatio.toDouble(),
          color = color,
          note = finalNote,
          contentSource = finalContentSource,
          createdAt = createdAt,
          updatedAt = now,
        )

        existingOverlaps.drop(1).forEach { subsumed ->
          postAnnotationQueries.markHighlightDeleted(updatedAt = now, id = subsumed.id)
        }

        syncPostAnnotationsFtsInternal(postId)

        saved =
          PostHighlight(
            id = finalId,
            postId = postId,
            exactText = exactText,
            markdownQuote = markdownQuote,
            prefix = prefix,
            suffix = suffix,
            positionRatio = positionRatio,
            color = color,
            note = finalNote,
            contentSource = finalContentSource,
            createdAt = createdAt,
            updatedAt = now,
            isDeleted = false,
          )
      }
      saved
    }
  }

  suspend fun updateHighlightColor(id: String, color: HighlightColor) {
    val now = Clock.System.now()
    withContext(dispatchersProvider.databaseWrite) {
      postAnnotationQueries.updateHighlightColor(color = color, updatedAt = now, id = id)
    }
  }

  suspend fun updateHighlightNote(id: String, postId: String, note: String?) {
    val now = Clock.System.now()
    val normalized = note?.trim()?.takeIf { it.isNotEmpty() }
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        postAnnotationQueries.updateHighlightNote(note = normalized, updatedAt = now, id = id)
        syncPostAnnotationsFtsInternal(postId)
      }
    }
  }

  suspend fun deleteHighlight(id: String, postId: String) {
    val now = Clock.System.now()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        postAnnotationQueries.markHighlightDeleted(updatedAt = now, id = id)
        syncPostAnnotationsFtsInternal(postId)
      }
    }
  }

  suspend fun restoreHighlight(highlight: PostHighlight) {
    val now = Clock.System.now()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        postAnnotationQueries.upsertHighlight(
          id = highlight.id,
          postId = highlight.postId,
          exactText = highlight.exactText,
          markdownQuote = highlight.markdownQuote,
          prefix = highlight.prefix,
          suffix = highlight.suffix,
          positionRatio = highlight.positionRatio.toDouble(),
          color = highlight.color,
          note = highlight.note,
          contentSource = highlight.contentSource,
          createdAt = highlight.createdAt,
          updatedAt = now,
        )
        syncPostAnnotationsFtsInternal(highlight.postId)
      }
    }
  }

  suspend fun deletePostAnnotations(postId: String) {
    val now = Clock.System.now()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val activeHighlights =
          postAnnotationQueries.highlightsForPost(postId, ::mapToHighlight).executeAsList()
        activeHighlights.forEach { highlight ->
          postAnnotationQueries.markHighlightDeleted(updatedAt = now, id = highlight.id)
        }
        postAnnotationQueries.markNoteDeleted(updatedAt = now, postId = postId)
        syncPostAnnotationsFtsInternal(postId)
      }
    }
  }

  suspend fun restorePostAnnotations(highlights: List<PostHighlight>, note: PostNote?) {
    val postId = highlights.firstOrNull()?.postId ?: note?.postId ?: return
    val now = Clock.System.now()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        highlights.forEach { highlight ->
          postAnnotationQueries.upsertHighlight(
            id = highlight.id,
            postId = highlight.postId,
            exactText = highlight.exactText,
            markdownQuote = highlight.markdownQuote,
            prefix = highlight.prefix,
            suffix = highlight.suffix,
            positionRatio = highlight.positionRatio.toDouble(),
            color = highlight.color,
            note = highlight.note,
            contentSource = highlight.contentSource,
            createdAt = highlight.createdAt,
            updatedAt = now,
          )
        }
        val trimmedNote = note?.note?.trim()
        if (note != null && !trimmedNote.isNullOrEmpty()) {
          postAnnotationQueries.upsertNote(
            postId = postId,
            note = trimmedNote,
            createdAt = note.createdAt,
            updatedAt = now,
          )
        }
        syncPostAnnotationsFtsInternal(postId)
      }
    }
  }

  suspend fun savePostNote(postId: String, note: String) {
    val now = Clock.System.now()
    val trimmed = note.trim()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        if (trimmed.isEmpty()) {
          postAnnotationQueries.markNoteDeleted(updatedAt = now, postId = postId)
        } else {
          postAnnotationQueries.upsertNote(
            postId = postId,
            note = trimmed,
            createdAt = now,
            updatedAt = now,
          )
        }
        syncPostAnnotationsFtsInternal(postId)
      }
    }
  }

  fun annotatedPostsPagingSource(): PagingSource<Int, ResolvedPost> {
    return ReadOnlyQueryPagingSource(
      countQuery = postAnnotationQueries.countAnnotatedPosts(),
      context = dispatchersProvider.databaseRead,
      queryProvider = { limit, offset ->
        postAnnotationQueries.annotatedPosts(limit, offset, mapper = ::mapToResolvedPost)
      },
    )
  }

  fun annotatedPostsCount(): Flow<Long> {
    return postAnnotationQueries
      .countAnnotatedPosts()
      .asFlow()
      .mapToOneOrNull(dispatchersProvider.databaseRead)
      .let { flow -> combine(flow) { values -> values[0] ?: 0L } }
  }

  fun annotatedPostsFlow(): Flow<List<AnnotatedPost>> {
    val postsFlow =
      postAnnotationQueries
        .annotatedPostsWithLatest(mapper = ::mapToResolvedPostWithLatest)
        .asFlow()
        .mapToList(dispatchersProvider.databaseRead)
    val highlightsFlow =
      postAnnotationQueries
        .activeHighlightsBlocking(mapper = ::mapToHighlight)
        .asFlow()
        .mapToList(dispatchersProvider.databaseRead)
    val notesFlow =
      postAnnotationQueries
        .activeNotesBlocking(mapper = ::mapToPostNote)
        .asFlow()
        .mapToList(dispatchersProvider.databaseRead)

    return combine(postsFlow, highlightsFlow, notesFlow) { posts, highlights, notes ->
        val highlightsByPost = highlights.groupBy { it.postId }
        val notesByPost = notes.associateBy { it.postId }
        posts.mapNotNull { (post, latestUpdatedAt) ->
          val postHighlights = highlightsByPost[post.id].orEmpty()
          val postNote = notesByPost[post.id]
          if (postHighlights.isEmpty() && postNote == null) {
            null
          } else {
            AnnotatedPost(
              post = post,
              postNote = postNote,
              highlights = postHighlights,
              latestUpdatedAt = latestUpdatedAt,
            )
          }
        }
      }
      .flowOn(dispatchersProvider.default)
  }

  suspend fun annotatedPost(postId: String): AnnotatedPost? {
    return withContext(dispatchersProvider.databaseRead) {
      val post =
        postAnnotationQueries
          .resolvedPostForAnnotation(postId = postId, mapper = ::mapToResolvedPost)
          .executeAsOneOrNull() ?: return@withContext null
      val highlights =
        postAnnotationQueries.highlightsForPost(postId, ::mapToHighlight).executeAsList()
      val note = postAnnotationQueries.noteForPost(postId, ::mapToPostNote).executeAsOneOrNull()
      if (highlights.isEmpty() && note == null) return@withContext null
      val latest =
        (highlights.map { it.updatedAt } + listOfNotNull(note?.updatedAt)).maxOrNull()
          ?: Clock.System.now()
      AnnotatedPost(post = post, postNote = note, highlights = highlights, latestUpdatedAt = latest)
    }
  }

  suspend fun allAnnotatedPostsBlocking(): List<AnnotatedPost> {
    return withContext(dispatchersProvider.databaseRead) {
      val posts =
        postAnnotationQueries
          .annotatedPostsWithLatest(mapper = ::mapToResolvedPostWithLatest)
          .executeAsList()
      val highlightsByPost =
        postAnnotationQueries.activeHighlightsBlocking(::mapToHighlight).executeAsList().groupBy {
          it.postId
        }
      val notesByPost =
        postAnnotationQueries.activeNotesBlocking(::mapToPostNote).executeAsList().associateBy {
          it.postId
        }
      posts.mapNotNull { (post, latestUpdatedAt) ->
        val postHighlights = highlightsByPost[post.id].orEmpty()
        val postNote = notesByPost[post.id]
        if (postHighlights.isEmpty() && postNote == null) {
          null
        } else {
          AnnotatedPost(
            post = post,
            postNote = postNote,
            highlights = postHighlights,
            latestUpdatedAt = latestUpdatedAt,
          )
        }
      }
    }
  }

  suspend fun allAnnotatedPostIdsBlocking(): List<String> {
    return withContext(dispatchersProvider.databaseRead) {
      postAnnotationQueries.allAnnotatedPostIds().executeAsList()
    }
  }

  suspend fun allHighlightsBlocking(): List<PostHighlight> {
    return withContext(dispatchersProvider.databaseRead) {
      postAnnotationQueries.allHighlightsBlocking(::mapToHighlight).executeAsList()
    }
  }

  suspend fun allNotesBlocking(): List<PostNote> {
    return withContext(dispatchersProvider.databaseRead) {
      postAnnotationQueries.allNotesBlocking(::mapToPostNote).executeAsList()
    }
  }

  suspend fun upsertSyncAnnotations(
    highlights: List<HighlightSyncEntity>,
    notes: List<PostNoteSyncEntity>,
  ) {
    if (highlights.isEmpty() && notes.isEmpty()) return

    val touchedPostIds = buildSet {
      highlights.forEach { add(it.postId) }
      notes.forEach { add(it.postId) }
    }

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        highlights.forEach { entity ->
          postAnnotationQueries.upsertSyncHighlight(
            id = entity.id,
            postId = entity.postId,
            exactText = entity.exactText,
            markdownQuote = entity.markdownQuote,
            prefix = entity.prefix,
            suffix = entity.suffix,
            positionRatio = entity.positionRatio.toDouble(),
            color = entity.color,
            note = entity.note,
            contentSource = entity.contentSource,
            createdAt = Instant.fromEpochMilliseconds(entity.createdAt),
            updatedAt = Instant.fromEpochMilliseconds(entity.updatedAt),
            isDeleted = entity.isDeleted,
          )
        }

        notes.forEach { entity ->
          postAnnotationQueries.upsertSyncNote(
            postId = entity.postId,
            note = entity.note,
            createdAt = Instant.fromEpochMilliseconds(entity.createdAt),
            updatedAt = Instant.fromEpochMilliseconds(entity.updatedAt),
            isDeleted = entity.isDeleted,
          )
        }

        touchedPostIds.forEach { postId -> syncPostAnnotationsFtsInternal(postId) }
      }
    }
  }

  private fun syncPostAnnotationsFtsInternal(postId: String) {
    val combined =
      postAnnotationQueries
        .annotationTextsForPost(postId)
        .executeAsList()
        .mapNotNull { it.trim().takeIf(String::isNotEmpty) }
        .joinToString("\n")
    postSearchFTSQueries.updateSearchAnnotations(annotations = combined, id = postId)
  }

  private fun mapToHighlight(
    id: String,
    postId: String,
    exactText: String,
    markdownQuote: String,
    prefix: String,
    suffix: String,
    positionRatio: Double,
    color: HighlightColor,
    note: String?,
    contentSource: HighlightContentSource,
    createdAt: Instant,
    updatedAt: Instant,
    isDeleted: Boolean,
  ): PostHighlight {
    return PostHighlight(
      id = id,
      postId = postId,
      exactText = exactText,
      markdownQuote = markdownQuote,
      prefix = prefix,
      suffix = suffix,
      positionRatio = positionRatio.toFloat(),
      color = color,
      note = note,
      contentSource = contentSource,
      createdAt = createdAt,
      updatedAt = updatedAt,
      isDeleted = isDeleted,
    )
  }

  private fun mapToPostNote(
    postId: String,
    note: String,
    createdAt: Instant,
    updatedAt: Instant,
    isDeleted: Boolean,
  ): PostNote {
    return PostNote(
      postId = postId,
      note = note,
      createdAt = createdAt,
      updatedAt = updatedAt,
      isDeleted = isDeleted,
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
    showFeedFavIcon: Boolean,
    feedContentReadingTime: Long?,
    articleContentReadingTime: Long?,
    seedColor: Long?,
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
      alwaysFetchFullArticle = true,
      showFeedFavIcon = showFeedFavIcon,
      feedContentReadingTime = feedContentReadingTime?.toInt(),
      articleContentReadingTime = articleContentReadingTime?.toInt(),
      seedColor = seedColor?.toInt(),
      audioProgress = audioProgress,
      audioDuration = audioDuration,
      feedCoverArtUrl = feedCoverArtUrl,
      feedLink = feedLink,
    )
  }

  private fun mapToResolvedPostWithLatest(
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
    showFeedFavIcon: Boolean,
    feedContentReadingTime: Long?,
    articleContentReadingTime: Long?,
    seedColor: Long?,
    audioProgress: Long,
    audioDuration: Long,
    feedCoverArtUrl: String?,
    feedLink: String,
    latestUpdatedAt: Instant?,
  ): Pair<ResolvedPost, Instant> {
    return mapToResolvedPost(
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
      showFeedFavIcon = showFeedFavIcon,
      feedContentReadingTime = feedContentReadingTime,
      articleContentReadingTime = articleContentReadingTime,
      seedColor = seedColor,
      audioProgress = audioProgress,
      audioDuration = audioDuration,
      feedCoverArtUrl = feedCoverArtUrl,
      feedLink = feedLink,
    ) to (latestUpdatedAt ?: Instant.fromEpochMilliseconds(0L))
  }
}
