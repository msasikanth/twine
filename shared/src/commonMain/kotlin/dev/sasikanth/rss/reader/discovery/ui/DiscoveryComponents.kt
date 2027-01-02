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

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.CompactEmptyState
import dev.sasikanth.rss.reader.components.HorizontalScrollbar
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.OutlinedButton
import dev.sasikanth.rss.reader.components.SelectablePillChip
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed
import dev.sasikanth.rss.reader.discovery.DiscoveryEvent
import dev.sasikanth.rss.reader.discovery.DiscoveryState
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.RSS
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.Search
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.discoveryAllCategories
import twine.shared.generated.resources.discoveryFreeLimitReached
import twine.shared.generated.resources.discoveryImportOpmlShort
import twine.shared.generated.resources.discoveryLookupTitle
import twine.shared.generated.resources.discoveryNoResults
import twine.shared.generated.resources.discoveryOnboardingContinue
import twine.shared.generated.resources.discoveryOnboardingLimitOnly
import twine.shared.generated.resources.discoveryOnboardingSkip
import twine.shared.generated.resources.discoveryOnboardingTitle
import twine.shared.generated.resources.discoveryRefresh
import twine.shared.generated.resources.discoverySearchAllCategories
import twine.shared.generated.resources.discoverySearchHintWithUrl
import twine.shared.generated.resources.discoveryTitle
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.proBadgeLabel

@Composable
internal fun DiscoveryTopBar(
  state: DiscoveryState,
  chipListState: androidx.compose.foundation.lazy.LazyListState,
  showOnboardingChrome: Boolean,
  goBack: () -> Unit,
  onImportOpml: () -> Unit,
  openPaywall: () -> Unit,
  dispatch: (DiscoveryEvent) -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
) {
  val colorScheme = AppTheme.colorScheme
  val focusManager = LocalFocusManager.current

  Column(modifier = modifier.fillMaxWidth()) {
    if (showOnboardingChrome) {
      Row(
        modifier =
          Modifier.fillMaxWidth()
            .statusBarsPadding()
            .padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        CircularIconButton(
          icon = TwineIcons.ArrowBack,
          label = stringResource(Res.string.buttonGoBack),
          onClick = goBack,
        )

        Spacer(Modifier.weight(1f))

        TranslucentButton(
          text = stringResource(Res.string.discoveryImportOpmlShort),
          onClick = onImportOpml,
        )
      }

      Column(
        modifier =
          Modifier.fillMaxWidth()
            .wrapContentWidth(Alignment.CenterHorizontally)
            .widthIn(max = Constants.MAX_CONTENT_WIDTH)
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 10.dp)
      ) {
        Text(
          text = stringResource(Res.string.discoveryOnboardingTitle),
          style = MaterialTheme.typography.headlineSmall,
          color = colorScheme.onSurface,
        )

        if (!state.isSubscribed) {
          Spacer(Modifier.height(4.dp))

          Text(
            text =
              stringResource(
                Res.string.discoveryOnboardingLimitOnly,
                state.addedFeedCount,
                Constants.MAX_FREE_FEEDS,
              ),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
        }
      }
    } else {
      SimpleTopAppBar(
        title = stringResource(Res.string.discoveryTitle),
        onBackClick = goBack,
        navigationIcon =
          when {
            !useMenuIcon -> TwineIcons.ArrowBack
            isDrawerOpen -> TwineIcons.MenuOpen
            else -> TwineIcons.Menu
          },
        navigationIconLabel =
          stringResource(if (useMenuIcon) Res.string.moreMenuOptions else Res.string.buttonGoBack),
        actions = {
          if (platform is Platform.Desktop) {
            if (state.isRefreshing) {
              Box(
                modifier = Modifier.padding(end = 12.dp).size(40.dp),
                contentAlignment = Alignment.Center,
              ) {
                CircularProgressIndicator(
                  modifier = Modifier.requiredSize(20.dp),
                  strokeWidth = 2.dp,
                  color = colorScheme.primary,
                )
              }
            } else {
              CircularIconButton(
                modifier = Modifier.padding(end = 12.dp),
                icon = TwineIcons.Refresh,
                label = stringResource(Res.string.discoveryRefresh),
                onClick = { dispatch(DiscoveryEvent.Refresh) },
              )
            }
          }
        },
      )
    }

    Column(
      modifier =
        Modifier.fillMaxWidth()
          .wrapContentWidth(Alignment.CenterHorizontally)
          .widthIn(max = Constants.MAX_CONTENT_WIDTH)
          .fillMaxWidth()
    ) {
      AnimatedVisibility(
        visible = state.isFreeLimitReached,
        enter =
          fadeIn(animationSpec = FloatingEnterEffectSpec) +
            expandVertically(animationSpec = floatingSpatialSpring()),
        exit =
          fadeOut(animationSpec = FloatingExitEffectSpec) +
            shrinkVertically(animationSpec = floatingSpatialSpring()),
      ) {
        FreeLimitBanner(
          addedCount = state.addedFeedCount,
          onUpgradeClick = openPaywall,
          modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
        )
      }

      DiscoverySearchBar(
        query = state.searchQuery,
        onQueryChange = { dispatch(DiscoveryEvent.SearchQueryChanged(it)) },
        onClearClick = { dispatch(DiscoveryEvent.SearchQueryChanged(TextFieldValue())) },
        onSearchAction = {
          focusManager.clearFocus()
          if (state.canShowCustomLookupCard) {
            dispatch(DiscoveryEvent.LookupCustomFeed(state.searchQuery.text))
          }
        },
        modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 6.dp),
      )

      AnimatedVisibility(
        visible = state.categories.isNotEmpty(),
        enter =
          fadeIn(animationSpec = FloatingEnterEffectSpec) +
            expandVertically(animationSpec = floatingSpatialSpring()),
        exit =
          fadeOut(animationSpec = FloatingExitEffectSpec) +
            shrinkVertically(animationSpec = floatingSpatialSpring()),
      ) {
        DiscoveryCategoryChipRail(
          state = state,
          chipListState = chipListState,
          onCategorySelect = { category ->
            focusManager.clearFocus()
            dispatch(DiscoveryEvent.CategorySelected(category))
          },
        )
      }
    }
  }
}

@Composable
internal fun DiscoveryFeedItem(
  feed: DiscoveryFeed,
  isAdded: Boolean,
  isRecentlyAdded: Boolean,
  isLoading: Boolean,
  allowRemoveState: Boolean,
  onAddFeed: () -> Unit,
  onRemoveFeed: () -> Unit,
  onFeedClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp)
        .clip(FeedItemShape)
        .clickable(onClick = onFeedClick)
        .padding(horizontal = 16.dp, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    FeedIcon(
      icon = feed.icon,
      homepageLink = feed.homepageLink,
      showFeedFavIcon = !feed.useFeedIcon,
      contentDescription = null,
      modifier =
        Modifier.requiredSize(44.dp).border(1.dp, colorScheme.outlineVariant, FeedIconShape),
    )

    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = feed.name,
        style = MaterialTheme.typography.titleMedium,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      val displayDescription = remember(feed.description) { feed.description.truncateForDisplay() }
      if (displayDescription.isNotBlank()) {
        Text(
          text = displayDescription,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    DiscoveryFeedActionButton(
      isAdded = isAdded,
      isRecentlyAdded = isRecentlyAdded,
      isLoading = isLoading,
      allowRemoveState = allowRemoveState,
      size = DiscoveryFeedActionSize.Compact,
      onAdd = onAddFeed,
      onRemove = onRemoveFeed,
    )
  }
}

@Composable
internal fun DiscoveryEmptyState(
  hasCategoryFilter: Boolean,
  onClearCategory: () -> Unit,
  modifier: Modifier = Modifier,
) {
  CompactEmptyState(
    message = stringResource(Res.string.discoveryNoResults),
    modifier = modifier,
    action =
      if (hasCategoryFilter) {
        {
          TranslucentButton(
            text = stringResource(Res.string.discoverySearchAllCategories),
            onClick = onClearCategory,
          )
        }
      } else {
        null
      },
  )
}

@Composable
internal fun DirectFeedLookupRow(
  query: String,
  isLoading: Boolean,
  showTopDivider: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme

  Column(modifier = modifier.fillMaxWidth()) {
    if (showTopDivider) {
      HorizontalDivider(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        color = colorScheme.outlineVariant,
      )
    }

    Row(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 8.dp)
          .clip(FeedItemShape)
          .clickable(enabled = !isLoading, onClick = onClick)
          .padding(horizontal = 16.dp, vertical = 14.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
      Icon(
        imageVector = TwineIcons.RSS,
        contentDescription = null,
        modifier = Modifier.requiredSize(24.dp),
        tint = colorScheme.onSurfaceVariant,
      )

      Text(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.discoveryLookupTitle, query),
        style = MaterialTheme.typography.titleMedium,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (isLoading) {
        CircularProgressIndicator(
          modifier = Modifier.requiredSize(20.dp),
          color = colorScheme.primary,
          strokeWidth = 2.dp,
        )
      }
    }
  }
}

@Composable
internal fun DiscoveryOnboardingBottomBar(
  addedFeedCount: Int,
  hasOnboardingFeeds: Boolean,
  onDone: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val isEInkMode = LocalEInkMode.current.enabled
  val colorSpec: FiniteAnimationSpec<Color> = if (isEInkMode) snap() else floatingQuickSpring()
  val containerColor by
    animateColorAsState(
      targetValue = if (hasOnboardingFeeds) colorScheme.primary else Color.Transparent,
      animationSpec = colorSpec,
      label = "OnboardingBottomBarContainerColor",
    )
  val contentColor by
    animateColorAsState(
      targetValue = if (hasOnboardingFeeds) colorScheme.onPrimary else colorScheme.onSurface,
      animationSpec = colorSpec,
      label = "OnboardingBottomBarContentColor",
    )
  val borderColor by
    animateColorAsState(
      targetValue = if (hasOnboardingFeeds) Color.Transparent else colorScheme.outlineVariant,
      animationSpec = colorSpec,
      label = "OnboardingBottomBarBorderColor",
    )

  Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    HorizontalDivider(color = colorScheme.outlineVariant)

    Box(
      modifier =
        Modifier.widthIn(max = Constants.MAX_CONTENT_WIDTH)
          .fillMaxWidth()
          .navigationBarsPadding()
          .padding(horizontal = 24.dp, vertical = 16.dp)
    ) {
      OutlinedButton(
        onClick = onDone,
        modifier = Modifier.fillMaxWidth().height(56.dp),
        shape = MaterialTheme.shapes.extraLarge,
        border = BorderStroke(1.dp, borderColor),
        colors =
          ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
          ),
      ) {
        val label =
          if (hasOnboardingFeeds) {
            pluralStringResource(
              Res.plurals.discoveryOnboardingContinue,
              addedFeedCount,
              addedFeedCount,
            )
          } else {
            stringResource(Res.string.discoveryOnboardingSkip)
          }

        AnimatedContent(
          targetState = label,
          transitionSpec = {
            if (isEInkMode) {
              EnterTransition.None togetherWith ExitTransition.None
            } else {
              fadeIn(animationSpec = FloatingEnterEffectSpec) togetherWith
                fadeOut(animationSpec = FloatingExitEffectSpec)
            }
          },
          label = "OnboardingContinueLabel",
        ) { targetLabel ->
          Text(
            text = targetLabel,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
          )
        }
      }
    }
  }
}

@Composable
private fun FreeLimitBanner(
  addedCount: Int,
  onUpgradeClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val shape = MaterialTheme.shapes.medium

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape)
        .background(colorScheme.surfaceContainerLow, shape)
        .border(1.dp, colorScheme.outlineVariant, shape)
        .clickable(onClick = onUpgradeClick)
        .padding(horizontal = 14.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      modifier = Modifier.weight(1f),
      text =
        stringResource(Res.string.discoveryFreeLimitReached, addedCount, Constants.MAX_FREE_FEEDS),
      style = MaterialTheme.typography.bodySmall,
      color = colorScheme.onSurfaceVariant,
    )

    Text(
      text = stringResource(Res.string.proBadgeLabel),
      style = MaterialTheme.typography.labelLarge,
      fontWeight = FontWeight.SemiBold,
      color = colorScheme.primary,
    )
  }
}

@Composable
private fun DiscoverySearchBar(
  query: TextFieldValue,
  onQueryChange: (TextFieldValue) -> Unit,
  onClearClick: () -> Unit,
  onSearchAction: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyles = LocalTranslucentStyles.current

  TextField(
    modifier =
      modifier
        .fillMaxWidth()
        .requiredHeight(50.dp)
        .border(1.dp, translucentStyles.default.outline, SearchBarShape),
    value = query,
    onValueChange = onQueryChange,
    singleLine = true,
    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colorScheme.onSurface),
    shape = SearchBarShape,
    keyboardOptions =
      KeyboardOptions(
        autoCorrectEnabled = false,
        keyboardType = KeyboardType.Uri,
        imeAction = ImeAction.Search,
      ),
    keyboardActions = KeyboardActions(onSearch = { onSearchAction() }),
    leadingIcon = {
      Icon(
        imageVector = TwineIcons.Search,
        contentDescription = null,
        modifier = Modifier.requiredSize(18.dp),
        tint = colorScheme.onSurfaceVariant,
      )
    },
    trailingIcon = {
      if (query.text.isNotBlank()) {
        IconButton(
          icon = TwineIcons.Close,
          contentDescription = null,
          size = IconButtonSize.Small,
          onClick = onClearClick,
        )
      }
    },
    placeholder = {
      Text(
        text = stringResource(Res.string.discoverySearchHintWithUrl),
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    },
    colors =
      TextFieldDefaults.colors(
        unfocusedContainerColor = translucentStyles.default.background,
        focusedContainerColor = translucentStyles.default.background,
        disabledContainerColor = translucentStyles.default.background,
        focusedIndicatorColor = Color.Transparent,
        unfocusedIndicatorColor = Color.Transparent,
        disabledIndicatorColor = Color.Transparent,
        errorIndicatorColor = Color.Transparent,
        cursorColor = colorScheme.primary,
        selectionColors =
          TextSelectionColors(
            handleColor = colorScheme.primary,
            backgroundColor = colorScheme.primary.copy(alpha = 0.4f),
          ),
      ),
  )
}

@Composable
private fun DiscoveryCategoryChipRail(
  state: DiscoveryState,
  chipListState: androidx.compose.foundation.lazy.LazyListState,
  onCategorySelect: (String?) -> Unit,
  modifier: Modifier = Modifier,
) {
  val countStyle = MaterialTheme.typography.labelMedium

  val scrollbarHoverState = rememberScrollbarHoverState()
  Column(
    modifier =
      modifier.fillMaxWidth().padding(vertical = 8.dp).trackScrollbarHover(scrollbarHoverState)
  ) {
    LazyRow(
      modifier = Modifier.fillMaxWidth().scrollOnMouseWheel(chipListState),
      state = chipListState,
      contentPadding = PaddingValues(horizontal = 24.dp),
      horizontalArrangement = Arrangement.spacedBy(8.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      item(key = "Category:All") {
        SelectablePillChip(
          selected = state.selectedCategory == null,
          label = stringResource(Res.string.discoveryAllCategories),
          onClick = { onCategorySelect(null) },
        )
      }

      items(items = state.groups, key = { "Category:${it.name}" }) { group ->
        val addedCount = state.addedCountForGroup(group)
        SelectablePillChip(
          selected = state.selectedCategory == group.name,
          label = group.name,
          onClick = {
            val nextCategory = if (state.selectedCategory == group.name) null else group.name
            onCategorySelect(nextCategory)
          },
          trailingContent =
            if (addedCount > 0) {
              { colorProducer ->
                BasicText(
                  text = addedCount.toString(),
                  style = countStyle,
                  color = { colorProducer().copy(alpha = 0.72f) },
                )
              }
            } else {
              null
            },
        )
      }
    }

    HorizontalScrollbar(
      listState = chipListState,
      hoverState = scrollbarHoverState,
      modifier = Modifier.fillMaxWidth().padding(start = 24.dp, top = 6.dp, end = 24.dp),
    )
  }
}

private val FeedItemShape = SmoothRoundedCornerShape(20.dp)
private val FeedIconShape = SmoothRoundedCornerShape(25)
private val SearchBarShape = RoundedCornerShape(50)
