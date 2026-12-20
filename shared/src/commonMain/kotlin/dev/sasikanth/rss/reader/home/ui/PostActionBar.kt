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
package dev.sasikanth.rss.reader.home.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.LocalAppCoroutineScope
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.AudioDownloadStatus
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.media.LocalAudioDownloadManager
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.ArrowUp
import dev.sasikanth.rss.reader.resources.icons.Bookmark
import dev.sasikanth.rss.reader.resources.icons.Bookmarked
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Comments
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Download
import dev.sasikanth.rss.reader.resources.icons.DownloadDone
import dev.sasikanth.rss.reader.resources.icons.MoreHorizFilled
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.Share
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Visibility
import dev.sasikanth.rss.reader.resources.icons.VisibilityOff
import dev.sasikanth.rss.reader.resources.icons.Website
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareResult
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.buildSmoothRectPath
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.formatCompactDuration
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.audioDownloadFailed
import twine.shared.generated.resources.audioDownloaded
import twine.shared.generated.resources.bookmark
import twine.shared.generated.resources.cancelDownload
import twine.shared.generated.resources.comments
import twine.shared.generated.resources.downloadAudio
import twine.shared.generated.resources.markAboveAsRead
import twine.shared.generated.resources.markAsRead
import twine.shared.generated.resources.markAsUnRead
import twine.shared.generated.resources.markBelowAsRead
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.openWebsite
import twine.shared.generated.resources.readingTimeEstimate
import twine.shared.generated.resources.removeDownload
import twine.shared.generated.resources.retryDownload
import twine.shared.generated.resources.share
import twine.shared.generated.resources.shareLinkCopied
import twine.shared.generated.resources.unBookmark

@Immutable
internal data class PostActionLabels(
  val comments: String,
  val bookmark: String,
  val unBookmark: String,
  val moreMenuOptions: String,
)

@Composable
internal fun rememberPostActionLabels(): PostActionLabels {
  val comments = stringResource(Res.string.comments)
  val bookmark = stringResource(Res.string.bookmark)
  val unBookmark = stringResource(Res.string.unBookmark)
  val moreMenuOptions = stringResource(Res.string.moreMenuOptions)
  return remember(comments, bookmark, unBookmark, moreMenuOptions) {
    PostActionLabels(
      comments = comments,
      bookmark = bookmark,
      unBookmark = unBookmark,
      moreMenuOptions = moreMenuOptions,
    )
  }
}

@Immutable
internal sealed interface PostDurationMetadata {
  data object None : PostDurationMetadata

  data class ReadingTime(val minutes: Int) : PostDurationMetadata

  data class AudioDuration(val durationMs: Long) : PostDurationMetadata
}

internal fun ResolvedPost.resolveDurationMetadata(
  readingTimeOverride: Int? = null
): PostDurationMetadata {
  if (!audioUrl.isNullOrBlank()) {
    return if (audioDuration > 0L) {
      PostDurationMetadata.AudioDuration(audioDuration)
    } else {
      PostDurationMetadata.None
    }
  }
  if (UrlUtils.videoProviderName(link) != null) {
    return PostDurationMetadata.None
  }
  val minutes = readingTimeOverride ?: feedContentReadingTime ?: 0
  return if (minutes > 0) PostDurationMetadata.ReadingTime(minutes) else PostDurationMetadata.None
}

@Composable
internal fun rememberAudioDownloadActionState(
  item: ResolvedPost
): Pair<AudioDownloadStatus?, (() -> Unit)?> {
  val downloadManager = LocalAudioDownloadManager.current
  val hasAudio = !item.audioUrl.isNullOrBlank()
  if (downloadManager == null || !hasAudio) {
    return null to null
  }
  val coroutineScope = LocalAppCoroutineScope.current ?: rememberCoroutineScope()
  val statusFlow =
    remember(downloadManager, item.id) { downloadManager.observeDownloadStatus(item.id) }
  val status by
    statusFlow.collectAsStateWithLifecycle(downloadManager.currentDownloadStatus(item.id))
  val action =
    remember(downloadManager, item, status, coroutineScope) {
      {
        when (status) {
          AudioDownloadStatus.QUEUED,
          AudioDownloadStatus.DOWNLOADING -> downloadManager.cancelDownload(item.id)
          AudioDownloadStatus.COMPLETED -> {
            coroutineScope.launch { downloadManager.removeDownload(item.id) }
          }
          AudioDownloadStatus.FAILED,
          null -> downloadManager.download(item)
        }
        Unit
      }
    }
  return status to action
}

@Composable
internal fun PostActionBar(
  feedName: String,
  feedIcon: String,
  feedHomepageLink: String,
  showFeedFavIcon: Boolean,
  postRead: Boolean,
  postRelativeTimestamp: String,
  postLink: String,
  postBookmarked: Boolean,
  commentsLink: String?,
  postDurationMetadata: PostDurationMetadata = PostDurationMetadata.None,
  onBookmarkClick: () -> Unit,
  onCommentsClick: () -> Unit,
  onTogglePostReadClick: () -> Unit,
  modifier: Modifier = Modifier,
  showDropdown: Boolean = false,
  alwaysShowMarkAsUnread: Boolean = false,
  hideMarkAsOptions: Boolean = false,
  onDropdownChange: (Boolean) -> Unit = {},
  config: PostMetadataConfig = PostMetadataConfig.DEFAULT,
  onSourceClick: () -> Unit,
  actionLabels: PostActionLabels? = null,
  unreadIndicatorCutoutColor: (() -> Color)? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
  audioDownloadStatus: AudioDownloadStatus? = null,
  onAudioDownloadAction: (() -> Unit)? = null,
  audioFileSizeLabel: String? = null,
  showAudioDownloadIndicator: Boolean = true,
) {
  val colorScheme = AppTheme.colorScheme
  Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
    Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
      SourceInfo(
        modifier =
          Modifier.weight(1f, fill = false)
            .widthIn(max = 120.dp)
            .heightIn(min = IconButtonSize.Small.containerSize)
            .clearAndSetSemantics {},
        feedName = feedName,
        feedIcon = feedIcon,
        feedHomepageLink = feedHomepageLink,
        showFeedFavIcon = showFeedFavIcon,
        config = config,
        postRead = postRead,
        onSourceClick = onSourceClick,
        unreadIndicatorCutoutColor = unreadIndicatorCutoutColor,
      )

      Text(
        modifier = Modifier.padding(horizontal = 8.dp).clearAndSetSemantics {},
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        text = Constants.BULLET_POINT,
        color = { colorScheme.outline },
      )

      Text(
        modifier = Modifier.clearAndSetSemantics {},
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        text = postRelativeTimestamp,
        color = { colorScheme.outline },
        textAlign = TextAlign.Start,
        overflow = TextOverflow.Ellipsis,
      )

      val durationLabel =
        when (postDurationMetadata) {
          PostDurationMetadata.None -> null
          is PostDurationMetadata.ReadingTime ->
            if (postDurationMetadata.minutes > 0) {
              stringResource(Res.string.readingTimeEstimate, postDurationMetadata.minutes)
            } else {
              null
            }
          is PostDurationMetadata.AudioDuration ->
            formatCompactDuration(postDurationMetadata.durationMs)
        }
      if (durationLabel != null) {
        Text(
          modifier = Modifier.padding(horizontal = 8.dp).clearAndSetSemantics {},
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1,
          text = Constants.BULLET_POINT,
          color = { colorScheme.outline },
        )

        Text(
          modifier = Modifier.clearAndSetSemantics {},
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1,
          text = durationLabel,
          color = { colorScheme.outline },
          textAlign = TextAlign.Start,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (audioFileSizeLabel != null) {
        Text(
          modifier = Modifier.padding(horizontal = 8.dp).clearAndSetSemantics {},
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1,
          text = Constants.BULLET_POINT,
          color = { colorScheme.outline },
        )

        Text(
          modifier = Modifier.clearAndSetSemantics {},
          style = MaterialTheme.typography.labelMedium,
          maxLines = 1,
          text = audioFileSizeLabel,
          color = { colorScheme.outline },
          textAlign = TextAlign.Start,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (showAudioDownloadIndicator && audioDownloadStatus != null) {
        Spacer(Modifier.requiredWidth(6.dp))
        AudioDownloadStatusIndicator(status = audioDownloadStatus)
      }
    }

    PostActions(
      postLink = postLink,
      postBookmarked = postBookmarked,
      postRead = postRead,
      config = config,
      commentsLink = commentsLink,
      showDropdown = showDropdown,
      alwaysShowMarkAsUnread = alwaysShowMarkAsUnread,
      hideMarkAsOptions = hideMarkAsOptions,
      onDropdownChange = onDropdownChange,
      onBookmarkClick = onBookmarkClick,
      onCommentsClick = onCommentsClick,
      togglePostReadClick = onTogglePostReadClick,
      actionLabels = actionLabels,
      onMarkAboveAsRead = onMarkAboveAsRead,
      onMarkBelowAsRead = onMarkBelowAsRead,
      audioDownloadStatus = audioDownloadStatus,
      onAudioDownloadAction = onAudioDownloadAction,
    )
  }
}

@Composable
internal fun AudioDownloadStatusIndicator(
  status: AudioDownloadStatus,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  when (status) {
    AudioDownloadStatus.QUEUED,
    AudioDownloadStatus.DOWNLOADING -> {
      CircularProgressIndicator(
        modifier = modifier.requiredSize(12.dp),
        strokeWidth = 1.5.dp,
        color = colorScheme.onSurfaceVariant,
      )
    }
    AudioDownloadStatus.COMPLETED -> {
      Icon(
        imageVector = TwineIcons.DownloadDone,
        contentDescription = stringResource(Res.string.audioDownloaded),
        tint = colorScheme.onSurfaceVariant,
        modifier = modifier.requiredSize(14.dp),
      )
    }
    AudioDownloadStatus.FAILED -> {
      Icon(
        imageVector = TwineIcons.Refresh,
        contentDescription = stringResource(Res.string.audioDownloadFailed),
        tint = colorScheme.error,
        modifier = modifier.requiredSize(14.dp),
      )
    }
  }
}

@Composable
private fun SourceInfo(
  feedIcon: String,
  feedHomepageLink: String,
  showFeedFavIcon: Boolean,
  feedName: String,
  postRead: Boolean,
  config: PostMetadataConfig,
  onSourceClick: () -> Unit,
  modifier: Modifier = Modifier,
  unreadIndicatorCutoutColor: (() -> Color)? = null,
) {
  val colorScheme = AppTheme.colorScheme

  Row(
    modifier =
      modifier.then(
        if (config.enablePostSource) {
          Modifier.clip(MaterialTheme.shapes.extraSmall).clickable(onClick = onSourceClick)
        } else {
          Modifier
        }
      ),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val showUnreadIndicator = config.showUnreadIndicator && !postRead
    val usePathCutout = unreadIndicatorCutoutColor == null
    Box(
      modifier =
        Modifier.requiredSize(18.dp).drawWithCache {
          val dotRadius = 3.dp.toPx()
          val haloRadius = 4.dp.toPx()
          val dotCenterX =
            if (layoutDirection == LayoutDirection.Ltr) size.width - dotRadius else dotRadius
          val dotCenter = Offset(dotCenterX, dotRadius)
          onDrawWithContent {
            drawContent()
            if (showUnreadIndicator) {
              if (unreadIndicatorCutoutColor != null) {
                drawCircle(
                  color = unreadIndicatorCutoutColor(),
                  radius = haloRadius,
                  center = dotCenter,
                )
              }
              drawCircle(color = colorScheme.error, radius = dotRadius, center = dotCenter)
            }
          }
        }
    ) {
      FeedIcon(
        icon = feedIcon,
        homepageLink = feedHomepageLink,
        showFeedFavIcon = showFeedFavIcon,
        contentDescription = null,
        modifier =
          Modifier.requiredSize(16.dp)
            .drawWithCache {
              val strokeWidth = 1.dp.toPx()
              val halfStroke = strokeWidth / 2f
              val borderPath =
                buildSmoothRectPath(
                  size = size,
                  radiusPx = size.minDimension * 0.25f,
                  inset = halfStroke,
                )
              val borderStyle = Stroke(width = strokeWidth)
              val cutoutPath =
                if (usePathCutout) {
                  val dotCenterOffset = 2.dp.toPx()
                  val dotCenterX =
                    if (layoutDirection == LayoutDirection.Ltr) size.width - dotCenterOffset
                    else dotCenterOffset
                  Path().apply {
                    addOval(
                      Rect(center = Offset(dotCenterX, dotCenterOffset), radius = 4.dp.toPx())
                    )
                  }
                } else {
                  null
                }
              onDrawWithContent {
                if (showUnreadIndicator && cutoutPath != null) {
                  clipPath(cutoutPath, clipOp = ClipOp.Difference) {
                    this@onDrawWithContent.drawContent()
                    drawPath(
                      path = borderPath,
                      color = colorScheme.outlineVariant,
                      style = borderStyle,
                    )
                  }
                } else {
                  drawContent()
                  drawPath(
                    path = borderPath,
                    color = colorScheme.outlineVariant,
                    style = borderStyle,
                  )
                }
              }
            }
            .align(Alignment.Center),
      )
    }

    Spacer(Modifier.requiredWidth(4.dp))

    Text(
      style = MaterialTheme.typography.labelMedium,
      maxLines = 1,
      text = feedName,
      color = {
        if (config.enablePostSource) {
          colorScheme.onSurface
        } else {
          colorScheme.onSurfaceVariant
        }
      },
      overflow = TextOverflow.Ellipsis,
    )
  }
}

@Composable
internal fun PostActions(
  postLink: String,
  postBookmarked: Boolean,
  postRead: Boolean,
  config: PostMetadataConfig,
  commentsLink: String?,
  modifier: Modifier = Modifier,
  showDropdown: Boolean = false,
  alwaysShowMarkAsUnread: Boolean = false,
  hideMarkAsOptions: Boolean = false,
  onDropdownChange: (Boolean) -> Unit = {},
  onBookmarkClick: () -> Unit,
  onCommentsClick: () -> Unit,
  actionLabels: PostActionLabels? = null,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
  audioDownloadStatus: AudioDownloadStatus? = null,
  onAudioDownloadAction: (() -> Unit)? = null,
  togglePostReadClick: () -> Unit,
) {
  Row(
    modifier = modifier.semantics { isTraversalGroup = true },
    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
  ) {
    if (!commentsLink.isNullOrBlank()) {
      val commentsLabel = actionLabels?.comments ?: stringResource(Res.string.comments)
      ActionTooltip(label = commentsLabel) {
        IconButton(
          icon = TwineIcons.Comments,
          contentDescription = commentsLabel,
          size = IconButtonSize.Small,
          onClick = onCommentsClick,
        )
      }
    }

    val bookmarkLabel =
      if (postBookmarked) {
        actionLabels?.unBookmark ?: stringResource(Res.string.unBookmark)
      } else {
        actionLabels?.bookmark ?: stringResource(Res.string.bookmark)
      }

    ActionTooltip(label = bookmarkLabel) {
      IconButton(
        icon =
          if (postBookmarked) {
            TwineIcons.Bookmarked
          } else {
            TwineIcons.Bookmark
          },
        contentDescription = bookmarkLabel,
        size = IconButtonSize.Small,
        onClick = onBookmarkClick,
      )
    }

    Box {
      val moreMenuOptionsLabel =
        actionLabels?.moreMenuOptions ?: stringResource(Res.string.moreMenuOptions)

      ActionTooltip(label = moreMenuOptionsLabel) {
        IconButton(
          icon = TwineIcons.MoreHorizFilled,
          contentDescription = moreMenuOptionsLabel,
          size = IconButtonSize.Small,
        ) {
          onDropdownChange(true)
        }
      }

      DropdownMenu(
        modifier = Modifier.width(IntrinsicSize.Min),
        expanded = showDropdown,
        onDismissRequest = { onDropdownChange(false) },
      ) {
        PostActionsMenuItems(
          postLink = postLink,
          postRead = postRead,
          config = config,
          alwaysShowMarkAsUnread = alwaysShowMarkAsUnread,
          hideMarkAsOptions = hideMarkAsOptions,
          onDropdownChange = onDropdownChange,
          togglePostReadClick = togglePostReadClick,
          onMarkAboveAsRead = onMarkAboveAsRead,
          onMarkBelowAsRead = onMarkBelowAsRead,
          audioDownloadStatus = audioDownloadStatus,
          onAudioDownloadAction = onAudioDownloadAction,
        )
      }
    }
  }
}

/**
 * A context menu with the same options as [PostActions]'s overflow menu, anchored at an arbitrary
 * [offset] (in px, relative to the current layout position) rather than a fixed icon. Used to show
 * a secondary-click context menu.
 */
@Composable
internal fun PostActionsContextMenu(
  postLink: String,
  postRead: Boolean,
  config: PostMetadataConfig,
  expanded: Boolean,
  onDismissRequest: () -> Unit,
  togglePostReadClick: () -> Unit,
  modifier: Modifier = Modifier,
  alwaysShowMarkAsUnread: Boolean = false,
  hideMarkAsOptions: Boolean = false,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
  audioDownloadStatus: AudioDownloadStatus? = null,
  onAudioDownloadAction: (() -> Unit)? = null,
) {
  DropdownMenu(
    modifier = modifier.width(IntrinsicSize.Min),
    expanded = expanded,
    onDismissRequest = onDismissRequest,
    offset = DpOffset.Zero,
  ) {
    PostActionsMenuItems(
      postLink = postLink,
      postRead = postRead,
      config = config,
      alwaysShowMarkAsUnread = alwaysShowMarkAsUnread,
      hideMarkAsOptions = hideMarkAsOptions,
      onDropdownChange = { if (!it) onDismissRequest() },
      togglePostReadClick = togglePostReadClick,
      onMarkAboveAsRead = onMarkAboveAsRead,
      onMarkBelowAsRead = onMarkBelowAsRead,
      audioDownloadStatus = audioDownloadStatus,
      onAudioDownloadAction = onAudioDownloadAction,
    )
  }
}

@Composable
private fun PostActionsMenuItems(
  postLink: String,
  postRead: Boolean,
  config: PostMetadataConfig,
  alwaysShowMarkAsUnread: Boolean,
  hideMarkAsOptions: Boolean,
  onDropdownChange: (Boolean) -> Unit,
  togglePostReadClick: () -> Unit,
  onMarkAboveAsRead: (() -> Unit)? = null,
  onMarkBelowAsRead: (() -> Unit)? = null,
  audioDownloadStatus: AudioDownloadStatus? = null,
  onAudioDownloadAction: (() -> Unit)? = null,
) {
  val coroutineScope = LocalAppCoroutineScope.current ?: rememberCoroutineScope()
  val showToggleReadUnread = config.showToggleReadUnreadOption && !hideMarkAsOptions
  val showMarkAbove = !hideMarkAsOptions && onMarkAboveAsRead != null
  val showMarkBelow = !hideMarkAsOptions && onMarkBelowAsRead != null

  if (showToggleReadUnread) {
    val markAsReadLabel =
      if (alwaysShowMarkAsUnread || postRead) {
        stringResource(Res.string.markAsUnRead)
      } else {
        stringResource(Res.string.markAsRead)
      }

    DropdownMenuItem(
      modifier = Modifier.fillMaxWidth(),
      leadingIcon =
        if (alwaysShowMarkAsUnread || postRead) {
          TwineIcons.VisibilityOff
        } else {
          TwineIcons.Visibility
        },
      text = markAsReadLabel,
      contentDescription = markAsReadLabel,
      onClick = {
        onDropdownChange(false)
        togglePostReadClick()
      },
    )
  }

  if (showMarkAbove) {
    val markAboveLabel = stringResource(Res.string.markAboveAsRead)
    DropdownMenuItem(
      modifier = Modifier.fillMaxWidth(),
      leadingIcon = TwineIcons.ArrowUp,
      text = markAboveLabel,
      contentDescription = markAboveLabel,
      onClick = {
        onDropdownChange(false)
        onMarkAboveAsRead()
      },
    )
  }

  if (showMarkBelow) {
    val markBelowLabel = stringResource(Res.string.markBelowAsRead)
    DropdownMenuItem(
      modifier = Modifier.fillMaxWidth(),
      leadingIcon = TwineIcons.ArrowDown,
      text = markBelowLabel,
      contentDescription = markBelowLabel,
      onClick = {
        onDropdownChange(false)
        onMarkBelowAsRead()
      },
    )
  }

  if (onAudioDownloadAction != null) {
    val downloadLabel =
      when (audioDownloadStatus) {
        AudioDownloadStatus.QUEUED,
        AudioDownloadStatus.DOWNLOADING -> stringResource(Res.string.cancelDownload)
        AudioDownloadStatus.COMPLETED -> stringResource(Res.string.removeDownload)
        AudioDownloadStatus.FAILED -> stringResource(Res.string.retryDownload)
        null -> stringResource(Res.string.downloadAudio)
      }
    val downloadIcon =
      when (audioDownloadStatus) {
        AudioDownloadStatus.QUEUED,
        AudioDownloadStatus.DOWNLOADING -> TwineIcons.Close
        AudioDownloadStatus.COMPLETED -> TwineIcons.DeleteOutline
        AudioDownloadStatus.FAILED,
        null -> TwineIcons.Download
      }
    DropdownMenuItem(
      modifier = Modifier.fillMaxWidth(),
      leadingIcon = downloadIcon,
      text = downloadLabel,
      contentDescription = downloadLabel,
      onClick = {
        onDropdownChange(false)
        onAudioDownloadAction()
      },
    )
  }

  if (showToggleReadUnread || showMarkAbove || showMarkBelow || onAudioDownloadAction != null) {
    DropdownMenuDivider()
  }

  val linkHandler = LocalLinkHandler.current
  val openWebsiteLabel = stringResource(Res.string.openWebsite)

  DropdownMenuItem(
    modifier = Modifier.fillMaxWidth(),
    leadingIcon = TwineIcons.Website,
    text = openWebsiteLabel,
    contentDescription = openWebsiteLabel,
    onClick = {
      coroutineScope.launch {
        onDropdownChange(false)
        delay(150.milliseconds)
        linkHandler.openLink(postLink)
      }
    },
  )

  val shareHandler = LocalShareHandler.current
  val snackbarHostState = LocalSnackbarHostState.current
  val shareLabel = stringResource(Res.string.share)
  val linkCopiedLabel = stringResource(Res.string.shareLinkCopied)

  DropdownMenuItem(
    modifier = Modifier.fillMaxWidth(),
    leadingIcon = TwineIcons.Share,
    text = shareLabel,
    contentDescription = shareLabel,
    onClick = {
      coroutineScope.launch {
        onDropdownChange(false)
        delay(150.milliseconds)
        if (shareHandler.share(postLink) == ShareResult.CopiedToClipboard) {
          snackbarHostState.showSnackbar(linkCopiedLabel)
        }
      }
    },
  )
}

@Immutable
data class PostMetadataConfig(
  val showUnreadIndicator: Boolean,
  val showToggleReadUnreadOption: Boolean,
  val enablePostSource: Boolean,
) {

  companion object {

    val DEFAULT =
      PostMetadataConfig(
        showUnreadIndicator = true,
        showToggleReadUnreadOption = true,
        enablePostSource = true,
      )
  }
}
