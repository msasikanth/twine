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

package dev.sasikanth.rss.reader.media.tts

import dev.sasikanth.rss.reader.core.network.AudioDownloadHttpClient
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream

class JvmArticleTtsManagerTest {

  @Test
  fun downloadModelSucceedsWhenSha256Matches() = runBlocking {
    val archiveBytes = createModelArchive()
    val expectedHash = sha256Hex(archiveBytes)
    val tempDir = Files.createTempDirectory("twine-tts-ok-").toFile()
    val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val manager =
      JvmArticleTtsManager(
        audioDownloadHttpClient = mockClient(archiveBytes),
        dispatchersProvider = testDispatchers(Dispatchers.IO),
        modelsRootDir = tempDir,
        scope = managerScope,
        modelUrl = "https://example.invalid/model.tar.bz2",
        expectedSha256 = expectedHash,
      )

    try {
      manager.downloadModel()
      val finalState =
        withTimeout(5_000L) {
          manager.modelState.first {
            it is ArticleTtsModelState.Ready || it is ArticleTtsModelState.Error
          }
        }

      assertIs<ArticleTtsModelState.Ready>(finalState)
      assertNotNull(manager.installedModelDir())
      assertEquals(0, tempDir.listFiles()?.count { it.name.endsWith(".part") })
    } finally {
      managerScope.cancel()
      tempDir.deleteRecursively()
    }
  }

  @Test
  fun downloadModelRejectsChecksumMismatchAndCleansUp() = runBlocking {
    val archiveBytes = createModelArchive()
    val tempDir = Files.createTempDirectory("twine-tts-bad-").toFile()
    val managerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val manager =
      JvmArticleTtsManager(
        audioDownloadHttpClient = mockClient(archiveBytes),
        dispatchersProvider = testDispatchers(Dispatchers.IO),
        modelsRootDir = tempDir,
        scope = managerScope,
        modelUrl = "https://example.invalid/model.tar.bz2",
        expectedSha256 = "0".repeat(64),
      )

    try {
      manager.downloadModel()
      val finalState =
        withTimeout(5_000L) {
          manager.modelState.first {
            it is ArticleTtsModelState.Ready || it is ArticleTtsModelState.Error
          }
        }

      val state = assertIs<ArticleTtsModelState.Error>(finalState)
      assertEquals("Voice model checksum mismatch", state.message)
      assertFalse(File(tempDir, ArticleTtsModelSpec.MODEL_ID).exists())
      assertEquals(0, tempDir.listFiles()?.count { it.name.endsWith(".part") })
    } finally {
      managerScope.cancel()
      tempDir.deleteRecursively()
    }
  }

  private fun mockClient(payload: ByteArray): AudioDownloadHttpClient {
    val engine = MockEngine {
      respond(
        content = payload,
        status = HttpStatusCode.OK,
        headers = headersOf(HttpHeaders.ContentLength, payload.size.toString()),
      )
    }
    return AudioDownloadHttpClient(HttpClient(engine))
  }

  private fun createModelArchive(): ByteArray {
    val output = ByteArrayOutputStream()
    BZip2CompressorOutputStream(output).use { bzip2 ->
      TarArchiveOutputStream(bzip2).use { tar ->
        ArticleTtsModelSpec.REQUIRED_FILES.forEach { fileName ->
          val content = "stub-$fileName".toByteArray()
          val entry = TarArchiveEntry("model-root/$fileName").apply { size = content.size.toLong() }
          tar.putArchiveEntry(entry)
          tar.write(content)
          tar.closeArchiveEntry()
        }
        tar.finish()
      }
    }
    return output.toByteArray()
  }

  private fun sha256Hex(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

  private fun testDispatchers(dispatcher: CoroutineDispatcher): DispatchersProvider =
    object : DispatchersProvider {
      override val io: CoroutineDispatcher = dispatcher
      override val main: CoroutineDispatcher = dispatcher
      override val databaseRead: CoroutineDispatcher = dispatcher
      override val databaseWrite: CoroutineDispatcher = dispatcher
      override val default: CoroutineDispatcher = dispatcher
    }
}
