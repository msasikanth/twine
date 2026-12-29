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

package dev.sasikanth.rss.reader.feed.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.sasikanth.rss.reader.components.FeedIconPicker
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.feed.FeedEvent
import dev.sasikanth.rss.reader.feed.FeedState
import dev.sasikanth.rss.reader.feed.FeedViewModel
import dev.sasikanth.rss.reader.notifications.isNotificationsSupported
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.delete
import twine.shared.generated.resources.feedEditUrlAction
import twine.shared.generated.resources.feedTitleHint
import twine.shared.generated.resources.markAsRead
import twine.shared.generated.resources.noUnreadPostsInFeed
import twine.shared.generated.resources.numberOfUnreadPostsInFeed
import twine.shared.generated.resources.removeFeed
import twine.shared.generated.resources.removeFeedDesc

@Composable
fun FeedInfoBottomSheet(
  feedViewModel: FeedViewModel,
  dismiss: () -> Unit,
  modifier: Modifier = Modifier,
  openFeedHealth: (() -> Unit)? = null,
  openBlockedWords: ((feedId: String, openAddSheet: Boolean) -> Unit)? = null,
) {
  val state by feedViewModel.state.collectAsStateWithLifecycle()
  val currentDismiss by rememberUpdatedState(dismiss)

  LaunchedEffect(state.dismissSheet) {
    if (state.dismissSheet) {
      currentDismiss()
    }
  }

  AppTheme(useDarkTheme = true) {
    val translucentStyle = LocalTranslucentStyles.current

    ModalSheet(
      modifier = Modifier.then(modifier),
      onDismissRequest = { dismiss() },
      containerColor = translucentStyle.default.background.compositeOver(Color.Black),
      contentColor = Color.Unspecified,
      contentWindowInsets = {
        WindowInsets.systemBars
          .only(WindowInsetsSides.Bottom)
          .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
      },
    ) {
      FeedInfoSheetContent(
        state = state,
        dispatch = feedViewModel::dispatch,
        openFeedHealth = openFeedHealth,
        openBlockedWords = openBlockedWords,
      )
    }
  }
}

@Composable
internal fun FeedInfoSheetContent(
  state: FeedState,
  dispatch: (FeedEvent) -> Unit,
  modifier: Modifier = Modifier,
  openFeedHealth: (() -> Unit)? = null,
  openBlockedWords: ((feedId: String, openAddSheet: Boolean) -> Unit)? = null,
  initialStep: FeedInfoStep = FeedInfoStep.Details,
) {
  val feed = state.feed
  var step by remember(feed?.id, initialStep) { mutableStateOf(initialStep) }
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

  LaunchedEffect(state.urlUpdatedEventId) {
    if (state.urlUpdatedEventId > 0) {
      step = FeedInfoStep.Details
    }
  }

  NavigationBackHandler(
    state = rememberNavigationEventState(NavigationEventInfo.None),
    isBackEnabled = step != FeedInfoStep.Details,
  ) {
    if (step == FeedInfoStep.EditUrl) {
      dispatch(FeedEvent.ClearUrlUpdateError)
    }
    step = FeedInfoStep.Details
  }

  AnimatedContent(
    targetState = step,
    modifier = modifier,
    transitionSpec = {
      horizontalStepTransform(forward = targetState != FeedInfoStep.Details, isRtl = isRtl)
    },
    label = "FeedInfoBottomSheetStep",
  ) { currentStep ->
    when (currentStep) {
      FeedInfoStep.Details -> {
        val scrollState = rememberScrollState()
        val scrollbarHoverState = rememberScrollbarHoverState()
        Box(modifier = Modifier.fillMaxWidth().trackScrollbarHover(scrollbarHoverState)) {
          Column(modifier = Modifier.fillMaxWidth().verticalScroll(scrollState)) {
            if (feed != null) {
              FeedIconPicker(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                icon = feed.icon,
                homepageLink = feed.homepageLink,
                showFeedFavIcon = feed.showFeedFavIcon,
                onShowFeedFavIconChange = { newValue ->
                  dispatch(FeedEvent.OnShowFeedFavIconChanged(newValue, feed.id))
                },
              )

              Spacer(Modifier.requiredHeight(16.dp))

              FeedLabelInput(
                modifier = Modifier.padding(horizontal = HORIZONTAL_PADDING),
                feed = feed,
                canEditUrl = state.canEditFeedUrl,
                onFeedNameChange = { newFeedName ->
                  dispatch(FeedEvent.OnFeedNameChanged(newFeedName = newFeedName, feedId = feed.id))
                },
                onEditUrlClick = {
                  dispatch(FeedEvent.ClearUrlUpdateError)
                  step = FeedInfoStep.EditUrl
                },
              )

              val hasHealthError =
                feed.syncError != null || (feed.consecutiveFetchErrors > 0 && !feed.isPaused)
              if (hasHealthError) {
                Spacer(Modifier.requiredHeight(16.dp))

                FeedHealthErrorBanner(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = HORIZONTAL_PADDING),
                  feed = feed,
                  isRetrying = state.isRetrying,
                  canRetry = !state.isServerManagedWithoutHealth || feed.syncError != null,
                  onRetryClick = { dispatch(FeedEvent.OnRetryFeed(feed.id)) },
                  onOpenFeedHealth = openFeedHealth,
                )
              }

              Spacer(Modifier.requiredHeight(8.dp))

              FeedUnreadCount(
                modifier = Modifier.fillMaxWidth().padding(horizontal = HORIZONTAL_PADDING),
                numberOfUnreadPosts = feed.numberOfUnreadPosts,
                onMarkPostsAsRead = { dispatch(FeedEvent.OnMarkPostsAsRead(feed.id)) },
              )

              Divider()

              AlwaysFetchSourceArticleSwitch(
                feed = feed,
                onValueChange = { newValue, feedId ->
                  dispatch(FeedEvent.OnAlwaysFetchSourceArticleChanged(newValue, feedId))
                },
              )

              Divider(horizontalInsets = HORIZONTAL_PADDING)

              HidePostsFromAllFeedsSwitch(
                feed = feed,
                onValueChange = { newValue, feedId ->
                  dispatch(FeedEvent.OnHideFromAllFeedsChanged(newValue, feedId))
                },
              )

              if (state.canPauseFeed) {
                Divider(horizontalInsets = HORIZONTAL_PADDING)

                PauseFeedUpdatesSwitch(
                  feed = feed,
                  onValueChange = { isPaused, feedId ->
                    dispatch(FeedEvent.OnPauseFeedChanged(isPaused, feedId))
                  },
                )
              }

              if (isNotificationsSupported) {
                Divider(horizontalInsets = HORIZONTAL_PADDING)

                EnableNotificationsSwitch(
                  feed = feed,
                  globalNotificationsEnabled = state.globalNotificationsEnabled,
                  onValueChange = { newValue, feedId ->
                    dispatch(FeedEvent.OnEnableNotificationsChanged(newValue, feedId))
                  },
                )
              }

              if (openBlockedWords != null) {
                Divider(horizontalInsets = HORIZONTAL_PADDING)

                ContentFiltersRow(
                  activeCount = state.activeContentFiltersCount,
                  onClick = { openBlockedWords(feed.id, state.scopedContentFiltersCount == 0) },
                )
              }

              Divider()

              FeedOptions(
                modifier = Modifier.padding(horizontal = HORIZONTAL_PADDING),
                feed = feed,
                onRequestDelete = { step = FeedInfoStep.ConfirmDelete },
              )

              Spacer(Modifier.requiredHeight(8.dp))
            } else {
              CircularProgressIndicator(
                modifier = Modifier.align(Alignment.CenterHorizontally),
                color = AppTheme.colorScheme.primary,
              )
            }
          }

          VerticalScrollbar(
            scrollState = scrollState,
            hoverState = scrollbarHoverState,
            modifier =
              Modifier.align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
          )
        }
      }
      FeedInfoStep.EditUrl -> {
        if (feed != null) {
          EditFeedUrlStep(
            feed = feed,
            isUpdatingUrl = state.isUpdatingUrl,
            urlUpdateError = state.urlUpdateError,
            onClearError = { dispatch(FeedEvent.ClearUrlUpdateError) },
            onCancel = {
              dispatch(FeedEvent.ClearUrlUpdateError)
              step = FeedInfoStep.Details
            },
            onSave = { newUrl -> dispatch(FeedEvent.OnUpdateFeedUrl(newUrl, feed.id)) },
          )
        }
      }
      FeedInfoStep.ConfirmDelete -> {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .padding(horizontal = HORIZONTAL_PADDING)
              .padding(bottom = 24.dp),
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text = stringResource(Res.string.removeFeed),
            style = MaterialTheme.typography.titleLarge,
            color = AppTheme.colorScheme.onSurface,
          )

          Text(
            text = stringResource(Res.string.removeFeedDesc, feed?.name.orEmpty()),
            style = MaterialTheme.typography.bodyMedium,
            color = AppTheme.colorScheme.onSurfaceVariant,
          )

          Spacer(Modifier.requiredHeight(8.dp))

          Row(modifier = Modifier.fillMaxWidth()) {
            InverseButton(
              modifier = Modifier.weight(1f),
              text = stringResource(Res.string.buttonCancel),
              onClick = { step = FeedInfoStep.Details },
            )

            Spacer(Modifier.requiredWidth(16.dp))

            TranslucentButton(
              modifier = Modifier.weight(1f),
              text = stringResource(Res.string.delete),
              onClick = {
                dispatch(FeedEvent.RemoveFeedClicked)
                step = FeedInfoStep.Details
              },
            )
          }
        }
      }
    }
  }
}

@Composable
private fun FeedUnreadCount(
  numberOfUnreadPosts: Long,
  modifier: Modifier = Modifier,
  onMarkPostsAsRead: () -> Unit,
) {
  Row(
    modifier = modifier,
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Spacer(Modifier.requiredWidth(8.dp))

    val hasUnreadPosts = numberOfUnreadPosts > 0
    val text =
      if (hasUnreadPosts) {
        pluralStringResource(
          Res.plurals.numberOfUnreadPostsInFeed,
          numberOfUnreadPosts.toInt(),
          numberOfUnreadPosts,
        )
      } else {
        stringResource(Res.string.noUnreadPostsInFeed)
      }

    Text(
      modifier = Modifier.weight(1f),
      text = text,
      color = AppTheme.colorScheme.onSurface,
      style = MaterialTheme.typography.labelLarge,
      textAlign = TextAlign.Start,
    )

    TextButton(
      enabled = hasUnreadPosts,
      onClick = onMarkPostsAsRead,
      shape = MaterialTheme.shapes.medium,
      colors =
        ButtonDefaults.textButtonColors(
          disabledContentColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.38f),
          contentColor = AppTheme.colorScheme.primary,
        ),
    ) {
      Icon(
        modifier = Modifier.requiredSize(18.dp),
        imageVector = TwineIcons.Check,
        contentDescription = null,
      )

      Spacer(Modifier.requiredWidth(8.dp))

      Text(
        text = stringResource(Res.string.markAsRead),
        style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}

@Composable
private fun FeedLabelInput(
  feed: Feed,
  canEditUrl: Boolean,
  onFeedNameChange: (String) -> Unit,
  modifier: Modifier = Modifier,
  onEditUrlClick: () -> Unit,
) {
  Row(
    Modifier.then(modifier)
      .clip(SmoothRoundedCornerShape(24.dp))
      .background(AppTheme.colorScheme.surfaceContainerLow)
      .padding(12.dp)
      .fillMaxWidth()
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
      Text(
        text = stringResource(Res.string.feedTitleHint),
        style = MaterialTheme.typography.labelSmall,
        color = AppTheme.colorScheme.onSurfaceVariant,
      )

      val input = remember(feed.name) { TextFieldState(feed.name) }
      val focusManager = LocalFocusManager.current
      val keyboardState by keyboardVisibilityAsState()

      LaunchedEffect(keyboardState) {
        if (keyboardState == KeyboardState.Closed) focusManager.clearFocus()
      }

      val textSelectionColors =
        TextSelectionColors(
          handleColor = AppTheme.colorScheme.primary,
          backgroundColor = AppTheme.colorScheme.primary.copy(0.4f),
        )

      val currentOnFeedNameChange by rememberUpdatedState(onFeedNameChange)

      // Debounce input changes
      LaunchedEffect(input) {
        snapshotFlow { input.text.toString() }
          .collectLatest { name ->
            if (name.isBlank()) return@collectLatest
            delay(500.milliseconds)
            currentOnFeedNameChange(name)
          }
      }

      CompositionLocalProvider(LocalTextSelectionColors provides textSelectionColors) {
        BasicTextField(
          modifier = Modifier.fillMaxWidth(),
          state = input,
          keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
          onKeyboardAction = {
            focusManager.clearFocus()
            onFeedNameChange(input.text.toString())
          },
          lineLimits = TextFieldLineLimits.SingleLine,
          textStyle =
            MaterialTheme.typography.titleMedium.copy(color = AppTheme.colorScheme.onSurface),
          cursorBrush = SolidColor(AppTheme.colorScheme.onSurface),
        )
      }

      HorizontalDivider(
        color = AppTheme.colorScheme.outline,
        modifier = Modifier.padding(end = if (canEditUrl) 0.dp else 32.dp),
      )

      Row(
        modifier =
          Modifier.fillMaxWidth()
            .then(
              if (canEditUrl) {
                Modifier.clip(SmoothRoundedCornerShape(10.dp)).clickable(onClick = onEditUrlClick)
              } else {
                Modifier
              }
            ),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          modifier = Modifier.weight(1f).padding(end = 8.dp),
          text = feed.link,
          maxLines = 2,
          overflow = TextOverflow.MiddleEllipsis,
          style = MaterialTheme.typography.labelSmall,
          color = AppTheme.colorScheme.onSurfaceVariant,
        )

        if (canEditUrl) {
          IconButton(
            icon = TwineIcons.Edit,
            contentDescription = stringResource(Res.string.feedEditUrlAction),
            size = IconButtonSize.Small,
            tint = AppTheme.colorScheme.onSurfaceVariant,
            onClick = onEditUrlClick,
          )
        }
      }
    }
  }
}

internal val HORIZONTAL_PADDING = 24.dp

internal enum class FeedInfoStep {
  Details,
  EditUrl,
  ConfirmDelete,
}
