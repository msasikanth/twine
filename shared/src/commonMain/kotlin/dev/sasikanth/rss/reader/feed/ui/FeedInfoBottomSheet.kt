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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.sasikanth.rss.reader.components.Button
import dev.sasikanth.rss.reader.components.ContextActionItem
import dev.sasikanth.rss.reader.components.FeedIconPicker
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.Switch
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.feed.FeedEvent
import dev.sasikanth.rss.reader.feed.FeedState
import dev.sasikanth.rss.reader.feed.FeedUrlUpdateError
import dev.sasikanth.rss.reader.feed.FeedViewModel
import dev.sasikanth.rss.reader.feedhealth.toDisplayMessage
import dev.sasikanth.rss.reader.notifications.isNotificationsSupported
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.CopyLink
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.FilterList
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Website
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import dev.sasikanth.rss.reader.utils.toClipEntry
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionDelete
import twine.shared.generated.resources.alwaysFetchSourceArticle
import twine.shared.generated.resources.blockedWords
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.contentFiltersActiveCount
import twine.shared.generated.resources.delete
import twine.shared.generated.resources.enableNotifications
import twine.shared.generated.resources.feedEditUrlAction
import twine.shared.generated.resources.feedEditUrlDuplicate
import twine.shared.generated.resources.feedEditUrlHint
import twine.shared.generated.resources.feedEditUrlInvalid
import twine.shared.generated.resources.feedEditUrlSave
import twine.shared.generated.resources.feedEditUrlTitle
import twine.shared.generated.resources.feedFetchErrorTitle
import twine.shared.generated.resources.feedHealthOpenDashboard
import twine.shared.generated.resources.feedHealthPauseUpdates
import twine.shared.generated.resources.feedHealthRetry
import twine.shared.generated.resources.feedOptionCopyLink
import twine.shared.generated.resources.feedOptionWebsite
import twine.shared.generated.resources.feedSyncErrorDescription
import twine.shared.generated.resources.feedSyncErrorTitle
import twine.shared.generated.resources.feedTitleHint
import twine.shared.generated.resources.hidePostsFromHome
import twine.shared.generated.resources.markAsRead
import twine.shared.generated.resources.noUnreadPostsInFeed
import twine.shared.generated.resources.numberOfUnreadPostsInFeed
import twine.shared.generated.resources.removeFeed
import twine.shared.generated.resources.removeFeedDesc

private val HORIZONTAL_PADDING = 24.dp

internal enum class FeedInfoStep {
  Details,
  EditUrl,
  ConfirmDelete,
}

@Composable
fun FeedInfoBottomSheet(
  feedViewModel: FeedViewModel,
  dismiss: () -> Unit,
  modifier: Modifier = Modifier,
  openFeedHealth: (() -> Unit)? = null,
  openBlockedWords: ((feedId: String, openAddSheet: Boolean) -> Unit)? = null,
) {
  val state by feedViewModel.state.collectAsStateWithLifecycle()

  LaunchedEffect(state.dismissSheet) {
    if (state.dismissSheet) {
      dismiss()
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
                onShowFeedFavIconChanged = { newValue ->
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
                onValueChanged = { newValue, feedId ->
                  dispatch(FeedEvent.OnAlwaysFetchSourceArticleChanged(newValue, feedId))
                },
              )

              Divider(horizontalInsets = HORIZONTAL_PADDING)

              HidePostsFromAllFeedsSwitch(
                feed = feed,
                onValueChanged = { newValue, feedId ->
                  dispatch(FeedEvent.OnHideFromAllFeedsChanged(newValue, feedId))
                },
              )

              if (state.canPauseFeed) {
                Divider(horizontalInsets = HORIZONTAL_PADDING)

                PauseFeedUpdatesSwitch(
                  feed = feed,
                  onValueChanged = { isPaused, feedId ->
                    dispatch(FeedEvent.OnPauseFeedChanged(isPaused, feedId))
                  },
                )
              }

              if (isNotificationsSupported) {
                Divider(horizontalInsets = HORIZONTAL_PADDING)

                EnableNotificationsSwitch(
                  feed = feed,
                  globalNotificationsEnabled = state.globalNotificationsEnabled,
                  onValueChanged = { newValue, feedId ->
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
private fun EditFeedUrlStep(
  feed: Feed,
  isUpdatingUrl: Boolean,
  urlUpdateError: FeedUrlUpdateError?,
  onClearError: () -> Unit,
  onCancel: () -> Unit,
  onSave: (String) -> Unit,
) {
  val urlInput = remember(feed.id, feed.link) { TextFieldState(feed.link) }
  val focusManager = LocalFocusManager.current
  val textSelectionColors =
    TextSelectionColors(
      handleColor = AppTheme.colorScheme.primary,
      backgroundColor = AppTheme.colorScheme.primary.copy(0.4f),
    )

  LaunchedEffect(urlInput) {
    snapshotFlow { urlInput.text.toString() }.drop(1).collectLatest { onClearError() }
  }

  Column(
    modifier =
      Modifier.fillMaxWidth().padding(horizontal = HORIZONTAL_PADDING).padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = stringResource(Res.string.feedEditUrlTitle),
      style = MaterialTheme.typography.titleLarge,
      color = AppTheme.colorScheme.onSurface,
    )

    Column(
      modifier =
        Modifier.fillMaxWidth()
          .clip(MaterialTheme.shapes.largeIncreased)
          .background(AppTheme.colorScheme.surfaceContainerLow)
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = stringResource(Res.string.feedEditUrlHint),
        style = MaterialTheme.typography.labelSmall,
        color = AppTheme.colorScheme.onSurfaceVariant,
      )

      CompositionLocalProvider(LocalTextSelectionColors provides textSelectionColors) {
        BasicTextField(
          modifier = Modifier.fillMaxWidth(),
          state = urlInput,
          enabled = !isUpdatingUrl,
          keyboardOptions =
            KeyboardOptions(
              autoCorrectEnabled = false,
              keyboardType = KeyboardType.Uri,
              imeAction = ImeAction.Done,
            ),
          onKeyboardAction = {
            focusManager.clearFocus()
            onSave(urlInput.text.toString())
          },
          lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
          textStyle =
            MaterialTheme.typography.bodyMedium.copy(color = AppTheme.colorScheme.onSurface),
          cursorBrush = SolidColor(AppTheme.colorScheme.onSurface),
        )
      }
    }

    if (urlUpdateError != null) {
      val errorMessage =
        when (urlUpdateError) {
          FeedUrlUpdateError.InvalidUrl -> stringResource(Res.string.feedEditUrlInvalid)
          FeedUrlUpdateError.DuplicateUrl -> stringResource(Res.string.feedEditUrlDuplicate)
          is FeedUrlUpdateError.FetchFailed -> {
            val base = urlUpdateError.errorType.toDisplayMessage()
            if (!urlUpdateError.detail.isNullOrBlank()) "$base (${urlUpdateError.detail})" else base
          }
        }
      Text(
        text = errorMessage,
        style = MaterialTheme.typography.bodySmall,
        color = AppTheme.colorScheme.error,
      )
    }

    Spacer(Modifier.requiredHeight(4.dp))

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      TranslucentButton(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.buttonCancel),
        enabled = !isUpdatingUrl,
        onClick = onCancel,
      )

      Spacer(Modifier.requiredWidth(16.dp))

      Button(
        modifier = Modifier.weight(1f),
        enabled = !isUpdatingUrl && urlInput.text.isNotBlank(),
        shape = RoundedCornerShape(50),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = AppTheme.colorScheme.inverseSurface,
            contentColor = AppTheme.colorScheme.inverseOnSurface,
            disabledContainerColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            disabledContentColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.38f),
          ),
        onClick = {
          focusManager.clearFocus()
          onSave(urlInput.text.toString())
        },
      ) {
        if (isUpdatingUrl) {
          CircularProgressIndicator(
            modifier = Modifier.requiredSize(18.dp),
            strokeWidth = 2.dp,
            color = AppTheme.colorScheme.inverseOnSurface,
          )
        } else {
          Text(
            text = stringResource(Res.string.feedEditUrlSave),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

@Composable
private fun FeedHealthErrorBanner(
  feed: Feed,
  isRetrying: Boolean,
  canRetry: Boolean,
  onRetryClick: () -> Unit,
  onOpenFeedHealth: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val isSyncError = feed.syncError != null
  val title =
    if (isSyncError) {
      stringResource(Res.string.feedSyncErrorTitle)
    } else {
      stringResource(Res.string.feedFetchErrorTitle)
    }
  val summary =
    if (isSyncError) {
      stringResource(Res.string.feedSyncErrorDescription)
    } else {
      feed.lastFetchErrorType.toDisplayMessage()
    }
  val detail = feed.syncError ?: feed.lastFetchErrorMessage

  val hasActions = canRetry || onOpenFeedHealth != null

  Column(
    modifier =
      modifier
        .clip(MaterialTheme.shapes.large)
        .background(AppTheme.colorScheme.surfaceContainerHigh)
        .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = if (hasActions) 4.dp else 12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = title,
      color = AppTheme.colorScheme.error,
      style = MaterialTheme.typography.labelLarge,
    )

    Text(
      text = summary,
      color = AppTheme.colorScheme.onSurface,
      style = MaterialTheme.typography.bodySmall,
    )

    if (!detail.isNullOrBlank()) {
      Text(
        text = detail,
        color = AppTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (hasActions) {
      Row(
        modifier = Modifier.offset(x = (-12).dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (canRetry) {
          TextButton(
            enabled = !isRetrying,
            onClick = onRetryClick,
            shape = MaterialTheme.shapes.medium,
            colors =
              ButtonDefaults.textButtonColors(
                contentColor = AppTheme.colorScheme.primary,
                disabledContentColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.38f),
              ),
          ) {
            if (isRetrying) {
              CircularProgressIndicator(
                modifier = Modifier.requiredSize(16.dp),
                strokeWidth = 2.dp,
                color = AppTheme.colorScheme.primary,
              )
            } else {
              Icon(
                modifier = Modifier.requiredSize(16.dp),
                imageVector = TwineIcons.Refresh,
                contentDescription = null,
              )
            }
            Spacer(Modifier.requiredWidth(6.dp))
            Text(
              text = stringResource(Res.string.feedHealthRetry),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        if (onOpenFeedHealth != null) {
          TextButton(
            onClick = onOpenFeedHealth,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colorScheme.onSurface),
          ) {
            Text(
              text = stringResource(Res.string.feedHealthOpenDashboard),
              style = MaterialTheme.typography.labelLarge,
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
  modifier: Modifier = Modifier,
  onFeedNameChange: (String) -> Unit,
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

      // Debounce input changes
      LaunchedEffect(input) {
        snapshotFlow { input.text.toString() }
          .collectLatest { name ->
            if (name.isBlank()) return@collectLatest
            delay(500.milliseconds)
            onFeedNameChange(name)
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

@Composable
private fun FeedOptions(feed: Feed, onRequestDelete: () -> Unit, modifier: Modifier = Modifier) {
  val coroutineScope = rememberCoroutineScope()
  val linkHandler = LocalLinkHandler.current
  val clipboard = LocalClipboard.current

  Row(modifier = modifier) {
    ContextActionItem(
      icon = TwineIcons.CopyLink,
      label = stringResource(Res.string.feedOptionCopyLink),
      modifier = Modifier.weight(1f),
      onClick = { coroutineScope.launch { clipboard.setClipEntry(feed.link.toClipEntry()) } },
    )

    ContextActionItem(
      icon = TwineIcons.Website,
      label = stringResource(Res.string.feedOptionWebsite),
      modifier = Modifier.weight(1f),
      onClick = { coroutineScope.launch { linkHandler.openLink(feed.link) } },
    )

    ContextActionItem(
      icon = TwineIcons.DeleteOutline,
      label = stringResource(Res.string.actionDelete),
      modifier = Modifier.weight(1f),
      onClick = onRequestDelete,
    )
  }
}

@Composable
private fun AlwaysFetchSourceArticleSwitch(
  feed: Feed,
  modifier: Modifier = Modifier,
  onValueChanged: (newValue: Boolean, feedId: String) -> Unit,
) {
  FeedOptionSwitch(
    title = stringResource(Res.string.alwaysFetchSourceArticle),
    checked = feed.alwaysFetchSourceArticle,
    modifier = modifier,
    onValueChanged = { newValue -> onValueChanged(newValue, feed.id) },
  )
}

@Composable
private fun PauseFeedUpdatesSwitch(
  feed: Feed,
  modifier: Modifier = Modifier,
  onValueChanged: (isPaused: Boolean, feedId: String) -> Unit,
) {
  FeedOptionSwitch(
    title = stringResource(Res.string.feedHealthPauseUpdates),
    checked = feed.isPaused,
    modifier = modifier,
    onValueChanged = { isPaused -> onValueChanged(isPaused, feed.id) },
  )
}

@Composable
private fun HidePostsFromAllFeedsSwitch(
  feed: Feed,
  modifier: Modifier = Modifier,
  onValueChanged: (newValue: Boolean, feedId: String) -> Unit,
) {
  FeedOptionSwitch(
    title = stringResource(Res.string.hidePostsFromHome),
    checked = feed.hideFromAllFeeds,
    modifier = modifier,
    onValueChanged = { newValue -> onValueChanged(newValue, feed.id) },
  )
}

@Composable
private fun EnableNotificationsSwitch(
  feed: Feed,
  globalNotificationsEnabled: Boolean,
  modifier: Modifier = Modifier,
  onValueChanged: (newValue: Boolean, feedId: String) -> Unit,
) {
  FeedOptionSwitch(
    title = stringResource(Res.string.enableNotifications),
    checked = globalNotificationsEnabled && feed.enableNotifications,
    modifier = modifier,
    onValueChanged = { newValue -> onValueChanged(newValue, feed.id) },
  )
}

@Composable
private fun FeedOptionSwitch(
  title: String,
  checked: Boolean,
  onValueChanged: (Boolean) -> Unit,
  modifier: Modifier = Modifier,
) {
  var checkedState by remember(checked) { mutableStateOf(checked) }

  Row(
    modifier =
      Modifier.clickable {
          checkedState = !checkedState
          onValueChanged(checkedState)
        }
        .padding(vertical = 4.dp, horizontal = HORIZONTAL_PADDING),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      modifier = Modifier.weight(1f),
      text = title,
      color = AppTheme.colorScheme.onSurface,
      style = MaterialTheme.typography.titleMedium,
    )

    Spacer(Modifier.width(16.dp))

    Switch(
      modifier = modifier,
      checked = checkedState,
      onCheckedChange = { newValue -> onValueChanged(newValue) },
    )
  }
}

@Composable
private fun ContentFiltersRow(
  activeCount: Int,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clickable(onClick = onClick)
        .padding(vertical = 12.dp, horizontal = HORIZONTAL_PADDING),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
      Text(
        text = stringResource(Res.string.blockedWords),
        color = AppTheme.colorScheme.onSurface,
        style = MaterialTheme.typography.titleMedium,
      )

      if (activeCount > 0) {
        Text(
          text =
            pluralStringResource(Res.plurals.contentFiltersActiveCount, activeCount, activeCount),
          color = AppTheme.colorScheme.onSurfaceVariant,
          style = MaterialTheme.typography.bodySmall,
        )
      }
    }

    Spacer(Modifier.width(16.dp))

    Icon(
      imageVector = TwineIcons.FilterList,
      contentDescription = null,
      tint = AppTheme.colorScheme.onSurfaceVariant,
      modifier = Modifier.requiredSize(20.dp),
    )
  }
}

@Composable
private fun Divider(horizontalInsets: Dp = 0.dp) {
  HorizontalDivider(
    modifier = Modifier.padding(vertical = 8.dp, horizontal = horizontalInsets),
    color = AppTheme.colorScheme.outlineVariant,
  )
}
