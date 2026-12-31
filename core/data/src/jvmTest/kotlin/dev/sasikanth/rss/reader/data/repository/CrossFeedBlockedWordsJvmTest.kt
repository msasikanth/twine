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
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import kotlin.test.Test
import kotlinx.coroutines.test.runTest

class CrossFeedBlockedWordsJvmTest {

  @Test
  fun blockedFeedFollowedByUnblockedDuplicateAndRefreshKeepsBothBlocked() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .blockedFeedFollowedByUnblockedDuplicateAndRefreshKeepsBothBlocked()
    } finally {
      driver.close()
    }
  }

  @Test
  fun unblockedFeedFollowedByBlockedDuplicateBlocksBothAndRemovingWordUnblocksBoth() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .unblockedFeedFollowedByBlockedDuplicateBlocksBothAndRemovingWordUnblocksBoth()
    } finally {
      driver.close()
    }
  }

  @Test
  fun singleFeedAndCrossFeedEditedPostsUnblockWhenNoCopyMatchesBlockedWord() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .singleFeedAndCrossFeedEditedPostsUnblockWhenNoCopyMatchesBlockedWord()
    } finally {
      driver.close()
    }
  }

  @Test
  fun directUpsertAndSyncRepositoryUpsertPreserveCrossFeedHiddenFlag() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .directUpsertAndSyncRepositoryUpsertPreserveCrossFeedHiddenFlag()
    } finally {
      driver.close()
    }
  }

  @Test
  fun scopedRuleHidesOnlyTargetedFeedCopyOfSharedUrl() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver).scopedRuleHidesOnlyTargetedFeedCopyOfSharedUrl()
    } finally {
      driver.close()
    }
  }

  @Test
  fun dynamicGroupScopingUpdatesHiddenFlagOnMembershipChange() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .dynamicGroupScopingUpdatesHiddenFlagOnMembershipChange()
    } finally {
      driver.close()
    }
  }

  @Test
  fun bodyAndAuthorTargetsMatchPlainTextAndNormalizedAuthors() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .bodyAndAuthorTargetsMatchPlainTextAndNormalizedAuthors()
    } finally {
      driver.close()
    }
  }

  @Test
  fun deletingScopedSourcePrunesOrSoftDeletesWithoutPromotingToGlobal() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .deletingScopedSourcePrunesOrSoftDeletesWithoutPromotingToGlobal()
    } finally {
      driver.close()
    }
  }

  @Test
  fun syncEntitySerializesAndDeserializesLegacyAndScopedRules() {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .syncEntitySerializesAndDeserializesLegacyAndScopedRules()
    } finally {
      driver.close()
    }
  }

  @Test
  fun editingDefaultGlobalRuleIntoScopedRuleDoesNotCollideWithQuickAdd() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .editingDefaultGlobalRuleIntoScopedRuleDoesNotCollideWithQuickAdd()
    } finally {
      driver.close()
    }
  }

  @Test
  fun editingRuleToMatchExistingRuleDeduplicates() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver).editingRuleToMatchExistingRuleDeduplicates()
    } finally {
      driver.close()
    }
  }

  @Test
  fun syncingScopedRuleReferencingLocallyDeletedFeedPrunesOrSoftDeletes() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .syncingScopedRuleReferencingLocallyDeletedFeedPrunesOrSoftDeletes()
    } finally {
      driver.close()
    }
  }

  @Test
  fun syncingScopedRuleReferencingHardDeletedOrMissingSourcePrunesOrSoftDeletes() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .syncingScopedRuleReferencingHardDeletedOrMissingSourcePrunesOrSoftDeletes()
    } finally {
      driver.close()
    }
  }

  @Test
  fun editingAndDeletingClockSkewedRuleProducesMonotonicUpdatedAt() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .editingAndDeletingClockSkewedRuleProducesMonotonicUpdatedAt()
    } finally {
      driver.close()
    }
  }

  @Test
  fun activeSourceNamesAndSearchSourcesExcludeDeletedAndMatchCaseInsensitively() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .activeSourceNamesAndSearchSourcesExcludeDeletedAndMatchCaseInsensitively()
    } finally {
      driver.close()
    }
  }

  @Test
  fun renamingDefaultGlobalRuleAndReAddingOriginalWordPreservesBoth() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .renamingDefaultGlobalRuleAndReAddingOriginalWordPreservesBoth()
    } finally {
      driver.close()
    }
  }

  @Test
  fun reconcilePostIdsIgnoresBookmarkedCopyInSoftDeletedFeed() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .reconcilePostIdsIgnoresBookmarkedCopyInSoftDeletedFeed()
    } finally {
      driver.close()
    }
  }

  @Test
  fun reconcileAllPostsHandlesMoreThanSingleBatch() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver).reconcileAllPostsHandlesMoreThanSingleBatch()
    } finally {
      driver.close()
    }
  }

  @Test
  fun savingScopedRuleForDeletedSourceDoesNotPromoteToGlobal() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .savingScopedRuleForDeletedSourceDoesNotPromoteToGlobal()
    } finally {
      driver.close()
    }
  }

  @Test
  fun activeFiltersSummaryForFeedCountsGlobalAndScopedSeparately() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .activeFiltersSummaryForFeedCountsGlobalAndScopedSeparately()
    } finally {
      driver.close()
    }
  }

  @Test
  fun unchangedBlockedWordsSyncSkipsReconciliationAndWidgetUpdate() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .unchangedBlockedWordsSyncSkipsReconciliationAndWidgetUpdate()
    } finally {
      driver.close()
    }
  }

  @Test
  fun unchangedFeedRefreshSkipsUnchangedPostsAndReconcilesModifiedAndNewPosts() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .unchangedFeedRefreshSkipsUnchangedPostsAndReconcilesModifiedAndNewPosts()
    } finally {
      driver.close()
    }
  }

  @Test
  fun syncPostUpsertSkipsStaleTimestampRowsAndReconcilesNewerUpdates() = runTest {
    val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)
    ReaderDatabase.Schema.create(driver)
    try {
      CrossFeedBlockedWordsTestSuite(driver)
        .syncPostUpsertSkipsStaleTimestampRowsAndReconcilesNewerUpdates()
    } finally {
      driver.close()
    }
  }
}
