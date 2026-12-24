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

import app.cash.sqldelight.coroutines.asFlow
import app.cash.sqldelight.coroutines.mapToList
import com.benasher44.uuid.Uuid
import com.benasher44.uuid.uuid4
import com.benasher44.uuid.uuidFrom
import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.BlockedWord
import dev.sasikanth.rss.reader.core.model.local.BlockedWordTarget
import dev.sasikanth.rss.reader.data.database.BlockedWordsQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.PostSearchFTSQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.sync.BlockedWordSyncEntity
import dev.sasikanth.rss.reader.data.utils.decodeBlockedWordTargets
import dev.sasikanth.rss.reader.data.utils.decodeScopeIds
import dev.sasikanth.rss.reader.data.utils.encodeBlockedWordTargets
import dev.sasikanth.rss.reader.data.utils.encodeScopeIds
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

data class FeedContentFiltersSummary(val totalActiveCount: Int = 0, val scopedCount: Int = 0)

@Inject
@AppScope
class BlockedWordsRepository(
  private val transactionRunner: TransactionRunner,
  private val blockedWordsQueries: BlockedWordsQueries,
  private val postQueries: PostQueries,
  private val postSearchFTSQueries: PostSearchFTSQueries,
  private val feedGroupFeedQueries: FeedGroupFeedQueries,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
) {
  private val evaluator =
    BlockedWordsEvaluator(
      blockedWordsQueries = blockedWordsQueries,
      postQueries = postQueries,
      postSearchFTSQueries = postSearchFTSQueries,
      feedGroupFeedQueries = feedGroupFeedQueries,
    )

  suspend fun addWord(word: String) {
    saveFilter(
      id = null,
      content = word,
      targets = BlockedWordTarget.DEFAULT,
      matchWholeWord = false,
      isGlobal = true,
      feedIds = emptySet(),
      groupIds = emptySet(),
    )
  }

  suspend fun saveFilter(
    id: Uuid? = null,
    content: String,
    targets: Set<BlockedWordTarget> = BlockedWordTarget.DEFAULT,
    matchWholeWord: Boolean = false,
    isGlobal: Boolean = true,
    feedIds: Set<String> = emptySet(),
    groupIds: Set<String> = emptySet(),
  ) {
    val trimmed = content.trim()
    if (trimmed.isBlank()) return

    val trimmedLower = trimmed.lowercase()
    val effectiveTargets = targets.ifEmpty { BlockedWordTarget.DEFAULT }
    val requestedFeedIds =
      if (isGlobal) emptySet()
      else feedIds.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
    val requestedGroupIds =
      if (isGlobal) emptySet()
      else groupIds.asSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()

    var shouldUpdateWidget = false
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val activeRules = evaluator.loadActiveRules()
        val existingRule = if (id != null) activeRules.firstOrNull { it.id == id } else null

        val normalizedFeedIds: Set<String>
        val normalizedGroupIds: Set<String>
        if (!isGlobal && (requestedFeedIds.isNotEmpty() || requestedGroupIds.isNotEmpty())) {
          val activeFeedIds = feedGroupFeedQueries.activeFeedIds().executeAsList().toSet()
          val activeGroupIds = feedGroupFeedQueries.activeGroupIds().executeAsList().toSet()
          normalizedFeedIds = requestedFeedIds.intersect(activeFeedIds)
          normalizedGroupIds = requestedGroupIds.intersect(activeGroupIds)
          if (normalizedFeedIds.isEmpty() && normalizedGroupIds.isEmpty()) {
            if (id != null) {
              val existingUpdatedAt =
                existingRule?.updatedAt
                  ?: blockedWordsQueries.updatedAtById(id.toString()).executeAsOneOrNull()
              blockedWordsQueries.remove(
                id = id.toString(),
                updatedAt = monotonicUpdatedAt(now, existingUpdatedAt),
              )
              evaluator.reconcileAllPosts()
              shouldUpdateWidget = true
            }
            return@invoke
          }
        } else {
          normalizedFeedIds = emptySet()
          normalizedGroupIds = emptySet()
        }

        val effectiveIsGlobal =
          isGlobal || (normalizedFeedIds.isEmpty() && normalizedGroupIds.isEmpty())
        val isDefaultGlobal =
          effectiveIsGlobal && !matchWholeWord && effectiveTargets == BlockedWordTarget.DEFAULT

        val duplicateRule =
          activeRules.firstOrNull { existing ->
            existing.id != id &&
              existing.content.lowercase() == trimmedLower &&
              existing.targets == effectiveTargets &&
              existing.matchWholeWord == matchWholeWord &&
              existing.isGlobal == effectiveIsGlobal &&
              existing.feedIds == normalizedFeedIds &&
              existing.groupIds == normalizedGroupIds
          }

        val deterministicIdForNewWord = nameBasedUuidOf(trimmedLower)
        val isDeterministicIdOccupied =
          activeRules.any { existing ->
            existing.id == deterministicIdForNewWord &&
              existing.id != id &&
              (!existing.hasDefaultOptions || existing.content.lowercase() != trimmedLower)
          }

        val targetId =
          when {
            id != null && duplicateRule != null -> {
              blockedWordsQueries.remove(
                id = id.toString(),
                updatedAt = monotonicUpdatedAt(now, existingRule?.updatedAt),
              )
              duplicateRule.id
            }
            id != null -> {
              val oldDeterministicId = existingRule?.let { nameBasedUuidOf(it.content.lowercase()) }
              val isOldDeterministicId = oldDeterministicId != null && id == oldDeterministicId
              val wordChanged =
                existingRule != null && existingRule.content.lowercase() != trimmedLower
              if (isOldDeterministicId && (!isDefaultGlobal || wordChanged)) {
                blockedWordsQueries.remove(
                  id = id.toString(),
                  updatedAt = monotonicUpdatedAt(now, existingRule.updatedAt),
                )
                if (isDefaultGlobal && !isDeterministicIdOccupied) {
                  deterministicIdForNewWord
                } else {
                  uuid4()
                }
              } else {
                id
              }
            }
            duplicateRule != null -> duplicateRule.id
            isDefaultGlobal -> if (isDeterministicIdOccupied) uuid4() else deterministicIdForNewWord
            else -> uuid4()
          }

        val targetExistingUpdatedAt =
          blockedWordsQueries.updatedAtById(targetId.toString()).executeAsOneOrNull()
        blockedWordsQueries.upsert(
          id = targetId.toString(),
          content = trimmed,
          targets = encodeBlockedWordTargets(effectiveTargets),
          matchWholeWord = matchWholeWord,
          isGlobal = effectiveIsGlobal,
          feedIds = encodeScopeIds(normalizedFeedIds),
          groupIds = encodeScopeIds(normalizedGroupIds),
          updatedAt =
            monotonicUpdatedAt(
              now,
              targetExistingUpdatedAt,
              existingRule?.updatedAt,
              duplicateRule?.updatedAt,
            ),
        )
        evaluator.reconcileAllPosts()
        shouldUpdateWidget = true
      }
    }
    if (shouldUpdateWidget) {
      widgetUpdater.updateUnreadWidget()
    }
  }

  suspend fun removeWord(id: Uuid) {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val existingUpdatedAt =
          blockedWordsQueries.updatedAtById(id.toString()).executeAsOneOrNull()
        blockedWordsQueries.remove(
          id = id.toString(),
          updatedAt = monotonicUpdatedAt(Clock.System.now(), existingUpdatedAt),
        )
        evaluator.reconcileAllPosts()
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  fun words(): Flow<List<BlockedWord>> =
    blockedWordsQueries
      .words(mapper = ::mapBlockedWord)
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)

  fun activeFiltersSummaryForFeed(feedId: String): Flow<FeedContentFiltersSummary> =
    combine(
      words(),
      feedGroupFeedQueries
        .activeGroupIdsForFeed(feedId)
        .asFlow()
        .mapToList(dispatchersProvider.databaseRead),
    ) { rules, rawGroupIds ->
      val feedGroupIds = rawGroupIds.mapNotNull { it.feedGroupId }.toSet()
      var totalCount = 0
      var scopedCount = 0
      rules.forEach { rule ->
        val matchesScope =
          !rule.isGlobal &&
            (feedId in rule.feedIds || rule.groupIds.any { groupId -> groupId in feedGroupIds })
        if (rule.isGlobal || matchesScope) {
          totalCount++
        }
        if (matchesScope) {
          scopedCount++
        }
      }
      FeedContentFiltersSummary(totalActiveCount = totalCount, scopedCount = scopedCount)
    }

  fun activeFiltersCountForFeed(feedId: String): Flow<Int> =
    activeFiltersSummaryForFeed(feedId).map { it.totalActiveCount }

  suspend fun allBlockedWordsBlocking(): List<BlockedWord> {
    return withContext(dispatchersProvider.databaseRead) {
      blockedWordsQueries.allBlockedWords(mapper = ::mapBlockedWord).executeAsList()
    }
  }

  suspend fun reconcileBlockedWords() {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke { evaluator.reconcileAllPosts() }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun reconcilePostIds(postIds: Collection<String>) {
    if (postIds.isEmpty()) return
    var didChangeVisibility = false
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke { didChangeVisibility = evaluator.reconcilePostIds(postIds) }
    }
    if (didChangeVisibility) {
      widgetUpdater.updateUnreadWidget()
    }
  }

  suspend fun upsertBlockedWords(
    blockedWords: List<BlockedWordSyncEntity>,
    forceReconcile: Boolean = false,
  ) {
    var didReconcile = false
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val rulesBefore =
          evaluator.loadActiveRules().map { it.copy(updatedAt = Instant.DISTANT_PAST) }.toSet()
        blockedWords.forEach { blockedWord ->
          val effectiveTargets = blockedWord.targets.ifEmpty { BlockedWordTarget.DEFAULT }
          val effectiveFeedIds = if (blockedWord.isGlobal) emptySet() else blockedWord.feedIds
          val effectiveGroupIds = if (blockedWord.isGlobal) emptySet() else blockedWord.groupIds
          blockedWordsQueries.upsertSyncBlockedWord(
            id = blockedWord.id,
            content = blockedWord.content,
            isDeleted = blockedWord.isDeleted,
            updatedAt = Instant.fromEpochMilliseconds(blockedWord.updatedAt),
            targets = encodeBlockedWordTargets(effectiveTargets),
            matchWholeWord = blockedWord.matchWholeWord,
            isGlobal = blockedWord.isGlobal,
            feedIds = encodeScopeIds(effectiveFeedIds),
            groupIds = encodeScopeIds(effectiveGroupIds),
          )
        }
        evaluator.pruneInactiveSources(now = Clock.System.now())
        val rulesAfter =
          evaluator.loadActiveRules().map { it.copy(updatedAt = Instant.DISTANT_PAST) }.toSet()
        if (forceReconcile || rulesBefore != rulesAfter) {
          evaluator.reconcileAllPosts()
          didReconcile = true
        }
      }
    }
    if (didReconcile) {
      widgetUpdater.updateUnreadWidget()
    }
  }

  private fun mapBlockedWord(
    id: String,
    content: String,
    isDeleted: Boolean,
    updatedAt: Instant,
    targets: String,
    matchWholeWord: Boolean,
    isGlobal: Boolean,
    feedIds: String,
    groupIds: String,
  ): BlockedWord {
    return BlockedWord(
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
}
