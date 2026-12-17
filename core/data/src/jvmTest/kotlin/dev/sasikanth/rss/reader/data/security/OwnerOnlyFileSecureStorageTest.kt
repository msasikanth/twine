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

import dev.sasikanth.rss.reader.util.DispatchersProvider
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermission
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest

class OwnerOnlyFileSecureStorageTest {

  private val tempDir: File = Files.createTempDirectory("twine-secure-storage-test").toFile()

  @OptIn(ExperimentalCoroutinesApi::class)
  private val testDispatchersProvider =
    object : DispatchersProvider {
      override val main: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val io: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val default: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseRead: CoroutineDispatcher = UnconfinedTestDispatcher()
      override val databaseWrite: CoroutineDispatcher = UnconfinedTestDispatcher()
    }

  @AfterTest
  fun cleanup() {
    tempDir.deleteRecursively()
  }

  @Test
  fun putGetOverwriteAndDeletePersistWithOwnerOnlyPermissions() = runTest {
    val file = File(tempDir, "nested/credentials.dat")
    val storage =
      OwnerOnlyFileSecureStorage(file = file, dispatchersProvider = testDispatchersProvider)

    assertNull(storage.get("user_auth_token"))

    storage.put("user_auth_token", "token-1")
    storage.put("user_refresh_token", "refresh-1")
    assertEquals("token-1", storage.get("user_auth_token"))
    assertEquals("refresh-1", storage.get("user_refresh_token"))

    storage.put("user_auth_token", "token-2")
    val reopened =
      OwnerOnlyFileSecureStorage(file = file, dispatchersProvider = testDispatchersProvider)
    assertEquals("token-2", reopened.get("user_auth_token"))
    assertEquals("refresh-1", reopened.get("user_refresh_token"))

    val osName = System.getProperty("os.name").orEmpty().lowercase()
    if (!osName.startsWith("win")) {
      val permissions = Files.getPosixFilePermissions(file.toPath())
      assertEquals(
        setOf(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE),
        permissions,
      )
    }

    reopened.delete("user_auth_token")
    assertNull(reopened.get("user_auth_token"))
    assertEquals("refresh-1", reopened.get("user_refresh_token"))
    assertTrue(file.exists())

    reopened.delete("user_refresh_token")
    assertNull(reopened.get("user_refresh_token"))
    assertFalse(file.exists())
  }
}
