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

import android.content.Context
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream

private const val WRITER_BUFFER_BYTES = 32 * 1024

class AndroidAudioDownloadStorage(context: Context) : AudioDownloadStorage {

  private val directory = File(context.filesDir, "audio_downloads")

  private fun ensureDirectory(): File {
    if (!directory.exists()) {
      directory.mkdirs()
    }
    return directory
  }

  private fun fileFor(fileName: String): File = File(ensureDirectory(), fileName)

  override fun resolveAbsolutePath(fileName: String): String = fileFor(fileName).absolutePath

  override fun exists(fileName: String): Boolean {
    val file = fileFor(fileName)
    return file.exists() && file.isFile
  }

  override fun fileSize(fileName: String): Long {
    val file = fileFor(fileName)
    return if (file.exists() && file.isFile) file.length() else 0L
  }

  override fun openTempWriter(tempFileName: String): AudioFileWriter {
    val file = fileFor(tempFileName)
    if (file.exists()) {
      file.delete()
    }
    val stream = BufferedOutputStream(FileOutputStream(file), WRITER_BUFFER_BYTES)
    return object : AudioFileWriter {
      override fun write(bytes: ByteArray, length: Int) {
        if (length > 0) {
          stream.write(bytes, 0, length)
        }
      }

      override fun flush() {
        stream.flush()
      }

      override fun close() {
        stream.close()
      }
    }
  }

  override fun moveTempToFinal(tempFileName: String, finalFileName: String): Boolean {
    val tempFile = fileFor(tempFileName)
    if (!tempFile.exists()) return false
    val finalFile = fileFor(finalFileName)
    if (finalFile.exists()) {
      finalFile.delete()
    }
    if (tempFile.renameTo(finalFile)) {
      return true
    }
    return runCatching {
        tempFile.copyTo(finalFile, overwrite = true)
        tempFile.delete()
        true
      }
      .getOrDefault(false)
  }

  override fun delete(fileName: String): Boolean {
    val file = fileFor(fileName)
    return if (file.exists()) file.delete() else false
  }

  override fun listFileNames(): List<String> {
    if (!directory.exists()) return emptyList()
    return directory.listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()
  }

  override fun clearAll() {
    if (!directory.exists()) return
    directory.listFiles()?.forEach { file ->
      if (file.isFile) {
        file.delete()
      }
    }
  }
}
