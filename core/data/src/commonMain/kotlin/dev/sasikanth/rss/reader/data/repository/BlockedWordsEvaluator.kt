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

import com.benasher44.uuid.uuidFrom
import dev.sasikanth.rss.reader.core.model.local.BlockedWord
import dev.sasikanth.rss.reader.core.model.local.PostFlag
import dev.sasikanth.rss.reader.data.database.BlockedWordsQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.utils.CompiledBlockedWord
import dev.sasikanth.rss.reader.data.utils.NormalizedPostText
import dev.sasikanth.rss.reader.data.utils.compileBlockedWord
import dev.sasikanth.rss.reader.data.utils.decodeBlockedWordTargets
import dev.sasikanth.rss.reader.data.utils.decodeScopeIds
import dev.sasikanth.rss.reader.data.utils.encodeBlockedWordTargets
import dev.sasikanth.rss.reader.data.utils.encodeScopeIds
import dev.sasikanth.rss.reader.data.utils.matchesBlockedWord
import dev.sasikanth.rss.reader.di.scopes.AppScope
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import me.tatarka.inject.annotations.Inject

internal fun monotonicUpdatedAt(now: Instant, vararg previous: Instant?): Instant {
  val maxPrevious = previous.filterNotNull().maxOrNull() ?: return now
  val candidate = maxPrevious + 1.milliseconds
  return if (now > candidate) now else candidate
}

@Inject
@AppScope
class BlockedWordsEvaluator(
  private val blockedWordsQueries: BlockedWordsQueries,
  private val postQueries: PostQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val feedGroupFeedQueries: FeedGroupFeedQueries,
) {
  private companion object {
    private const val SQLITE_BATCH_SIZE = 990
    private const val RECONCILE_BATCH_SIZE = 250L
  }

  private data class EvaluationRow(
    val rowId: Long,
    val postId: String,
    val sourceId: String,
    val title: String,
    val description: String,
    val body: String,
    val isCurrentlyHidden: Boolean,
  )

  internal fun loadActiveRules(): List<BlockedWord> {
    return blockedWordsQueries
      .words(
        mapper = {
          id,
          content,
          isDeleted,
          updatedAt,
          targets,
          matchWholeWord,
          isGlobal,
          feedIds,
          groupIds ->
          BlockedWord(
            id = uuidFrom(id),
            content = content,
            targets = decodeBlockedWordTargets(targets),
            matchWholeWord = matchWholeWord,
            isGlobal = isGlobal,
            feedIds = decodeScopeIds(feedIds),
            groupIds = decodeScopeIds(groupIds),
            isDeleted = isDeleted,
            updatedAt = updatedAt,
          )
        }
      )
      .executeAsList()
  }

  internal fun loadActiveCompiledRules(): List<CompiledBlockedWord> {
    val activeRules = loadActiveRules()
    if (activeRules.isEmpty()) return emptyList()

    val needsGroups = activeRules.any { !it.isGlobal && it.groupIds.isNotEmpty() }
    val groupFeeds =
      if (needsGroups) {
        val map = mutableMapOf<String, MutableSet<String>>()
        feedGroupFeedQueries.allActiveGroupFeeds().executeAsList().forEach { row ->
          val groupId = row.feedGroupId ?: return@forEach
          val feedId = row.feedId ?: return@forEach
          map.getOrPut(groupId) { mutableSetOf() }.add(feedId)
        }
        map
      } else {
        emptyMap()
      }

    return activeRules.mapNotNull { rule -> compileBlockedWord(rule, groupFeeds) }
  }

  internal fun reconcileAllPosts(): Boolean {
    val compiledRules = loadActiveCompiledRules()
    if (compiledRules.isEmpty()) {
      postQueries.unblockAllPosts()
      return true
    }

    var changed = false
    var afterId: String? = null
    while (true) {
      val batchIds =
        postQueries
          .activePostIdsAfter(afterId = afterId, limit = RECONCILE_BATCH_SIZE)
          .executeAsList()
      if (batchIds.isEmpty()) break

      if (reconcilePostIds(postIds = batchIds, compiledRules = compiledRules)) {
        changed = true
      }
      if (batchIds.size < RECONCILE_BATCH_SIZE) break
      afterId = batchIds.last()
    }
    return changed
  }

  internal fun reconcileBackfilledPostIds(postIds: Collection<String>): Boolean {
    if (postIds.isEmpty()) return false
    val compiledRules = loadActiveCompiledRules()
    if (compiledRules.none { it.checksBody || it.checksAuthor }) return false
    return reconcilePostIds(postIds = postIds, compiledRules = compiledRules)
  }

  internal fun reconcilePostIds(
    postIds: Collection<String>,
    compiledRules: List<CompiledBlockedWord> = loadActiveCompiledRules(),
  ): Boolean {
    val distinctIds = postIds.distinct()
    if (distinctIds.isEmpty()) return false

    if (compiledRules.isEmpty()) {
      var changed = false
      distinctIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
        val rowIdsToUnblock = postQueries.hiddenPostRowIdsByIds(ids = chunk).executeAsList()
        if (rowIdsToUnblock.isNotEmpty()) {
          postQueries.setPostsUnblockedByRowIds(rowIdsToUnblock)
          changed = true
        }
      }
      return changed
    }

    val needsBody = compiledRules.any { it.checksBody }
    val needsAuthors = compiledRules.any { it.checksAuthor }
    val chunkSize = if (needsBody) RECONCILE_BATCH_SIZE.toInt() else SQLITE_BATCH_SIZE
    var changed = false
    distinctIds.chunked(chunkSize).forEach { chunk ->
      val rows =
        if (needsBody) {
          postQueries
            .postRowsByIds(ids = chunk) { rowId, id, sourceId, title, description, flags, body ->
              EvaluationRow(
                rowId = rowId,
                postId = id,
                sourceId = sourceId,
                title = title,
                description = description,
                body = body,
                isCurrentlyHidden = PostFlag.Hidden in flags,
              )
            }
            .executeAsList()
        } else {
          postQueries
            .postRowsByIdsWithoutBody(ids = chunk) { rowId, id, sourceId, title, description, flags
              ->
              EvaluationRow(
                rowId = rowId,
                postId = id,
                sourceId = sourceId,
                title = title,
                description = description,
                body = "",
                isCurrentlyHidden = PostFlag.Hidden in flags,
              )
            }
            .executeAsList()
        }
      if (rows.isEmpty()) return@forEach

      val authorsByPostId =
        if (needsAuthors) {
          val map = mutableMapOf<String, MutableList<String>>()
          postSearchFTSQueries.postAuthorsByPostIds(postIds = chunk).executeAsList().forEach { row
            ->
            map.getOrPut(row.postId) { mutableListOf() }.add(row.normalizedName)
          }
          map
        } else {
          emptyMap()
        }

      if (
        applyReconciliation(
          rows = rows,
          authorsByPostId = authorsByPostId,
          compiledRules = compiledRules,
        )
      ) {
        changed = true
      }
    }
    return changed
  }

  internal fun reconcileGroupMembershipChange(
    affectedFeedIds: Collection<String>,
    affectedGroupIds: Collection<String>,
  ): Boolean {
    val distinctFeedIds = affectedFeedIds.distinct()
    val groupIdSet = affectedGroupIds.toSet()
    if (distinctFeedIds.isEmpty() || groupIdSet.isEmpty()) return false

    val activeRules = loadActiveRules()
    val hasAffectedGroupRule =
      activeRules.any { rule -> !rule.isGlobal && rule.groupIds.any { it in groupIdSet } }
    if (!hasAffectedGroupRule) return false

    val compiledRules = loadActiveCompiledRules()
    val postIds =
      distinctFeedIds.chunked(SQLITE_BATCH_SIZE).flatMap { chunk ->
        postQueries.activePostIdsForFeeds(feedIds = chunk).executeAsList()
      }
    return reconcilePostIds(postIds = postIds, compiledRules = compiledRules)
  }

  internal fun collectPostIdsAffectedBySourceDeletion(
    deletedFeedIds: Set<String>,
    deletedGroupIds: Set<String>,
  ): Set<String> {
    if (deletedFeedIds.isEmpty() && deletedGroupIds.isEmpty()) return emptySet()

    val activeRules = loadActiveRules()
    if (activeRules.isEmpty()) return emptySet()

    val affectedPostIds = mutableSetOf<String>()
    if (deletedFeedIds.isNotEmpty() && activeRules.any { it.isGlobal }) {
      deletedFeedIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
        affectedPostIds.addAll(
          postQueries.sharedActivePostIdsForFeeds(feedIds = chunk).executeAsList()
        )
      }
    }

    if (
      deletedGroupIds.isNotEmpty() &&
        activeRules.any { rule -> !rule.isGlobal && rule.groupIds.any { it in deletedGroupIds } }
    ) {
      val groupMemberFeedIds =
        deletedGroupIds
          .chunked(SQLITE_BATCH_SIZE)
          .flatMap { chunk ->
            feedGroupFeedQueries.feedIdsForGroups(groupIds = chunk).executeAsList()
          }
          .mapNotNull { it.feedId }
          .filterNot { it in deletedFeedIds }
          .distinct()

      groupMemberFeedIds.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
        affectedPostIds.addAll(postQueries.activePostIdsForFeeds(feedIds = chunk).executeAsList())
      }
    }

    return affectedPostIds
  }

  internal fun pruneInactiveSources(now: Instant) {
    val activeFeedIds = feedGroupFeedQueries.activeFeedIds().executeAsList().toSet()
    val activeGroupIds = feedGroupFeedQueries.activeGroupIds().executeAsList().toSet()

    val activeRules = loadActiveRules()
    activeRules.forEach { rule ->
      if (rule.isGlobal) return@forEach

      val remainingFeeds = rule.feedIds.intersect(activeFeedIds)
      val remainingGroups = rule.groupIds.intersect(activeGroupIds)
      if (remainingFeeds == rule.feedIds && remainingGroups == rule.groupIds) return@forEach

      val updatedAt = monotonicUpdatedAt(now, rule.updatedAt)
      if (remainingFeeds.isEmpty() && remainingGroups.isEmpty()) {
        blockedWordsQueries.remove(id = rule.id.toString(), updatedAt = updatedAt)
      } else {
        blockedWordsQueries.upsert(
          id = rule.id.toString(),
          content = rule.content,
          targets = encodeBlockedWordTargets(rule.targets),
          matchWholeWord = rule.matchWholeWord,
          isGlobal = false,
          feedIds = encodeScopeIds(remainingFeeds),
          groupIds = encodeScopeIds(remainingGroups),
          updatedAt = updatedAt,
        )
      }
    }
  }

  internal fun onSourcesDeleted(
    deletedFeedIds: Set<String>,
    deletedGroupIds: Set<String>,
    now: Instant,
  ) {
    if (deletedFeedIds.isEmpty() && deletedGroupIds.isEmpty()) return

    val activeRules = loadActiveRules()
    activeRules.forEach { rule ->
      if (rule.isGlobal) return@forEach

      val remainingFeeds = rule.feedIds - deletedFeedIds
      val remainingGroups = rule.groupIds - deletedGroupIds
      if (remainingFeeds == rule.feedIds && remainingGroups == rule.groupIds) return@forEach

      val updatedAt = monotonicUpdatedAt(now, rule.updatedAt)
      if (remainingFeeds.isEmpty() && remainingGroups.isEmpty()) {
        blockedWordsQueries.remove(id = rule.id.toString(), updatedAt = updatedAt)
      } else {
        blockedWordsQueries.upsert(
          id = rule.id.toString(),
          content = rule.content,
          targets = encodeBlockedWordTargets(rule.targets),
          matchWholeWord = rule.matchWholeWord,
          isGlobal = false,
          feedIds = encodeScopeIds(remainingFeeds),
          groupIds = encodeScopeIds(remainingGroups),
          updatedAt = updatedAt,
        )
      }
    }
  }

  private fun applyReconciliation(
    rows: List<EvaluationRow>,
    authorsByPostId: Map<String, List<String>>,
    compiledRules: List<CompiledBlockedWord>,
  ): Boolean {
    val globalRules = compiledRules.filter { it.rule.isGlobal }
    val scopedRulesByFeed = mutableMapOf<String, MutableList<CompiledBlockedWord>>()
    compiledRules.forEach { compiled ->
      val feedIds = compiled.effectiveFeedIds ?: return@forEach
      feedIds.forEach { feedId ->
        scopedRulesByFeed.getOrPut(feedId) { mutableListOf() }.add(compiled)
      }
    }

    val rowIdsToBlock = mutableListOf<Long>()
    val rowIdsToUnblock = mutableListOf<Long>()

    rows
      .groupBy { it.postId }
      .forEach { (postId, groupRows) ->
        val authors = authorsByPostId[postId].orEmpty()
        val normalizedRows =
          groupRows.map { row ->
            row to
              NormalizedPostText(
                rawTitle = row.title,
                rawDescription = row.description,
                rawBody = row.body,
                rawAuthors = authors,
              )
          }
        val isGloballyBlocked =
          globalRules.isNotEmpty() &&
            normalizedRows.any { (_, normalized) ->
              globalRules.any { rule -> matchesBlockedWord(rule = rule, text = normalized) }
            }

        normalizedRows.forEach { (row, normalized) ->
          val shouldHide =
            if (isGloballyBlocked) {
              true
            } else {
              val rulesForFeed = scopedRulesByFeed[row.sourceId]
              !rulesForFeed.isNullOrEmpty() &&
                rulesForFeed.any { rule -> matchesBlockedWord(rule = rule, text = normalized) }
            }

          if (shouldHide && !row.isCurrentlyHidden) {
            rowIdsToBlock.add(row.rowId)
          } else if (!shouldHide && row.isCurrentlyHidden) {
            rowIdsToUnblock.add(row.rowId)
          }
        }
      }

    if (rowIdsToBlock.isNotEmpty()) {
      rowIdsToBlock.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
        postQueries.setPostsBlockedByRowIds(chunk)
      }
    }
    if (rowIdsToUnblock.isNotEmpty()) {
      rowIdsToUnblock.chunked(SQLITE_BATCH_SIZE).forEach { chunk ->
        postQueries.setPostsUnblockedByRowIds(chunk)
      }
    }
    return rowIdsToBlock.isNotEmpty() || rowIdsToUnblock.isNotEmpty()
  }
}
