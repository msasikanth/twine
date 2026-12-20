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

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class NextcloudNewsUser(
  val id: String,
  val displayName: String,
  val email: String,
  val version: String,
)

@Serializable data class NextcloudOcsUserResponse(val ocs: NextcloudOcsEnvelope? = null)

@Serializable data class NextcloudOcsEnvelope(val data: NextcloudOcsUserData? = null)

@Serializable
data class NextcloudOcsUserData(
  val id: String? = null,
  @SerialName("display-name") val displayName: String? = null,
  val email: String? = null,
)
