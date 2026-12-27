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

package dev.sasikanth.rss.reader.home.ui

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import dev.sasikanth.rss.reader.app.PaneContentAvailability
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost

@Immutable
internal data class HomePaneContext(
  val isFoldablePaneLayout: Boolean = false,
  val isDrawerOpen: Boolean = false,
  val activeReaderPostId: String? = null,
  val canAutoSelectFirstPost: Boolean = false,
  val shortcutsEnabled: Boolean = true,
  val onAutoSelectFirstPost: (Int, ResolvedPost) -> Unit = { _, _ -> },
  val onPostsAvailabilityChange: (PaneContentAvailability) -> Unit = {},
  val onScrollStateChange: (Boolean) -> Unit = {},
  val onReaderExitDecision: (ReaderExitDecision) -> Unit = {},
)

@Immutable
internal data class HomeSyncBannerState(
  val syncError: Exception? = null,
  val onSyncErrorClick: () -> Unit = {},
  val onSyncErrorDismiss: () -> Unit = {},
)

@Immutable
internal data class PostSourceSummary(
  val feedName: String,
  val feedIcon: String,
  val feedHomepageLink: String,
  val showFeedFavIcon: Boolean,
  val postRead: Boolean,
  val postRelativeTimestamp: String,
  val postLink: String,
  val postBookmarked: Boolean,
  val commentsLink: String?,
  val durationMetadata: PostDurationMetadata = PostDurationMetadata.None,
  val postId: String = "",
)

@Immutable
internal data class PostItemActions(
  val onClick: () -> Unit = {},
  val onBookmarkClick: () -> Unit = {},
  val onCommentsClick: () -> Unit = {},
  val onSourceClick: () -> Unit = {},
  val onToggleRead: (updatedReadStatus: Boolean) -> Unit = {},
  val onMarkAboveAsRead: (() -> Unit)? = null,
  val onMarkBelowAsRead: (() -> Unit)? = null,
)
