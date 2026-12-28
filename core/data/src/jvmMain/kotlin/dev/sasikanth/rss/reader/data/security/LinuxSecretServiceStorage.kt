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

package dev.sasikanth.rss.reader.data.security

import co.touchlab.kermit.Logger
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.ptr.PointerByReference
import dev.sasikanth.rss.reader.data.vault.VAULT_SECRET
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class LinuxSecretServiceStorage(
  private val fallback: SecureStorage,
  private val dispatchersProvider: DispatchersProvider,
  private val serviceName: String = DEFAULT_SERVICE_NAME,
) : SecureStorage {

  private val mutex = Mutex()
  private var secretServiceAvailable: Boolean = true
  private var loggedFallbackWarning: Boolean = false

  override suspend fun get(key: String): String? {
    val (handled, value) =
      withContext(dispatchersProvider.io) {
        mutex.withLock {
          if (!secretServiceAvailable) return@withLock false to null
          try {
            val bindings = SecretServiceBindings.instance
            if (bindings == null) {
              markUnavailable("libsecret-1 is not installed")
              return@withLock false to null
            }

            withAttributes(bindings, key) { table ->
              val errorRef = PointerByReference()
              val passwordPtr =
                bindings.libsecret.secret_password_lookupv_sync(
                  bindings.schema,
                  table,
                  null,
                  errorRef,
                )
              val errorPtr = errorRef.value
              if (errorPtr != null) {
                bindings.glib.g_error_free(errorPtr)
                markUnavailable("D-Bus Secret Service lookup failed")
                return@withAttributes false to null
              }

              if (passwordPtr == null) {
                return@withAttributes true to null
              }

              val secret =
                try {
                  passwordPtr.getString(0, "UTF-8")
                } finally {
                  bindings.libsecret.secret_password_free(passwordPtr)
                }
              true to secret
            }
          } catch (t: Throwable) {
            markUnavailable(t.message ?: t::class.simpleName.orEmpty())
            false to null
          }
        }
      }

    check(handled || key != VAULT_SECRET)
    return if (handled) value else fallback.get(key)
  }

  override suspend fun put(key: String, value: String) {
    val handled =
      withContext(dispatchersProvider.io) {
        mutex.withLock {
          if (!secretServiceAvailable) return@withLock false
          try {
            val bindings = SecretServiceBindings.instance
            if (bindings == null) {
              markUnavailable("libsecret-1 is not installed")
              return@withLock false
            }

            withAttributes(bindings, key) { table ->
              val errorRef = PointerByReference()
              val stored =
                bindings.libsecret.secret_password_storev_sync(
                  bindings.schema,
                  table,
                  SECRET_COLLECTION_DEFAULT,
                  "$LABEL_PREFIX$key",
                  value,
                  null,
                  errorRef,
                )
              val errorPtr = errorRef.value
              if (errorPtr != null) {
                bindings.glib.g_error_free(errorPtr)
                markUnavailable("D-Bus Secret Service store failed")
                return@withAttributes false
              }
              stored
            }
          } catch (t: Throwable) {
            markUnavailable(t.message ?: t::class.simpleName.orEmpty())
            false
          }
        }
      }

    if (!handled) {
      check(key != VAULT_SECRET)
      fallback.put(key, value)
    }
  }

  override suspend fun delete(key: String) {
    val handled =
      withContext(dispatchersProvider.io) {
        mutex.withLock {
          if (!secretServiceAvailable) return@withLock false
          try {
            val bindings = SecretServiceBindings.instance
            if (bindings == null) {
              markUnavailable("libsecret-1 is not installed")
              return@withLock false
            }

            withAttributes(bindings, key) { table ->
              val errorRef = PointerByReference()
              bindings.libsecret.secret_password_clearv_sync(bindings.schema, table, null, errorRef)
              val errorPtr = errorRef.value
              if (errorPtr != null) {
                bindings.glib.g_error_free(errorPtr)
                markUnavailable("D-Bus Secret Service clear failed")
                return@withAttributes false
              }
              true
            }
          } catch (t: Throwable) {
            markUnavailable(t.message ?: t::class.simpleName.orEmpty())
            false
          }
        }
      }

    check(handled || key != VAULT_SECRET)
    if (key != VAULT_SECRET) fallback.delete(key)
  }

  private fun markUnavailable(reason: String) {
    secretServiceAvailable = false
    if (!loggedFallbackWarning) {
      loggedFallbackWarning = true
      Logger.w {
        "Secret Service unavailable ($reason); falling back to owner-only file credentials"
      }
    }
  }

  private inline fun <T> withAttributes(
    bindings: SecretServiceBindings,
    account: String,
    block: (Pointer) -> T,
  ): T {
    val serviceKey = cStringMemory(ATTR_SERVICE)
    val serviceVal = cStringMemory(serviceName)
    val accountKey = cStringMemory(ATTR_ACCOUNT)
    val accountVal = cStringMemory(account)
    val table = bindings.glib.g_hash_table_new(bindings.gStrHash, bindings.gStrEqual)
    return try {
      bindings.glib.g_hash_table_insert(table, serviceKey, serviceVal)
      bindings.glib.g_hash_table_insert(table, accountKey, accountVal)
      block(table)
    } finally {
      bindings.glib.g_hash_table_unref(table)
    }
  }

  private fun cStringMemory(value: String): Memory {
    val bytes = value.encodeToByteArray() + 0.toByte()
    return Memory(bytes.size.toLong()).apply { write(0, bytes, 0, bytes.size) }
  }

  class SecretSchemaAttribute : Structure() {
    @JvmField var name: String? = null
    @JvmField var type: Int = 0

    override fun getFieldOrder(): List<String> = listOf("name", "type")
  }

  class SecretSchema : Structure() {
    @JvmField var name: String? = null
    @JvmField var flags: Int = 0
    @JvmField
    @Suppress("UNCHECKED_CAST")
    var attributes: Array<SecretSchemaAttribute> =
      SecretSchemaAttribute().toArray(32) as Array<SecretSchemaAttribute>

    override fun getFieldOrder(): List<String> = listOf("name", "flags", "attributes")
  }

  private interface GLibLib : Library {
    fun g_hash_table_new(hashFunc: Pointer, keyEqualFunc: Pointer): Pointer

    fun g_hash_table_insert(hashTable: Pointer, key: Pointer, value: Pointer)

    fun g_hash_table_unref(hashTable: Pointer)

    fun g_error_free(error: Pointer)
  }

  private interface LibSecretLib : Library {
    fun secret_password_storev_sync(
      schema: SecretSchema,
      attributes: Pointer,
      collection: String?,
      label: String,
      password: String,
      cancellable: Pointer?,
      error: PointerByReference,
    ): Boolean

    fun secret_password_lookupv_sync(
      schema: SecretSchema,
      attributes: Pointer,
      cancellable: Pointer?,
      error: PointerByReference,
    ): Pointer?

    fun secret_password_clearv_sync(
      schema: SecretSchema,
      attributes: Pointer,
      cancellable: Pointer?,
      error: PointerByReference,
    ): Boolean

    fun secret_password_free(password: Pointer)
  }

  private class SecretServiceBindings(
    val glib: GLibLib,
    val libsecret: LibSecretLib,
    val gStrHash: Pointer,
    val gStrEqual: Pointer,
    val schema: SecretSchema,
  ) {
    companion object {
      val instance: SecretServiceBindings? by lazy {
        runCatching {
            val glibNative = NativeLibrary.getInstance("glib-2.0")
            val glib = Native.load("glib-2.0", GLibLib::class.java)
            val libsecret = Native.load("secret-1", LibSecretLib::class.java)
            val gStrHash = glibNative.getFunction("g_str_hash")
            val gStrEqual = glibNative.getFunction("g_str_equal")
            val schema =
              SecretSchema().apply {
                name = SCHEMA_NAME
                flags = SECRET_SCHEMA_NONE
                attributes[0].name = ATTR_SERVICE
                attributes[0].type = SECRET_SCHEMA_ATTRIBUTE_STRING
                attributes[1].name = ATTR_ACCOUNT
                attributes[1].type = SECRET_SCHEMA_ATTRIBUTE_STRING
              }
            SecretServiceBindings(glib, libsecret, gStrHash, gStrEqual, schema)
          }
          .getOrNull()
      }
    }
  }

  private companion object {
    const val DEFAULT_SERVICE_NAME = "dev.sasikanth.rss.reader.credentials"
    const val SCHEMA_NAME = "dev.sasikanth.rss.reader.Credentials"
    const val ATTR_SERVICE = "service"
    const val ATTR_ACCOUNT = "account"
    const val LABEL_PREFIX = "Twine: "
    const val SECRET_COLLECTION_DEFAULT = "default"
    const val SECRET_SCHEMA_NONE = 0
    const val SECRET_SCHEMA_ATTRIBUTE_STRING = 0
  }
}
