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

import dev.sasikanth.rss.reader.core.model.local.normalizePostAuthors
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.core.network.parser.common.ArticleHtmlParser
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.ATTR_RDF_RESOURCE
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_CONTENT_ENCODED
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_DC_CREATOR
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_DC_DATE
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_DESCRIPTION
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_FEED_IMAGE
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_LINK
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_PUB_DATE
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_RSS_CHANNEL
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_RSS_ITEM
import dev.sasikanth.rss.reader.core.network.parser.xml.XmlFeedParser.Companion.TAG_TITLE
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import me.tatarka.inject.annotations.Inject
import org.kobjects.ktxml.api.EventType
import org.kobjects.ktxml.api.XmlPullParser

@Inject
class RDFContentParser(override val articleHtmlParser: ArticleHtmlParser) : XmlContentParser() {

  override suspend fun parse(feedUrl: String, parser: XmlPullParser): FeedPayload {
    advanceToContainerTag(parser, TAG_RSS_CHANNEL)

    var title: String? = null
    var link: String? = null
    var description: String? = null
    var iconUrl: String? = null

    // Parse channel
    while (parser.next() != EventType.END_TAG) {
      if (parser.eventType != EventType.START_TAG) continue

      when (parser.name) {
        TAG_TITLE -> {
          title = parser.nextText()
        }
        TAG_LINK -> {
          if (link.isNullOrBlank()) {
            link = parser.nextText()
          } else {
            parser.skipSubTree()
          }
        }
        TAG_DESCRIPTION -> {
          description = parser.nextText()
        }
        TAG_FEED_IMAGE -> {
          iconUrl = readFeedIcon(parser)
        }
        else -> parser.skipSubTree()
      }
    }

    val postHostLink = UrlUtils.extractHost(link ?: feedUrl)

    return createFeedPayload(
      name = title,
      description = description,
      icon = iconUrl,
      coverArtUrl = iconUrl,
      homepageLink = link,
      link = feedUrl,
      posts =
        postsFlow(
          parser = parser,
          containerTag = XmlFeedParser.RDF_TAG,
          itemTag = TAG_RSS_ITEM,
          readItem = { readRssItem(it, postHostLink) },
        ),
    )
  }

  private fun readFeedIcon(parser: XmlPullParser): String? {
    parser.require(EventType.START_TAG, parser.namespace, TAG_FEED_IMAGE)
    val link = parser.getAttributeValue(parser.namespace, ATTR_RDF_RESOURCE)
    parser.nextTag()
    parser.require(EventType.END_TAG, parser.namespace, TAG_FEED_IMAGE)
    return link
  }

  private fun readRssItem(parser: XmlPullParser, hostLink: String?): PostPayload? {
    parser.require(EventType.START_TAG, parser.namespace, TAG_RSS_ITEM)

    var title: String? = null
    var link: String? = null
    var rawDescription: String? = null
    var rawContentEncoded: String? = null
    var date: String? = null
    var image: String? = null
    val dcCreators = mutableListOf<String>()

    forEachChildTag(parser, TAG_RSS_ITEM) { name ->
      when {
        name == TAG_TITLE -> {
          title = parser.nextText()
        }
        link.isNullOrBlank() && name == TAG_LINK -> {
          link = parser.nextText()
        }
        name == TAG_DESCRIPTION -> {
          rawDescription = parser.nextText().trimIndent()
        }
        name == TAG_CONTENT_ENCODED -> {
          rawContentEncoded = parser.nextText().trimIndent()
        }
        name == TAG_PUB_DATE || name == TAG_DC_DATE -> {
          date = parser.nextText()
        }
        name == TAG_DC_CREATOR -> {
          readAuthorElement(parser)?.let(dcCreators::add)
        }
        else -> parser.skipSubTree()
      }
    }

    val postContent =
      resolveDeferredPostContent(primaryHtml = rawContentEncoded, secondaryHtml = rawDescription)

    return createPostPayload(
      title = title,
      link = link,
      description = postContent?.textContent,
      rawContent = postContent?.rawContent,
      imageUrl = postContent?.heroImage ?: image,
      audioUrl = null,
      date = date,
      hostLink = hostLink,
      authors = normalizePostAuthors(dcCreators),
    )
  }
}
