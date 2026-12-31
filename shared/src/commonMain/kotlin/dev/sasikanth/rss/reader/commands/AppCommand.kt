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

package dev.sasikanth.rss.reader.commands

import androidx.compose.runtime.Immutable

sealed interface AppCommand {
  data object OpenCommandPalette : AppCommand

  data object ShowKeyboardShortcuts : AppCommand

  data object GoHome : AppCommand

  data object GoSearch : AppCommand

  data object GoDiscovery : AppCommand

  data object GoBookmarks : AppCommand

  data object GoHighlights : AppCommand

  data object GoDownloads : AppCommand

  data object GoInsights : AppCommand

  data object GoSettings : AppCommand

  data object OpenFeedHealth : AppCommand

  data object OpenBlockedWords : AppCommand

  data object AddFeed : AppCommand

  data object RefreshFeeds : AppCommand

  data object ToggleSidebar : AppCommand

  data object CycleThemeMode : AppCommand

  data object ToggleEInkMode : AppCommand

  data object ToggleFocusReading : AppCommand

  data object ToggleAudioPlayback : AppCommand

  data object SeekAudioBackward : AppCommand

  data object SeekAudioForward : AppCommand

  data object OpenCurrentlyPlaying : AppCommand

  data class OpenUnreadPost(val postIndex: Int, val postId: String) : AppCommand

  data object StopAudio : AppCommand

  data object ReaderNextPost : AppCommand

  data object ReaderPreviousPost : AppCommand

  data object ReaderToggleBookmark : AppCommand

  data object ReaderToggleRead : AppCommand

  data object ReaderOpenInBrowser : AppCommand

  data object ReaderToggleSettings : AppCommand

  data object ReaderToggleFullArticle : AppCommand

  data object ReaderFindInArticle : AppCommand
}

enum class CommandSource {
  Shortcut,
  MenuBar,
  Palette,
}

enum class AppMenuDestination {
  Home,
  Search,
  Discovery,
  Bookmarks,
  Highlights,
  Downloads,
  Insights,
  Settings,
}

@Immutable
data class AppMenuState(
  val isInMain: Boolean = false,
  val isReaderOpen: Boolean = false,
  val isSideNavigationAvailable: Boolean = false,
  val isSideNavigationExpanded: Boolean = false,
  val selectedDestination: AppMenuDestination? = null,
  val hasActiveAudio: Boolean = false,
  val isAudioPlaying: Boolean = false,
  val audioTitle: String? = null,
  val isCommandPaletteOpen: Boolean = false,
)
