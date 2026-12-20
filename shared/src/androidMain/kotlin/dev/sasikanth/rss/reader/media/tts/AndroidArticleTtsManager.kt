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

import android.content.Context
import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.core.network.AudioDownloadHttpClient
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.contentLength
import io.ktor.http.isSuccess
import io.ktor.utils.io.cancel
import io.ktor.utils.io.readAvailable
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

@AppScope
class AndroidArticleTtsManager
internal constructor(
  private val engineInstaller: AndroidTtsEngineModuleInstaller,
  private val audioDownloadHttpClient: AudioDownloadHttpClient,
  private val dispatchersProvider: DispatchersProvider,
  private val modelsRootDir: File,
  private val scope: CoroutineScope,
  private val modelUrl: String = ArticleTtsModelSpec.MODEL_URL,
  private val expectedSha256: String? = ArticleTtsModelSpec.MODEL_SHA256,
) : ArticleTtsManager {

  @Inject
  constructor(
    context: Context,
    engineInstaller: AndroidTtsEngineModuleInstaller,
    audioDownloadHttpClient: AudioDownloadHttpClient,
    dispatchersProvider: DispatchersProvider,
  ) : this(
    engineInstaller = engineInstaller,
    audioDownloadHttpClient = audioDownloadHttpClient,
    dispatchersProvider = dispatchersProvider,
    modelsRootDir = File(context.filesDir, "tts_models"),
    scope = CoroutineScope(SupervisorJob() + dispatchersProvider.io),
  )

  private val modelDir: File
    get() = File(modelsRootDir, ArticleTtsModelSpec.MODEL_ID)

  private val tempArchiveFile: File
    get() = File(modelsRootDir, "${ArticleTtsModelSpec.MODEL_ID}.tar.bz2.part")

  private val stagingDir: File
    get() = File(modelsRootDir, ".${ArticleTtsModelSpec.MODEL_ID}.extracting")

  private val _modelState =
    MutableStateFlow<ArticleTtsModelState>(ArticleTtsModelState.NotDownloaded)
  override val modelState: StateFlow<ArticleTtsModelState> = _modelState.asStateFlow()

  override val isSupported: Boolean = true
  override val availableVoices: List<ArticleTtsVoice> = DefaultSupertonicVoices
  override val modelDisplayName: String = ArticleTtsModelSpec.MODEL_DISPLAY_NAME
  override val estimatedDownloadSizeBytes: Long = ArticleTtsModelSpec.ESTIMATED_DOWNLOAD_BYTES

  private val mutex = Mutex()
  private var downloadJob: Job? = null
  private val beforeDeleteHooks = CopyOnWriteArrayList<() -> Unit>()

  init {
    refreshModelState()
  }

  fun addBeforeDeleteHook(hook: () -> Unit) {
    beforeDeleteHooks.add(hook)
  }

  fun installedModelDir(): File? {
    val dir = modelDir
    if (!dir.isDirectory) return null
    val hasAllFiles =
      ArticleTtsModelSpec.REQUIRED_FILES.all { name ->
        File(dir, name).let { it.exists() && it.isFile }
      }
    return if (hasAllFiles) dir else null
  }

  override fun refreshModelState() {
    if (downloadJob?.isActive == true) return
    val installed = installedModelDir()
    _modelState.value =
      if (engineInstaller.isEngineInstalled() && installed != null) {
        ArticleTtsModelState.Ready(computeDirectorySize(installed))
      } else {
        ArticleTtsModelState.NotDownloaded
      }
  }

  override fun downloadModel() {
    val current = _modelState.value
    if (current is ArticleTtsModelState.Downloading || current is ArticleTtsModelState.Ready) return
    if (downloadJob?.isActive == true) return

    downloadJob =
      scope.launch {
        mutex.withLock {
          val alreadyInstalled = installedModelDir()
          if (engineInstaller.isEngineInstalled() && alreadyInstalled != null) {
            _modelState.value = ArticleTtsModelState.Ready(computeDirectorySize(alreadyInstalled))
            return@withLock
          }

          modelsRootDir.mkdirs()
          cleanupTempFiles()
          _modelState.value =
            ArticleTtsModelState.Downloading(
              downloadedBytes = 0L,
              totalBytes = ArticleTtsModelSpec.ESTIMATED_DOWNLOAD_BYTES,
            )

          try {
            var splitInstalledBytes = 0L
            if (!engineInstaller.isEngineInstalled()) {
              engineInstaller.ensureEngineInstalled { downloaded, total ->
                val safeTotal = total.coerceAtLeast(downloaded)
                splitInstalledBytes = safeTotal
                _modelState.value =
                  ArticleTtsModelState.Downloading(
                    downloadedBytes = downloaded.coerceAtLeast(0L),
                    totalBytes = safeTotal + ArticleTtsModelSpec.ESTIMATED_DOWNLOAD_BYTES,
                  )
              }
            }

            if (installedModelDir() == null) {
              downloadArchive(offsetBytes = splitInstalledBytes)
              val archiveBytes = tempArchiveFile.length()
              val displayTotal = splitInstalledBytes + archiveBytes
              _modelState.value =
                ArticleTtsModelState.Downloading(
                  downloadedBytes = displayTotal,
                  totalBytes = displayTotal.takeIf { it > 0L },
                  isExtracting = true,
                )
              extractArchive()
              val installed = installedModelDir()
              if (installed == null) {
                throw IllegalStateException("Extracted model is missing required files")
              }
              tempArchiveFile.delete()
            }

            val readyDir =
              installedModelDir()
                ?: throw IllegalStateException("Voice model files not found after install")
            _modelState.value = ArticleTtsModelState.Ready(computeDirectorySize(readyDir))
          } catch (e: CancellationException) {
            cleanupTempFiles()
            refreshStateFromDisk()
            throw e
          } catch (e: Exception) {
            Logger.e(e) { "Failed to download article TTS model" }
            cleanupTempFiles()
            _modelState.value = ArticleTtsModelState.Error(e.message)
          }
        }
      }
  }

  override fun cancelDownload() {
    downloadJob?.cancel()
    downloadJob = null
    cleanupTempFiles()
    refreshModelState()
  }

  override suspend fun deleteModel() {
    withContext(dispatchersProvider.io) {
      downloadJob?.cancel()
      downloadJob = null
      mutex.withLock {
        beforeDeleteHooks.forEach { hook ->
          try {
            hook()
          } catch (e: Exception) {
            Logger.e(e) { "TTS before-delete hook failed" }
          }
        }
        cleanupTempFiles()
        if (modelDir.exists()) {
          modelDir.deleteRecursively()
        }
        engineInstaller.uninstallIfSupported()
        _modelState.value = ArticleTtsModelState.NotDownloaded
      }
    }
  }

  private fun refreshStateFromDisk() {
    val installed = installedModelDir()
    _modelState.value =
      if (engineInstaller.isEngineInstalled() && installed != null) {
        ArticleTtsModelState.Ready(computeDirectorySize(installed))
      } else {
        ArticleTtsModelState.NotDownloaded
      }
  }

  private suspend fun downloadArchive(offsetBytes: Long) {
    val targetFile = tempArchiveFile
    val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
    val digest = MessageDigest.getInstance("SHA-256")
    var downloaded = 0L
    var lastEmitMs = 0L

    audioDownloadHttpClient.httpClient.prepareGet(modelUrl).execute { response ->
      if (!response.status.isSuccess()) {
        throw IllegalStateException("HTTP ${response.status.value} downloading voice model")
      }
      val totalBytes = response.contentLength() ?: ArticleTtsModelSpec.ESTIMATED_DOWNLOAD_BYTES
      val combinedTotal = offsetBytes + totalBytes
      val channel = response.bodyAsChannel()
      try {
        FileOutputStream(targetFile).buffered(DOWNLOAD_BUFFER_BYTES).use { output ->
          while (true) {
            coroutineContext.ensureActive()
            val read = channel.readAvailable(buffer)
            if (read == -1) break
            if (read == 0) continue
            digest.update(buffer, 0, read)
            output.write(buffer, 0, read)
            downloaded += read
            val now = System.currentTimeMillis()
            if (now - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
              lastEmitMs = now
              _modelState.value =
                ArticleTtsModelState.Downloading(
                  downloadedBytes = offsetBytes + downloaded,
                  totalBytes = combinedTotal.takeIf { it > 0L },
                )
            }
          }
          output.flush()
        }
      } finally {
        channel.cancel()
      }
    }

    if (expectedSha256 != null) {
      val actualSha256 = digest.digest().joinToString("") { "%02x".format(it) }
      if (!actualSha256.equals(expectedSha256, ignoreCase = true)) {
        throw SecurityException("Voice model checksum mismatch")
      }
    }
  }

  private suspend fun extractArchive() {
    val archiveFile = tempArchiveFile
    val targetStaging = stagingDir
    if (targetStaging.exists()) {
      targetStaging.deleteRecursively()
    }
    targetStaging.mkdirs()

    val canonicalRoot = targetStaging.canonicalFile
    val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)

    BufferedInputStream(FileInputStream(archiveFile), DOWNLOAD_BUFFER_BYTES).use { buffered ->
      BZip2CompressorInputStream(buffered).use { bzip2 ->
        TarArchiveInputStream(bzip2).use { tar ->
          while (true) {
            coroutineContext.ensureActive()
            val entry = tar.nextEntry ?: break
            if (entry.isDirectory) continue

            val relativePath = entry.name.replace('\\', '/').trimStart('/').substringAfter('/', "")
            if (relativePath.isBlank()) continue

            val outFile = File(canonicalRoot, relativePath).canonicalFile
            if (!outFile.path.startsWith(canonicalRoot.path + File.separator)) {
              throw SecurityException("Refusing to extract entry outside target dir: ${entry.name}")
            }

            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).buffered(DOWNLOAD_BUFFER_BYTES).use { out ->
              while (true) {
                coroutineContext.ensureActive()
                val read = tar.read(buffer)
                if (read == -1) break
                out.write(buffer, 0, read)
              }
              out.flush()
            }
          }
        }
      }
    }

    val missing =
      ArticleTtsModelSpec.REQUIRED_FILES.filterNot { name -> File(targetStaging, name).isFile }
    if (missing.isNotEmpty()) {
      throw IllegalStateException("Voice model archive missing files: ${missing.joinToString()}")
    }

    if (modelDir.exists()) {
      modelDir.deleteRecursively()
    }
    if (!targetStaging.renameTo(modelDir)) {
      targetStaging.copyRecursively(modelDir, overwrite = true)
      targetStaging.deleteRecursively()
    }
  }

  private fun cleanupTempFiles() {
    runCatching {
      if (tempArchiveFile.exists()) tempArchiveFile.delete()
      if (stagingDir.exists()) stagingDir.deleteRecursively()
    }
  }

  private fun computeDirectorySize(dir: File): Long {
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
  }

  companion object {
    private const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
    private const val PROGRESS_EMIT_INTERVAL_MS = 150L
  }
}
