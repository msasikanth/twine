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

@Serializable
data class NextcloudNewsFeedsPayload(
  val feeds: List<NextcloudNewsFeed> = emptyList(),
  val starredCount: Int = 0,
  val newestItemId: Long? = null,
)

@Serializable
data class NextcloudNewsFeed(
  val id: Long,
  val url: String,
  val title: String? = null,
  val faviconLink: String? = null,
  val added: Long? = null,
  val nextUpdateTime: Long? = null,
  val folderId: Long? = null,
  val unreadCount: Int? = null,
  val link: String? = null,
  val pinned: Boolean = false,
  val updateErrorCount: Int = 0,
  val lastUpdateError: String? = null,
)
