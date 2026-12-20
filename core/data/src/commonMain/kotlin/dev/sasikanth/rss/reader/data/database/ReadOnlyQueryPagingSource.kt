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

package dev.sasikanth.rss.reader.data.database

import androidx.paging.PagingSource
import androidx.paging.PagingState
import app.cash.sqldelight.Query
import kotlin.concurrent.Volatile
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.withContext

/**
 * Offset-based SQLDelight [PagingSource] that executes read queries directly on [context] without
 * wrapping them in a write transaction. In SQLite WAL mode this allows paging loads to run on
 * concurrent read connections instead of blocking behind active writers (sync, FTS backfill, etc.),
 * while still invalidating cleanly if any watched table changes mid-load.
 */
internal class ReadOnlyOffsetQueryPagingSource<RowType : Any>(
  private val countQuery: Query<Long>,
  private val context: CoroutineContext,
  private val queryProvider: (limit: Long, offset: Long) -> Query<RowType>,
  private val initialOffset: Int = 0,
) : PagingSource<Int, RowType>(), Query.Listener {

  override val jumpingSupported: Boolean = true

  @Volatile private var currentQuery: Query<RowType>? = null
  @Volatile private var listeningToCountQuery: Boolean = false

  init {
    registerInvalidatedCallback {
      if (listeningToCountQuery) {
        listeningToCountQuery = false
        countQuery.removeListener(this)
      }
      currentQuery?.removeListener(this)
      currentQuery = null
    }
  }

  override fun queryResultsChanged() {
    invalidate()
  }

  override suspend fun load(params: LoadParams<Int>): LoadResult<Int, RowType> =
    withContext(context) {
      if (invalid) return@withContext LoadResult.Invalid()

      if (!listeningToCountQuery) {
        listeningToCountQuery = true
        countQuery.addListener(this@ReadOnlyOffsetQueryPagingSource)
        if (invalid) {
          listeningToCountQuery = false
          countQuery.removeListener(this@ReadOnlyOffsetQueryPagingSource)
          return@withContext LoadResult.Invalid()
        }
      }

      val key = params.key ?: initialOffset
      val limit =
        when (params) {
          is LoadParams.Prepend -> minOf(key, params.loadSize)
          else -> params.loadSize
        }

      val rawCount = countQuery.executeAsOne()
      if (invalid) return@withContext LoadResult.Invalid()

      require(rawCount <= Int.MAX_VALUE) {
        "Count query returned $rawCount which exceeds Int.MAX_VALUE"
      }
      val count = rawCount.toInt()
      val offset =
        when (params) {
          is LoadParams.Prepend -> maxOf(0, key - params.loadSize)
          is LoadParams.Append -> key
          is LoadParams.Refresh ->
            if (key >= count - params.loadSize) maxOf(0, count - params.loadSize) else key
        }

      val pageQuery = queryProvider(limit.toLong(), offset.toLong())
      val previousQuery = currentQuery
      if (previousQuery !== pageQuery) {
        previousQuery?.removeListener(this@ReadOnlyOffsetQueryPagingSource)
        currentQuery = pageQuery
        pageQuery.addListener(this@ReadOnlyOffsetQueryPagingSource)
        if (invalid) {
          pageQuery.removeListener(this@ReadOnlyOffsetQueryPagingSource)
          currentQuery = null
          return@withContext LoadResult.Invalid()
        }
      }

      val data = pageQuery.executeAsList()
      if (invalid) return@withContext LoadResult.Invalid()

      val nextPosToLoad = offset + data.size
      LoadResult.Page(
        data = data,
        prevKey = offset.takeIf { it > 0 && data.isNotEmpty() },
        nextKey = nextPosToLoad.takeIf { data.isNotEmpty() && data.size >= limit && it < count },
        itemsBefore = offset,
        itemsAfter = maxOf(0, count - nextPosToLoad),
      )
    }

  override fun getRefreshKey(state: PagingState<Int, RowType>): Int? {
    return state.anchorPosition?.let { maxOf(0, it - (state.config.initialLoadSize / 2)) }
  }
}

internal fun <RowType : Any> ReadOnlyQueryPagingSource(
  countQuery: Query<Long>,
  context: CoroutineContext,
  queryProvider: (limit: Long, offset: Long) -> Query<RowType>,
  initialOffset: Int = 0,
): PagingSource<Int, RowType> =
  ReadOnlyOffsetQueryPagingSource(
    countQuery = countQuery,
    context = context,
    queryProvider = queryProvider,
    initialOffset = initialOffset,
  )
