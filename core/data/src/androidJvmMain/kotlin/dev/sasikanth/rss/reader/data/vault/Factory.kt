// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.data.vault

import app.cash.sqldelight.db.SqlDriver
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.repository.BlockedWordsEvaluator
import dev.sasikanth.rss.reader.data.security.SecureStorage

internal actual fun vaultBackend(
  driver: SqlDriver,
  storage: SecureStorage,
  database: ReaderDatabase,
): VaultBackend? =
  VaultManager(
    driver,
    storage,
    BlockedWordsEvaluator(
      database.blockedWordsQueries,
      database.postQueries,
      database.postSearchFTSQueries,
      database.feedGroupFeedQueries,
    ),
  )
