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
package dev.sasikanth.rss.reader.data.utils

import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.util.nameBasedUuidOf

object PostIdentityResolver {

  fun resolveIds(feedLink: String, posts: List<PostPayload>): List<String> {
    if (posts.isEmpty()) return emptyList()
    return posts.map { post -> resolveId(feedLink, post) }
  }

  fun resolveId(feedLink: String, post: PostPayload): String {
    val cleanLink = post.link.trim()
    if (cleanLink.isNotEmpty()) {
      return nameBasedUuidOf(cleanLink).toString()
    }
    val cleanGuid = post.guid?.trim()?.ifBlank { null }
    if (cleanGuid != null) {
      return nameBasedUuidOf("$feedLink#$cleanGuid").toString()
    }
    return nameBasedUuidOf("$feedLink#${post.title}#${post.date}").toString()
  }
}
