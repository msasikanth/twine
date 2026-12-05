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
@file:OptIn(ExperimentalFoundationApi::class)

package dev.sasikanth.rss.reader.home.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.PostSharedElementScope
import dev.sasikanth.rss.reader.ui.readerHeroCornerRadius
import dev.sasikanth.rss.reader.ui.rememberPostItemSharedContainerTransition
import dev.sasikanth.rss.reader.ui.rememberPostSharedActionBarModifier
import dev.sasikanth.rss.reader.ui.rememberPostSharedImageTransition
import dev.sasikanth.rss.reader.ui.rememberPostSharedTitleModifier
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlin.math.roundToInt

private val FeaturedItemExpandedPadding = PaddingValues(horizontal = 64.dp)
private val FeaturedItemCompactPadding = PaddingValues(0.dp)
internal val FeaturedItemHighlightPadding = 14.dp
private val FeaturedItemCornerRadius = 36.dp
private val FeaturedItemShape = RoundedCornerShape(FeaturedItemCornerRadius)

private val featuredItemPadding: PaddingValues
  @Composable
  @ReadOnlyComposable
  get() {
    val sizeClass = LocalWindowSizeClass.current
    return when {
      sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND) ->
        FeaturedItemExpandedPadding
      else -> FeaturedItemCompactPadding
    }
  }

/**
 * The title reserves three lines worth of height so every page of the pager is the same height. The
 * line count is only known once the title is laid out, so it is kept off the snapshot system and
 * read back in the filler's own measure pass; writing it to state would make the Layout phase
 * invalidate a Composition read and compose every page twice.
 */
private class TitleFiller {
  var heightPx = 0f
}

@Composable
internal fun FeaturedPostItem(
  item: ResolvedPost,
  contentAlphaProvider: () -> Float,
  onClick: () -> Unit,
  onBookmarkClick: () -> Unit,
  onCommentsClick: () -> Unit,
  onSourceClick: () -> Unit,
  updateReadStatus: (updatedReadStatus: Boolean) -> Unit,
  modifier: Modifier = Modifier,
  sharedElementScope: PostSharedElementScope? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
  featuredImage: @Composable (suppressInnerClip: Boolean) -> Unit,
) {
  var readStatus by remember(item.id, item.read) { mutableStateOf(item.read) }
  val targetAlpha = if (readStatus) Constants.ITEM_READ_ALPHA else Constants.ITEM_UNREAD_ALPHA
  val initialAlpha = remember(item.id) { targetAlpha }
  var hasAlphaTransitioned by remember(item.id) { mutableStateOf(false) }
  val alphaAnimatable = remember(item.id) { Animatable(initialAlpha) }
  if (hasAlphaTransitioned || targetAlpha != initialAlpha) {
    LaunchedEffect(item.id, targetAlpha) {
      hasAlphaTransitioned = true
      alphaAnimatable.animateTo(targetAlpha)
    }
  }
  var showDropdown by remember { mutableStateOf(false) }
  val colorScheme = AppTheme.colorScheme
  val containerTransition =
    rememberPostItemSharedContainerTransition(
      scope = sharedElementScope,
      postId = item.id,
      ownCornerRadius = FeaturedItemCornerRadius,
      backdropColor = { colorScheme.backdrop },
      drawOpaqueBackdrop = false,
    )

  Column(
    modifier =
      Modifier.then(modifier)
        .padding(featuredItemPadding)
        .clip(FeaturedItemShape)
        .combinedClickable(onClick = onClick, onLongClick = { showDropdown = true })
        .then(containerTransition.modifier)
        .graphicsLayer {
          compositingStrategy = CompositingStrategy.ModulateAlpha
          this.alpha = alphaAnimatable.value * contentAlphaProvider.invoke()
        }
        .padding(
          start = FeaturedItemHighlightPadding,
          top = FeaturedItemHighlightPadding,
          end = FeaturedItemHighlightPadding,
          bottom = 16.dp,
        )
  ) {
    val density = LocalDensity.current
    val titleTextStyle = MaterialTheme.typography.headlineMedium
    val titleMaxLines = 3
    val titleFiller = remember(item.link) { TitleFiller() }
    val overlayAlphaProvider: () -> Float = {
      alphaAnimatable.value * contentAlphaProvider.invoke()
    }
    val titleSharedModifier =
      rememberPostSharedTitleModifier(
        scope = sharedElementScope,
        postId = item.id,
        overlayAlphaProvider = overlayAlphaProvider,
      )
    val actionBarSharedModifier =
      rememberPostSharedActionBarModifier(
        scope = sharedElementScope,
        postId = item.id,
        overlayAlphaProvider = overlayAlphaProvider,
      )

    if (!item.imageUrl.isNullOrBlank() && !LocalBlockImage.current) {
      val imageTransition =
        rememberPostSharedImageTransition(
          scope = sharedElementScope,
          postId = item.id,
          ownCornerRadius = 28.dp,
          peerCornerRadius = item.readerHeroCornerRadius(),
          registerAsSource = true,
          overlayAlphaProvider = overlayAlphaProvider,
        )
      Box(modifier = imageTransition.modifier) {
        featuredImage(imageTransition.isOverlayTransitionActive)
      }
    } else {
      featuredImage(false)
    }

    Spacer(Modifier.height(16.dp))

    val isDarkTheme = AppTheme.isDark
    val displayTitle =
      remember(item.title, item.description) {
        item.title.ifBlank { item.description }.truncateForDisplay()
      }
    val displayDescription = remember(item.description) { item.description.truncateForDisplay() }
    Text(
      modifier =
        Modifier.then(titleSharedModifier).graphicsLayer {
          blendMode =
            if (isDarkTheme) {
              BlendMode.Screen
            } else {
              BlendMode.Multiply
            }
        },
      text = displayTitle,
      style = titleTextStyle,
      color = { colorScheme.onSurfaceVariant },
      maxLines = titleMaxLines,
      overflow = TextOverflow.Ellipsis,
      onTextLayout = { textLayoutResult ->
        val numberOfLines = textLayoutResult.lineCount
        titleFiller.heightPx =
          if (numberOfLines < titleMaxLines) {
            with(density) { titleTextStyle.lineHeight.toPx() } * (titleMaxLines - numberOfLines)
          } else {
            0f
          }
      },
    )

    Spacer(Modifier.height(8.dp))

    Text(
      modifier = containerTransition.nonSharedContentModifier,
      text = displayDescription,
      style = MaterialTheme.typography.bodyMedium,
      color = { colorScheme.outline },
      minLines = 3,
      maxLines = 3,
      overflow = TextOverflow.Ellipsis,
    )

    Spacer(
      Modifier.layout { measurable, _ ->
        val height = titleFiller.heightPx.roundToInt()
        val placeable = measurable.measure(Constraints.fixed(width = 0, height = height))
        layout(0, height) { placeable.place(0, 0) }
      }
    )

    Spacer(modifier = Modifier.requiredHeight(4.dp))

    val relativeTimestamp = item.date.formatRelativeTime()
    PostActionBar(
      modifier = actionBarSharedModifier,
      feedName = item.feedName,
      feedIcon = item.feedIcon,
      feedHomepageLink = item.feedHomepageLink,
      showFeedFavIcon = item.showFeedFavIcon,
      postRead = readStatus,
      postRelativeTimestamp = relativeTimestamp,
      postLink = item.link,
      postBookmarked = item.bookmarked,
      commentsLink = item.commentsLink,
      postReadingTimeEstimate = item.feedContentReadingTime ?: 0,
      onBookmarkClick = onBookmarkClick,
      onCommentsClick = onCommentsClick,
      onTogglePostReadClick = {
        readStatus = !readStatus
        updateReadStatus(readStatus)
      },
      showDropdown = showDropdown,
      onDropdownChange = { showDropdown = it },
      onSourceClick = onSourceClick,
      onMarkAboveAsRead = onMarkAboveAsRead,
      onMarkBelowAsRead = onMarkBelowAsRead,
    )
  }
}
