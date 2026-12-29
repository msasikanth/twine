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

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import dev.sasikanth.rss.reader.core.model.local.SearchSortOrder
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class DatabaseMaintenanceTest {

  private lateinit var driver: JdbcSqliteDriver
  private lateinit var database: ReaderDatabase
  private lateinit var databaseMaintenanceRepository: DatabaseMaintenanceRepository

  @BeforeTest
  fun setup() {
    driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    database = createTestDatabase(driver)
    val repos = TestRepositories(driver = driver, database = database)
    databaseMaintenanceRepository = repos.databaseMaintenanceRepository
  }

  @AfterTest
  fun tearDown() {
    driver.close()
  }

  @Test
  fun deleteAllLocalDataClearsSavedSearches() = runTest {
    val now = Instant.fromEpochSeconds(1_700_000_000)
    database.savedSearchQueries.insert(
      id = "saved-1",
      name = "Kotlin",
      query = "kotlin",
      sortOrder = SearchSortOrder.Relevance.value,
      sourceId = null,
      filtersJson = "{}",
      createdAt = now,
      updatedAt = now,
      lastUsedAt = now,
    )
    assertEquals(1, database.savedSearchQueries.allSavedSearches().executeAsList().size)

    databaseMaintenanceRepository.deleteAllLocalData()

    assertTrue(database.savedSearchQueries.allSavedSearches().executeAsList().isEmpty())
  }
}
