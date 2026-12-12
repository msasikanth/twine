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
import com.benasher44.uuid.uuid4
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.SearchFilters
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.data.database.SavedSearchQueries
import dev.sasikanth.rss.reader.data.database.TransactionRunner
import dev.sasikanth.rss.reader.data.sync.SavedSearchSyncEntity
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class SavedSearchRepository(
  private val transactionRunner: TransactionRunner,
  private val savedSearchQueries: SavedSearchQueries,
  private val dispatchersProvider: DispatchersProvider,
) {
  private val json = Json { ignoreUnknownKeys = true }

  fun savedSearches(): Flow<List<SavedSearch>> {
    return savedSearchQueries
      .savedSearches(::mapToSavedSearch)
      .asFlow()
      .mapToList(dispatchersProvider.databaseRead)
  }

  suspend fun allSavedSearchesBlocking(): List<SavedSearch> {
    return withContext(dispatchersProvider.databaseRead) {
      savedSearchQueries.allSavedSearches(::mapToSavedSearch).executeAsList()
    }
  }

  suspend fun save(
    name: String,
    query: String,
    sortOrder: SearchSortOrder,
    sourceId: String?,
    filters: SearchFilters,
    existingId: String? = null,
  ): SavedSearch {
    val trimmedName = name.trim()
    val trimmedQuery = query.trim()
    val id = existingId ?: uuid4().toString()
    val now = Clock.System.now()
    val filtersJson = json.encodeToString(filters)

    withContext(dispatchersProvider.databaseWrite) {
      savedSearchQueries.insert(
        id = id,
        name = trimmedName,
        query = trimmedQuery,
        sortOrder = sortOrder.value,
        sourceId = sourceId,
        filtersJson = filtersJson,
        createdAt = now,
        updatedAt = now,
        lastUsedAt = now,
      )
    }

    return SavedSearch(
      id = id,
      name = trimmedName,
      query = trimmedQuery,
      sortOrder = sortOrder,
      sourceId = sourceId,
      filters = filters,
      createdAt = now,
      updatedAt = now,
      lastUsedAt = now,
      isDeleted = false,
    )
  }

  suspend fun rename(id: String, name: String) {
    val trimmedName = name.trim()
    if (trimmedName.isEmpty()) return

    withContext(dispatchersProvider.databaseWrite) {
      savedSearchQueries.updateName(name = trimmedName, updatedAt = Clock.System.now(), id = id)
    }
  }

  suspend fun markUsed(id: String) {
    withContext(dispatchersProvider.databaseWrite) {
      savedSearchQueries.updateLastUsedAt(lastUsedAt = Clock.System.now(), id = id)
    }
  }

  suspend fun delete(id: String) {
    withContext(dispatchersProvider.databaseWrite) {
      savedSearchQueries.markDeleted(updatedAt = Clock.System.now(), id = id)
    }
  }

  suspend fun upsertSyncSavedSearches(savedSearches: List<SavedSearchSyncEntity>) {
    if (savedSearches.isEmpty()) return

    withContext(dispatchersProvider.databaseWrite) {
      transactionRunner.invoke {
        savedSearches.forEach { entity ->
          savedSearchQueries.upsertSyncSavedSearch(
            id = entity.id,
            name = entity.name,
            query = entity.query,
            sortOrder = entity.sortOrder.value,
            sourceId = entity.sourceId,
            filtersJson = json.encodeToString(entity.filters),
            createdAt = Instant.fromEpochMilliseconds(entity.createdAt),
            updatedAt = Instant.fromEpochMilliseconds(entity.updatedAt),
            lastUsedAt = Instant.fromEpochMilliseconds(entity.lastUsedAt),
            isDeleted = entity.isDeleted,
          )
        }
      }
    }
  }

  private fun mapToSavedSearch(
    id: String,
    name: String,
    query: String,
    sortOrder: String,
    sourceId: String?,
    filtersJson: String,
    createdAt: Instant,
    updatedAt: Instant,
    lastUsedAt: Instant,
    isDeleted: Boolean,
  ): SavedSearch {
    val decodedFilters =
      runCatching { json.decodeFromString<SearchFilters>(filtersJson) }
        .getOrDefault(SearchFilters.DEFAULT)

    return SavedSearch(
      id = id,
      name = name,
      query = query,
      sortOrder = SearchSortOrder.fromValue(sortOrder),
      sourceId = sourceId,
      filters = decodedFilters,
      createdAt = createdAt,
      updatedAt = updatedAt,
      lastUsedAt = lastUsedAt,
      isDeleted = isDeleted,
    )
  }
}
