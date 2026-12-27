// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.data.vault

import app.cash.sqldelight.db.SqlDriver
import dev.sasikanth.rss.reader.data.repository.BlockedWordsEvaluator
import dev.sasikanth.rss.reader.data.security.SecureStorage
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal const val VAULT_SECRET = "twine_encrypted_webdav_v1"

internal class VaultManager(
  driver: SqlDriver,
  private val storage: SecureStorage,
  blockedWords: BlockedWordsEvaluator? = null,
  private val transport: (String, String, String, String) -> Mailbox = { base, user, password, id ->
    WebDav(base, user, password, id)
  },
) : VaultBackend {
  private val store = VaultStore(driver, blockedWords)
  private val lock = Mutex()
  override val state = MutableStateFlow(VaultStatus(busy = true))

  override fun generate() = VaultCipher.generate()

  override suspend fun isActive() =
    withContext(Dispatchers.IO) {
      try {
        store.active()
      } catch (e: Exception) {
        if (e is CancellationException) throw e
        true
      }
    }

  override suspend fun refresh() =
    withContext(Dispatchers.IO) {
      lock.withLock {
        try {
          val active = store.active()
          val message =
            if (active && store.retry == Long.MAX_VALUE)
              "Automatic sync paused. Reconnect with valid credentials."
            else state.value.message
          state.value = VaultStatus(active, false, message, if (active) store.last else 0)
          active
        } catch (e: Exception) {
          if (e is CancellationException) throw e
          state.value =
            VaultStatus(busy = true, message = "Unable to check local sync status. Restart Twine.")
          true
        }
      }
    }

  private suspend fun secure(action: suspend () -> String?): String? {
    try {
      return action()
    } catch (e: Exception) {
      if (e is CancellationException) throw e
      throw VaultError("Secure storage unavailable. Unlock the keyring and restart Twine.")
    }
  }

  private suspend fun run(
    manual: Boolean = true,
    skipInactive: Boolean = false,
    operation: suspend () -> String,
  ): Boolean =
    withContext(Dispatchers.IO) {
      lock.withLock {
        if (skipInactive && !store.active()) return@withLock true
        if (!manual) {
          if (!store.active()) return@withLock false
          val now = System.currentTimeMillis()
          if (now < store.retry) return@withLock false
          val elapsed = now - store.last
          if (
            elapsed in 0 until 60_000L || (elapsed in 0 until 7_200_000L && store.dirty().isEmpty())
          )
            return@withLock true
        }
        state.value = state.value.copy(busy = true, message = "")
        var message = ""
        try {
          message = operation()
          true
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          message =
            when (e) {
              is VaultError -> e.reason
              is IOException ->
                "Network or WebDAV error. Changes retained. Check the URL and connection."
              else ->
                "Sync stopped. Check local storage, WebDAV, and vault format. Changes retained."
            }
          if (store.active()) {
            val cooldown = (e as? VaultError)?.cooldown ?: 0L
            store.pause(
              if (cooldown == Long.MAX_VALUE) cooldown
              else System.currentTimeMillis() + maxOf(cooldown, 300_000L)
            )
          }
          false
        } finally {
          val active = store.active()
          state.value = VaultStatus(active, false, message, if (active) store.last else 0)
        }
      }
    }

  override suspend fun connect(
    url: String,
    user: String,
    password: String,
    code: String,
    create: Boolean,
  ) {
    run {
      store.checkLocal()
      val active = store.active()
      val cipher = VaultCipher(code)
      if (active && (create || cipher.id != store.vaultId))
        throw VaultError("Use the existing vault code or disconnect first.")
      val protocol = VaultProtocol(store, cipher, transport(url, user, password, cipher.id))
      val saved = Json.encodeToString(listOf(url, user, password, code))
      secure { storage.get(VAULT_SECRET) }
      protocol.verify(create)
      secure {
        storage.put(VAULT_SECRET, saved)
        check(storage.get(VAULT_SECRET) == saved)
        null
      }
      if (!active) store.attach(cipher.id, joining = !create)
      exchange(protocol)
    }
  }

  private suspend fun exchange(protocol: VaultProtocol): String {
    val context = currentCoroutineContext()
    protocol.sync { context.ensureActive() }
    store.success(System.currentTimeMillis())
    return if (store.dirty().isEmpty()) "Sync completed." else "Connected. New changes pending."
  }

  override suspend fun sync(manual: Boolean) =
    run(manual) {
      check(store.active())
      val saved =
        secure { storage.get(VAULT_SECRET) }
          ?: throw VaultError("Unlock secure storage or reconnect with your recovery code.")
      val (url, user, password, code) = Json.decodeFromString<List<String>>(saved)
      val cipher = VaultCipher(code)
      exchange(VaultProtocol(store, cipher, transport(url, user, password, cipher.id)))
    }

  override suspend fun disconnect() {
    run { detach() }
  }

  override suspend fun prepareForLocalReset() = run(skipInactive = true) { detach() }

  private suspend fun detach(): String {
    secure {
      storage.delete(VAULT_SECRET)
      check(storage.get(VAULT_SECRET) == null)
      null
    }
    if (store.active()) store.detach()
    return "Disconnected. Local reading data and remote encrypted files remain."
  }
}
