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

package dev.sasikanth.rss.reader.reader

import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AppFont
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration

sealed interface ReaderEvent {

  data class TogglePostBookmark(val postId: String, val currentBookmarkStatus: Boolean) :
    ReaderEvent

  data class PostPageChanged(val postIndex: Int, val post: ResolvedPost) : ReaderEvent

  data class ShowPanelContent(val panelContent: ReaderPanelContent) : ReaderEvent

  data object CollapsePanel : ReaderEvent

  data class UpdateReaderFont(val font: AppFont?) : ReaderEvent

  data class UpdateThemeVariant(val themeVariant: ThemeVariant) : ReaderEvent

  data class UpdateFontScaleFactor(val fontScaleFactor: Float) : ReaderEvent

  data class UpdateFontLineHeightFactor(val fontLineHeightFactor: Float) : ReaderEvent

  data class ToggleFocusReading(val enabled: Boolean) : ReaderEvent

  data object MarkOpenPaywallDone : ReaderEvent

  data object OnInitialTransitionSettled : ReaderEvent

  data object OnUserInteracted : ReaderEvent

  data class OnMarkAsUnread(val postId: String) : ReaderEvent

  data class TogglePostReadStatus(val postId: String, val currentReadStatus: Boolean) : ReaderEvent

  data class UpdateAudioSeekForwardDuration(val duration: AudioSeekDuration) : ReaderEvent

  data class UpdateAudioSeekBackwardDuration(val duration: AudioSeekDuration) : ReaderEvent

  data object DownloadArticleTtsModel : ReaderEvent

  data object CancelArticleTtsModelDownload : ReaderEvent

  data class UpdateArticleTtsVoice(val voiceId: Int) : ReaderEvent

  data class UpdateLastUsedHighlightColor(val color: HighlightColor) : ReaderEvent

  data class UpdateMarkdownExportFormat(val format: MarkdownExportFormat) : ReaderEvent
}
