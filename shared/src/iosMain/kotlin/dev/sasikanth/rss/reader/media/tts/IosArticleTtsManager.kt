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
import kotlin.coroutines.cancellation.CancellationException
import kotlin.coroutines.coroutineContext
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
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
import platform.CoreCrypto.CC_SHA256_CTX
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.CoreCrypto.CC_SHA256_Final
import platform.CoreCrypto.CC_SHA256_Init
import platform.CoreCrypto.CC_SHA256_Update
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSDate
import platform.Foundation.NSDirectoryEnumerationSkipsHiddenFiles
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.timeIntervalSince1970
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite

@OptIn(ExperimentalForeignApi::class)
@AppScope
class IosArticleTtsManager
internal constructor(
  private val audioDownloadHttpClient: AudioDownloadHttpClient,
  private val dispatchersProvider: DispatchersProvider,
  private val modelsRootPath: String,
  private val scope: CoroutineScope,
  private val modelUrl: String = ArticleTtsModelSpec.MODEL_URL,
  private val expectedSha256: String? = ArticleTtsModelSpec.MODEL_SHA256,
) : ArticleTtsManager {

  @Inject
  constructor(
    audioDownloadHttpClient: AudioDownloadHttpClient,
    dispatchersProvider: DispatchersProvider,
  ) : this(
    audioDownloadHttpClient = audioDownloadHttpClient,
    dispatchersProvider = dispatchersProvider,
    modelsRootPath = defaultModelsRootPath(),
    scope = CoroutineScope(SupervisorJob() + dispatchersProvider.io),
  )

  private val fileManager = NSFileManager.defaultManager

  private val modelDirPath: String
    get() = "$modelsRootPath/${ArticleTtsModelSpec.MODEL_ID}"

  private val tempArchivePath: String
    get() = "$modelsRootPath/${ArticleTtsModelSpec.MODEL_ID}.tar.bz2.part"

  private val stagingDirPath: String
    get() = "$modelsRootPath/.${ArticleTtsModelSpec.MODEL_ID}.extracting"

  private val _modelState =
    MutableStateFlow<ArticleTtsModelState>(ArticleTtsModelState.NotDownloaded)
  override val modelState: StateFlow<ArticleTtsModelState> = _modelState.asStateFlow()

  override val isSupported: Boolean = true
  override val availableVoices: List<ArticleTtsVoice> = DefaultSupertonicVoices
  override val modelDisplayName: String = ArticleTtsModelSpec.MODEL_DISPLAY_NAME
  override val estimatedDownloadSizeBytes: Long = ArticleTtsModelSpec.ESTIMATED_DOWNLOAD_BYTES

  private val mutex = Mutex()
  private var downloadJob: Job? = null
  private val beforeDeleteHooks = mutableListOf<() -> Unit>()

  init {
    refreshModelState()
  }

  fun addBeforeDeleteHook(hook: () -> Unit) {
    beforeDeleteHooks.add(hook)
  }

  fun installedModelDirPath(): String? {
    val dir = modelDirPath
    val hasAllFiles =
      ArticleTtsModelSpec.REQUIRED_FILES.all { name -> fileManager.fileExistsAtPath("$dir/$name") }
    return if (hasAllFiles) dir else null
  }

  override fun refreshModelState() {
    if (downloadJob?.isActive == true) return
    val installed = installedModelDirPath()
    _modelState.value =
      if (installed != null) {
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
          if (installedModelDirPath() != null) {
            refreshModelState()
            return@withLock
          }

          ensureModelsRootDir()
          cleanupTempFiles()
          _modelState.value =
            ArticleTtsModelState.Downloading(
              downloadedBytes = 0L,
              totalBytes = ArticleTtsModelSpec.ESTIMATED_DOWNLOAD_BYTES,
            )

          try {
            downloadArchive()
            val totalDownloaded = fileSizeBytes(tempArchivePath)
            _modelState.value =
              ArticleTtsModelState.Downloading(
                downloadedBytes = totalDownloaded,
                totalBytes = totalDownloaded.takeIf { it > 0L },
                isExtracting = true,
              )
            extractArchive()
            val installed = installedModelDirPath()
            if (installed == null) {
              throw IllegalStateException("Extracted model is missing required files")
            }
            excludeFromBackup(modelsRootPath)
            excludeFromBackup(installed)
            fileManager.removeItemAtPath(tempArchivePath, null)
            _modelState.value = ArticleTtsModelState.Ready(computeDirectorySize(installed))
          } catch (e: CancellationException) {
            cleanupTempFiles()
            _modelState.value =
              installedModelDirPath()?.let { ArticleTtsModelState.Ready(computeDirectorySize(it)) }
                ?: ArticleTtsModelState.NotDownloaded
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
        if (fileManager.fileExistsAtPath(modelDirPath)) {
          fileManager.removeItemAtPath(modelDirPath, null)
        }
        _modelState.value = ArticleTtsModelState.NotDownloaded
      }
    }
  }

  private fun ensureModelsRootDir() {
    if (!fileManager.fileExistsAtPath(modelsRootPath)) {
      fileManager.createDirectoryAtPath(
        path = modelsRootPath,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
      )
    }
    excludeFromBackup(modelsRootPath)
  }

  private fun excludeFromBackup(path: String) {
    val url = NSURL.fileURLWithPath(path)
    runCatching {
      url.setResourceValue(value = true, forKey = NSURLIsExcludedFromBackupKey, error = null)
    }
  }

  private suspend fun downloadArchive() {
    val targetPath = tempArchivePath
    val buffer = ByteArray(DOWNLOAD_BUFFER_BYTES)
    var downloaded = 0L
    var lastEmitMs = 0L

    val actualSha256 = memScoped {
      val shaCtx = alloc<CC_SHA256_CTX>()
      CC_SHA256_Init(shaCtx.ptr)

      audioDownloadHttpClient.httpClient.prepareGet(modelUrl).execute { response ->
        if (!response.status.isSuccess()) {
          throw IllegalStateException("HTTP ${response.status.value} downloading voice model")
        }
        val totalBytes = response.contentLength() ?: ArticleTtsModelSpec.ESTIMATED_DOWNLOAD_BYTES
        val channel = response.bodyAsChannel()
        val fp =
          fopen(targetPath, "wb")
            ?: throw IllegalStateException("Failed to open archive destination: $targetPath")
        try {
          while (true) {
            coroutineContext.ensureActive()
            val read = channel.readAvailable(buffer)
            if (read == -1) break
            if (read == 0) continue
            buffer.usePinned { pinned ->
              CC_SHA256_Update(shaCtx.ptr, pinned.addressOf(0), read.toUInt())
              val written = fwrite(pinned.addressOf(0), 1u, read.toULong(), fp).toInt()
              if (written != read) {
                throw IllegalStateException("Failed writing voice model archive")
              }
            }
            downloaded += read
            val nowMs = (NSDate().timeIntervalSince1970 * 1000.0).toLong()
            if (nowMs - lastEmitMs >= PROGRESS_EMIT_INTERVAL_MS) {
              lastEmitMs = nowMs
              _modelState.value =
                ArticleTtsModelState.Downloading(
                  downloadedBytes = downloaded,
                  totalBytes = totalBytes.takeIf { it > 0L },
                )
            }
          }
        } finally {
          fclose(fp)
          channel.cancel()
        }
      }

      val digest = UByteArray(CC_SHA256_DIGEST_LENGTH)
      digest.usePinned { pinned -> CC_SHA256_Final(pinned.addressOf(0).reinterpret(), shaCtx.ptr) }
      digest.toHexString()
    }

    if (expectedSha256 != null && !actualSha256.equals(expectedSha256, ignoreCase = true)) {
      throw IllegalStateException("Voice model checksum mismatch")
    }
  }

  private suspend fun extractArchive() {
    if (fileManager.fileExistsAtPath(stagingDirPath)) {
      fileManager.removeItemAtPath(stagingDirPath, null)
    }

    Bzip2TarExtractor.extract(archivePath = tempArchivePath, targetDirPath = stagingDirPath)

    val missing =
      ArticleTtsModelSpec.REQUIRED_FILES.filterNot { name ->
        fileManager.fileExistsAtPath("$stagingDirPath/$name")
      }
    if (missing.isNotEmpty()) {
      throw IllegalStateException("Voice model archive missing files: ${missing.joinToString()}")
    }

    if (fileManager.fileExistsAtPath(modelDirPath)) {
      fileManager.removeItemAtPath(modelDirPath, null)
    }
    val moved = fileManager.moveItemAtPath(stagingDirPath, modelDirPath, null)
    if (!moved) {
      throw IllegalStateException("Failed to move extracted voice model into place")
    }
  }

  private fun cleanupTempFiles() {
    runCatching {
      if (fileManager.fileExistsAtPath(tempArchivePath)) {
        fileManager.removeItemAtPath(tempArchivePath, null)
      }
      if (fileManager.fileExistsAtPath(stagingDirPath)) {
        fileManager.removeItemAtPath(stagingDirPath, null)
      }
    }
  }

  private fun fileSizeBytes(path: String): Long {
    val attrs = fileManager.attributesOfItemAtPath(path, null) ?: return 0L
    return (attrs[NSFileSize] as? NSNumber)?.longLongValue ?: 0L
  }

  private fun computeDirectorySize(dirPath: String): Long {
    val url = NSURL.fileURLWithPath(dirPath)
    val enumerator =
      fileManager.enumeratorAtURL(
        url = url,
        includingPropertiesForKeys = listOf(NSURLIsExcludedFromBackupKey),
        options = NSDirectoryEnumerationSkipsHiddenFiles,
        errorHandler = null,
      ) ?: return 0L

    var total = 0L
    while (true) {
      val next = enumerator.nextObject() as? NSURL ?: break
      val path = next.path ?: continue
      total += fileSizeBytes(path)
    }
    return total
  }

  private fun UByteArray.toHexString(): String {
    val chars = CharArray(size * 2)
    val hex = "0123456789abcdef"
    for (i in indices) {
      val value = this[i].toInt()
      chars[i * 2] = hex[value ushr 4]
      chars[i * 2 + 1] = hex[value and 0x0F]
    }
    return chars.concatToString()
  }

  companion object {
    private const val DOWNLOAD_BUFFER_BYTES = 64 * 1024
    private const val PROGRESS_EMIT_INTERVAL_MS = 150L

    private fun defaultModelsRootPath(): String {
      val appSupport =
        NSFileManager.defaultManager
          .URLForDirectory(
            directory = NSApplicationSupportDirectory,
            inDomain = NSUserDomainMask,
            appropriateForURL = null,
            create = true,
            error = null,
          )
          ?.path
          .orEmpty()
      return "$appSupport/tts_models"
    }
  }
}
