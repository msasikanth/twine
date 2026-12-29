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
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.core.model.local.SourceType
import dev.sasikanth.rss.reader.data.database.FeedGroupFeedQueries
import dev.sasikanth.rss.reader.data.database.FeedGroupQueries
import dev.sasikanth.rss.reader.data.database.FeedQueries
import dev.sasikanth.rss.reader.data.database.SourceQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.withContext

internal class SourcesTreeOrderStore(
  private val transactionRunner: TransactionRunner,
  private val feedQueries: FeedQueries,
  private val feedGroupQueries: FeedGroupQueries,
  private val feedGroupFeedQueries: FeedGroupFeedQueries,
  private val sourceQueries: SourceQueries,
  private val blockedWordsEvaluator: BlockedWordsEvaluator,
  private val widgetUpdater: WidgetUpdater,
  private val dispatchersProvider: DispatchersProvider,
) {
  suspend fun applySourcesTreeMutation(
    previousSortOrder: FeedsOrderBy,
    switchToCustomSort: Boolean,
    visibleRootBefore: List<Source>,
    visibleRootAfter: List<Source>,
    affectedGroupFeedsBefore: Map<String, List<Feed>>,
    affectedGroupFeedsAfter: Map<String, List<Feed>>,
    groupMembershipChange: GroupMembershipMove?,
  ) {
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val isCustomActive = switchToCustomSort || previousSortOrder == FeedsOrderBy.Custom

        val rootPositionsBefore = mutableMapOf<String, Pair<SourceType, Double>>()
        visibleRootBefore.forEach { source ->
          rootPositionsBefore[source.id] = source.sourceType to source.position
        }

        val groupFeedPositionsBefore = mutableMapOf<String, MutableMap<String, Double>>()
        affectedGroupFeedsBefore.forEach { (groupId, feeds) ->
          val map = mutableMapOf<String, Double>()
          feeds.forEach { feed -> map[feed.id] = feed.position }
          groupFeedPositionsBefore[groupId] = map
        }

        if (switchToCustomSort && previousSortOrder != FeedsOrderBy.Custom) {
          val allRoot =
            sourceQueries
              .topLevelSources(
                postsAfter = Instant.DISTANT_PAST,
                postsUpperBound = Instant.DISTANT_FUTURE,
                unreadOnly = 0L,
                orderBy = previousSortOrder.value,
              )
              .executeAsList()
          allRoot.forEachIndexed { index, row ->
            val pos = index.toDouble()
            if (row.type == "group") {
              if (row.position != pos) {
                feedGroupQueries.updatePosition(position = pos, updatedAt = now, id = row.id)
              }
              if (row.id in rootPositionsBefore) {
                rootPositionsBefore[row.id] = SourceType.FeedGroup to pos
              }
            } else {
              if (row.position != pos) {
                feedQueries.updatePosition(position = pos, lastUpdatedAt = now, id = row.id)
              }
              if (row.id in rootPositionsBefore) {
                rootPositionsBefore[row.id] = SourceType.Feed to pos
              }
            }
          }

          val activeGroupIds = feedGroupFeedQueries.activeGroupIds().executeAsList().toSet()
          if (activeGroupIds.isNotEmpty()) {
            val allGrouped =
              sourceQueries
                .feedsInGroups(
                  postsAfter = Instant.DISTANT_PAST,
                  postsUpperBound = Instant.DISTANT_FUTURE,
                  groupIds = activeGroupIds,
                  unreadOnly = 0L,
                  orderBy = previousSortOrder.value,
                )
                .executeAsList()
            val byGroup = allGrouped.groupBy { it.feedGroupId }
            byGroup.forEach { (groupId, rows) ->
              val groupMap = groupFeedPositionsBefore[groupId]
              var groupPositionSeeded = false
              rows.forEachIndexed { index, row ->
                val pos = index.toDouble()
                if (row.position != pos) {
                  feedGroupFeedQueries.updateFeedPositionInGroup(
                    position = pos,
                    feedGroupId = groupId,
                    feedId = row.id,
                  )
                  groupPositionSeeded = true
                }
                if (groupMap != null && row.id in groupMap) {
                  groupMap[row.id] = pos
                }
              }
              if (groupPositionSeeded) {
                feedGroupQueries.updateUpdatedAt(now, groupId)
              }
            }
          }
        } else if (isCustomActive) {
          val dbTopLevelPositions =
            sourceQueries.topLevelPositions().executeAsList().associateBy { it.id }
          visibleRootBefore.forEach { source ->
            val dbRow = dbTopLevelPositions[source.id]
            if (dbRow != null) {
              rootPositionsBefore[source.id] = source.sourceType to dbRow.position
            }
          }

          affectedGroupFeedsBefore.keys.forEach { groupId ->
            val dbGroupPositions =
              feedGroupFeedQueries.feedsInGroupOrdered(groupId).executeAsList().associate {
                (it.feedId ?: "") to it.position
              }
            val groupMap = groupFeedPositionsBefore[groupId] ?: return@forEach
            groupMap.keys.toList().forEach { feedId ->
              dbGroupPositions[feedId]?.let { dbPos -> groupMap[feedId] = dbPos }
            }
          }
        }

        if (groupMembershipChange != null) {
          val affectedGroupIds = mutableSetOf<String>()
          val fromGroupId = groupMembershipChange.fromGroupId
          val toGroupId = groupMembershipChange.toGroupId
          val feedId = groupMembershipChange.feedId

          if (fromGroupId != null) {
            feedGroupFeedQueries.removeFeedFromGroup(feedId = feedId, feedGroupId = fromGroupId)
            feedGroupQueries.updateUpdatedAt(now, fromGroupId)
            affectedGroupIds.add(fromGroupId)
          }
          if (toGroupId != null) {
            feedGroupFeedQueries.addFeedToGroup(feedGroupId = toGroupId, feedId = feedId)
            feedGroupQueries.updateUpdatedAt(now, toGroupId)
            affectedGroupIds.add(toGroupId)
          }

          feedQueries.updateLastUpdatedAt(lastUpdatedAt = now, id = feedId)
          blockedWordsEvaluator.reconcileGroupMembershipChange(
            affectedFeedIds = listOf(feedId),
            affectedGroupIds = affectedGroupIds,
          )
        }

        if (isCustomActive) {
          val movedOutWhileStillGrouped =
            groupMembershipChange?.fromGroupId != null &&
              groupMembershipChange.toGroupId == null &&
              feedGroupFeedQueries
                .activeGroupIdsForFeed(groupMembershipChange.feedId)
                .executeAsList()
                .isNotEmpty()
          val beforeRootIds = visibleRootBefore.map { it.id }
          val afterRootIds = visibleRootAfter.map { it.id }
          if (beforeRootIds != afterRootIds) {
            val beforeRootPosMap = rootPositionsBefore.mapValues { it.value.second }
            val updatedRootPositions =
              computeUpdatedPositions(
                beforeIds = beforeRootIds,
                beforePositions = beforeRootPosMap,
                afterIds = afterRootIds,
              )
            visibleRootAfter.forEach { source ->
              if (movedOutWhileStillGrouped && source.id == groupMembershipChange.feedId) {
                return@forEach
              }
              val newPos = updatedRootPositions[source.id] ?: return@forEach
              val oldPos = beforeRootPosMap[source.id]
              val isNewlyInserted = oldPos == null
              if (isNewlyInserted || oldPos != newPos) {
                when (source.sourceType) {
                  SourceType.FeedGroup -> {
                    feedGroupQueries.updatePosition(
                      position = newPos,
                      updatedAt = now,
                      id = source.id,
                    )
                  }
                  SourceType.Feed -> {
                    feedQueries.updatePosition(
                      position = newPos,
                      lastUpdatedAt = now,
                      id = source.id,
                    )
                  }
                }
              }
            }
          }

          affectedGroupFeedsAfter.forEach { (groupId, afterFeeds) ->
            val skipTargetBecauseInsertedAtTop =
              groupMembershipChange?.insertAtTopOfTargetGroup == true &&
                groupMembershipChange.toGroupId == groupId
            if (skipTargetBecauseInsertedAtTop) return@forEach

            val beforeFeeds = affectedGroupFeedsBefore[groupId].orEmpty()
            val beforeIds = beforeFeeds.map { it.id }
            val afterIds = afterFeeds.map { it.id }
            if (beforeIds == afterIds) return@forEach
            val beforePosMap = groupFeedPositionsBefore[groupId].orEmpty()
            val updatedPositions =
              computeUpdatedPositions(
                beforeIds = beforeIds,
                beforePositions = beforePosMap,
                afterIds = afterIds,
              )
            var groupChanged = false
            afterFeeds.forEach { feed ->
              val newPos = updatedPositions[feed.id] ?: return@forEach
              val oldPos = beforePosMap[feed.id]
              if (oldPos == null || oldPos != newPos) {
                feedGroupFeedQueries.updateFeedPositionInGroup(
                  position = newPos,
                  feedGroupId = groupId,
                  feedId = feed.id,
                )
                groupChanged = true
              }
            }
            if (groupChanged) {
              feedGroupQueries.updateUpdatedAt(now, groupId)
            }
          }
        }
      }
    }
    if (groupMembershipChange != null) {
      widgetUpdater.updateUnreadWidget()
    }
  }

  suspend fun applyImportedSourcesOrder(
    topLevelSources: List<Pair<SourceType, String>>,
    groupFeeds: Map<String, List<String>>,
  ) {
    if (topLevelSources.isEmpty() && groupFeeds.isEmpty()) return
    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        val now = Clock.System.now()
        val existingMin = sourceQueries.minTopLevelPosition().executeAsOneOrNull()?.MIN
        val startPosition = (existingMin ?: topLevelSources.size.toDouble()) - topLevelSources.size

        topLevelSources.forEachIndexed { index, (type, id) ->
          val pos = startPosition + index.toDouble()
          when (type) {
            SourceType.FeedGroup -> {
              feedGroupQueries.updatePosition(position = pos, updatedAt = now, id = id)
            }
            SourceType.Feed -> {
              feedQueries.updatePosition(position = pos, lastUpdatedAt = now, id = id)
            }
          }
        }

        groupFeeds.forEach { (groupId, feedIds) ->
          feedIds.forEachIndexed { index, feedId ->
            feedGroupFeedQueries.upsertFeedInGroup(
              feedGroupId = groupId,
              feedId = feedId,
              position = index.toDouble(),
            )
          }
          feedGroupQueries.updateUpdatedAt(now, groupId)
        }
      }
    }
    widgetUpdater.updateUnreadWidget()
  }
}

data class GroupMembershipMove(
  val feedId: String,
  val fromGroupId: String?,
  val toGroupId: String?,
  val insertAtTopOfTargetGroup: Boolean = false,
)

internal fun computeUpdatedPositions(
  beforeIds: List<String>,
  beforePositions: Map<String, Double>,
  afterIds: List<String>,
): Map<String, Double> {
  if (afterIds.isEmpty()) return emptyMap()
  val beforeIdSet = beforeIds.toSet()
  val survivingAfterIds = afterIds.filter { it in beforeIdSet }
  val survivingBeforeIds = beforeIds.filter { it in survivingAfterIds.toSet() }
  val result = mutableMapOf<String, Double>()

  if (survivingAfterIds == survivingBeforeIds) {
    survivingAfterIds.forEach { id -> beforePositions[id]?.let { result[id] = it } }
  } else {
    val sortedSlots = survivingBeforeIds.mapNotNull { beforePositions[it] }.sorted()
    survivingAfterIds.forEachIndexed { index, id ->
      val pos = sortedSlots.getOrNull(index) ?: index.toDouble()
      result[id] = pos
    }
  }

  val insertedIndices = afterIds.indices.filter { afterIds[it] !in beforeIdSet }
  insertedIndices.forEach { idx ->
    val id = afterIds[idx]
    val beforeNeighborPos = (idx - 1 downTo 0).firstNotNullOfOrNull { result[afterIds[it]] }
    val afterNeighborPos =
      (idx + 1 until afterIds.size).firstNotNullOfOrNull { result[afterIds[it]] }
    val interpolated =
      when {
        beforeNeighborPos != null && afterNeighborPos != null -> {
          (beforeNeighborPos + afterNeighborPos) / 2.0
        }
        beforeNeighborPos != null -> beforeNeighborPos + 1.0
        afterNeighborPos != null -> afterNeighborPos - 1.0
        else -> 0.0
      }
    result[id] = interpolated
  }

  ensureStrictlyIncreasingPositions(afterIds, result)

  return result
}

private fun ensureStrictlyIncreasingPositions(
  orderedIds: List<String>,
  positions: MutableMap<String, Double>,
) {
  if (orderedIds.size < 2) return
  var i = 0
  while (i < orderedIds.size - 1) {
    val startPos = positions[orderedIds[i]]
    val nextPos = positions[orderedIds[i + 1]]
    if (startPos == null || nextPos == null) {
      i += 1
      continue
    }
    if (nextPos > startPos) {
      i += 1
      continue
    }
    var end = i + 1
    while (end + 1 < orderedIds.size) {
      val prev = positions[orderedIds[end]] ?: break
      val candidate = positions[orderedIds[end + 1]] ?: break
      if (candidate <= startPos || candidate <= prev) {
        end += 1
      } else {
        break
      }
    }
    val upper = if (end + 1 < orderedIds.size) positions[orderedIds[end + 1]] else null
    val count = end - i + 1
    if (upper != null && upper > startPos) {
      val step = (upper - startPos) / count
      for (k in 0 until count) {
        positions[orderedIds[i + k]] = startPos + k * step
      }
    } else {
      for (k in 0 until count) {
        positions[orderedIds[i + k]] = startPos + k.toDouble()
      }
    }
    i = end + 1
  }

  val isStrictlyIncreasing =
    (1 until orderedIds.size).all { idx ->
      val prev = positions[orderedIds[idx - 1]]
      val curr = positions[orderedIds[idx]]
      prev != null && curr != null && curr > prev
    }
  if (!isStrictlyIncreasing) {
    orderedIds.forEachIndexed { index, id -> positions[id] = index.toDouble() }
  }
}
