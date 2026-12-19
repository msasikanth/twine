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

package dev.sasikanth.rss.reader.data.audio

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSFileSize
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.NSURLIsExcludedFromBackupKey
import platform.Foundation.NSUserDomainMask
import platform.Foundation.numberWithBool
import platform.posix.fclose
import platform.posix.fflush
import platform.posix.fopen
import platform.posix.fwrite

@OptIn(ExperimentalForeignApi::class)
class IosAudioDownloadStorage : AudioDownloadStorage {

  private val fileManager = NSFileManager.defaultManager

  private fun ensureDirectoryUrl(): NSURL {
    val baseUrl =
      requireNotNull(
        fileManager.URLForDirectory(
          directory = NSApplicationSupportDirectory,
          inDomain = NSUserDomainMask,
          appropriateForURL = null,
          create = true,
          error = null,
        )
      )
    val dirUrl = requireNotNull(baseUrl.URLByAppendingPathComponent("audio_downloads", true))
    val path = dirUrl.path.orEmpty()
    if (!fileManager.fileExistsAtPath(path)) {
      fileManager.createDirectoryAtURL(
        url = dirUrl,
        withIntermediateDirectories = true,
        attributes = null,
        error = null,
      )
    }
    excludeFromBackup(dirUrl)
    return dirUrl
  }

  private fun fileUrl(fileName: String): NSURL =
    requireNotNull(ensureDirectoryUrl().URLByAppendingPathComponent(fileName, false))

  private fun excludeFromBackup(url: NSURL) {
    url.setResourceValue(
      value = NSNumber.numberWithBool(true),
      forKey = NSURLIsExcludedFromBackupKey,
      error = null,
    )
  }

  override fun resolveAbsolutePath(fileName: String): String = fileUrl(fileName).path.orEmpty()

  override fun exists(fileName: String): Boolean {
    val path = resolveAbsolutePath(fileName)
    return path.isNotEmpty() && fileManager.fileExistsAtPath(path)
  }

  override fun fileSize(fileName: String): Long {
    val path = resolveAbsolutePath(fileName)
    if (path.isEmpty() || !fileManager.fileExistsAtPath(path)) return 0L
    val attrs = fileManager.attributesOfItemAtPath(path, error = null) ?: return 0L
    return (attrs[NSFileSize] as? NSNumber)?.longLongValue ?: 0L
  }

  override fun openTempWriter(tempFileName: String): AudioFileWriter {
    val path = resolveAbsolutePath(tempFileName)
    if (fileManager.fileExistsAtPath(path)) {
      fileManager.removeItemAtPath(path, error = null)
    }
    val file =
      fopen(path, "wb")
        ?: throw IllegalStateException("Failed to open temp audio file for writing: $path")
    return object : AudioFileWriter {
      private var closed = false

      override fun write(bytes: ByteArray, length: Int) {
        if (length <= 0) return
        bytes.usePinned { pinned ->
          val written = fwrite(pinned.addressOf(0), 1u, length.toULong(), file)
          if (written != length.toULong()) {
            throw IllegalStateException("Short write to audio file: $written of $length bytes")
          }
        }
      }

      override fun flush() {
        if (!closed) {
          fflush(file)
        }
      }

      override fun close() {
        if (!closed) {
          closed = true
          fflush(file)
          fclose(file)
        }
      }
    }
  }

  override fun moveTempToFinal(tempFileName: String, finalFileName: String): Boolean {
    val tempUrl = fileUrl(tempFileName)
    val tempPath = tempUrl.path ?: return false
    if (!fileManager.fileExistsAtPath(tempPath)) return false

    val finalUrl = fileUrl(finalFileName)
    val finalPath = finalUrl.path ?: return false
    if (fileManager.fileExistsAtPath(finalPath)) {
      fileManager.removeItemAtURL(finalUrl, error = null)
    }
    val moved = fileManager.moveItemAtURL(srcURL = tempUrl, toURL = finalUrl, error = null)
    if (moved) {
      excludeFromBackup(finalUrl)
    }
    return moved
  }

  override fun delete(fileName: String): Boolean {
    val path = resolveAbsolutePath(fileName)
    if (path.isEmpty() || !fileManager.fileExistsAtPath(path)) return false
    return fileManager.removeItemAtPath(path, error = null)
  }

  override fun listFileNames(): List<String> {
    val path = ensureDirectoryUrl().path ?: return emptyList()
    val items = fileManager.contentsOfDirectoryAtPath(path, error = null) ?: return emptyList()
    return items.mapNotNull { it as? String }
  }

  override fun clearAll() {
    val dirUrl = ensureDirectoryUrl()
    listFileNames().forEach { name ->
      val url = dirUrl.URLByAppendingPathComponent(name, false) ?: return@forEach
      fileManager.removeItemAtURL(url, error = null)
    }
  }
}
