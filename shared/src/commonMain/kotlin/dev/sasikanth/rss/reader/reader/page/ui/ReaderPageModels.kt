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

package dev.sasikanth.rss.reader.reader.page.ui

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.ui.geometry.Rect
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.markdown.ActiveFindMatchBounds
import dev.sasikanth.rss.reader.markdown.MarkdownVideo
import dev.sasikanth.rss.reader.markdown.ReaderFindPresentation
import dev.sasikanth.rss.reader.media.tts.ArticleTtsModelState
import dev.sasikanth.rss.reader.media.tts.ArticleTtsVoice
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent

@Immutable
internal data class ArticleTtsState(
  val isSupported: Boolean = false,
  val modelState: ArticleTtsModelState = ArticleTtsModelState.Unsupported,
  val voiceId: Int = 0,
  val voices: List<ArticleTtsVoice> = emptyList(),
  val estimatedDownloadBytes: Long = 0L,
)

@Immutable
internal data class ArticleTtsActions(
  val onListenClick: () -> Unit = {},
  val onDownloadModel: () -> Unit = {},
  val onCancelDownload: () -> Unit = {},
  val onVoiceChange: (Int) -> Unit = {},
)

@Immutable
internal data class ReaderPagePostActions(
  val onBookmarkClick: () -> Unit = {},
  val onCommentsClick: () -> Unit = {},
  val onMarkAsUnread: () -> Unit = {},
  val onTogglePostRead: () -> Unit = {},
  val onOpenWebsite: () -> Unit = {},
  val onImageClick: (ImageClickEvent) -> Unit = {},
  val onWatchVideo: (String) -> Unit = {},
  val onVideoClick: (MarkdownVideo) -> Unit = {},
)

@Immutable
internal data class ReaderPageHostCallbacks(
  val onHeroVisibilityChange: (Boolean) -> Unit = {},
  val onBackdropVisibilityProviderChange: ((() -> Float)?) -> Unit = {},
  val onScrollStateChange: (LazyListState?) -> Unit = {},
  val onContentWidthChange: (androidx.compose.ui.unit.Dp) -> Unit = {},
  val onResolvedCoverArtUrlChange: (String?) -> Unit = {},
  val onFindContextUpdate: (ReaderPageFindContext) -> Unit = {},
  val onAnnotationsContextUpdate: (ReaderPageAnnotationsContext) -> Unit = {},
)

@Immutable
internal data class ReaderSearchAndHighlightState(
  val isFindOpen: Boolean = false,
  val findPresentation: ReaderFindPresentation? = null,
  val findScrollRequest: ReaderFindScrollRequest? = null,
  val latestFindBounds: ActiveFindMatchBounds? = null,
  val highlightScrollRequest: ReaderHighlightScrollRequest? = null,
  val latestJumpHighlightBounds: Triple<String, Float, Float>? = null,
  val lastUsedHighlightColor: HighlightColor = HighlightColor.Amber,
)

@Immutable
internal data class ReaderHighlightActions(
  val onLastUsedColorChange: (HighlightColor) -> Unit = {},
  val onHighlightClick: (PostHighlight, Rect) -> Unit = { _, _ -> },
  val onHighlightCreate: (PostHighlight, Boolean) -> Unit = { _, _ -> },
  val onSelectionFeedback: (String) -> Unit = {},
)
