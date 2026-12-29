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

package dev.sasikanth.rss.reader.discovery.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.sasikanth.rss.reader.components.Button
import dev.sasikanth.rss.reader.components.HorizontalScrollbar
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed
import dev.sasikanth.rss.reader.discovery.DiscoveryState
import dev.sasikanth.rss.reader.discovery.ResolvedDiscoveryCollection
import dev.sasikanth.rss.reader.discovery.normalizeFeedLink
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.StarShine
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.buildSmoothRectPath
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.discoveryAdded
import twine.shared.generated.resources.discoveryCollectionAddFeeds
import twine.shared.generated.resources.discoveryCollectionAddedProgress
import twine.shared.generated.resources.discoveryCollectionAddingProgress
import twine.shared.generated.resources.discoveryCollectionAllAdded
import twine.shared.generated.resources.discoveryCollectionFeedCount
import twine.shared.generated.resources.discoveryCollectionsTitle
import twine.shared.generated.resources.discoveryFreeLimitReached
import twine.shared.generated.resources.discoveryFreeSlotsRemaining
import twine.shared.generated.resources.discoveryUnlockPro
import twine.shared.generated.resources.discoveryUnlockUnlimited

@Composable
internal fun DiscoveryCollectionsShelf(
  collections: ImmutableList<ResolvedDiscoveryCollection>,
  addedCountProvider: (ResolvedDiscoveryCollection) -> Int,
  isFullyAddedProvider: (ResolvedDiscoveryCollection) -> Boolean,
  onCollectionClick: (ResolvedDiscoveryCollection) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()

  BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
    val horizontalEdgePadding =
      ((maxWidth - Constants.MAX_CONTENT_WIDTH) / 2f).coerceAtLeast(0.dp) + 24.dp

    val scrollbarHoverState = rememberScrollbarHoverState()
    Column(modifier = Modifier.fillMaxWidth().trackScrollbarHover(scrollbarHoverState)) {
      SubHeader(
        text = stringResource(Res.string.discoveryCollectionsTitle),
        modifier =
          Modifier.fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = Constants.MAX_CONTENT_WIDTH)
            .fillMaxWidth(),
      )

      LazyRow(
        modifier = Modifier.fillMaxWidth().scrollOnMouseWheel(listState),
        state = listState,
        contentPadding = PaddingValues(horizontal = horizontalEdgePadding),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
      ) {
        items(items = collections, key = { it.id }, contentType = { "CollectionCard" }) { collection
          ->
          DiscoveryCollectionCard(
            collection = collection,
            addedCount = addedCountProvider(collection),
            isFullyAdded = isFullyAddedProvider(collection),
            onClick = { onCollectionClick(collection) },
          )
        }
      }

      HorizontalScrollbar(
        listState = listState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.fillMaxWidth()
            .padding(start = horizontalEdgePadding, top = 8.dp, end = horizontalEdgePadding),
      )
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiscoveryCollectionPreviewSheet(
  collection: ResolvedDiscoveryCollection,
  state: DiscoveryState,
  onAddFeeds: (List<DiscoveryFeed>) -> Unit,
  onUpgradeClick: () -> Unit,
  dismiss: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme

  ModalSheet(
    onDismissRequest = dismiss,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
  ) {
    DiscoveryCollectionPreviewSheetBody(
      collection = collection,
      state = state,
      onAddFeeds = onAddFeeds,
      onUpgradeClick = onUpgradeClick,
    )
  }
}

@Composable
internal fun DiscoveryCollectionPreviewSheetBody(
  collection: ResolvedDiscoveryCollection,
  state: DiscoveryState,
  onAddFeeds: (List<DiscoveryFeed>) -> Unit,
  onUpgradeClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val listState = rememberLazyListState()
  val selectionLimit = state.remainingFreeFeeds
  val unaddedFeeds =
    remember(collection.feeds, state.addedFeedIdByLink, state.resolvedLinkAliases) {
      collection.feeds.filterNot { state.isFeedAdded(it) }
    }

  var selectedLinks by
    remember(collection.id, state.isSubscribed) {
      mutableStateOf(unaddedFeeds.take(selectionLimit).map { normalizeFeedLink(it.link) }.toSet())
    }

  LaunchedEffect(unaddedFeeds, selectionLimit) {
    val unaddedKeys = unaddedFeeds.map { normalizeFeedLink(it.link) }.toSet()
    val pruned = selectedLinks.filter { it in unaddedKeys }.take(selectionLimit).toSet()
    if (pruned != selectedLinks) {
      selectedLinks = pruned
    }
  }

  val selectedFeeds =
    remember(unaddedFeeds, selectedLinks) {
      unaddedFeeds.filter { normalizeFeedLink(it.link) in selectedLinks }
    }
  val hasMoreThanLimit = !state.isSubscribed && unaddedFeeds.size > selectionLimit

  Column(modifier = modifier.fillMaxWidth()) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
      Text(
        text = collection.name,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        color = colorScheme.onSurface,
      )

      Spacer(Modifier.height(4.dp))

      Text(
        text = collection.description,
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
      )

      if (hasMoreThanLimit) {
        Spacer(Modifier.height(10.dp))

        Text(
          text =
            if (selectionLimit > 0) {
              pluralStringResource(
                Res.plurals.discoveryFreeSlotsRemaining,
                selectionLimit,
                selectionLimit,
              )
            } else {
              stringResource(
                Res.string.discoveryFreeLimitReached,
                state.addedFeedCount,
                Constants.MAX_FREE_FEEDS,
              )
            },
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.onSurfaceVariant,
        )

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(MaterialTheme.shapes.medium)
              .clickable(enabled = !state.isAddingCollection, onClick = onUpgradeClick)
              .padding(vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Icon(
            modifier = Modifier.size(16.dp),
            imageVector = TwineIcons.StarShine,
            contentDescription = null,
            tint = colorScheme.primary,
          )

          Spacer(Modifier.width(8.dp))

          Text(
            text = stringResource(Res.string.discoveryUnlockUnlimited),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.primary,
          )
        }
      } else {
        Spacer(Modifier.height(12.dp))
      }
    }

    HorizontalDivider(color = colorScheme.outlineVariant)

    val scrollbarHoverState = rememberScrollbarHoverState()
    Box(
      modifier =
        Modifier.fillMaxWidth().weight(1f, fill = false).trackScrollbarHover(scrollbarHoverState)
    ) {
      LazyColumn(
        state = listState,
        modifier =
          Modifier.fillMaxWidth()
            .edgeToEdgeBottomFade(
              scrollableState = listState,
              includeNavigationBarInset = false,
              fadeColor = colorScheme.surfaceContainerLow,
            ),
        contentPadding = PaddingValues(vertical = 8.dp),
      ) {
        items(
          items = collection.feeds,
          key = { feed -> feed.link },
          contentType = { "CollectionFeedItem" },
        ) { feed ->
          val key = normalizeFeedLink(feed.link)
          val isAdded = state.isFeedAdded(feed)
          val isInProgress = state.isFeedInProgress(feed)
          val isSelected = !isAdded && key in selectedLinks
          val canSelectMore = selectedLinks.size < selectionLimit
          val isLimitDisabled = !isAdded && !isSelected && !canSelectMore

          CollectionFeedItem(
            feed = feed,
            isAdded = isAdded,
            isSelected = isSelected,
            isInProgress = isInProgress,
            isLimitDisabled = isLimitDisabled,
            toggleEnabled = !isAdded && !state.isAddingCollection && (isSelected || canSelectMore),
            onToggle = {
              selectedLinks =
                when {
                  key in selectedLinks -> selectedLinks - key
                  selectedLinks.size < selectionLimit -> selectedLinks + key
                  else -> selectedLinks
                }
            },
          )
        }
      }

      VerticalScrollbar(
        listState = listState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
      )
    }

    HorizontalDivider(color = colorScheme.outlineVariant)

    val isZeroSlotsFree = !state.isSubscribed && selectionLimit == 0 && unaddedFeeds.isNotEmpty()
    val buttonEnabled =
      when {
        state.isAddingCollection -> false
        unaddedFeeds.isEmpty() -> false
        isZeroSlotsFree -> true
        else -> selectedFeeds.isNotEmpty()
      }

    Button(
      onClick = {
        if (isZeroSlotsFree) {
          onUpgradeClick()
        } else {
          onAddFeeds(selectedFeeds)
        }
      },
      enabled = buttonEnabled,
      shape = MaterialTheme.shapes.extraLarge,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp).height(52.dp),
    ) {
      val progress = state.collectionAddProgress
      if (state.isAddingCollection && progress != null) {
        CircularProgressIndicator(
          modifier = Modifier.requiredSize(18.dp),
          color = colorScheme.onPrimary,
          strokeWidth = 2.dp,
        )
        Spacer(Modifier.width(10.dp))
        Text(
          text =
            stringResource(
              Res.string.discoveryCollectionAddingProgress,
              progress.first,
              progress.second,
            ),
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
      } else {
        val label =
          when {
            unaddedFeeds.isEmpty() -> stringResource(Res.string.discoveryCollectionAllAdded)
            isZeroSlotsFree -> stringResource(Res.string.discoveryUnlockPro)
            else ->
              pluralStringResource(
                Res.plurals.discoveryCollectionAddFeeds,
                selectedFeeds.size,
                selectedFeeds.size,
              )
          }
        Text(
          text = label,
          style = MaterialTheme.typography.titleMedium,
          fontWeight = FontWeight.SemiBold,
        )
      }
    }
  }
}

@Composable
private fun DiscoveryCollectionCard(
  collection: ResolvedDiscoveryCollection,
  addedCount: Int,
  isFullyAdded: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme

  Column(
    modifier =
      modifier
        .width(248.dp)
        .clip(CollectionCardShape)
        .background(colorScheme.surfaceContainerLow, CollectionCardShape)
        .border(1.dp, colorScheme.outlineVariant, CollectionCardShape)
        .clickable(onClick = onClick)
        .padding(18.dp)
  ) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.SpaceBetween,
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy((-10).dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val previewFeeds = remember(collection.feeds) { collection.feeds.take(4) }
        previewFeeds.forEachIndexed { index, feed ->
          FeedIcon(
            icon = feed.icon,
            homepageLink = feed.homepageLink,
            showFeedFavIcon = !feed.useFeedIcon,
            contentDescription = null,
            modifier =
              Modifier.zIndex((previewFeeds.size - index).toFloat())
                .requiredSize(36.dp)
                .drawCollectionIconHalo(colorScheme.surfaceContainerLow)
                .border(1.dp, colorScheme.outlineVariant, CollectionIconShape),
          )
        }
      }

      if (isFullyAdded) {
        Icon(
          imageVector = TwineIcons.Check,
          contentDescription = null,
          tint = colorScheme.primary,
          modifier = Modifier.requiredSize(18.dp),
        )
      }
    }

    Spacer(Modifier.height(14.dp))

    Text(
      text = collection.name,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.SemiBold,
      color = colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )

    Spacer(Modifier.height(4.dp))

    Text(
      text = collection.description,
      style = MaterialTheme.typography.bodySmall,
      color = colorScheme.onSurfaceVariant,
      maxLines = 2,
      minLines = 2,
      overflow = TextOverflow.Ellipsis,
    )

    Spacer(Modifier.height(12.dp))

    val metadataLabel =
      when {
        isFullyAdded -> stringResource(Res.string.discoveryAdded)
        addedCount > 0 ->
          stringResource(
            Res.string.discoveryCollectionAddedProgress,
            addedCount,
            collection.feeds.size,
          )
        else ->
          pluralStringResource(
            Res.plurals.discoveryCollectionFeedCount,
            collection.feeds.size,
            collection.feeds.size,
          )
      }

    Text(
      text = metadataLabel,
      style = MaterialTheme.typography.labelMedium,
      fontWeight = FontWeight.Medium,
      color = if (isFullyAdded) colorScheme.primary else colorScheme.onSurfaceVariant,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
private fun CollectionFeedItem(
  feed: DiscoveryFeed,
  isAdded: Boolean,
  isSelected: Boolean,
  isInProgress: Boolean,
  isLimitDisabled: Boolean,
  toggleEnabled: Boolean,
  onToggle: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue = if (isSelected) translucentStyle.default.background else Color.Transparent,
      animationSpec = floatingQuickSpring(),
      label = "CollectionFeedItemBackground",
    )
  val itemAlpha = if (isLimitDisabled) 0.38f else 1f
  val toggleModifier =
    if (isAdded) {
      Modifier
    } else {
      Modifier.toggleable(
        value = isSelected,
        enabled = toggleEnabled,
        role = Role.Checkbox,
        onValueChange = { onToggle() },
      )
    }

  Row(
    modifier =
      Modifier.fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(MaterialTheme.shapes.large)
        .drawBehind { drawRect(backgroundColor) }
        .then(toggleModifier)
        .padding(horizontal = 12.dp, vertical = 10.dp)
        .alpha(itemAlpha),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    FeedIcon(
      icon = feed.icon,
      homepageLink = feed.homepageLink,
      showFeedFavIcon = !feed.useFeedIcon,
      contentDescription = null,
      modifier =
        Modifier.requiredSize(40.dp).border(1.dp, colorScheme.outlineVariant, CollectionIconShape),
    )

    Text(
      text = feed.name,
      style = MaterialTheme.typography.titleSmall,
      color = colorScheme.onSurface,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
      modifier = Modifier.weight(1f),
    )

    when {
      isInProgress -> {
        CircularProgressIndicator(
          modifier = Modifier.requiredSize(18.dp),
          color = colorScheme.primary,
          strokeWidth = 2.dp,
        )
      }
      isAdded -> {
        Text(
          text = stringResource(Res.string.discoveryAdded),
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.onSurfaceVariant,
        )
      }
      isSelected -> {
        Icon(
          imageVector = TwineIcons.Check,
          contentDescription = null,
          tint = colorScheme.primary,
          modifier = Modifier.requiredSize(20.dp),
        )
      }
    }
  }
}

@Composable
private fun DiscoveryCollectionsShelfPreviewContent() {
  val sampleFeeds =
    persistentListOf(
      DiscoveryFeed(
        name = "The Verge",
        link = "https://www.theverge.com/rss/index.xml",
        description = "Technology, science, art, and culture.",
        homepageLink = "https://www.theverge.com",
        icon = "",
        useFeedIcon = false,
      ),
      DiscoveryFeed(
        name = "Ars Technica",
        link = "https://arstechnica.com/feed/",
        description = "Serving the technologist since 1998.",
        homepageLink = "https://arstechnica.com",
        icon = "",
        useFeedIcon = false,
      ),
      DiscoveryFeed(
        name = "404 Media",
        link = "https://www.404media.co/rss/",
        description = "Independent journalism on technology.",
        homepageLink = "https://www.404media.co",
        icon = "",
        useFeedIcon = false,
      ),
      DiscoveryFeed(
        name = "WIRED",
        link = "https://www.wired.com/feed/rss",
        description = "The latest from WIRED.",
        homepageLink = "https://www.wired.com",
        icon = "",
        useFeedIcon = false,
      ),
    )
  val collections =
    persistentListOf(
      ResolvedDiscoveryCollection(
        id = "tech-pulse",
        name = "Tech Pulse",
        description = "Daily coverage of gadgets, platforms, and tech culture",
        feeds = sampleFeeds,
      ),
      ResolvedDiscoveryCollection(
        id = "indie-web",
        name = "Indie Web",
        description = "Independent writers and personal blogs across the open web",
        feeds = sampleFeeds,
      ),
    )

  DiscoveryCollectionsShelf(
    collections = collections,
    addedCountProvider = { if (it.id == "indie-web") 4 else 2 },
    isFullyAddedProvider = { it.id == "indie-web" },
    onCollectionClick = {},
    modifier = Modifier.background(AppTheme.colorScheme.backdrop).padding(bottom = 16.dp),
  )
}

private fun Modifier.drawCollectionIconHalo(haloColor: Color): Modifier = drawWithCache {
  val spread = 2.dp.toPx()
  val haloPath =
    buildSmoothRectPath(size = size, radiusPx = size.minDimension * 0.25f, inset = -spread)
  onDrawBehind { drawPath(path = haloPath, color = haloColor) }
}

private val CollectionCardShape = SmoothRoundedCornerShape(24.dp)
private val CollectionIconShape = SmoothRoundedCornerShape(25)

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun DiscoveryCollectionSheetPreview() {
  AppTheme(useDarkTheme = true) {
    val feeds =
      persistentListOf(
        DiscoveryFeed(
          name = "The Verge",
          link = "https://www.theverge.com/rss/index.xml",
          description = "Technology, science, art, and culture.",
          homepageLink = "https://www.theverge.com",
          icon = "",
          useFeedIcon = false,
        ),
        DiscoveryFeed(
          name = "Ars Technica",
          link = "https://arstechnica.com/feed/",
          description = "Serving the technologist since 1998.",
          homepageLink = "https://arstechnica.com",
          icon = "",
          useFeedIcon = false,
        ),
        DiscoveryFeed(
          name = "404 Media",
          link = "https://www.404media.co/rss/",
          description = "Independent journalism on technology.",
          homepageLink = "https://www.404media.co",
          icon = "",
          useFeedIcon = false,
        ),
      )
    val collection =
      ResolvedDiscoveryCollection(
        id = "tech-pulse",
        name = "Tech Pulse",
        description = "Daily coverage of gadgets, platforms, and tech culture",
        feeds = feeds,
      )
    DiscoveryCollectionPreviewSheetBody(
      collection = collection,
      state = DiscoveryState.DEFAULT.copy(addedFeedCount = 18),
      onAddFeeds = {},
      onUpgradeClick = {},
      modifier = Modifier.background(AppTheme.colorScheme.surfaceContainerLow),
    )
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=280dp,dpi=420")
@Composable
private fun DiscoveryCollectionsShelfLightPreview() {
  AppTheme(useDarkTheme = false) { DiscoveryCollectionsShelfPreviewContent() }
}

@Preview(locale = "en", device = "spec:width=412dp,height=280dp,dpi=420")
@Composable
private fun DiscoveryCollectionsShelfDarkPreview() {
  AppTheme(useDarkTheme = true) { DiscoveryCollectionsShelfPreviewContent() }
}
