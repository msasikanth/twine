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

import bz2.twine_bz_alloc_stream
import bz2.twine_bz_decompress_chunk
import bz2.twine_bz_decompress_end
import bz2.twine_bz_decompress_init
import bz2.twine_bz_free_stream
import bz2.twine_bz_ok
import bz2.twine_bz_stream_end
import kotlin.coroutines.coroutineContext
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.ensureActive
import platform.Foundation.NSData
import platform.Foundation.NSFileHandle
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.fileHandleForReadingAtPath
import platform.Foundation.readDataOfLength
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class)
internal object Bzip2TarExtractor {

  private const val TAR_BLOCK_SIZE = 512
  private const val CHUNK_BYTES = 64 * 1024

  suspend fun extract(archivePath: String, targetDirPath: String) {
    val fileManager = NSFileManager.defaultManager
    fileManager.createDirectoryAtPath(
      path = targetDirPath,
      withIntermediateDirectories = true,
      attributes = null,
      error = null,
    )
    val canonicalRoot = canonicalPath(targetDirPath)
    val handle =
      NSFileHandle.fileHandleForReadingAtPath(archivePath)
        ?: throw IllegalStateException("Cannot open archive for reading: $archivePath")

    val tarState = TarStreamState(canonicalRoot = canonicalRoot, fileManager = fileManager)
    val outBuffer = ByteArray(CHUNK_BYTES)

    try {
      memScoped {
        val bzHandle =
          twine_bz_alloc_stream() ?: throw IllegalStateException("Failed to allocate bzip2 stream")
        val inConsumedVar = alloc<UIntVar>()
        val outProducedVar = alloc<UIntVar>()
        val bzOk = twine_bz_ok()
        val bzStreamEnd = twine_bz_stream_end()
        val initResult = twine_bz_decompress_init(bzHandle)
        if (initResult != bzOk) {
          twine_bz_free_stream(bzHandle)
          throw IllegalStateException("BZ2_bzDecompressInit failed with code $initResult")
        }

        try {
          var streamEnded = false
          while (!streamEnded) {
            coroutineContext.ensureActive()
            val inputData = handle.readDataOfLength(CHUNK_BYTES.toULong())
            val inputLength = inputData.length.toInt()
            if (inputLength == 0) {
              if (!streamEnded) {
                throw IllegalStateException("Unexpected end of bzip2 archive")
              }
              break
            }

            val inputBytes = inputData.toByteArray()
            inputBytes.usePinned { inPinned ->
              var inOffset = 0
              while (inOffset < inputLength && !streamEnded) {
                coroutineContext.ensureActive()
                val rc =
                  outBuffer.usePinned { outPinned ->
                    twine_bz_decompress_chunk(
                      bzHandle,
                      inPinned.addressOf(inOffset),
                      (inputLength - inOffset).toUInt(),
                      inConsumedVar.ptr,
                      outPinned.addressOf(0),
                      outBuffer.size.toUInt(),
                      outProducedVar.ptr,
                    )
                  }
                val consumed = inConsumedVar.value
                val produced = outProducedVar.value
                inOffset += consumed.toInt()
                if (produced > 0u) {
                  tarState.consume(outBuffer, produced.toInt())
                }
                when (rc) {
                  bzOk -> {
                    if (consumed == 0u && produced == 0u) {
                      throw IllegalStateException("bzip2 decompression made no progress")
                    }
                  }
                  bzStreamEnd -> streamEnded = true
                  else -> throw IllegalStateException("BZ2_bzDecompress failed with code $rc")
                }
              }
            }
          }
        } finally {
          tarState.closeCurrentFile()
          twine_bz_decompress_end(bzHandle)
          twine_bz_free_stream(bzHandle)
        }
      }
    } finally {
      handle.closeAndReturnError(null)
    }
  }

  private fun canonicalPath(path: String): String {
    val standardized = NSURL.fileURLWithPath(path).URLByStandardizingPath?.path ?: path
    return standardized.trimEnd('/')
  }

  private fun NSData.toByteArray(): ByteArray {
    val len = length.toInt()
    if (len == 0) return ByteArray(0)
    val bytes = ByteArray(len)
    bytes.usePinned { pinned ->
      memcpy(pinned.addressOf(0), this.bytes?.reinterpret<kotlinx.cinterop.ByteVar>(), length)
    }
    return bytes
  }

  private class TarStreamState(
    private val canonicalRoot: String,
    private val fileManager: NSFileManager,
  ) {
    private val headerBuffer = ByteArray(TAR_BLOCK_SIZE)
    private var headerFilled = 0

    private var currentRemaining = 0L
    private var currentPadding = 0
    private var currentFileHandle: kotlinx.cinterop.CPointer<platform.posix.FILE>? = null
    private var currentEntryType: Byte = 0
    private var pendingSpecialBytes = ArrayList<Byte>()
    private var pendingLongName: String? = null
    private var pendingPaxPath: String? = null

    fun consume(data: ByteArray, length: Int) {
      var offset = 0
      while (offset < length) {
        if (currentRemaining > 0L) {
          val toCopy = minOf(currentRemaining, (length - offset).toLong()).toInt()
          when (currentEntryType) {
            TYPE_GNU_LONGNAME,
            TYPE_PAX_EXTENDED -> {
              for (i in 0 until toCopy) {
                pendingSpecialBytes.add(data[offset + i])
              }
            }
            TYPE_REGULAR,
            TYPE_REGULAR_OLD -> {
              val fp = currentFileHandle
              if (fp != null) {
                data.usePinned { pinned ->
                  val written = fwrite(pinned.addressOf(offset), 1u, toCopy.toULong(), fp).toInt()
                  if (written != toCopy) {
                    throw IllegalStateException("Failed writing extracted tar entry")
                  }
                }
              }
            }
          }
          offset += toCopy
          currentRemaining -= toCopy
          if (currentRemaining == 0L) {
            finishCurrentEntry()
          }
          continue
        }

        if (currentPadding > 0) {
          val skip = minOf(currentPadding, length - offset)
          offset += skip
          currentPadding -= skip
          continue
        }

        val need = TAR_BLOCK_SIZE - headerFilled
        val copy = minOf(need, length - offset)
        data.copyInto(headerBuffer, headerFilled, offset, offset + copy)
        headerFilled += copy
        offset += copy

        if (headerFilled == TAR_BLOCK_SIZE) {
          headerFilled = 0
          processHeader()
        }
      }
    }

    private fun processHeader() {
      if (headerBuffer.all { it == 0.toByte() }) {
        return
      }

      val rawName = pendingPaxPath ?: pendingLongName ?: buildUstarName(headerBuffer)
      pendingPaxPath = null
      pendingLongName = null

      val typeFlag = headerBuffer[156]
      val size = parseOctal(headerBuffer, 124, 12)
      val padding = ((TAR_BLOCK_SIZE - (size % TAR_BLOCK_SIZE)) % TAR_BLOCK_SIZE).toInt()

      currentEntryType = typeFlag
      currentRemaining = size
      currentPadding = padding

      when (typeFlag) {
        TYPE_GNU_LONGNAME,
        TYPE_PAX_EXTENDED -> {
          pendingSpecialBytes.clear()
        }
        TYPE_DIRECTORY -> {
          val outPath = resolveSafeOutputPath(rawName)
          if (outPath != null) {
            fileManager.createDirectoryAtPath(
              path = outPath,
              withIntermediateDirectories = true,
              attributes = null,
              error = null,
            )
          }
          currentRemaining = 0L
          currentPadding = padding
        }
        TYPE_REGULAR,
        TYPE_REGULAR_OLD -> {
          val outPath = resolveSafeOutputPath(rawName)
          if (outPath != null) {
            val parent = outPath.substringBeforeLast('/', "")
            if (parent.isNotEmpty()) {
              fileManager.createDirectoryAtPath(
                path = parent,
                withIntermediateDirectories = true,
                attributes = null,
                error = null,
              )
            }
            currentFileHandle =
              fopen(outPath, "wb") ?: throw IllegalStateException("Failed to create file: $outPath")
            if (size == 0L) {
              closeCurrentFile()
            }
          }
        }
        else -> {
          closeCurrentFile()
        }
      }
    }

    private fun finishCurrentEntry() {
      when (currentEntryType) {
        TYPE_GNU_LONGNAME -> {
          pendingLongName = pendingSpecialBytes.toByteArray().decodeToString().trimEnd('\u0000')
          pendingSpecialBytes.clear()
        }
        TYPE_PAX_EXTENDED -> {
          pendingPaxPath = parsePaxPath(pendingSpecialBytes.toByteArray())
          pendingSpecialBytes.clear()
        }
        TYPE_REGULAR,
        TYPE_REGULAR_OLD -> closeCurrentFile()
      }
      currentEntryType = 0
    }

    fun closeCurrentFile() {
      val fp = currentFileHandle ?: return
      currentFileHandle = null
      fclose(fp)
    }

    private fun resolveSafeOutputPath(entryName: String): String? {
      val normalized = entryName.replace('\\', '/').trimStart('/')
      val relativePath = normalized.substringAfter('/', "")
      if (relativePath.isBlank()) return null

      val segments = relativePath.split('/')
      if (segments.any { it == ".." || it.isEmpty() || it == "." }) {
        if (segments.any { it == ".." }) {
          throw IllegalStateException("Refusing to extract entry outside target dir: $entryName")
        }
      }

      val candidate = canonicalPath("$canonicalRoot/$relativePath")
      if (!candidate.startsWith("$canonicalRoot/")) {
        throw IllegalStateException("Refusing to extract entry outside target dir: $entryName")
      }
      return candidate
    }

    private fun buildUstarName(header: ByteArray): String {
      val name = readCString(header, 0, 100)
      val prefix = readCString(header, 345, 155)
      return if (prefix.isNotEmpty()) "$prefix/$name" else name
    }

    private fun readCString(buffer: ByteArray, offset: Int, maxLength: Int): String {
      var end = offset
      val limit = offset + maxLength
      while (end < limit && buffer[end] != 0.toByte()) {
        end++
      }
      return buffer.decodeToString(offset, end)
    }

    private fun parseOctal(buffer: ByteArray, offset: Int, length: Int): Long {
      var result = 0L
      val end = offset + length
      var i = offset
      while (i < end && (buffer[i] == ' '.code.toByte() || buffer[i] == 0.toByte())) {
        i++
      }
      while (i < end && buffer[i] != 0.toByte() && buffer[i] != ' '.code.toByte()) {
        val digit = buffer[i].toInt() - '0'.code
        if (digit !in 0..7) {
          throw IllegalStateException("Invalid octal size in tar header")
        }
        result = (result shl 3) or digit.toLong()
        i++
      }
      return result
    }

    private fun parsePaxPath(bytes: ByteArray): String? {
      val text = bytes.decodeToString()
      var index = 0
      while (index < text.length) {
        val spaceIdx = text.indexOf(' ', index)
        if (spaceIdx == -1) break
        val len = text.substring(index, spaceIdx).toIntOrNull() ?: break
        val recordEnd = (index + len).coerceAtMost(text.length)
        val record = text.substring(spaceIdx + 1, recordEnd).trimEnd('\n')
        if (record.startsWith("path=")) {
          return record.removePrefix("path=")
        }
        index = recordEnd
      }
      return null
    }
  }

  private const val TYPE_REGULAR: Byte = '0'.code.toByte()
  private const val TYPE_REGULAR_OLD: Byte = 0
  private const val TYPE_DIRECTORY: Byte = '5'.code.toByte()
  private const val TYPE_GNU_LONGNAME: Byte = 'L'.code.toByte()
  private const val TYPE_PAX_EXTENDED: Byte = 'x'.code.toByte()
}
