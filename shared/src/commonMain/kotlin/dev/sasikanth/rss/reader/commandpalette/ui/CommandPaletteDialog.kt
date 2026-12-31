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

package dev.sasikanth.rss.reader.commandpalette.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.sasikanth.rss.reader.commandpalette.CommandPaletteDataState
import dev.sasikanth.rss.reader.commandpalette.CommandPaletteEntry
import dev.sasikanth.rss.reader.commandpalette.CommandPaletteSection
import dev.sasikanth.rss.reader.commandpalette.filterCommandPaletteEntries
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.AppMenuState
import dev.sasikanth.rss.reader.components.DesktopScrollbarContentEndPadding
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.SavedSearch
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupIconGrid
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.ArticleShortcut
import dev.sasikanth.rss.reader.resources.icons.Bookmark
import dev.sasikanth.rss.reader.resources.icons.Changelog
import dev.sasikanth.rss.reader.resources.icons.CheckCircle
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.DataUsageRoundedFilled
import dev.sasikanth.rss.reader.resources.icons.Download
import dev.sasikanth.rss.reader.resources.icons.FilterList
import dev.sasikanth.rss.reader.resources.icons.Forward30
import dev.sasikanth.rss.reader.resources.icons.Home
import dev.sasikanth.rss.reader.resources.icons.LightAndDarkMode
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.MonitorHeart
import dev.sasikanth.rss.reader.resources.icons.Newsstand
import dev.sasikanth.rss.reader.resources.icons.Notes
import dev.sasikanth.rss.reader.resources.icons.OpenBrowser
import dev.sasikanth.rss.reader.resources.icons.Pause
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.Replay30
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.Settings
import dev.sasikanth.rss.reader.resources.icons.Stop
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Visibility
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingBorderInnerShadow
import dev.sasikanth.rss.reader.ui.floatingBorderOuterShadow
import dev.sasikanth.rss.reader.utils.SuppressShortcuts
import dev.sasikanth.rss.reader.utils.formatPrimaryShiftShortcut
import dev.sasikanth.rss.reader.utils.formatPrimaryShortcut
import dev.sasikanth.rss.reader.utils.matchesPrimaryShortcut
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.blockedWords
import twine.shared.generated.resources.bookmarks
import twine.shared.generated.resources.cdLoadFullArticle
import twine.shared.generated.resources.commandCycleTheme
import twine.shared.generated.resources.commandHideSidebar
import twine.shared.generated.resources.commandPaletteClear
import twine.shared.generated.resources.commandPaletteEmpty
import twine.shared.generated.resources.commandPalettePlaceholder
import twine.shared.generated.resources.commandPaletteSectionActions
import twine.shared.generated.resources.commandPaletteSectionDestinations
import twine.shared.generated.resources.commandPaletteSectionFeeds
import twine.shared.generated.resources.commandPaletteSectionGroups
import twine.shared.generated.resources.commandPaletteSectionSavedSearches
import twine.shared.generated.resources.commandSeekBackward
import twine.shared.generated.resources.commandSeekForward
import twine.shared.generated.resources.commandShowSidebar
import twine.shared.generated.resources.commandToggleEInkMode
import twine.shared.generated.resources.commandToggleFocusReading
import twine.shared.generated.resources.commandToggleReadStatus
import twine.shared.generated.resources.discoveryTitle
import twine.shared.generated.resources.downloads
import twine.shared.generated.resources.feedHealthTitle
import twine.shared.generated.resources.highlightsTitle
import twine.shared.generated.resources.insights
import twine.shared.generated.resources.keyboardShortcutsAddFeed
import twine.shared.generated.resources.keyboardShortcutsOpenInBrowser
import twine.shared.generated.resources.keyboardShortcutsRefresh
import twine.shared.generated.resources.keyboardShortcutsTitle
import twine.shared.generated.resources.keyboardShortcutsToggleBookmark
import twine.shared.generated.resources.nowPlayingStop
import twine.shared.generated.resources.pause
import twine.shared.generated.resources.play
import twine.shared.generated.resources.postsSearchHint
import twine.shared.generated.resources.readerFindInArticle
import twine.shared.generated.resources.readerOpenCurrentEpisode
import twine.shared.generated.resources.readerSettings
import twine.shared.generated.resources.screenHome
import twine.shared.generated.resources.settings

@Composable
internal fun CommandPaletteDialog(
  dataState: CommandPaletteDataState,
  menuState: AppMenuState,
  onCommandSelect: (AppCommand) -> Unit,
  onSourceSelect: (Source) -> Unit,
  onSavedSearchSelect: (SavedSearch) -> Unit,
  onDismiss: () -> Unit,
  onToggleCommandPalette: () -> Unit = onDismiss,
) {
  val staticEntries = rememberStaticCommandPaletteEntries(menuState)
  val allEntries =
    remember(staticEntries, dataState) {
      buildList(
        staticEntries.size +
          dataState.savedSearches.size +
          dataState.groups.size +
          dataState.feeds.size
      ) {
        addAll(staticEntries)
        dataState.savedSearches.forEach { add(CommandPaletteEntry.SavedSearchEntry(it)) }
        dataState.groups.forEach { add(CommandPaletteEntry.FeedGroupEntry(it)) }
        dataState.feeds.forEach { add(CommandPaletteEntry.FeedEntry(it)) }
      }
    }

  val queryState = rememberTextFieldState()
  val query = queryState.text.toString()
  val sectionGroups =
    remember(query, allEntries) { filterCommandPaletteEntries(query = query, entries = allEntries) }
  val flatEntries = remember(sectionGroups) { sectionGroups.flatMap { group -> group.entries } }
  val entryListIndices =
    remember(sectionGroups) {
      buildList {
        var listIndex = 0
        sectionGroups.forEach { group ->
          listIndex++ // section header item
          repeat(group.entries.size) {
            add(listIndex)
            listIndex++
          }
        }
      }
    }

  var selectedIndex by remember { mutableIntStateOf(0) }
  LaunchedEffect(flatEntries) { selectedIndex = 0 }

  val listState = rememberLazyListState()
  val focusRequester = remember { FocusRequester() }

  LaunchedEffect(Unit) { focusRequester.requestFocus() }

  LaunchedEffect(selectedIndex, entryListIndices) {
    val targetListIndex = entryListIndices.getOrNull(selectedIndex) ?: return@LaunchedEffect
    val visibleItems = listState.layoutInfo.visibleItemsInfo
    val visibleItem = visibleItems.firstOrNull { it.index == targetListIndex }
    val isFullyVisible =
      visibleItem != null &&
        visibleItem.offset >= listState.layoutInfo.viewportStartOffset &&
        visibleItem.offset + visibleItem.size <= listState.layoutInfo.viewportEndOffset
    if (!isFullyVisible) {
      listState.scrollToItem(targetListIndex)
    }
  }

  val executeEntry: (CommandPaletteEntry) -> Unit = { entry ->
    when (entry) {
      is CommandPaletteEntry.Destination -> onCommandSelect(entry.command)
      is CommandPaletteEntry.Action -> onCommandSelect(entry.command)
      is CommandPaletteEntry.SavedSearchEntry -> onSavedSearchSelect(entry.savedSearch)
      is CommandPaletteEntry.FeedGroupEntry -> onSourceSelect(entry.group)
      is CommandPaletteEntry.FeedEntry -> onSourceSelect(entry.feed)
    }
  }

  val colorScheme = AppTheme.colorScheme

  SuppressShortcuts()

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false),
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize()
          .background(Color.Black.copy(alpha = 0.4f))
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = onDismiss,
          )
          .windowInsetsPadding(WindowInsets.safeDrawing)
          .imePadding()
          .onPreviewKeyEvent { event ->
            when {
              event.type == KeyEventType.KeyDown && event.key == Key.Escape -> {
                onDismiss()
                true
              }
              event.matchesPrimaryShortcut(Key.K) -> {
                onToggleCommandPalette()
                true
              }
              event.type == KeyEventType.KeyDown && event.key == Key.DirectionDown -> {
                if (flatEntries.isNotEmpty()) {
                  selectedIndex = (selectedIndex + 1) % flatEntries.size
                }
                true
              }
              event.type == KeyEventType.KeyDown && event.key == Key.DirectionUp -> {
                if (flatEntries.isNotEmpty()) {
                  selectedIndex = (selectedIndex - 1 + flatEntries.size) % flatEntries.size
                }
                true
              }
              event.type == KeyEventType.KeyDown &&
                (event.key == Key.Enter || event.key == Key.NumPadEnter) -> {
                val entry = flatEntries.getOrNull(selectedIndex)
                if (entry != null) {
                  executeEntry(entry)
                  true
                } else {
                  false
                }
              }
              else -> false
            }
          },
      contentAlignment = Alignment.TopCenter,
    ) {
      val outlineColor = colorScheme.outlineVariant
      val isDark = AppTheme.isDark
      Surface(
        modifier =
          Modifier.padding(top = 72.dp, bottom = 24.dp, start = 16.dp, end = 16.dp)
            .widthIn(max = 580.dp)
            .fillMaxWidth()
            .heightIn(max = 520.dp)
            .floatingBorderOuterShadow(
              shape = PaletteShape,
              isDarkTheme = isDark,
              colorProvider = { outlineColor },
            )
            .clickable(
              interactionSource = remember { MutableInteractionSource() },
              indication = null,
              onClick = {},
            ),
        shape = PaletteShape,
        color = colorScheme.surfaceContainerLowest,
        contentColor = colorScheme.onSurface,
        tonalElevation = 0.dp,
        shadowElevation = 16.dp,
      ) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .floatingBorderInnerShadow(
                shape = PaletteShape,
                isDarkTheme = isDark,
                colorProvider = { outlineColor },
              )
        ) {
          Row(
            modifier =
              Modifier.fillMaxWidth()
                .padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Icon(
              modifier = Modifier.requiredSize(20.dp),
              imageVector = TwineIcons.Search,
              contentDescription = null,
              tint = colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.width(12.dp))

            BasicTextField(
              state = queryState,
              modifier = Modifier.weight(1f).focusRequester(focusRequester),
              lineLimits = TextFieldLineLimits.SingleLine,
              textStyle = MaterialTheme.typography.bodyLarge.copy(color = colorScheme.onSurface),
              cursorBrush = SolidColor(colorScheme.primary),
              keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
              decorator = { innerTextField ->
                Box(propagateMinConstraints = true, contentAlignment = Alignment.CenterStart) {
                  if (query.isEmpty()) {
                    Text(
                      text = stringResource(Res.string.commandPalettePlaceholder),
                      style = MaterialTheme.typography.bodyLarge,
                      color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                      maxLines = 1,
                      overflow = TextOverflow.Ellipsis,
                    )
                  }

                  innerTextField()
                }
              },
            )

            Spacer(Modifier.width(8.dp))

            Box(
              modifier = Modifier.requiredSize(IconButtonSize.Small.containerSize),
              contentAlignment = Alignment.Center,
            ) {
              if (query.isNotEmpty()) {
                IconButton(
                  icon = TwineIcons.Close,
                  contentDescription = stringResource(Res.string.commandPaletteClear),
                  size = IconButtonSize.Small,
                  tint = colorScheme.onSurfaceVariant,
                  onClick = {
                    queryState.clearText()
                    focusRequester.requestFocus()
                  },
                )
              }
            }
          }

          HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)

          if (flatEntries.isEmpty()) {
            Box(
              modifier = Modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 24.dp),
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = stringResource(Res.string.commandPaletteEmpty),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
              )
            }
          } else {
            val scrollbarHoverState = rememberScrollbarHoverState()
            Box(
              modifier =
                Modifier.fillMaxWidth()
                  .weight(1f, fill = false)
                  .trackScrollbarHover(scrollbarHoverState)
            ) {
              LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding =
                  PaddingValues(
                    start = 8.dp,
                    end = 8.dp + DesktopScrollbarContentEndPadding,
                    top = 8.dp,
                    bottom = 8.dp,
                  ),
              ) {
                var runningFlatIndex = 0
                sectionGroups.forEach { group ->
                  item(key = "section:${group.section.name}") {
                    Text(
                      text = sectionTitle(group.section),
                      style = MaterialTheme.typography.labelMedium,
                      color = colorScheme.onSurfaceVariant,
                      modifier =
                        Modifier.fillMaxWidth()
                          .padding(horizontal = 12.dp)
                          .padding(top = 10.dp, bottom = 4.dp),
                    )
                  }

                  group.entries.forEach { entry ->
                    val entryFlatIndex = runningFlatIndex++
                    item(key = entry.id) {
                      CommandPaletteRow(
                        entry = entry,
                        isSelected = entryFlatIndex == selectedIndex,
                        onHover = { selectedIndex = entryFlatIndex },
                        onClick = { executeEntry(entry) },
                      )
                    }
                  }
                }
              }

              VerticalScrollbar(
                listState = listState,
                hoverState = scrollbarHoverState,
                modifier =
                  Modifier.align(Alignment.CenterEnd)
                    .fillMaxHeight()
                    .padding(top = 8.dp, bottom = 8.dp, end = 4.dp),
              )
            }
          }
        }
      }
    }
  }
}

@Composable
private fun CommandPaletteRow(
  entry: CommandPaletteEntry,
  isSelected: Boolean,
  onHover: () -> Unit,
  onClick: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val interactionSource = remember { MutableInteractionSource() }
  val isHovered by interactionSource.collectIsHoveredAsState()
  val currentOnHover by rememberUpdatedState(onHover)

  LaunchedEffect(isHovered) {
    if (isHovered) {
      currentOnHover()
    }
  }

  val rowBackgroundColor = if (isSelected) colorScheme.surfaceContainerHigh else Color.Transparent
  val cutoutColor =
    if (isSelected) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainerLowest

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .clip(PaletteRowShape)
        .background(rowBackgroundColor)
        .hoverable(interactionSource = interactionSource)
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    when (entry) {
      is CommandPaletteEntry.Destination -> {
        Icon(
          modifier = Modifier.requiredSize(20.dp),
          imageVector = entry.icon,
          contentDescription = null,
          tint = if (isSelected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
        )
      }
      is CommandPaletteEntry.Action -> {
        Icon(
          modifier = Modifier.requiredSize(20.dp),
          imageVector = entry.icon,
          contentDescription = null,
          tint = if (isSelected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
        )
      }
      is CommandPaletteEntry.SavedSearchEntry -> {
        Icon(
          modifier = Modifier.requiredSize(20.dp),
          imageVector = TwineIcons.Search,
          contentDescription = null,
          tint = if (isSelected) colorScheme.onSurface else colorScheme.onSurfaceVariant,
        )
      }
      is CommandPaletteEntry.FeedGroupEntry -> {
        FeedGroupIconGrid(
          feedHomepageLinks = entry.group.feedHomepageLinks,
          feedIconLinks = entry.group.feedIconLinks,
          feedShowFavIconSettings = entry.group.feedShowFavIconSettings,
          iconSize = 10.dp,
          cutoutColor = { cutoutColor },
        )
      }
      is CommandPaletteEntry.FeedEntry -> {
        FeedIcon(
          icon = entry.feed.icon,
          homepageLink = entry.feed.homepageLink,
          showFeedFavIcon = entry.feed.showFeedFavIcon,
          contentDescription = null,
          modifier = Modifier.requiredSize(20.dp),
        )
      }
    }

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = entry.title,
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      val subtitle = entry.subtitle
      if (!subtitle.isNullOrBlank()) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    val shortcut = entry.shortcutLabel
    if (!shortcut.isNullOrBlank()) {
      Text(
        text = shortcut,
        style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
        color = colorScheme.onSurfaceVariant,
        modifier =
          Modifier.clip(ShortcutChipShape)
            .background(
              if (isSelected) colorScheme.surfaceContainerHighest
              else colorScheme.surfaceContainerHigh
            )
            .padding(vertical = 3.dp, horizontal = 6.dp),
      )
    }
  }
}

@Composable
private fun sectionTitle(section: CommandPaletteSection): String =
  when (section) {
    CommandPaletteSection.Destinations ->
      stringResource(Res.string.commandPaletteSectionDestinations)
    CommandPaletteSection.Actions -> stringResource(Res.string.commandPaletteSectionActions)
    CommandPaletteSection.SavedSearches ->
      stringResource(Res.string.commandPaletteSectionSavedSearches)
    CommandPaletteSection.Groups -> stringResource(Res.string.commandPaletteSectionGroups)
    CommandPaletteSection.Feeds -> stringResource(Res.string.commandPaletteSectionFeeds)
  }

@Composable
private fun rememberStaticCommandPaletteEntries(
  menuState: AppMenuState
): List<CommandPaletteEntry> {
  val homeLabel = stringResource(Res.string.screenHome)
  val searchLabel = stringResource(Res.string.postsSearchHint)
  val discoveryLabel = stringResource(Res.string.discoveryTitle)
  val bookmarksLabel = stringResource(Res.string.bookmarks)
  val highlightsLabel = stringResource(Res.string.highlightsTitle)
  val downloadsLabel = stringResource(Res.string.downloads)
  val insightsLabel = stringResource(Res.string.insights)
  val settingsLabel = stringResource(Res.string.settings)
  val feedHealthLabel = stringResource(Res.string.feedHealthTitle)
  val blockedWordsLabel = stringResource(Res.string.blockedWords)
  val addFeedLabel = stringResource(Res.string.keyboardShortcutsAddFeed)
  val refreshLabel = stringResource(Res.string.keyboardShortcutsRefresh)
  val toggleSidebarLabel =
    stringResource(
      if (menuState.isSideNavigationExpanded) Res.string.commandHideSidebar
      else Res.string.commandShowSidebar
    )
  val cycleThemeLabel = stringResource(Res.string.commandCycleTheme)
  val toggleEInkModeLabel = stringResource(Res.string.commandToggleEInkMode)
  val toggleFocusReadingLabel = stringResource(Res.string.commandToggleFocusReading)
  val shortcutsLabel = stringResource(Res.string.keyboardShortcutsTitle)
  val playPauseLabel =
    stringResource(if (menuState.isAudioPlaying) Res.string.pause else Res.string.play)
  val seekBackwardLabel = stringResource(Res.string.commandSeekBackward)
  val seekForwardLabel = stringResource(Res.string.commandSeekForward)
  val openPlayingLabel = stringResource(Res.string.readerOpenCurrentEpisode)
  val stopLabel = stringResource(Res.string.nowPlayingStop)
  val toggleBookmarkLabel = stringResource(Res.string.keyboardShortcutsToggleBookmark)
  val toggleReadLabel = stringResource(Res.string.commandToggleReadStatus)
  val openInBrowserLabel = stringResource(Res.string.keyboardShortcutsOpenInBrowser)
  val readerSettingsLabel = stringResource(Res.string.readerSettings)
  val toggleFullArticleLabel = stringResource(Res.string.cdLoadFullArticle)
  val findInArticleLabel = stringResource(Res.string.readerFindInArticle)

  return remember(
    menuState.isSideNavigationAvailable,
    menuState.isSideNavigationExpanded,
    menuState.isReaderOpen,
    menuState.hasActiveAudio,
    menuState.isAudioPlaying,
    menuState.audioTitle,
    homeLabel,
    searchLabel,
    discoveryLabel,
    bookmarksLabel,
    highlightsLabel,
    downloadsLabel,
    insightsLabel,
    settingsLabel,
    feedHealthLabel,
    blockedWordsLabel,
    addFeedLabel,
    refreshLabel,
    toggleSidebarLabel,
    cycleThemeLabel,
    toggleEInkModeLabel,
    toggleFocusReadingLabel,
    shortcutsLabel,
    playPauseLabel,
    seekBackwardLabel,
    seekForwardLabel,
    openPlayingLabel,
    stopLabel,
    toggleBookmarkLabel,
    toggleReadLabel,
    openInBrowserLabel,
    readerSettingsLabel,
    toggleFullArticleLabel,
    findInArticleLabel,
  ) {
    buildList {
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.GoHome,
          icon = TwineIcons.Home,
          title = homeLabel,
          keywords = listOf("all feeds", "posts", "timeline"),
          shortcutLabel = formatPrimaryShortcut("1"),
        )
      )
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.GoSearch,
          icon = TwineIcons.Search,
          title = searchLabel,
          keywords = listOf("find", "articles"),
          shortcutLabel = formatPrimaryShiftShortcut("F"),
        )
      )
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.GoDiscovery,
          icon = TwineIcons.Newsstand,
          title = discoveryLabel,
          keywords = listOf("explore", "browse", "catalog", "collections"),
          shortcutLabel = formatPrimaryShortcut("2"),
        )
      )
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.GoBookmarks,
          icon = TwineIcons.Bookmark,
          title = bookmarksLabel,
          keywords = listOf("saved", "starred", "favorites"),
          shortcutLabel = formatPrimaryShortcut("3"),
        )
      )
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.GoHighlights,
          icon = TwineIcons.Notes,
          title = highlightsLabel,
          keywords = listOf("notes", "annotations", "quotes", "export"),
        )
      )
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.GoDownloads,
          icon = TwineIcons.Download,
          title = downloadsLabel,
          keywords = listOf("offline", "podcasts", "audio"),
          shortcutLabel = formatPrimaryShortcut("4"),
        )
      )
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.GoInsights,
          icon = TwineIcons.DataUsageRoundedFilled,
          title = insightsLabel,
          keywords = listOf("stats", "statistics", "analytics", "reading"),
          shortcutLabel = formatPrimaryShortcut("5"),
        )
      )
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.GoSettings,
          icon = TwineIcons.Settings,
          title = settingsLabel,
          keywords = listOf("preferences", "appearance", "sync"),
          shortcutLabel = formatPrimaryShortcut(","),
        )
      )
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.OpenFeedHealth,
          icon = TwineIcons.MonitorHeart,
          title = feedHealthLabel,
          keywords = listOf("errors", "broken", "status", "paused"),
        )
      )
      add(
        CommandPaletteEntry.Destination(
          command = AppCommand.OpenBlockedWords,
          icon = TwineIcons.FilterList,
          title = blockedWordsLabel,
          keywords = listOf("mute", "filters", "hide"),
        )
      )

      add(
        CommandPaletteEntry.Action(
          command = AppCommand.AddFeed,
          icon = TwineIcons.Add,
          title = addFeedLabel,
          keywords = listOf("subscribe", "new feed", "rss"),
          shortcutLabel = formatPrimaryShortcut("N"),
        )
      )
      add(
        CommandPaletteEntry.Action(
          command = AppCommand.RefreshFeeds,
          icon = TwineIcons.Refresh,
          title = refreshLabel,
          keywords = listOf("sync", "reload", "update"),
          shortcutLabel = formatPrimaryShortcut("R"),
        )
      )
      if (menuState.isSideNavigationAvailable) {
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.ToggleSidebar,
            icon = TwineIcons.MenuOpen,
            title = toggleSidebarLabel,
            keywords = listOf("sidebar", "drawer", "navigation", "rail"),
            shortcutLabel = formatPrimaryShortcut("\\"),
          )
        )
      }
      add(
        CommandPaletteEntry.Action(
          command = AppCommand.CycleThemeMode,
          icon = TwineIcons.LightAndDarkMode,
          title = cycleThemeLabel,
          keywords = listOf("dark", "light", "appearance", "mode"),
        )
      )
      add(
        CommandPaletteEntry.Action(
          command = AppCommand.ToggleEInkMode,
          icon = TwineIcons.LightAndDarkMode,
          title = toggleEInkModeLabel,
          keywords =
            listOf(
              "paper",
              "print",
              "pages",
              "e-ink",
              "eink",
              "e-reader",
              "ereader",
              "animations",
              "motion",
            ),
        )
      )
      add(
        CommandPaletteEntry.Action(
          command = AppCommand.ToggleFocusReading,
          icon = TwineIcons.Visibility,
          title = toggleFocusReadingLabel,
          keywords = listOf("focus", "reading", "bionic", "bold", "guide", "reader"),
        )
      )
      if (menuState.isReaderOpen) {
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.ReaderToggleBookmark,
            icon = TwineIcons.Bookmark,
            title = toggleBookmarkLabel,
            keywords = listOf("bookmark", "save", "star", "article"),
            shortcutLabel = "B",
          )
        )
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.ReaderToggleRead,
            icon = TwineIcons.CheckCircle,
            title = toggleReadLabel,
            keywords = listOf("read", "unread", "article"),
            shortcutLabel = "U",
          )
        )
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.ReaderOpenInBrowser,
            icon = TwineIcons.OpenBrowser,
            title = openInBrowserLabel,
            keywords = listOf("browser", "website", "external", "open"),
            shortcutLabel = "V",
          )
        )
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.ReaderToggleSettings,
            icon = TwineIcons.Settings,
            title = readerSettingsLabel,
            keywords = listOf("font", "reader", "appearance", "typography"),
            shortcutLabel = "S",
          )
        )
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.ReaderToggleFullArticle,
            icon = TwineIcons.ArticleShortcut,
            title = toggleFullArticleLabel,
            keywords = listOf("full", "article", "reader", "content", "fetch"),
            shortcutLabel = "F",
          )
        )
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.ReaderFindInArticle,
            icon = TwineIcons.Search,
            title = findInArticleLabel,
            keywords = listOf("find", "search", "article", "page"),
            shortcutLabel = formatPrimaryShortcut("F"),
          )
        )
      }
      if (menuState.hasActiveAudio) {
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.ToggleAudioPlayback,
            icon = if (menuState.isAudioPlaying) TwineIcons.Pause else TwineIcons.Play,
            title = playPauseLabel,
            subtitle = menuState.audioTitle,
            keywords = listOf("audio", "podcast", "player"),
          )
        )
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.SeekAudioBackward,
            icon = TwineIcons.Replay30,
            title = seekBackwardLabel,
            keywords = listOf("rewind", "podcast", "audio"),
          )
        )
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.SeekAudioForward,
            icon = TwineIcons.Forward30,
            title = seekForwardLabel,
            keywords = listOf("skip", "podcast", "audio"),
          )
        )
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.OpenCurrentlyPlaying,
            icon = TwineIcons.Play,
            title = openPlayingLabel,
            subtitle = menuState.audioTitle,
            keywords = listOf("now playing", "podcast", "episode"),
          )
        )
        add(
          CommandPaletteEntry.Action(
            command = AppCommand.StopAudio,
            icon = TwineIcons.Stop,
            title = stopLabel,
            keywords = listOf("audio", "podcast"),
          )
        )
      }
      add(
        CommandPaletteEntry.Action(
          command = AppCommand.ShowKeyboardShortcuts,
          icon = TwineIcons.Changelog,
          title = shortcutsLabel,
          keywords = listOf("help", "keys", "hotkeys"),
          shortcutLabel = formatPrimaryShortcut("/"),
        )
      )
    }
  }
}

private val PaletteShape = SmoothRoundedCornerShape(20.dp)
private val PaletteRowShape = SmoothRoundedCornerShape(12.dp)
private val ShortcutChipShape = RoundedCornerShape(6.dp)
