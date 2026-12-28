// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.data.vault

import app.cash.sqldelight.db.SqlDriver
import dev.sasikanth.rss.reader.data.database.ReaderDatabase
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.data.security.SecureStorage
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Inject

internal expect fun vaultBackend(
  driver: SqlDriver,
  storage: SecureStorage,
  database: ReaderDatabase,
): VaultBackend?

@AppScope
@Inject
class EncryptedSync(
  driver: SqlDriver,
  storage: SecureStorage,
  database: ReaderDatabase,
  private val settings: SettingsRepository,
  dispatchers: DispatchersProvider,
) {
  private val scope = CoroutineScope(SupervisorJob() + dispatchers.io)
  private val backend = vaultBackend(driver, storage, database)
  val supported = backend != null
  val status = backend?.state ?: MutableStateFlow(VaultStatus())

  init {
    scope.launch { backend?.refresh() }
  }

  fun generate() = checkNotNull(backend).generate()

  fun connect(url: String, user: String, password: String, code: String, create: Boolean) {
    scope.launch { backend?.connect(url.trim(), user.trim(), password, code.trim(), create) }
  }

  fun disconnect() {
    scope.launch { backend?.disconnect() }
  }

  fun syncNow() {
    scope.launch { backend?.sync(true) }
  }

  suspend fun active() = backend?.isActive() == true

  suspend fun prepareForLocalReset() = backend?.prepareForLocalReset() != false

  suspend fun autoSync(): Boolean {
    if (!settings.enableAutoSync.first()) return true
    return backend?.sync(false) == true
  }
}
