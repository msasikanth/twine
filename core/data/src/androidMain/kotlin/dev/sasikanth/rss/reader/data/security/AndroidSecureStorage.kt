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

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyPermanentlyInvalidatedException
import android.security.keystore.KeyProperties
import androidx.core.content.edit
import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.util.DispatchersProvider
import java.security.GeneralSecurityException
import java.security.InvalidKeyException
import java.security.KeyStore
import java.security.UnrecoverableKeyException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class AndroidSecureStorage(
  context: Context,
  private val dispatchersProvider: DispatchersProvider,
) : SecureStorage {

  private val mutex = Mutex()
  private val preferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

  override suspend fun get(key: String): String? =
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        val encrypted = preferences.getString(key, null) ?: return@withLock null
        try {
          val secretKey = loadKey() ?: return@withLock null
          AesGcmCipher.decrypt(encrypted, secretKey)
        } catch (e: GeneralSecurityException) {
          Logger.e(e) { "Failed to decrypt value for key=$key" }
          null
        } catch (e: IllegalArgumentException) {
          Logger.e(e) { "Corrupted secure storage payload for key=$key" }
          null
        }
      }
    }

  override suspend fun put(key: String, value: String) {
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        val encrypted = encryptWithRecovery(value)
        val committed = preferences.edit().putString(key, encrypted).commit()
        if (!committed) {
          throw IllegalStateException("Failed to persist value to Android secure storage")
        }
      }
    }
  }

  override suspend fun delete(key: String) {
    withContext(dispatchersProvider.io) {
      mutex.withLock { preferences.edit(commit = true) { remove(key) } }
    }
  }

  private fun encryptWithRecovery(value: String): String {
    return try {
      AesGcmCipher.encrypt(value, getOrCreateKey())
    } catch (e: InvalidKeyException) {
      Logger.w(e) { "AndroidKeyStore key invalidated; regenerating key" }
      deleteKey()
      AesGcmCipher.encrypt(value, generateKey())
    } catch (e: KeyPermanentlyInvalidatedException) {
      Logger.w(e) { "AndroidKeyStore key permanently invalidated; regenerating key" }
      deleteKey()
      AesGcmCipher.encrypt(value, generateKey())
    } catch (e: UnrecoverableKeyException) {
      Logger.w(e) { "AndroidKeyStore key unrecoverable; regenerating key" }
      deleteKey()
      AesGcmCipher.encrypt(value, generateKey())
    }
  }

  private fun getOrCreateKey(): SecretKey {
    return loadKey() ?: generateKey()
  }

  private fun loadKey(): SecretKey? {
    val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
    return keyStore.getKey(KEY_ALIAS, null) as? SecretKey
  }

  private fun generateKey(): SecretKey {
    val keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
    val spec =
      KeyGenParameterSpec.Builder(
          KEY_ALIAS,
          KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
        )
        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
        .setKeySize(256)
        .setRandomizedEncryptionRequired(true)
        .build()
    keyGenerator.init(spec)
    return keyGenerator.generateKey()
  }

  private fun deleteKey() {
    runCatching {
      val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
      if (keyStore.containsAlias(KEY_ALIAS)) {
        keyStore.deleteEntry(KEY_ALIAS)
      }
    }
  }

  private companion object {
    const val ANDROID_KEYSTORE = "AndroidKeyStore"
    const val KEY_ALIAS = "dev.sasikanth.rss.reader.secure_storage_key"
    const val PREFS_NAME = "twine_secure_storage"
  }
}
