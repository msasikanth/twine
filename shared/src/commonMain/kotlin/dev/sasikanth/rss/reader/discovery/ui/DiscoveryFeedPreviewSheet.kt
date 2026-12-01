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
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.size.Size
import dev.sasikanth.rss.reader.addfeed.AddFeedErrorType
import dev.sasikanth.rss.reader.components.Button
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed
import dev.sasikanth.rss.reader.discovery.DiscoveryFeedCadence
import dev.sasikanth.rss.reader.discovery.DiscoveryFeedPreviewState
import dev.sasikanth.rss.reader.discovery.DiscoveryPreviewPost
import dev.sasikanth.rss.reader.discovery.displayHost
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.CopyLink
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Website
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.toClipEntry
import dev.sasikanth.rss.reader.utils.truncateForDisplay
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.discoveryAddFeedFull
import twine.shared.generated.resources.discoveryAdded
import twine.shared.generated.resources.discoveryCadenceDaily
import twine.shared.generated.resources.discoveryCadenceMonthly
import twine.shared.generated.resources.discoveryCadenceOccasional
import twine.shared.generated.resources.discoveryCadenceWeekly
import twine.shared.generated.resources.discoveryCopied
import twine.shared.generated.resources.discoveryNoRecentPosts
import twine.shared.generated.resources.discoveryPreviewAudio
import twine.shared.generated.resources.discoveryPreviewError
import twine.shared.generated.resources.discoveryPreviewRetry
import twine.shared.generated.resources.discoveryRecentPosts
import twine.shared.generated.resources.discoveryUpdatedAt
import twine.shared.generated.resources.errorFeedNotFound
import twine.shared.generated.resources.errorMalformedXml
import twine.shared.generated.resources.errorRequestTimeout
import twine.shared.generated.resources.errorServer
import twine.shared.generated.resources.errorTooManyRedirects
import twine.shared.generated.resources.errorUnAuthorized
import twine.shared.generated.resources.errorUnknown
import twine.shared.generated.resources.errorUnknownHttpStatus
import twine.shared.generated.resources.errorUnsupportedFeed
import twine.shared.generated.resources.feedOptionCopyLink
import twine.shared.generated.resources.feedOptionWebsite

private val PreviewFeedIconShape = RoundedCornerShape(25)
private val PreviewThumbnailShape = RoundedCornerShape(12.dp)
private val PreviewThumbnailSize = Size(256, 256)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DiscoveryFeedPreviewSheet(
  feed: DiscoveryFeed,
  category: String?,
  previewState: DiscoveryFeedPreviewState,
  isAdded: Boolean,
  isLoading: Boolean,
  onAddFeed: () -> Unit,
  onRemoveFeed: () -> Unit,
  onRetryPreview: () -> Unit,
  dismiss: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme

  ModalSheet(
    onDismissRequest = dismiss,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
  ) {
    DiscoveryFeedPreviewSheetBody(
      feed = feed,
      category = category,
      previewState = previewState,
      isAdded = isAdded,
      isLoading = isLoading,
      onAddFeed = onAddFeed,
      onRemoveFeed = onRemoveFeed,
      onRetryPreview = onRetryPreview,
    )
  }
}

@Composable
internal fun DiscoveryFeedPreviewSheetBody(
  feed: DiscoveryFeed,
  category: String?,
  previewState: DiscoveryFeedPreviewState,
  isAdded: Boolean,
  isLoading: Boolean,
  onAddFeed: () -> Unit,
  onRemoveFeed: () -> Unit,
  onRetryPreview: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val linkHandler = LocalLinkHandler.current
  val clipboard = LocalClipboard.current
  val coroutineScope = rememberCoroutineScope()
  var copied by remember(feed.link) { mutableStateOf(false) }

  LaunchedEffect(copied) {
    if (copied) {
      delay(2.seconds)
      copied = false
    }
  }

  val loaded = previewState as? DiscoveryFeedPreviewState.Loaded
  val displayIcon = loaded?.resolvedIcon ?: feed.icon
  val displayHomepage = loaded?.resolvedHomepageLink ?: feed.homepageLink
  val displayDescription =
    remember(feed.description, loaded?.resolvedDescription) {
      feed.description
        .ifBlank { loaded?.resolvedDescription.orEmpty() }
        .truncateForDisplay(maxLength = 1_000)
    }
  val host = remember(displayHomepage, feed.link) { displayHost(displayHomepage, feed.link) }

  Column(modifier = modifier.fillMaxWidth()) {
    Column(
      modifier =
        Modifier.weight(1f, fill = false)
          .fillMaxWidth()
          .verticalScroll(rememberScrollState())
          .padding(vertical = 8.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
      ) {
        FeedIcon(
          icon = displayIcon,
          homepageLink = displayHomepage,
          showFeedFavIcon = !feed.useFeedIcon,
          contentDescription = null,
          modifier =
            Modifier.requiredSize(56.dp)
              .border(1.dp, colorScheme.outlineVariant, PreviewFeedIconShape),
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = feed.name,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
          )

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (host.isNotBlank()) {
              Text(
                text = host,
                style = MaterialTheme.typography.labelMedium,
                color = colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
              )
            }

            if (!category.isNullOrBlank()) {
              Text(
                text = category,
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
                modifier =
                  Modifier.clip(RoundedCornerShape(8.dp))
                    .background(colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
              )
            }
          }
        }
      }

      AnimatedVisibility(
        visible = loaded != null && (loaded.latestPostDate != null || loaded.cadence != null)
      ) {
        if (loaded != null) {
          val cadenceSummary = buildCadenceSummary(loaded.latestPostDate, loaded.cadence)
          if (cadenceSummary.isNotBlank()) {
            Text(
              text = cadenceSummary,
              style = MaterialTheme.typography.labelMedium,
              color = colorScheme.primary,
              modifier = Modifier.padding(horizontal = 24.dp).padding(top = 12.dp),
            )
          }
        }
      }

      if (displayDescription.isNotBlank()) {
        Spacer(Modifier.height(12.dp))

        Text(
          text = displayDescription,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
          modifier = Modifier.padding(horizontal = 24.dp),
        )
      }

      Spacer(Modifier.height(16.dp))

      Row(
        modifier = Modifier.padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        val websiteTarget = displayHomepage.ifBlank { feed.link }
        PreviewActionChip(
          icon = TwineIcons.Website,
          label = stringResource(Res.string.feedOptionWebsite),
          onClick = { coroutineScope.launch { linkHandler.openLink(websiteTarget) } },
        )

        PreviewActionChip(
          icon = if (copied) TwineIcons.Check else TwineIcons.CopyLink,
          label =
            if (copied) {
              stringResource(Res.string.discoveryCopied)
            } else {
              stringResource(Res.string.feedOptionCopyLink)
            },
          onClick = {
            coroutineScope.launch {
              clipboard.setClipEntry(feed.link.toClipEntry())
              copied = true
            }
          },
        )
      }

      HorizontalDivider(
        modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
        color = colorScheme.outlineVariant,
      )

      Text(
        text = stringResource(Res.string.discoveryRecentPosts),
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 24.dp),
      )

      Spacer(Modifier.height(12.dp))

      AnimatedContent(
        targetState = previewState,
        contentKey = { it::class },
        transitionSpec = {
          fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(150))
        },
        label = "DiscoveryPreviewPosts",
      ) { state ->
        when (state) {
          DiscoveryFeedPreviewState.Loading ->
            PreviewPostsSkeleton(modifier = Modifier.padding(horizontal = 24.dp))
          is DiscoveryFeedPreviewState.Loaded -> {
            if (state.posts.isEmpty()) {
              Text(
                text = stringResource(Res.string.discoveryNoRecentPosts),
                style = MaterialTheme.typography.bodyMedium,
                color = colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
              )
            } else {
              Column {
                state.posts.forEachIndexed { index, post ->
                  PreviewPostRow(
                    post = post,
                    onClick = {
                      if (post.link.isNotBlank()) {
                        coroutineScope.launch { linkHandler.openLink(post.link) }
                      }
                    },
                  )
                  if (index < state.posts.lastIndex) {
                    HorizontalDivider(
                      modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                      color = colorScheme.outlineVariant,
                    )
                  }
                }
              }
            }
          }
          is DiscoveryFeedPreviewState.Error -> {
            PreviewErrorCard(
              errorType = state.errorType,
              onRetry = onRetryPreview,
              modifier = Modifier.padding(horizontal = 24.dp),
            )
          }
        }
      }

      Spacer(Modifier.height(12.dp))
    }

    HorizontalDivider(color = colorScheme.outlineVariant)

    PreviewSheetFooterButton(
      isAdded = isAdded,
      isLoading = isLoading,
      onAddFeed = onAddFeed,
      onRemoveFeed = onRemoveFeed,
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
    )
  }
}

@Composable
private fun buildCadenceSummary(latestPostDate: Long?, cadence: DiscoveryFeedCadence?): String {
  val parts = buildList {
    if (latestPostDate != null && latestPostDate > 0L) {
      val relative = Instant.fromEpochMilliseconds(latestPostDate).formatRelativeTime()
      add(stringResource(Res.string.discoveryUpdatedAt, relative))
    }
    if (cadence != null) {
      val cadenceLabel =
        when (cadence) {
          is DiscoveryFeedCadence.PostsPerDay ->
            pluralStringResource(Res.plurals.discoveryCadenceDaily, cadence.count, cadence.count)
          is DiscoveryFeedCadence.PostsPerWeek ->
            pluralStringResource(Res.plurals.discoveryCadenceWeekly, cadence.count, cadence.count)
          is DiscoveryFeedCadence.PostsPerMonth ->
            pluralStringResource(Res.plurals.discoveryCadenceMonthly, cadence.count, cadence.count)
          DiscoveryFeedCadence.Occasional -> stringResource(Res.string.discoveryCadenceOccasional)
        }
      add(cadenceLabel)
    }
  }
  return parts.joinToString(" ${Constants.BULLET_POINT} ")
}

@Composable
private fun PreviewActionChip(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val shape = RoundedCornerShape(12.dp)

  Row(
    modifier =
      modifier
        .clip(shape)
        .background(translucentStyle.default.background, shape)
        .border(1.dp, colorScheme.outlineVariant, shape)
        .clickable(onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(6.dp),
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      modifier = Modifier.requiredSize(16.dp),
      tint = colorScheme.onSurfaceVariant,
    )
    Text(text = label, style = MaterialTheme.typography.labelLarge, color = colorScheme.onSurface)
  }
}

@Composable
private fun PreviewPostRow(
  post: DiscoveryPreviewPost,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val blockImages = LocalBlockImage.current
  val rawDisplayTitle = post.title.ifBlank { post.description }
  val showDescription = post.description.isNotBlank() && post.description != rawDisplayTitle
  val displayTitle = remember(rawDisplayTitle) { rawDisplayTitle.truncateForDisplay() }
  val displayDescription = remember(post.description) { post.description.truncateForDisplay() }

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 8.dp)
        .clip(RoundedCornerShape(16.dp))
        .clickable(enabled = post.link.isNotBlank(), onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.Top,
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      if (displayTitle.isNotBlank()) {
        Text(
          text = displayTitle,
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      if (showDescription && displayDescription.isNotBlank()) {
        Text(
          text = displayDescription,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      val hasValidDate = post.isDateParsedCorrectly && post.date > 0L
      val hasAudio = !post.audioUrl.isNullOrBlank()
      if (hasValidDate || hasAudio) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(8.dp),
          modifier = Modifier.padding(top = 2.dp),
        ) {
          if (hasValidDate) {
            Text(
              text = Instant.fromEpochMilliseconds(post.date).formatRelativeTime(),
              style = MaterialTheme.typography.labelSmall,
              color = colorScheme.outline,
            )
          }
          if (hasAudio) {
            Row(
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(3.dp),
              modifier =
                Modifier.clip(RoundedCornerShape(6.dp))
                  .background(colorScheme.surfaceContainerHigh)
                  .padding(horizontal = 6.dp, vertical = 2.dp),
            ) {
              Icon(
                imageVector = TwineIcons.Play,
                contentDescription = null,
                modifier = Modifier.requiredSize(12.dp),
                tint = colorScheme.primary,
              )
              Text(
                text = stringResource(Res.string.discoveryPreviewAudio),
                style = MaterialTheme.typography.labelSmall,
                color = colorScheme.onSurfaceVariant,
              )
            }
          }
        }
      }
    }

    if (!blockImages && !post.imageUrl.isNullOrBlank()) {
      AsyncImage(
        url = post.imageUrl,
        contentDescription = null,
        modifier = Modifier.requiredSize(56.dp).clip(PreviewThumbnailShape),
        contentScale = ContentScale.Crop,
        size = PreviewThumbnailSize,
      )
    }
  }
}

@Composable
private fun PreviewPostsSkeleton(modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val infiniteTransition = rememberInfiniteTransition(label = "PreviewSkeleton")
  val pulseAlpha by
    infiniteTransition.animateFloat(
      initialValue = 0.35f,
      targetValue = 0.75f,
      animationSpec =
        infiniteRepeatable(
          animation = tween(durationMillis = 900),
          repeatMode = RepeatMode.Reverse,
        ),
      label = "PreviewSkeletonAlpha",
    )

  Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
    repeat(3) {
      Row(
        modifier = Modifier.fillMaxWidth().graphicsLayer { alpha = pulseAlpha },
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Top,
      ) {
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
          Box(
            modifier =
              Modifier.fillMaxWidth(0.9f)
                .height(14.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colorScheme.surfaceContainerHighest)
          )
          Box(
            modifier =
              Modifier.fillMaxWidth(0.65f)
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(colorScheme.surfaceContainerHigh)
          )
          Box(
            modifier =
              Modifier.width(56.dp)
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
                .background(colorScheme.surfaceContainerHigh)
          )
        }

        Box(
          modifier =
            Modifier.size(56.dp)
              .clip(PreviewThumbnailShape)
              .background(colorScheme.surfaceContainerHigh)
        )
      }
    }
  }
}

@Composable
private fun PreviewErrorCard(
  errorType: AddFeedErrorType,
  onRetry: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val shape = RoundedCornerShape(16.dp)

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .clip(shape)
        .background(colorScheme.surfaceContainerHigh, shape)
        .border(1.dp, colorScheme.outlineVariant, shape)
        .padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
      Text(
        text = stringResource(Res.string.discoveryPreviewError),
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
      )
      Text(
        text = discoveryErrorMessage(errorType),
        style = MaterialTheme.typography.bodySmall,
        color = colorScheme.onSurfaceVariant,
      )
    }

    TextButton(
      onClick = onRetry,
      contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    ) {
      Text(
        text = stringResource(Res.string.discoveryPreviewRetry),
        style = MaterialTheme.typography.labelLarge,
        color = colorScheme.primary,
      )
    }
  }
}

@Composable
private fun PreviewSheetFooterButton(
  isAdded: Boolean,
  isLoading: Boolean,
  onAddFeed: () -> Unit,
  onRemoveFeed: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val containerColor by
    animateColorAsState(
      targetValue = if (isAdded) colorScheme.surfaceContainerHigh else colorScheme.primary,
      animationSpec = spring(stiffness = Spring.StiffnessMedium),
      label = "PreviewFooterContainer",
    )
  val contentColor by
    animateColorAsState(
      targetValue = if (isAdded) colorScheme.onSurface else colorScheme.onPrimary,
      animationSpec = spring(stiffness = Spring.StiffnessMedium),
      label = "PreviewFooterContent",
    )

  Button(
    modifier =
      modifier
        .requiredHeight(52.dp)
        .then(
          if (isAdded) {
            Modifier.border(BorderStroke(1.dp, colorScheme.outlineVariant), CircleShape)
          } else {
            Modifier
          }
        ),
    onClick = { if (isAdded) onRemoveFeed() else onAddFeed() },
    enabled = !isLoading,
    shape = CircleShape,
    colors =
      ButtonDefaults.buttonColors(
        containerColor = containerColor,
        contentColor = contentColor,
        disabledContainerColor = containerColor,
        disabledContentColor = contentColor,
      ),
  ) {
    AnimatedContent(
      targetState =
        when {
          isLoading -> PreviewActionVisualState.Loading
          isAdded -> PreviewActionVisualState.Added
          else -> PreviewActionVisualState.Idle
        },
      transitionSpec = { fadeIn(tween(150)) togetherWith fadeOut(tween(120)) },
      label = "PreviewFooterCta",
    ) { visualState ->
      when (visualState) {
        PreviewActionVisualState.Loading -> {
          CircularProgressIndicator(
            modifier = Modifier.requiredSize(20.dp),
            color = contentColor,
            strokeWidth = 2.dp,
          )
        }
        PreviewActionVisualState.Added -> {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = TwineIcons.Check,
              contentDescription = null,
              modifier = Modifier.requiredSize(18.dp),
              tint = colorScheme.primary,
            )
            Text(
              text = stringResource(Res.string.discoveryAdded),
              style = MaterialTheme.typography.titleMedium,
              color = contentColor,
            )
          }
        }
        PreviewActionVisualState.Idle -> {
          Text(
            text = stringResource(Res.string.discoveryAddFeedFull),
            style = MaterialTheme.typography.titleMedium,
            color = contentColor,
          )
        }
      }
    }
  }
}

private enum class PreviewActionVisualState {
  Idle,
  Loading,
  Added,
}

@Composable
internal fun discoveryErrorMessage(errorType: AddFeedErrorType): String {
  return when (errorType) {
    AddFeedErrorType.UnknownFeedType -> stringResource(Res.string.errorUnsupportedFeed)
    AddFeedErrorType.FailedToParseXML -> stringResource(Res.string.errorMalformedXml)
    AddFeedErrorType.Timeout -> stringResource(Res.string.errorRequestTimeout)
    is AddFeedErrorType.Unknown -> errorType.e.message ?: stringResource(Res.string.errorUnknown)
    is AddFeedErrorType.FeedNotFound ->
      stringResource(Res.string.errorFeedNotFound, errorType.statusCode.value)
    is AddFeedErrorType.ServerError ->
      stringResource(Res.string.errorServer, errorType.statusCode.value)
    AddFeedErrorType.TooManyRedirects -> stringResource(Res.string.errorTooManyRedirects)
    is AddFeedErrorType.UnAuthorized ->
      stringResource(Res.string.errorUnAuthorized, errorType.statusCode.value)
    is AddFeedErrorType.UnknownHttpStatusError ->
      stringResource(Res.string.errorUnknownHttpStatus, errorType.statusCode.value)
  }
}

internal suspend fun resolveDiscoveryErrorMessage(errorType: AddFeedErrorType): String {
  return when (errorType) {
    AddFeedErrorType.UnknownFeedType -> getString(Res.string.errorUnsupportedFeed)
    AddFeedErrorType.FailedToParseXML -> getString(Res.string.errorMalformedXml)
    AddFeedErrorType.Timeout -> getString(Res.string.errorRequestTimeout)
    is AddFeedErrorType.Unknown -> errorType.e.message ?: getString(Res.string.errorUnknown)
    is AddFeedErrorType.FeedNotFound ->
      getString(Res.string.errorFeedNotFound, errorType.statusCode.value)
    is AddFeedErrorType.ServerError -> getString(Res.string.errorServer, errorType.statusCode.value)
    AddFeedErrorType.TooManyRedirects -> getString(Res.string.errorTooManyRedirects)
    is AddFeedErrorType.UnAuthorized ->
      getString(Res.string.errorUnAuthorized, errorType.statusCode.value)
    is AddFeedErrorType.UnknownHttpStatusError ->
      getString(Res.string.errorUnknownHttpStatus, errorType.statusCode.value)
  }
}
