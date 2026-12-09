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
import com.sun.jna.platform.win32.Crypt32Util
import dev.sasikanth.rss.reader.util.DispatchersProvider
import java.io.File
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlin.io.encoding.Base64
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

internal class WindowsDpapiSecureStorage(
  private val file: File,
  private val dispatchersProvider: DispatchersProvider,
) : SecureStorage {

  private val mutex = Mutex()
  private val json = Json { ignoreUnknownKeys = true }

  override suspend fun get(key: String): String? =
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        val encoded = readAll()[key] ?: return@withLock null
        try {
          val protectedBytes = Base64.decode(encoded)
          Crypt32Util.cryptUnprotectData(protectedBytes, ENTROPY, 0, null).decodeToString()
        } catch (e: Exception) {
          Logger.e(e) { "Failed to decrypt Windows DPAPI credential for key=$key" }
          null
        }
      }
    }

  override suspend fun put(key: String, value: String) {
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        val protectedBytes =
          Crypt32Util.cryptProtectData(value.encodeToByteArray(), ENTROPY, 0, null, null)
        val entries = readAll().toMutableMap()
        entries[key] = Base64.encode(protectedBytes)
        writeAll(entries)
      }
    }
  }

  override suspend fun delete(key: String) {
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        val entries = readAll().toMutableMap()
        if (entries.remove(key) != null) {
          if (entries.isEmpty()) {
            file.delete()
          } else {
            writeAll(entries)
          }
        }
      }
    }
  }

  private fun readAll(): Map<String, String> {
    if (!file.exists()) return emptyMap()
    return try {
      val content = file.readText()
      if (content.isBlank()) emptyMap() else json.decodeFromString<Map<String, String>>(content)
    } catch (e: Exception) {
      Logger.e(e) { "Failed to read DPAPI credentials file: ${file.absolutePath}" }
      emptyMap()
    }
  }

  private fun writeAll(entries: Map<String, String>) {
    file.parentFile?.mkdirs()
    val tempFile = File.createTempFile("${file.name}.", ".tmp", file.parentFile)
    try {
      tempFile.writeText(json.encodeToString(entries))
      try {
        Files.move(
          tempFile.toPath(),
          file.toPath(),
          StandardCopyOption.ATOMIC_MOVE,
          StandardCopyOption.REPLACE_EXISTING,
        )
      } catch (_: AtomicMoveNotSupportedException) {
        Files.move(tempFile.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
      }
    } finally {
      if (tempFile.exists()) {
        tempFile.delete()
      }
    }
  }

  private companion object {
    val ENTROPY = "dev.sasikanth.rss.reader.credentials".encodeToByteArray()
  }
}
