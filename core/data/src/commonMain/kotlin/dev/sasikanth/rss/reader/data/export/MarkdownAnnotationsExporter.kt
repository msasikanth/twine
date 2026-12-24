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

package dev.sasikanth.rss.reader.data.export

import dev.sasikanth.rss.reader.core.model.local.AnnotatedPost
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.decodePostAuthors
import dev.sasikanth.rss.reader.core.model.local.filterDisplayAuthors
import dev.sasikanth.rss.reader.data.repository.AnnotationsRepository
import dev.sasikanth.rss.reader.data.repository.PostContentRepository
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.openFileSaver
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class MarkdownAnnotationsExporter(
  private val annotationsRepository: AnnotationsRepository,
  private val postContentRepository: PostContentRepository,
  private val dispatchersProvider: DispatchersProvider,
) {

  suspend fun formatSinglePost(postId: String, format: MarkdownExportFormat): String? {
    val annotatedPost = annotationsRepository.annotatedPost(postId) ?: return null
    val authors = loadAuthors(annotatedPost)
    return withContext(dispatchersProvider.default) {
      formatPost(annotatedPost = annotatedPost, authors = authors, format = format)
    }
  }

  suspend fun exportSinglePostToFile(postId: String, format: MarkdownExportFormat): Boolean {
    val annotatedPost = annotationsRepository.annotatedPost(postId) ?: return false
    val authors = loadAuthors(annotatedPost)
    val markdown =
      withContext(dispatchersProvider.default) {
        formatPost(annotatedPost = annotatedPost, authors = authors, format = format)
      }
    val suggestedName = sanitizeFilename(annotatedPost.post.title.ifBlank { "highlights" })
    val file =
      withContext(dispatchersProvider.main) {
        FileKit.openFileSaver(
          suggestedName = suggestedName,
          defaultExtension = "md",
          allowedExtensions = setOf("md"),
        )
      } ?: return false
    withContext(dispatchersProvider.io) { file.write(markdown.encodeToByteArray()) }
    return true
  }

  suspend fun exportAllToFile(format: MarkdownExportFormat, asZip: Boolean): Boolean {
    val allPosts = annotationsRepository.allAnnotatedPostsBlocking()
    if (allPosts.isEmpty()) return false
    val postsWithAuthors = allPosts.map { it to loadAuthors(it) }
    val bytes =
      withContext(dispatchersProvider.default) {
        if (asZip) {
          buildZipBytes(posts = postsWithAuthors, format = format)
        } else {
          formatCombined(posts = postsWithAuthors, format = format).encodeToByteArray()
        }
      }
    val extension = if (asZip) "zip" else "md"
    val file =
      withContext(dispatchersProvider.main) {
        FileKit.openFileSaver(
          suggestedName = "twine-highlights",
          defaultExtension = extension,
          allowedExtensions = setOf(extension),
        )
      } ?: return false
    withContext(dispatchersProvider.io) { file.write(bytes) }
    return true
  }

  private suspend fun loadAuthors(annotatedPost: AnnotatedPost): List<String> {
    val content = postContentRepository.postContent(annotatedPost.post.id).firstOrNull()
    return filterDisplayAuthors(decodePostAuthors(content?.authors), annotatedPost.post.feedName)
  }

  companion object {
    private const val MAX_FILENAME_LENGTH = 100
    private val INVALID_FILENAME_CHARS = Regex("""[\\/:*?"<>|\u0000-\u001F\u007F]""")
    private val WHITESPACE_RUN = Regex("""\s+""")

    fun formatPost(
      annotatedPost: AnnotatedPost,
      authors: List<String> = emptyList(),
      format: MarkdownExportFormat = MarkdownExportFormat.Obsidian,
      timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String {
      return when (format) {
        MarkdownExportFormat.Obsidian -> formatObsidian(annotatedPost, authors, timeZone)
        MarkdownExportFormat.Logseq -> formatLogseq(annotatedPost, authors, timeZone)
      }
    }

    fun formatCombined(
      posts: List<Pair<AnnotatedPost, List<String>>>,
      format: MarkdownExportFormat,
      timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): String {
      val separator =
        when (format) {
          MarkdownExportFormat.Obsidian -> "\n\n---\n\n"
          MarkdownExportFormat.Logseq -> "\n\n"
        }
      return posts.joinToString(separator) { (annotatedPost, authors) ->
        formatPost(annotatedPost, authors, format, timeZone)
      }
    }

    fun sanitizeFilename(title: String, fallback: String = "untitled"): String {
      val cleaned =
        title
          .replace(INVALID_FILENAME_CHARS, " ")
          .replace(WHITESPACE_RUN, " ")
          .trim()
          .trim('.')
          .trim()
      val truncated =
        if (cleaned.length > MAX_FILENAME_LENGTH) {
          cleaned.take(MAX_FILENAME_LENGTH).trim().trim('.')
        } else {
          cleaned
        }
      return truncated.ifBlank { fallback }
    }

    fun buildZipBytes(
      posts: List<Pair<AnnotatedPost, List<String>>>,
      format: MarkdownExportFormat,
      timeZone: TimeZone = TimeZone.currentSystemDefault(),
    ): ByteArray {
      val usedNames = mutableSetOf<String>()
      val entries =
        posts.map { (annotatedPost, authors) ->
          val baseName = sanitizeFilename(annotatedPost.post.title)
          var candidate = "$baseName.md"
          var counter = 2
          while (!usedNames.add(candidate.lowercase())) {
            val suffix = "-$counter"
            val trimmedBase =
              if (baseName.length + suffix.length > MAX_FILENAME_LENGTH) {
                baseName.take(MAX_FILENAME_LENGTH - suffix.length).trim().trim('.')
              } else {
                baseName
              }
            candidate = "$trimmedBase$suffix.md"
            counter++
          }
          val markdown = formatPost(annotatedPost, authors, format, timeZone)
          candidate to markdown.encodeToByteArray()
        }
      return SimpleZipWriter.write(entries)
    }

    private fun formatObsidian(
      annotatedPost: AnnotatedPost,
      authors: List<String>,
      timeZone: TimeZone,
    ): String {
      val post = annotatedPost.post
      val title = post.title.ifBlank { post.feedName }.trim()
      val publishedDate = post.date.toLocalDateTime(timeZone).date.toString()

      return buildString {
        appendLine("---")
        appendLine("title: ${yamlQuote(title)}")
        if (post.link.isNotBlank()) {
          appendLine("url: ${yamlQuote(post.link)}")
        }
        if (post.feedName.isNotBlank()) {
          appendLine("feed: ${yamlQuote(post.feedName)}")
        }
        if (authors.isNotEmpty()) {
          appendLine("authors:")
          authors.forEach { author -> appendLine("  - ${yamlQuote(author)}") }
        }
        appendLine("published: $publishedDate")
        appendLine("---")
        appendLine()
        if (post.link.isNotBlank()) {
          append("# [")
          append(title)
          append("](")
          append(post.link)
          append(")")
        } else {
          append("# ")
          append(title)
        }

        val articleNote = annotatedPost.postNote?.note?.trim()
        if (!articleNote.isNullOrEmpty()) {
          append("\n\n")
          append(articleNote)
        }

        if (annotatedPost.highlights.isNotEmpty()) {
          append("\n\n## Highlights")
          annotatedPost.highlights.forEach { highlight ->
            val quoteSource = highlight.markdownQuote.ifBlank { highlight.exactText }.trim()
            append("\n\n")
            append(formatBlockquote(quoteSource))
            val noteText = highlight.note?.trim()
            if (!noteText.isNullOrEmpty()) {
              append("\n\n")
              append(noteText)
            }
          }
        }
      }
    }

    private fun formatLogseq(
      annotatedPost: AnnotatedPost,
      authors: List<String>,
      timeZone: TimeZone,
    ): String {
      val post = annotatedPost.post
      val title = post.title.ifBlank { post.feedName }.trim().replace('\n', ' ')
      val publishedDate = post.date.toLocalDateTime(timeZone).date.toString()

      return buildString {
        appendLine("title:: $title")
        if (post.link.isNotBlank()) {
          appendLine("url:: ${post.link}")
        }
        if (post.feedName.isNotBlank()) {
          appendLine("feed:: ${post.feedName.replace('\n', ' ')}")
        }
        if (authors.isNotEmpty()) {
          appendLine("author:: ${authors.joinToString(", ")}")
        }
        append("published:: [[$publishedDate]]")

        val articleNote = annotatedPost.postNote?.note?.trim()
        val hasHighlights = annotatedPost.highlights.isNotEmpty()
        if (!articleNote.isNullOrEmpty()) {
          append("\n\n")
          append(formatLogseqBullet(articleNote, indent = ""))
          if (hasHighlights) {
            append("\n")
          }
        } else if (hasHighlights) {
          append("\n\n")
        }

        if (hasHighlights) {
          append("- ## Highlights")
          annotatedPost.highlights.forEach { highlight ->
            val quoteSource = highlight.markdownQuote.ifBlank { highlight.exactText }.trim()
            val quotedLines = formatBlockquote(quoteSource).split('\n')
            append("\n  - ")
            append(quotedLines.first())
            quotedLines.drop(1).forEach { line ->
              append("\n    ")
              append(line)
            }
            val noteText = highlight.note?.trim()
            if (!noteText.isNullOrEmpty()) {
              append("\n")
              append(formatLogseqBullet(noteText, indent = "    "))
            }
          }
        }
      }
    }

    private fun formatBlockquote(text: String): String {
      return text.replace("\r\n", "\n").split('\n').joinToString("\n") { line ->
        if (line.isBlank()) ">" else "> $line"
      }
    }

    private fun formatLogseqBullet(text: String, indent: String): String {
      val lines = text.replace("\r\n", "\n").split('\n')
      return buildString {
        append(indent)
        append("- ")
        append(lines.first())
        lines.drop(1).forEach { line ->
          append('\n')
          append(indent)
          append("  ")
          append(line)
        }
      }
    }

    private fun yamlQuote(value: String): String {
      val escaped =
        value
          .replace("\\", "\\\\")
          .replace("\"", "\\\"")
          .replace("\r\n", "\\n")
          .replace("\n", "\\n")
          .replace("\r", "\\n")
          .replace("\t", "\\t")
      return "\"$escaped\""
    }
  }
}

internal object SimpleZipWriter {
  private const val LOCAL_FILE_HEADER_SIG = 0x04034b50
  private const val CENTRAL_DIR_HEADER_SIG = 0x02014b50
  private const val END_OF_CENTRAL_DIR_SIG = 0x06054b50
  private const val VERSION_NEEDED = 20
  private const val UTF8_FLAG = 0x0800
  private const val METHOD_STORED = 0
  private const val DOS_DATE_DEFAULT = 0x0021

  private val CRC32_TABLE: IntArray =
    IntArray(256) { i ->
      var c = i
      repeat(8) { c = if ((c and 1) != 0) -0x12477ce0 xor (c ushr 1) else c ushr 1 }
      c
    }

  fun write(entries: List<Pair<String, ByteArray>>): ByteArray {
    val body = ByteArrayBuffer()
    val centralDir = ByteArrayBuffer()

    for ((name, data) in entries) {
      val nameBytes = name.encodeToByteArray()
      val crc = crc32(data)
      val localOffset = body.size

      body.writeIntLE(LOCAL_FILE_HEADER_SIG)
      body.writeShortLE(VERSION_NEEDED)
      body.writeShortLE(UTF8_FLAG)
      body.writeShortLE(METHOD_STORED)
      body.writeShortLE(0)
      body.writeShortLE(DOS_DATE_DEFAULT)
      body.writeIntLE(crc)
      body.writeIntLE(data.size)
      body.writeIntLE(data.size)
      body.writeShortLE(nameBytes.size)
      body.writeShortLE(0)
      body.writeBytes(nameBytes)
      body.writeBytes(data)

      centralDir.writeIntLE(CENTRAL_DIR_HEADER_SIG)
      centralDir.writeShortLE(VERSION_NEEDED)
      centralDir.writeShortLE(VERSION_NEEDED)
      centralDir.writeShortLE(UTF8_FLAG)
      centralDir.writeShortLE(METHOD_STORED)
      centralDir.writeShortLE(0)
      centralDir.writeShortLE(DOS_DATE_DEFAULT)
      centralDir.writeIntLE(crc)
      centralDir.writeIntLE(data.size)
      centralDir.writeIntLE(data.size)
      centralDir.writeShortLE(nameBytes.size)
      centralDir.writeShortLE(0)
      centralDir.writeShortLE(0)
      centralDir.writeShortLE(0)
      centralDir.writeShortLE(0)
      centralDir.writeIntLE(0)
      centralDir.writeIntLE(localOffset)
      centralDir.writeBytes(nameBytes)
    }

    val cdOffset = body.size
    val cdSize = centralDir.size
    body.writeBytes(centralDir.toByteArray())

    body.writeIntLE(END_OF_CENTRAL_DIR_SIG)
    body.writeShortLE(0)
    body.writeShortLE(0)
    body.writeShortLE(entries.size)
    body.writeShortLE(entries.size)
    body.writeIntLE(cdSize)
    body.writeIntLE(cdOffset)
    body.writeShortLE(0)

    return body.toByteArray()
  }

  internal fun crc32(data: ByteArray): Int {
    var crc = -1
    for (byte in data) {
      crc = CRC32_TABLE[(crc xor (byte.toInt() and 0xFF)) and 0xFF] xor (crc ushr 8)
    }
    return crc xor -1
  }

  private class ByteArrayBuffer(initialCapacity: Int = 256) {
    private var buffer = ByteArray(initialCapacity)
    var size: Int = 0
      private set

    private fun ensureCapacity(extra: Int) {
      val required = size + extra
      if (required <= buffer.size) return
      var nextSize = buffer.size * 2
      while (nextSize < required) {
        nextSize *= 2
      }
      buffer = buffer.copyOf(nextSize)
    }

    fun writeShortLE(value: Int) {
      ensureCapacity(2)
      buffer[size++] = (value and 0xFF).toByte()
      buffer[size++] = ((value ushr 8) and 0xFF).toByte()
    }

    fun writeIntLE(value: Int) {
      ensureCapacity(4)
      buffer[size++] = (value and 0xFF).toByte()
      buffer[size++] = ((value ushr 8) and 0xFF).toByte()
      buffer[size++] = ((value ushr 16) and 0xFF).toByte()
      buffer[size++] = ((value ushr 24) and 0xFF).toByte()
    }

    fun writeBytes(bytes: ByteArray) {
      if (bytes.isEmpty()) return
      ensureCapacity(bytes.size)
      bytes.copyInto(buffer, destinationOffset = size)
      size += bytes.size
    }

    fun toByteArray(): ByteArray = buffer.copyOf(size)
  }
}
