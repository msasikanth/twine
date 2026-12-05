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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import dev.sasikanth.rss.reader.components.ContextActionItem
import dev.sasikanth.rss.reader.components.FeedIconPicker
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.Switch
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.feed.FeedEvent
import dev.sasikanth.rss.reader.feed.FeedViewModel
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.CopyLink
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Website
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import dev.sasikanth.rss.reader.utils.toClipEntry
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.actionDelete
import twine.shared.generated.resources.alwaysFetchSourceArticle
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.delete
import twine.shared.generated.resources.enableNotifications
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

private enum class FeedInfoStep {
  Details,
  ConfirmDelete,
}

@Composable
fun FeedInfoBottomSheet(
  feedViewModel: FeedViewModel,
  dismiss: () -> Unit,
  modifier: Modifier = Modifier,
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
      val feed = state.feed
      var step by remember(feed?.id) { mutableStateOf(FeedInfoStep.Details) }
      val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

      NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = step == FeedInfoStep.ConfirmDelete,
      ) {
        step = FeedInfoStep.Details
      }

      AnimatedContent(
        targetState = step,
        transitionSpec = {
          horizontalStepTransform(
            forward = targetState == FeedInfoStep.ConfirmDelete,
            isRtl = isRtl,
          )
        },
        label = "FeedInfoBottomSheetStep",
      ) { currentStep ->
        when (currentStep) {
          FeedInfoStep.Details -> {
            Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
              if (feed != null) {
                FeedIconPicker(
                  modifier = Modifier.align(Alignment.CenterHorizontally),
                  icon = feed.icon,
                  homepageLink = feed.homepageLink,
                  showFeedFavIcon = feed.showFeedFavIcon,
                  onShowFeedFavIconChanged = { newValue ->
                    feedViewModel.dispatch(FeedEvent.OnShowFeedFavIconChanged(newValue, feed.id))
                  },
                )

                Spacer(Modifier.requiredHeight(16.dp))

                FeedLabelInput(
                  modifier = Modifier.padding(horizontal = HORIZONTAL_PADDING),
                  feed = feed,
                  onFeedNameChange = { newFeedName ->
                    feedViewModel.dispatch(
                      FeedEvent.OnFeedNameChanged(newFeedName = newFeedName, feedId = feed.id)
                    )
                  },
                )

                val syncError = feed.syncError
                if (syncError != null) {
                  Spacer(Modifier.requiredHeight(16.dp))

                  FeedSyncError(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = HORIZONTAL_PADDING),
                    syncError = syncError,
                  )
                }

                Spacer(Modifier.requiredHeight(8.dp))

                FeedUnreadCount(
                  modifier = Modifier.fillMaxWidth().padding(horizontal = HORIZONTAL_PADDING),
                  numberOfUnreadPosts = feed.numberOfUnreadPosts,
                  onMarkPostsAsRead = {
                    feedViewModel.dispatch(FeedEvent.OnMarkPostsAsRead(feed.id))
                  },
                )

                Divider()

                AlwaysFetchSourceArticleSwitch(
                  feed = feed,
                  onValueChanged = { newValue, feedId ->
                    feedViewModel.dispatch(
                      FeedEvent.OnAlwaysFetchSourceArticleChanged(newValue, feedId)
                    )
                  },
                )

                Divider(horizontalInsets = HORIZONTAL_PADDING)

                HidePostsFromAllFeedsSwitch(
                  feed = feed,
                  onValueChanged = { newValue, feedId ->
                    feedViewModel.dispatch(FeedEvent.OnHideFromAllFeedsChanged(newValue, feedId))
                  },
                )

                if (platform != Platform.Apple) {
                  Divider(horizontalInsets = HORIZONTAL_PADDING)

                  EnableNotificationsSwitch(
                    feed = feed,
                    globalNotificationsEnabled = state.globalNotificationsEnabled,
                    onValueChanged = { newValue, feedId ->
                      feedViewModel.dispatch(
                        FeedEvent.OnEnableNotificationsChanged(newValue, feedId)
                      )
                    },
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
          }
          FeedInfoStep.ConfirmDelete -> {
            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .padding(horizontal = HORIZONTAL_PADDING)
                  .padding(bottom = 24.dp),
              verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
              Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
              ) {
                IconButton(
                  icon = TwineIcons.ArrowBack,
                  contentDescription = stringResource(Res.string.buttonGoBack),
                  onClick = { step = FeedInfoStep.Details },
                )

                Text(
                  text = stringResource(Res.string.removeFeed),
                  style = MaterialTheme.typography.titleLarge,
                  color = AppTheme.colorScheme.onSurface,
                )
              }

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
                    feedViewModel.dispatch(FeedEvent.RemoveFeedClicked)
                    step = FeedInfoStep.Details
                  },
                )
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun FeedSyncError(syncError: String, modifier: Modifier = Modifier) {
  Column(
    modifier =
      modifier
        .clip(RoundedCornerShape(16.dp))
        .background(AppTheme.colorScheme.surfaceContainerHigh)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = stringResource(Res.string.feedSyncErrorTitle),
      color = AppTheme.colorScheme.error,
      style = MaterialTheme.typography.labelLarge,
    )

    Text(
      text = stringResource(Res.string.feedSyncErrorDescription),
      color = AppTheme.colorScheme.onSurface,
      style = MaterialTheme.typography.bodySmall,
    )

    Text(
      text = syncError,
      color = AppTheme.colorScheme.onSurfaceVariant,
      style = MaterialTheme.typography.bodySmall,
    )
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
  modifier: Modifier = Modifier,
  onFeedNameChange: (String) -> Unit,
) {
  Row(
    Modifier.then(modifier)
      .clip(RoundedCornerShape(24.dp))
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
        modifier = Modifier.padding(end = 32.dp),
      )

      Text(
        modifier = Modifier.padding(end = 8.dp),
        text = feed.link,
        maxLines = 2,
        overflow = TextOverflow.MiddleEllipsis,
        style = MaterialTheme.typography.labelSmall,
        color = AppTheme.colorScheme.onSurfaceVariant,
      )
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
private fun Divider(horizontalInsets: Dp = 0.dp) {
  HorizontalDivider(
    modifier = Modifier.padding(vertical = 8.dp, horizontal = horizontalInsets),
    color = AppTheme.colorScheme.outlineVariant,
  )
}
