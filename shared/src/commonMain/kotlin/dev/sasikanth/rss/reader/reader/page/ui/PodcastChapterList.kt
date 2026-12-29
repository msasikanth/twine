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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.model.State
import dev.sasikanth.rss.reader.components.ToggleableButtonGroup
import dev.sasikanth.rss.reader.components.ToggleableButtonItem
import dev.sasikanth.rss.reader.core.model.local.MediaChapter
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.reader.page.ReaderProcessingProgress
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.readerChapterSponsor
import twine.shared.generated.resources.readerChapters
import twine.shared.generated.resources.readerShowNotes

@Composable
private fun PodcastChapterRow(
  chapter: MediaChapter,
  isActive: Boolean,
  enabled: Boolean,
  timestampColumnWidth: Dp,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val pillBackground =
    when {
      isActive -> colorScheme.inverseSurface
      chapter.isSponsor -> colorScheme.surfaceContainer
      else -> colorScheme.surfaceContainerHigh
    }
  val pillTextColor =
    if (isActive) {
      colorScheme.inverseOnSurface
    } else {
      colorScheme.onSurfaceVariant
    }
  val titleColor =
    when {
      isActive -> colorScheme.onSurface
      chapter.isSponsor -> colorScheme.onSurfaceVariant
      else -> colorScheme.onSurface
    }

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(ChapterRowShape)
        .semantics { role = Role.Button }
        .clickable(enabled = enabled, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Box(
      modifier = Modifier.widthIn(min = timestampColumnWidth),
      contentAlignment = Alignment.CenterEnd,
    ) {
      Box(
        modifier =
          Modifier.background(pillBackground, ChapterTimestampShape)
            .padding(horizontal = ChapterTimestampHorizontalPadding, vertical = 4.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = chapter.formattedTime,
          style =
            MaterialTheme.typography.labelMedium.copy(
              fontFeatureSettings = "tnum",
              fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
            ),
          color = pillTextColor,
          textAlign = TextAlign.End,
          maxLines = 1,
          softWrap = false,
        )
      }
    }

    Text(
      modifier = Modifier.weight(1f),
      text = chapter.title,
      style =
        if (isActive) {
          MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
        } else {
          MaterialTheme.typography.bodyMedium
        },
      color = titleColor,
      textAlign = TextAlign.Start,
      maxLines = 2,
      overflow = TextOverflow.Ellipsis,
    )

    if (chapter.isSponsor) {
      Box(
        modifier =
          Modifier.background(colorScheme.secondary.copy(alpha = 0.16f), ChapterTimestampShape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = stringResource(Res.string.readerChapterSponsor),
          style = MaterialTheme.typography.labelSmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
        )
      }
    }
  }
}

internal val ChapterTimestampHorizontalPadding = 10.dp

internal enum class PodcastContentTab {
  ShowNotes,
  Chapters,
}

internal fun LazyListScope.podcastBodyItems(
  readerPost: ResolvedPost,
  chapters: List<MediaChapter>,
  selectedTab: PodcastContentTab,
  onTabSelected: (PodcastContentTab) -> Unit,
  activeChapterIndex: Int,
  timestampColumnWidth: Dp,
  isPlayerAvailable: Boolean,
  onChapterClick: (MediaChapter) -> Unit,
  markdownContentState: State,
  contentParsingProgress: ReaderProcessingProgress,
  markdownComponents: MarkdownComponents,
  itemModifier: Modifier = Modifier,
) {
  if (chapters.isNotEmpty()) {
    item(key = "podcast-content-tabs", contentType = "podcast-content-tabs") {
      DisableSelection {
        val showNotesLabel = stringResource(Res.string.readerShowNotes)
        val chaptersLabel = stringResource(Res.string.readerChapters)
        val tabItems =
          remember(selectedTab, showNotesLabel, chaptersLabel) {
            listOf(
              ToggleableButtonItem(
                label = showNotesLabel,
                isSelected = selectedTab == PodcastContentTab.ShowNotes,
                identifier = PodcastContentTab.ShowNotes,
              ),
              ToggleableButtonItem(
                label = chaptersLabel,
                isSelected = selectedTab == PodcastContentTab.Chapters,
                identifier = PodcastContentTab.Chapters,
              ),
            )
          }

        ToggleableButtonGroup(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = 24.dp)
              .padding(bottom = 16.dp)
              .then(itemModifier),
          items = tabItems,
          onItemSelect = { item ->
            val tab = item.identifier as? PodcastContentTab ?: return@ToggleableButtonGroup
            onTabSelected(tab)
          },
        )
      }
    }
  }

  when (selectedTab) {
    PodcastContentTab.Chapters if chapters.isNotEmpty() -> {
      itemsIndexed(
        items = chapters,
        key = { index, chapter -> "chapter:$index:${chapter.timestampMs}" },
        contentType = { _, _ -> "podcast-chapter" },
      ) { index, chapter ->
        DisableSelection {
          PodcastChapterRow(
            chapter = chapter,
            isActive = index == activeChapterIndex,
            enabled = isPlayerAvailable,
            timestampColumnWidth = timestampColumnWidth,
            onClick = { onChapterClick(chapter) },
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 2.dp).then(itemModifier),
          )
        }
      }
    }
    else -> {
      if (contentParsingProgress == ReaderProcessingProgress.Loading) {
        item(key = "progress-indicator", contentType = "progress-indicator") {
          ReaderProgressIndicator(modifier = itemModifier)
        }
      }

      if (markdownContentState is State.Success) {
        readerMarkdownItems(
          postId = readerPost.id,
          markdownContentState = markdownContentState,
          markdownComponents = markdownComponents,
          itemModifier = itemModifier,
        )
      }
    }
  }
}

internal fun PlaybackState.resolveActiveChapterIndex(
  postId: String,
  chapters: List<MediaChapter>,
): Int {
  if (playingPostId != postId || chapters.isEmpty()) return -1
  val index = chapters.indexOfLast { it.timestampMs <= currentPosition }
  if (index < 0) return -1
  val endMs = chapters[index].endTimestampMs
  return if (endMs != null && currentPosition >= endMs) -1 else index
}

private val ChapterTimestampShape = SmoothRoundedCornerShape(8.dp)
private val ChapterRowShape = SmoothRoundedCornerShape(14.dp)
