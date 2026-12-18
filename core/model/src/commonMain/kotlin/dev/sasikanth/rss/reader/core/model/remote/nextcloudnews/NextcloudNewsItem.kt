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

package dev.sasikanth.rss.reader.core.model.remote.nextcloudnews

import kotlinx.serialization.Serializable

@Serializable data class NextcloudNewsItemsPayload(val items: List<NextcloudNewsItem> = emptyList())

@Serializable
data class NextcloudNewsItem(
  val id: Long,
  val guid: String = "",
  val guidHash: String = "",
  val url: String? = null,
  val title: String? = null,
  val author: String? = null,
  val pubDate: Long? = null,
  val body: String? = null,
  val enclosureMime: String? = null,
  val enclosureLink: String? = null,
  val mediaThumbnail: String? = null,
  val mediaDescription: String? = null,
  val feedId: Long,
  val unread: Boolean = true,
  val starred: Boolean = false,
  val lastModified: Long = 0L,
  val rtl: Boolean = false,
  val fingerprint: String? = null,
  val contentHash: String? = null,
)
