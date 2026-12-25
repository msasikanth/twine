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

package dev.sasikanth.rss.reader.core.network.utils

import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.readAvailable
import io.ktor.utils.io.readBuffer
import korlibs.io.lang.Charset
import korlibs.io.lang.Charsets
import kotlinx.io.Buffer
import kotlinx.io.readByteArray

private val ENCODING_REGEX = """<?xml.*encoding=["']([^"']+)["'].*?>""".toRegex()

internal const val MAX_FEED_RESPONSE_BYTES = 20L * 1024L * 1024L

internal class ResponseTooLargeException(message: String) : UnsupportedOperationException(message)

internal suspend fun ByteReadChannel.readBytesWithLimit(
  maxBytes: Long = MAX_FEED_RESPONSE_BYTES
): ByteArray {
  val buffer = Buffer()
  val chunk = ByteArray(16 * 1024)
  var totalRead = 0L

  while (!isClosedForRead) {
    val read = readAvailable(chunk, 0, chunk.size)
    if (read < 0) break
    if (read == 0) continue

    totalRead += read
    if (totalRead > maxBytes) {
      throw ResponseTooLargeException("Feed response exceeded maximum size of $maxBytes bytes")
    }
    buffer.write(chunk, 0, read)
  }

  return buffer.readByteArray()
}

internal suspend fun ByteReadChannel.toCharIterator(
  charset: Charset,
  platformPageSize: Long,
): CharIterator {
  val bytes = readBuffer().readByteArray()
  return bytes.toXmlCharIterator(charset, platformPageSize)
}

internal fun ByteArray.toXmlCharIterator(charset: Charset, platformPageSize: Long): CharIterator {
  val firstChunkSize = minOf(size, platformPageSize.toInt())
  val encodingContent = buildString {
    Charsets.UTF8.decode(this, this@toXmlCharIterator, 0, firstChunkSize)
  }
  val encodingCharset = findEncodingCharset(encodingContent, charset)

  val decoded = buildString(size) { encodingCharset.decode(this, this@toXmlCharIterator) }
  val normalized =
    if (decoded.contains("&acirc;&#128;")) {
      decoded.replace("&acirc;&#128;&#148;", "&ndash;").replace("&acirc;&#128;&#153;", "&apos;")
    } else {
      decoded
    }

  val finalXml =
    if (normalized.startsWith("\uFEFF")) {
      normalized.substring(1)
    } else {
      normalized
    }

  return finalXml.iterator()
}

internal fun findEncodingCharset(encodingContent: String, fallbackCharset: Charset) =
  (ENCODING_REGEX.find(encodingContent)?.groupValues?.get(1)?.let { encoding ->
    try {
      Charset.forName(encoding)
    } catch (e: Exception) {
      null
    }
  } ?: fallbackCharset)
