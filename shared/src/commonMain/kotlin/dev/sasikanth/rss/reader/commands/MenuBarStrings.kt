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

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.blockedWords
import twine.shared.generated.resources.bookmarks
import twine.shared.generated.resources.cdLoadFullArticle
import twine.shared.generated.resources.commandCycleTheme
import twine.shared.generated.resources.commandHideSidebar
import twine.shared.generated.resources.commandPaletteTitle
import twine.shared.generated.resources.commandSeekBackward
import twine.shared.generated.resources.commandSeekForward
import twine.shared.generated.resources.commandShowSidebar
import twine.shared.generated.resources.commandToggleReadStatus
import twine.shared.generated.resources.discoveryTitle
import twine.shared.generated.resources.downloads
import twine.shared.generated.resources.feedHealthTitle
import twine.shared.generated.resources.highlightsTitle
import twine.shared.generated.resources.insights
import twine.shared.generated.resources.keyboardShortcutsAddFeed
import twine.shared.generated.resources.keyboardShortcutsNextPost
import twine.shared.generated.resources.keyboardShortcutsOpenInBrowser
import twine.shared.generated.resources.keyboardShortcutsPreviousPost
import twine.shared.generated.resources.keyboardShortcutsRefresh
import twine.shared.generated.resources.keyboardShortcutsTitle
import twine.shared.generated.resources.keyboardShortcutsToggleBookmark
import twine.shared.generated.resources.menuArticle
import twine.shared.generated.resources.menuCloseWindow
import twine.shared.generated.resources.menuFile
import twine.shared.generated.resources.menuGo
import twine.shared.generated.resources.menuHelp
import twine.shared.generated.resources.menuPlayback
import twine.shared.generated.resources.menuQuit
import twine.shared.generated.resources.menuView
import twine.shared.generated.resources.nowPlayingStop
import twine.shared.generated.resources.pause
import twine.shared.generated.resources.play
import twine.shared.generated.resources.postsSearchHint
import twine.shared.generated.resources.readerFindInArticle
import twine.shared.generated.resources.readerOpenCurrentEpisode
import twine.shared.generated.resources.readerSettings
import twine.shared.generated.resources.screenHome
import twine.shared.generated.resources.settings
import twine.shared.generated.resources.trayAllCaughtUp
import twine.shared.generated.resources.trayHideTwine
import twine.shared.generated.resources.trayQuitTwine
import twine.shared.generated.resources.trayRefreshing
import twine.shared.generated.resources.trayShowTwine
import twine.shared.generated.resources.trayUnreadCount
import twine.shared.generated.resources.trayViewAllUnread

@Immutable
data class AppMenuBarStrings(
  val fileMenu: String,
  val goMenu: String,
  val viewMenu: String,
  val articleMenu: String,
  val playbackMenu: String,
  val helpMenu: String,
  val commandPalette: String,
  val addFeed: String,
  val refreshFeeds: String,
  val settings: String,
  val home: String,
  val search: String,
  val discovery: String,
  val bookmarks: String,
  val highlights: String,
  val downloads: String,
  val insights: String,
  val feedHealth: String,
  val blockedWords: String,
  val showSidebar: String,
  val hideSidebar: String,
  val cycleTheme: String,
  val nextArticle: String,
  val previousArticle: String,
  val toggleBookmark: String,
  val toggleReadStatus: String,
  val openInBrowser: String,
  val readerSettings: String,
  val toggleFullArticle: String,
  val findInArticle: String,
  val play: String,
  val pause: String,
  val seekBackward: String,
  val seekForward: String,
  val openPlayingEpisode: String,
  val stop: String,
  val keyboardShortcuts: String,
  val closeWindow: String,
  val quit: String,
)

@Composable
fun rememberAppMenuBarStrings(): AppMenuBarStrings {
  return AppMenuBarStrings(
    fileMenu = stringResource(Res.string.menuFile),
    goMenu = stringResource(Res.string.menuGo),
    viewMenu = stringResource(Res.string.menuView),
    articleMenu = stringResource(Res.string.menuArticle),
    playbackMenu = stringResource(Res.string.menuPlayback),
    helpMenu = stringResource(Res.string.menuHelp),
    commandPalette = "${stringResource(Res.string.commandPaletteTitle)}…",
    addFeed = "${stringResource(Res.string.keyboardShortcutsAddFeed)}…",
    refreshFeeds = stringResource(Res.string.keyboardShortcutsRefresh),
    settings = stringResource(Res.string.settings),
    home = stringResource(Res.string.screenHome),
    search = stringResource(Res.string.postsSearchHint),
    discovery = stringResource(Res.string.discoveryTitle),
    bookmarks = stringResource(Res.string.bookmarks),
    highlights = stringResource(Res.string.highlightsTitle),
    downloads = stringResource(Res.string.downloads),
    insights = stringResource(Res.string.insights),
    feedHealth = stringResource(Res.string.feedHealthTitle),
    blockedWords = stringResource(Res.string.blockedWords),
    showSidebar = stringResource(Res.string.commandShowSidebar),
    hideSidebar = stringResource(Res.string.commandHideSidebar),
    cycleTheme = stringResource(Res.string.commandCycleTheme),
    nextArticle = stringResource(Res.string.keyboardShortcutsNextPost),
    previousArticle = stringResource(Res.string.keyboardShortcutsPreviousPost),
    toggleBookmark = stringResource(Res.string.keyboardShortcutsToggleBookmark),
    toggleReadStatus = stringResource(Res.string.commandToggleReadStatus),
    openInBrowser = stringResource(Res.string.keyboardShortcutsOpenInBrowser),
    readerSettings = stringResource(Res.string.readerSettings),
    toggleFullArticle = stringResource(Res.string.cdLoadFullArticle),
    findInArticle = "${stringResource(Res.string.readerFindInArticle)}…",
    play = stringResource(Res.string.play),
    pause = stringResource(Res.string.pause),
    seekBackward = stringResource(Res.string.commandSeekBackward),
    seekForward = stringResource(Res.string.commandSeekForward),
    openPlayingEpisode = stringResource(Res.string.readerOpenCurrentEpisode),
    stop = stringResource(Res.string.nowPlayingStop),
    keyboardShortcuts = stringResource(Res.string.keyboardShortcutsTitle),
    closeWindow = stringResource(Res.string.menuCloseWindow),
    quit = stringResource(Res.string.menuQuit),
  )
}

@Immutable
data class AppTrayStrings(
  val showTwine: String,
  val hideTwine: String,
  val unreadSummary: String,
  val viewAllUnread: String,
  val refreshFeeds: String,
  val refreshing: String,
  val play: String,
  val pause: String,
  val stop: String,
  val settings: String,
  val quitTwine: String,
)

@Composable
fun rememberAppTrayStrings(unreadCount: Long): AppTrayStrings {
  val unreadCountInt = unreadCount.coerceIn(0L, Int.MAX_VALUE.toLong()).toInt()
  val unreadSummary =
    if (unreadCountInt > 0) {
      pluralStringResource(Res.plurals.trayUnreadCount, unreadCountInt, unreadCountInt)
    } else {
      stringResource(Res.string.trayAllCaughtUp)
    }

  return AppTrayStrings(
    showTwine = stringResource(Res.string.trayShowTwine),
    hideTwine = stringResource(Res.string.trayHideTwine),
    unreadSummary = unreadSummary,
    viewAllUnread = stringResource(Res.string.trayViewAllUnread),
    refreshFeeds = stringResource(Res.string.keyboardShortcutsRefresh),
    refreshing = stringResource(Res.string.trayRefreshing),
    play = stringResource(Res.string.play),
    pause = stringResource(Res.string.pause),
    stop = stringResource(Res.string.nowPlayingStop),
    settings = stringResource(Res.string.settings),
    quitTwine = stringResource(Res.string.trayQuitTwine),
  )
}
