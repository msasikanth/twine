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

package dev.sasikanth.rss.reader.core.network.nextcloudnews

import io.ktor.resources.Resource
import kotlinx.serialization.Serializable

@Serializable
@Resource("index.php/apps/news/api/v1-3")
class NextcloudNewsApi {

  @Serializable
  @Resource("version")
  class Version(val parent: NextcloudNewsApi = NextcloudNewsApi())

  @Serializable @Resource("status") class Status(val parent: NextcloudNewsApi = NextcloudNewsApi())

  @Serializable
  @Resource("folders")
  class Folders(val parent: NextcloudNewsApi = NextcloudNewsApi())

  @Serializable
  @Resource("folders/{folderId}")
  class Folder(val parent: NextcloudNewsApi = NextcloudNewsApi(), val folderId: Long)

  @Serializable @Resource("feeds") class Feeds(val parent: NextcloudNewsApi = NextcloudNewsApi())

  @Serializable
  @Resource("feeds/{feedId}")
  class Feed(val parent: NextcloudNewsApi = NextcloudNewsApi(), val feedId: Long) {

    @Serializable @Resource("move") class Move(val parent: Feed)

    @Serializable @Resource("rename") class Rename(val parent: Feed)
  }

  @Serializable
  @Resource("items")
  class Items(
    val parent: NextcloudNewsApi = NextcloudNewsApi(),
    val batchSize: Int? = null,
    val offset: Long? = null,
    val type: Int? = null,
    val id: Long? = null,
    val getRead: Boolean? = null,
    val oldestFirst: Boolean? = null,
  )

  @Serializable
  @Resource("items/updated")
  class UpdatedItems(
    val parent: NextcloudNewsApi = NextcloudNewsApi(),
    val lastModified: Long,
    val type: Int = 3,
    val id: Long = 0L,
  )

  @Serializable
  @Resource("items/read/multiple")
  class ReadMultiple(val parent: NextcloudNewsApi = NextcloudNewsApi())

  @Serializable
  @Resource("items/unread/multiple")
  class UnreadMultiple(val parent: NextcloudNewsApi = NextcloudNewsApi())

  @Serializable
  @Resource("items/star/multiple")
  class StarMultiple(val parent: NextcloudNewsApi = NextcloudNewsApi())

  @Serializable
  @Resource("items/unstar/multiple")
  class UnstarMultiple(val parent: NextcloudNewsApi = NextcloudNewsApi())
}

@Serializable @Resource("ocs/v2.php/cloud/user") class NextcloudOcsUser(val format: String = "json")
