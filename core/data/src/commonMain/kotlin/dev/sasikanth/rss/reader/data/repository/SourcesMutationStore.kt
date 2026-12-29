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

import dev.sasikanth.rss.reader.core.base.widget.WidgetUpdater
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.SourceType
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupQueries
import dev.sasikanth.rss.reader.data.database.FeedQueries
import dev.sasikanth.rss.reader.data.database.PostQueries
import dev.sasikanth.rss.reader.data.database.ReadingHistoryQueries
import dev.sasikanth.rss.reader.data.database.SourceQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlinx.coroutines.withContext

internal class SourcesMutationStore(
  private val transactionRunner: TransactionRunner,
  private val feedQueries: FeedQueries,
  private val postQueries: PostQueries,
  private val feedGroupQueries: FeedGroupQueries,
  private val feedGroupFeedQueries: FeedGroupFeedQueries,
  private val sourceQueries: SourceQueries,
  private val readingHistoryQueries: ReadingHistoryQueries,
  private val blockedWordsEvaluator: BlockedWordsEvaluator,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
) {
  suspend fun toggleSourcePinStatus(source: Source) {
    val now =
      if (source.pinnedAt == null) {
        Clock.System.now()
      } else {
        null
      }

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        feedQueries.updatePinnedAt(
          pinnedAt = now,
          id = source.id,
          lastUpdatedAt = Clock.System.now(),
        )
        feedGroupQueries.updatePinnedAt(
          pinnedAt = now,
          id = source.id,
          updatedAt = Clock.System.now(),
        )
      }
    }
  }

  suspend fun pinSources(sources: Set<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        sourcesSnapshot.forEach { source ->
          feedQueries.updatePinnedAt(id = source.id, pinnedAt = now, lastUpdatedAt = now)
          feedGroupQueries.updatePinnedAt(id = source.id, pinnedAt = now, updatedAt = now)
        }
      }
    }
  }

  suspend fun unpinSources(sources: Set<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        sourcesSnapshot.forEach { source ->
          feedQueries.updatePinnedAt(id = source.id, pinnedAt = null, lastUpdatedAt = now)
          feedGroupQueries.updatePinnedAt(id = source.id, pinnedAt = null, updatedAt = now)
        }
      }
    }
  }

  suspend fun restorePinnedSources(sources: Collection<Source>) {
    val sourcesSnapshot = sources.toList()
    if (sourcesSnapshot.isEmpty()) return

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        sourcesSnapshot.forEach { source ->
          val pinnedAt = source.pinnedAt ?: now
          feedQueries.updatePinnedAt(id = source.id, pinnedAt = pinnedAt, lastUpdatedAt = now)
          feedQueries.updatedPinnedPosition(
            pinnedPosition = source.pinnedPosition,
            id = source.id,
            lastUpdatedAt = now,
          )
          feedGroupQueries.updatePinnedAt(id = source.id, pinnedAt = pinnedAt, updatedAt = now)
          feedGroupQueries.updatedPinnedPosition(
            pinnedPosition = source.pinnedPosition,
            id = source.id,
            updatedAt = now,
          )
        }
      }
    }
  }

  suspend fun updatedSourcePinnedPosition(sources: List<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        sourcesSnapshot.forEachIndexed { index, source ->
          feedQueries.updatedPinnedPosition(
            pinnedPosition = index.toDouble(),
            id = source.id,
            lastUpdatedAt = now,
          )
          feedGroupQueries.updatedPinnedPosition(
            pinnedPosition = index.toDouble(),
            id = source.id,
            updatedAt = now,
          )
        }
      }
    }
  }

  suspend fun replaceFeedsInGroup(groupId: String, feedIds: List<String>) {
    val feedIdsSnapshot = feedIds.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val previousFeedIds =
          feedGroupFeedQueries
            .feedIdsForGroups(groupIds = listOf(groupId))
            .executeAsList()
            .mapNotNull { it.feedId }
        feedGroupFeedQueries.removeAllFeedsFromGroup(groupId)
        feedIdsSnapshot.forEachIndexed { index, feedId ->
          feedGroupFeedQueries.upsertFeedInGroup(
            feedGroupId = groupId,
            feedId = feedId,
            position = index.toDouble(),
          )
        }
        blockedWordsEvaluator.reconcileGroupMembershipChange(
          affectedFeedIds = previousFeedIds + feedIdsSnapshot,
          affectedGroupIds = listOf(groupId),
        )
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun addFeedIdsToGroups(groupIds: Set<String>, feedIds: List<String>) {
    val groupIdsSnapshot = groupIds.toList()
    val targetGroupIdSet = groupIdsSnapshot.toSet()
    val feedIdsSnapshot = feedIds.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val affectedGroupIds = mutableSetOf<String>().apply { addAll(groupIdsSnapshot) }
        var nextTopPosition =
          if (targetGroupIdSet.isEmpty()) {
            (sourceQueries.minTopLevelPosition().executeAsOneOrNull()?.MIN ?: 1.0) - 1.0
          } else {
            0.0
          }
        val previouslyActiveGroupedFeedIds = mutableSetOf<String>()

        feedIdsSnapshot.forEach { feedId ->
          if (
            targetGroupIdSet.isEmpty() &&
              feedGroupFeedQueries.activeGroupIdsForFeed(feedId).executeAsList().isNotEmpty()
          ) {
            previouslyActiveGroupedFeedIds.add(feedId)
          }
          val currentGroupIds =
            feedGroupFeedQueries.groupIdsForFeed(feedId).executeAsList().mapNotNull {
              it.feedGroupId
            }

          currentGroupIds.forEach { currentGroupId ->
            if (currentGroupId !in targetGroupIdSet) {
              feedGroupFeedQueries.removeFeedFromGroup(
                feedId = feedId,
                feedGroupId = currentGroupId,
              )
              feedGroupQueries.updateUpdatedAt(now, currentGroupId)
              affectedGroupIds.add(currentGroupId)
            }
          }
        }

        groupIdsSnapshot.forEach { groupId ->
          feedIdsSnapshot.forEach { feedId ->
            feedGroupFeedQueries.addFeedToGroup(feedGroupId = groupId, feedId = feedId)
          }
          feedGroupQueries.updateUpdatedAt(now, groupId)
        }

        feedIdsSnapshot.forEach { feedId ->
          if (
            feedId in previouslyActiveGroupedFeedIds &&
              feedGroupFeedQueries.activeGroupIdsForFeed(feedId).executeAsList().isEmpty()
          ) {
            feedQueries.updatePosition(position = nextTopPosition, lastUpdatedAt = now, id = feedId)
            nextTopPosition -= 1.0
          } else {
            feedQueries.updateLastUpdatedAt(lastUpdatedAt = now, id = feedId)
          }
        }

        blockedWordsEvaluator.reconcileGroupMembershipChange(
          affectedFeedIds = feedIdsSnapshot,
          affectedGroupIds = affectedGroupIds,
        )
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun removeFeedIdsFromGroups(groupIds: Set<String>, feedIds: List<String>) {
    val groupIdsSnapshot = groupIds.toList()
    val feedIdsSnapshot = feedIds.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        var nextTopPosition =
          (sourceQueries.minTopLevelPosition().executeAsOneOrNull()?.MIN ?: 1.0) - 1.0
        groupIdsSnapshot.forEach { groupId ->
          feedIdsSnapshot.forEach { feedId ->
            feedGroupFeedQueries.removeFeedFromGroup(feedId = feedId, feedGroupId = groupId)
          }
          feedGroupQueries.updateUpdatedAt(now, groupId)
        }
        feedIdsSnapshot.forEach { feedId ->
          if (feedGroupFeedQueries.activeGroupIdsForFeed(feedId).executeAsList().isEmpty()) {
            feedQueries.updatePosition(position = nextTopPosition, lastUpdatedAt = now, id = feedId)
            nextTopPosition -= 1.0
          } else {
            feedQueries.updateLastUpdatedAt(lastUpdatedAt = now, id = feedId)
          }
        }
        blockedWordsEvaluator.reconcileGroupMembershipChange(
          affectedFeedIds = feedIdsSnapshot,
          affectedGroupIds = groupIdsSnapshot,
        )
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun removeFeed(feedId: String) {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val affectedPostIds =
          blockedWordsEvaluator.collectPostIdsAffectedBySourceDeletion(
            deletedFeedIds = setOf(feedId),
            deletedGroupIds = emptySet(),
          )
        feedQueries.markAsDeleted(id = feedId, lastUpdatedAt = now)
        postQueries.deletePostsForFeed(feedId)
        blockedWordsEvaluator.onSourcesDeleted(
          deletedFeedIds = setOf(feedId),
          deletedGroupIds = emptySet(),
          now = now,
        )
        blockedWordsEvaluator.reconcilePostIds(affectedPostIds)
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun markSourcesAsDeleted(sources: Set<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val deletedFeedIds = mutableSetOf<String>()
        val deletedGroupIds = mutableSetOf<String>()
        sourcesSnapshot.forEach { source ->
          when (source.sourceType) {
            SourceType.Feed -> deletedFeedIds.add(source.id)
            SourceType.FeedGroup -> deletedGroupIds.add(source.id)
          }
        }
        val affectedPostIds =
          blockedWordsEvaluator.collectPostIdsAffectedBySourceDeletion(
            deletedFeedIds = deletedFeedIds,
            deletedGroupIds = deletedGroupIds,
          )
        val candidateUngroupedFeedIds =
          if (deletedGroupIds.isNotEmpty()) {
            feedGroupFeedQueries
              .feedIdsForGroups(deletedGroupIds)
              .executeAsList()
              .mapNotNull { it.feedId }
              .filter { it !in deletedFeedIds }
              .distinct()
          } else {
            emptyList()
          }
        var nextTopPosition =
          if (candidateUngroupedFeedIds.isNotEmpty()) {
            (sourceQueries.minTopLevelPosition().executeAsOneOrNull()?.MIN ?: 1.0) - 1.0
          } else {
            0.0
          }
        sourcesSnapshot.forEach { source ->
          feedQueries.markAsDeleted(id = source.id, lastUpdatedAt = now)
          postQueries.deletePostsForFeed(source.id)
          feedGroupQueries.markAsDeleted(id = source.id, updatedAt = now)
        }
        candidateUngroupedFeedIds.forEach { feedId ->
          if (feedGroupFeedQueries.activeGroupIdsForFeed(feedId).executeAsList().isEmpty()) {
            feedQueries.updatePositionOnly(position = nextTopPosition, id = feedId)
            nextTopPosition -= 1.0
          }
        }
        blockedWordsEvaluator.onSourcesDeleted(
          deletedFeedIds = deletedFeedIds,
          deletedGroupIds = deletedGroupIds,
          now = now,
        )
        blockedWordsEvaluator.reconcilePostIds(affectedPostIds)
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun deleteSources(sources: Set<Source>) {
    val sourcesSnapshot = sources.toList()
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val candidateFeedIds = mutableSetOf<String>()
        val candidateGroupIds = mutableSetOf<String>()
        sourcesSnapshot.forEach { source ->
          when (source.sourceType) {
            SourceType.Feed -> candidateFeedIds.add(source.id)
            SourceType.FeedGroup -> candidateGroupIds.add(source.id)
          }
        }
        val affectedPostIds =
          blockedWordsEvaluator.collectPostIdsAffectedBySourceDeletion(
            deletedFeedIds = candidateFeedIds,
            deletedGroupIds = candidateGroupIds,
          )
        val deletedFeedIds = mutableSetOf<String>()
        val deletedGroupIds = mutableSetOf<String>()
        sourcesSnapshot.forEach { source ->
          when (source.sourceType) {
            SourceType.Feed -> {
              postQueries.deletePostsForFeed(source.id)
              val postsCount = postQueries.countPostsForFeed(source.id).executeAsOne()
              if (postsCount == 0L) {
                readingHistoryQueries.syncFeedMetadata(feedId = source.id)
                feedQueries.remove(id = source.id)
                deletedFeedIds.add(source.id)
              }
            }
            SourceType.FeedGroup -> {
              feedGroupQueries.remove(id = source.id)
              deletedGroupIds.add(source.id)
            }
          }
        }
        blockedWordsEvaluator.onSourcesDeleted(
          deletedFeedIds = deletedFeedIds,
          deletedGroupIds = deletedGroupIds,
          now = now,
        )
        blockedWordsEvaluator.reconcilePostIds(affectedPostIds)
      }
    }
    widgetUpdater.updateUnreadWidget()
  }

  suspend fun updateFeedHideFromAllFeeds(feedId: String, newValue: Boolean) {
    withContext(dispatchersProvider.databaseWrite) {
      feedQueries.updateHideFromAllFeeds(
        hideFromAllFeeds = newValue,
        lastUpdatedAt = Clock.System.now(),
        id = feedId,
      )
    }
    widgetUpdater.updateUnreadWidget()
  }
}
