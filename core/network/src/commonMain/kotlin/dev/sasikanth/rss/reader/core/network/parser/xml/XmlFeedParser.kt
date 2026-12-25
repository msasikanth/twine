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
package dev.sasikanth.rss.reader.core.network.parser.xml

import co.touchlab.kermit.Logger
import com.fleeksoft.ksoup.nodes.Entities
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.network.utils.toCharIterator
import dev.sasikanth.rss.reader.core.network.utils.toXmlCharIterator
import dev.sasikanth.rss.reader.exceptions.XmlParsingError
import dev.sasikanth.rss.reader.util.DispatchersProvider
import io.ktor.utils.io.ByteReadChannel
import korlibs.io.lang.Charset
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject
import org.kobjects.ktxml.api.XmlPullParserException
import org.kobjects.ktxml.mini.MiniXmlPullParser

@Inject
class XmlFeedParser(
  private val dispatchersProvider: DispatchersProvider,
  private val rssContentParser: RSSContentParser,
  private val atomContentParser: AtomContentParser,
  private val rdfContentParser: RDFContentParser,
  private val platformPageSize: Long,
) {

  suspend fun parse(
    content: ByteReadChannel,
    feedUrl: String,
    charset: Charset,
    fetchYouTubeChannelImage: Boolean = true,
  ): FeedPayload =
    parseCharIterator(
      charIterator = content.toCharIterator(charset, platformPageSize),
      feedUrl = feedUrl,
      fetchYouTubeChannelImage = fetchYouTubeChannelImage,
    )

  suspend fun parseBytes(
    bytes: ByteArray,
    feedUrl: String,
    charset: Charset,
    fetchYouTubeChannelImage: Boolean = true,
  ): FeedPayload =
    parseCharIterator(
      charIterator = bytes.toXmlCharIterator(charset, platformPageSize),
      feedUrl = feedUrl,
      fetchYouTubeChannelImage = fetchYouTubeChannelImage,
    )

  private suspend fun parseCharIterator(
    charIterator: CharIterator,
    feedUrl: String,
    fetchYouTubeChannelImage: Boolean = true,
  ): FeedPayload {
    return try {
      withContext(dispatchersProvider.io) {
        val parser =
          MiniXmlPullParser(
            source = charIterator,
            relaxed = true,
            entityResolver = ::resolveHtmlEntity,
          )

        parser.nextTag()

        return@withContext when (parser.name) {
          RDF_TAG -> rdfContentParser.parse(feedUrl, parser)
          RSS_TAG -> rssContentParser.parse(feedUrl, parser)
          ATOM_TAG ->
            atomContentParser.parse(
              feedUrl = feedUrl,
              parser = parser,
              fetchYouTubeChannelImage = fetchYouTubeChannelImage,
            )
          HTML_TAG -> throw HtmlContentException()
          else -> throw UnsupportedOperationException("Unknown feed type: ${parser.name}")
        }
      }
    } catch (e: XmlPullParserException) {
      Logger.e(throwable = e) { "Failed to parse the feed" }
      throw XmlParsingError(e.stackTraceToString())
    }
  }

  private fun resolveHtmlEntity(name: String): String? = Entities.getByName(name).ifEmpty { null }

  companion object {
    const val RDF_TAG = "rdf:RDF"
    const val RSS_TAG = "rss"
    const val ATOM_TAG = "feed"
    const val HTML_TAG = "html"

    const val RSS_MEDIA_TYPE = "application/rss+xml"
    const val ATOM_MEDIA_TYPE = "application/atom+xml"

    private val htmlTag = Regex("<.+?>")
    private val blankLine = Regex("(?m)^[ \t]*\r?\n")

    internal const val TAG_RSS_CHANNEL = "channel"
    internal const val TAG_ATOM_FEED = "feed"
    internal const val TAG_RSS_ITEM = "item"
    internal const val TAG_ATOM_ENTRY = "entry"

    internal const val TAG_TITLE = "title"
    internal const val TAG_LINK = "link"
    internal const val TAG_GUID = "guid"
    internal const val TAG_ID = "id"
    internal const val TAG_URL = "url"
    internal const val TAG_DESCRIPTION = "description"
    internal const val TAG_ENCLOSURE = "enclosure"
    internal const val TAG_CONTENT_ENCODED = "content:encoded"
    internal const val TAG_CONTENT = "content"
    internal const val TAG_SUMMARY = "summary"
    internal const val TAG_SUBTITLE = "subtitle"
    internal const val TAG_PUB_DATE = "pubDate"
    internal const val TAG_DC_DATE = "dc:date"
    internal const val TAG_PUBLISHED = "published"
    internal const val TAG_UPDATED = "updated"
    internal const val TAG_FEATURED_IMAGE = "featuredImage"
    internal const val TAG_COMMENTS = "comments"
    internal const val TAG_FEED_IMAGE = "image"
    internal const val TAG_AUTHOR = "author"
    internal const val TAG_DC_CREATOR = "dc:creator"
    internal const val TAG_ITUNES_AUTHOR = "itunes:author"
    internal const val TAG_ITUNES_DURATION = "itunes:duration"
    internal const val TAG_NAME = "name"
    internal const val TAG_URI = "uri"
    internal const val TAG_ICON = "icon"
    internal const val TAG_LOGO = "logo"
    internal const val TAG_ITUNES_IMAGE = "itunes:image"
    internal const val TAG_PODCAST_IMAGES = "podcast:images"
    internal const val TAG_GOOGLEPLAY_IMAGE = "googleplay:image"
    internal const val TAG_MEDIA_GROUP = "media:group"
    internal const val TAG_MEDIA_CONTENT = "media:content"
    internal const val TAG_MEDIA_DESCRIPTION = "media:description"
    internal const val TAG_MEDIA_THUMBNAIL = "media:thumbnail"
    internal const val TAG_PODCAST_CHAPTERS = "podcast:chapters"
    internal const val TAG_PSC_CHAPTERS = "psc:chapters"
    internal const val TAG_PSC_CHAPTER = "psc:chapter"

    internal const val ATTR_URL = "url"
    internal const val ATTR_TYPE = "type"
    internal const val ATTR_MEDIUM = "medium"
    internal const val ATTR_SRCSET = "srcset"
    internal const val ATTR_REL = "rel"
    internal const val ATTR_HREF = "href"
    internal const val ATTR_RDF_RESOURCE = "rdf:resource"
    internal const val ATTR_START = "start"
    internal const val ATTR_TITLE = "title"
    internal const val ATTR_IMAGE = "image"
    internal const val ATTR_DURATION = "duration"

    internal const val ATTR_VALUE_ALTERNATE = "alternate"

    fun cleanText(text: String?) = text?.replace(htmlTag, "")?.replace(blankLine, "")?.trim()
  }
}

internal class HtmlContentException : Exception()
