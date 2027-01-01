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

package dev.sasikanth.rss.reader.reader.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.resources.icons.ArticleShortcut
import dev.sasikanth.rss.reader.resources.icons.OpenBrowser
import dev.sasikanth.rss.reader.resources.icons.Pause
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.RSS
import dev.sasikanth.rss.reader.resources.icons.Settings
import dev.sasikanth.rss.reader.resources.icons.Share
import dev.sasikanth.rss.reader.resources.icons.Stop
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareResult
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.cdLoadFullArticle
import twine.shared.generated.resources.cdWatchVideo
import twine.shared.generated.resources.nowPlayingStop
import twine.shared.generated.resources.openInYouTube
import twine.shared.generated.resources.openWebsite
import twine.shared.generated.resources.pause
import twine.shared.generated.resources.play
import twine.shared.generated.resources.readerCollapseEpisodePage
import twine.shared.generated.resources.readerExpandPlayer
import twine.shared.generated.resources.readerLoadEpisodePage
import twine.shared.generated.resources.readerNowPlaying
import twine.shared.generated.resources.readerOpenCurrentEpisode
import twine.shared.generated.resources.readerSettings
import twine.shared.generated.resources.share
import twine.shared.generated.resources.shareLinkCopied

@Composable
internal fun ReaderActionPill(
  mode: ReaderPillMode,
  postLink: String,
  selectedAppColorScheme: AppColorScheme?,
  openInBrowserClick: () -> Unit,
  loadFullArticleClick: () -> Unit,
  watchVideoClick: () -> Unit,
  openReaderViewSettings: () -> Unit,
  onMiniPlayPauseClick: () -> Unit,
  onExpandPlayerClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = selectedAppColorScheme ?: AppTheme.colorScheme
  val shareHandler = LocalShareHandler.current
  val snackbarHostState = LocalSnackbarHostState.current
  val coroutineScope = rememberCoroutineScope()
  val linkCopiedLabel = stringResource(Res.string.shareLinkCopied)

  val onShareClick =
    remember(postLink, shareHandler, snackbarHostState, linkCopiedLabel) {
      {
        coroutineScope.launch {
          if (shareHandler.share(postLink) == ShareResult.CopiedToClipboard) {
            snackbarHostState.showSnackbar(linkCopiedLabel)
          }
        }
        Unit
      }
    }

  val isMiniPlayer = mode is ReaderPillMode.PodcastMiniPlayer
  var lastMiniPlayerMode by remember { mutableStateOf<ReaderPillMode.PodcastMiniPlayer?>(null) }
  if (mode is ReaderPillMode.PodcastMiniPlayer) {
    lastMiniPlayerMode = mode
  }

  val startSlot =
    when (mode) {
      is ReaderPillMode.Article,
      is ReaderPillMode.PodcastUtility -> PillStartSlot.OpenBrowser
      is ReaderPillMode.Video -> PillStartSlot.Share
      is ReaderPillMode.PodcastMiniPlayer -> PillStartSlot.MiniPlayerArtwork
    }

  val isToggleActive =
    when (mode) {
      is ReaderPillMode.Article -> mode.loadFullArticle
      is ReaderPillMode.PodcastUtility -> mode.showFullArticle
      is ReaderPillMode.PodcastMiniPlayer -> mode.isPlaying
      is ReaderPillMode.Video -> !mode.isInlineYouTube
    }

  val isEInkMode = LocalEInkMode.current.enabled
  val transition = updateTransition(isToggleActive)
  val toggleWidthState =
    transition.animateDp(transitionSpec = { if (isEInkMode) snap() else ToggleSpringSpec }) {
      if (it) 88.dp else 72.dp
    }
  val toggleVerticalPaddingState =
    transition.animateDp(transitionSpec = { if (isEInkMode) snap() else ToggleSpringSpec }) {
      if (it) 8.dp else 12.dp
    }
  val toggleProgressState =
    transition.animateFloat(
      transitionSpec = { if (isEInkMode) snap() else floatingQuickSpring() }
    ) {
      if (it) 1f else 0f
    }

  val startPadding by
    animateDpAsState(
      targetValue = if (isMiniPlayer) 11.dp else 12.dp,
      animationSpec = if (isEInkMode) snap() else ToggleSpringSpec,
    )
  val endPadding by
    animateDpAsState(
      targetValue = if (isMiniPlayer && isToggleActive) 8.dp else 12.dp,
      animationSpec = if (isEInkMode) snap() else ToggleSpringSpec,
    )

  Row(
    modifier =
      modifier
        .wrapContentWidth()
        .height(BottomBarHeight)
        .padding(start = startPadding, end = endPadding),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    AnimatedContent(
      targetState = startSlot,
      transitionSpec = {
        if (isEInkMode) {
          EnterTransition.None togetherWith ExitTransition.None
        } else {
          fadeIn(PillContentCrossfadeSpec) togetherWith
            fadeOut(PillContentCrossfadeSpec) using
            SizeTransform(clip = false) { _, _ -> PillModeSizeTransform }
        }
      },
      contentAlignment = Alignment.Center,
    ) { targetStartSlot ->
      when (targetStartSlot) {
        PillStartSlot.OpenBrowser -> {
          PillIconButton(
            label = stringResource(Res.string.openWebsite),
            icon = TwineIcons.OpenBrowser,
            onClick = openInBrowserClick,
            contentColor = { colorScheme.onSurfaceVariant },
          )
        }
        PillStartSlot.Share -> {
          PillIconButton(
            label = stringResource(Res.string.share),
            icon = TwineIcons.Share,
            onClick = onShareClick,
            contentColor = { colorScheme.onSurfaceVariant },
          )
        }
        PillStartSlot.MiniPlayerArtwork -> {
          val miniMode = lastMiniPlayerMode
          if (miniMode != null) {
            val expandLabel = stringResource(Res.string.readerExpandPlayer)
            ActionTooltip(label = expandLabel) {
              CircularProgressArtwork(
                coverUrl = miniMode.coverUrl,
                progress = miniMode.progress,
                isBuffering = miniMode.isBuffering,
                slotSize = MiniArtworkSlotSize,
                artworkSize = MiniArtworkSize,
                fallbackIconSize = 16.dp,
                ringColor = colorScheme.primary,
                trackColor = colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
                modifier =
                  Modifier.clip(CircleShape)
                    .semantics {
                      role = Role.Button
                      contentDescription = expandLabel
                    }
                    .clickable(onClick = onExpandPlayerClick),
              )
            }
          }
        }
      }
    }

    Spacer(Modifier.width(8.dp))

    val isCenterEnabled =
      when (mode) {
        is ReaderPillMode.Article -> mode.canLoadFullArticle
        is ReaderPillMode.PodcastUtility -> mode.canLoadFullArticle
        is ReaderPillMode.PodcastMiniPlayer,
        is ReaderPillMode.Video -> true
      }

    val centerLabel =
      when (mode) {
        is ReaderPillMode.Article -> stringResource(Res.string.cdLoadFullArticle)
        is ReaderPillMode.PodcastUtility ->
          stringResource(
            if (mode.showFullArticle) {
              Res.string.readerCollapseEpisodePage
            } else {
              Res.string.readerLoadEpisodePage
            }
          )
        is ReaderPillMode.PodcastMiniPlayer ->
          stringResource(if (mode.isPlaying) Res.string.pause else Res.string.play)
        is ReaderPillMode.Video ->
          stringResource(
            if (mode.isInlineYouTube) Res.string.openInYouTube else Res.string.cdWatchVideo
          )
      }
    val centerIcon =
      when (mode) {
        is ReaderPillMode.Article,
        is ReaderPillMode.PodcastUtility -> TwineIcons.ArticleShortcut
        is ReaderPillMode.PodcastMiniPlayer ->
          if (mode.isPlaying) TwineIcons.Pause else TwineIcons.Play
        is ReaderPillMode.Video ->
          if (mode.isInlineYouTube) TwineIcons.OpenBrowser else TwineIcons.Play
      }
    val centerOnClick =
      when (mode) {
        is ReaderPillMode.Article,
        is ReaderPillMode.PodcastUtility -> loadFullArticleClick
        is ReaderPillMode.PodcastMiniPlayer -> onMiniPlayPauseClick
        is ReaderPillMode.Video -> watchVideoClick
      }
    val showProgress = mode is ReaderPillMode.PodcastMiniPlayer && mode.isBuffering

    ActionTooltip(label = centerLabel) {
      BottomBarToggleIconButton(
        label = centerLabel,
        icon = centerIcon,
        onClick = centerOnClick,
        enabled = isCenterEnabled,
        verticalPadding = { toggleVerticalPaddingState.value },
        backgroundColor = {
          val base =
            lerpColor(
              colorScheme.surfaceContainerHighest,
              colorScheme.primaryContainer,
              toggleProgressState.value,
            )
          if (isCenterEnabled) base else base.copy(alpha = 0.5f)
        },
        contentColor = {
          val base =
            lerpColor(
              colorScheme.onSurface,
              colorScheme.onPrimaryContainer,
              toggleProgressState.value,
            )
          if (isCenterEnabled) base else base.copy(alpha = 0.38f)
        },
        minWidth = { toggleWidthState.value },
        showProgress = showProgress,
      )
    }

    AnimatedVisibility(
      visible = !isMiniPlayer,
      enter =
        if (isEInkMode) EnterTransition.None
        else
          fadeIn(PillContentCrossfadeSpec) +
            slideInHorizontally(animationSpec = PillSlideSpringSpec) { it / 2 } +
            expandHorizontally(animationSpec = PillModeSizeTransform, expandFrom = Alignment.Start),
      exit =
        if (isEInkMode) ExitTransition.None
        else
          fadeOut(FloatingExitEffectSpec) +
            slideOutHorizontally(animationSpec = PillSlideSpringSpec) { it / 2 } +
            shrinkHorizontally(
              animationSpec = PillModeSizeTransform,
              shrinkTowards = Alignment.Start,
            ),
    ) {
      Row(verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(8.dp))
        PillIconButton(
          label = stringResource(Res.string.readerSettings),
          icon = TwineIcons.Settings,
          onClick = openReaderViewSettings,
          contentColor = { colorScheme.onSurfaceVariant },
        )
      }
    }
  }
}

@Composable
internal fun DockedNowPlayingStrip(
  coverUrl: String?,
  title: String?,
  artist: String?,
  isPlaying: Boolean,
  isBuffering: Boolean,
  progress: Float,
  onOpenClick: () -> Unit,
  onPlayPauseClick: () -> Unit,
  onStopClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val haptic = LocalHapticFeedback.current
  val isActive = isPlaying || isBuffering
  val openLabel = stringResource(Res.string.readerOpenCurrentEpisode)
  val playPauseLabel = stringResource(if (isActive) Res.string.pause else Res.string.play)
  val stopLabel = stringResource(Res.string.nowPlayingStop)

  val nowPlayingFallback = stringResource(Res.string.readerNowPlaying)

  val displayLabel =
    remember(title, artist, nowPlayingFallback) {
      when {
        !title.isNullOrBlank() && !artist.isNullOrBlank() ->
          "$title ${Constants.BULLET_POINT} $artist"
        !title.isNullOrBlank() -> title
        !artist.isNullOrBlank() -> artist
        else -> nowPlayingFallback
      }
    }

  Column(modifier = modifier.widthIn(max = 332.dp).fillMaxWidth()) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .semantics {
            role = Role.Button
            contentDescription = openLabel
          }
          .clickable(onClick = onOpenClick)
          .padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 10.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
      CircularProgressArtwork(
        coverUrl = coverUrl,
        progress = progress,
        isBuffering = isBuffering,
        slotSize = DockedArtworkSlotSize,
        artworkSize = DockedArtworkSize,
        fallbackIconSize = 14.dp,
        ringColor = colorScheme.primary,
        trackColor = colorScheme.onSurfaceVariant.copy(alpha = 0.25f),
      )

      val isEInkMode = LocalEInkMode.current.enabled
      Text(
        modifier =
          Modifier.weight(1f)
            .then(
              if (isPlaying && !isEInkMode) {
                Modifier.basicMarquee(iterations = Int.MAX_VALUE)
              } else {
                Modifier
              }
            ),
        text = displayLabel,
        style = MaterialTheme.typography.labelMedium,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        CircularIconButton(
          icon = if (isActive) TwineIcons.Pause else TwineIcons.Play,
          label = playPauseLabel,
          backgroundColor =
            if (isActive) colorScheme.primaryContainer else colorScheme.surfaceContainerHighest,
          contentColor = if (isActive) colorScheme.onPrimaryContainer else colorScheme.onSurface,
          onClick = onPlayPauseClick,
        )

        CircularIconButton(
          icon = TwineIcons.Stop,
          label = stopLabel,
          backgroundColor = colorScheme.surfaceContainerHighest,
          contentColor = colorScheme.onSurfaceVariant,
          onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onStopClick()
          },
        )
      }
    }

    Box(
      modifier =
        Modifier.fillMaxWidth()
          .padding(horizontal = 20.dp)
          .height(1.dp)
          .background(colorScheme.bottomSheetBorder)
    )
  }
}

@Composable
private fun PillIconButton(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  contentColor: () -> Color,
) {
  ActionTooltip(label = label) {
    BottomBarIconButton(
      modifier = Modifier.padding(vertical = 12.dp),
      label = label,
      icon = icon,
      onClick = onClick,
      contentColor = contentColor,
      minWidth = { IconSlotWidth },
    )
  }
}

@Composable
private fun CircularProgressArtwork(
  coverUrl: String?,
  progress: Float,
  isBuffering: Boolean,
  slotSize: Dp,
  artworkSize: Dp,
  fallbackIconSize: Dp,
  ringColor: Color,
  trackColor: Color,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val shouldBlockImage = LocalBlockImage.current

  Box(
    modifier =
      modifier.size(slotSize).drawWithCache {
        val strokeWidth = 2.dp.toPx()
        val stroke = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
        val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)

        onDrawBehind {
          drawArc(
            color = trackColor,
            startAngle = 0f,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = stroke,
          )

          val sweep = progress.coerceIn(0f, 1f) * 360f
          if (sweep > 0f) {
            drawArc(
              color = ringColor,
              startAngle = -90f,
              sweepAngle = sweep,
              useCenter = false,
              topLeft = topLeft,
              size = arcSize,
              style = stroke,
            )
          }
        }
      },
    contentAlignment = Alignment.Center,
  ) {
    Box(
      modifier = Modifier.requiredSize(artworkSize).clip(CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      if (!coverUrl.isNullOrBlank() && !shouldBlockImage) {
        AsyncImage(
          url = coverUrl,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.requiredSize(artworkSize),
        )
      } else {
        Box(
          modifier =
            Modifier.requiredSize(artworkSize).background(colorScheme.surfaceContainerHigh),
          contentAlignment = Alignment.Center,
        ) {
          Icon(
            modifier = Modifier.requiredSize(fallbackIconSize),
            imageVector = TwineIcons.RSS,
            contentDescription = null,
            tint = colorScheme.onSurfaceVariant,
          )
        }
      }

      if (isBuffering) {
        Box(
          modifier = Modifier.requiredSize(artworkSize).background(Color.Black.copy(alpha = 0.45f))
        )
        CircularProgressIndicator(
          modifier = Modifier.requiredSize(16.dp),
          color = Color.White,
          strokeWidth = 2.dp,
        )
      }
    }
  }
}

@Composable
private fun BottomBarIconButton(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  contentColor: () -> Color,
  minWidth: () -> Dp,
  modifier: Modifier = Modifier,
) {
  val painter = rememberVectorPainter(icon)
  Box(
    modifier =
      Modifier.then(modifier)
        .layout { measurable, constraints ->
          val minWidthPx = minWidth().roundToPx().coerceAtLeast(constraints.minWidth)
          val placeable =
            measurable.measure(
              constraints.copy(
                minWidth = minWidthPx,
                maxWidth = maxOf(constraints.maxWidth, minWidthPx),
              )
            )
          layout(placeable.width, placeable.height) { placeable.placeRelative(0, 0) }
        }
        .clip(PillShape)
        .semantics {
          role = Role.Button
          contentDescription = label
        }
        .clickable { onClick() },
    contentAlignment = Alignment.Center,
  ) {
    Spacer(
      modifier =
        Modifier.padding(vertical = 10.dp).requiredSize(20.dp).drawBehind {
          with(painter) { draw(size = size, colorFilter = ColorFilter.tint(contentColor())) }
        }
    )
  }
}

@Composable
private fun BottomBarToggleIconButton(
  label: String,
  icon: ImageVector,
  onClick: () -> Unit,
  verticalPadding: () -> Dp,
  backgroundColor: () -> Color,
  contentColor: () -> Color,
  minWidth: () -> Dp,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  showProgress: Boolean = false,
) {
  Box(
    modifier =
      modifier
        .fillMaxHeight()
        .layout { measurable, constraints ->
          val vPadPx = verticalPadding().roundToPx()
          val minHeightPx = 40.dp.roundToPx()
          val targetHeight = (constraints.maxHeight - vPadPx * 2).coerceAtLeast(minHeightPx)
          val minWidthPx = minWidth().roundToPx()
          val placeable =
            measurable.measure(
              constraints.copy(
                minWidth = minWidthPx,
                maxWidth = maxOf(constraints.maxWidth, minWidthPx),
                minHeight = targetHeight,
                maxHeight = targetHeight,
              )
            )
          val layoutHeight = maxOf(constraints.maxHeight, placeable.height + vPadPx * 2)
          layout(placeable.width, layoutHeight) {
            placeable.placeRelative(0, (layoutHeight - placeable.height) / 2)
          }
        }
        .clip(PillShape)
        .drawBehind { drawRect(backgroundColor()) }
        .semantics {
          role = Role.Button
          contentDescription = label
        }
        .clickable(enabled = enabled) { onClick() },
    contentAlignment = Alignment.Center,
  ) {
    Crossfade(
      targetState = if (showProgress) null else icon,
      animationSpec = PillContentCrossfadeSpec,
    ) { targetIcon ->
      if (targetIcon == null) {
        ToggleProgressIndicator(color = contentColor)
      } else {
        val painter = rememberVectorPainter(targetIcon)
        Spacer(
          modifier =
            Modifier.requiredSize(20.dp).drawBehind {
              with(painter) { draw(size = size, colorFilter = ColorFilter.tint(contentColor())) }
            }
        )
      }
    }
  }
}

@Composable
private fun ToggleProgressIndicator(color: () -> Color) {
  CircularProgressIndicator(
    modifier = Modifier.requiredSize(20.dp),
    color = color(),
    strokeWidth = 2.dp,
  )
}

@Immutable
internal sealed interface ReaderPillMode {
  data class Article(val loadFullArticle: Boolean, val canLoadFullArticle: Boolean = true) :
    ReaderPillMode

  data class PodcastUtility(val showFullArticle: Boolean, val canLoadFullArticle: Boolean = true) :
    ReaderPillMode

  data class PodcastMiniPlayer(
    val coverUrl: String?,
    val isPlaying: Boolean,
    val isBuffering: Boolean,
    val progress: Float,
  ) : ReaderPillMode

  data class Video(val isInlineYouTube: Boolean = false) : ReaderPillMode
}

private enum class PillStartSlot {
  OpenBrowser,
  Share,
  MiniPlayerArtwork,
}

private fun lerpColor(start: Color, stop: Color, fraction: Float): Color =
  when {
    fraction <= 0f -> start
    fraction >= 1f -> stop
    else -> lerp(start, stop, fraction)
  }

private val PillShape = RoundedCornerShape(50)
private val BottomBarHeight = 64.dp
private val IconSlotWidth = 52.dp
private val MiniArtworkSize = 36.dp
private val MiniArtworkSlotSize = 42.dp
private val DockedArtworkSize = 28.dp
private val DockedArtworkSlotSize = 34.dp
private val ToggleSpringSpec = floatingQuickSpring(Dp.VisibilityThreshold)
private val PillModeSizeTransform = floatingSpatialSpring(IntSize.VisibilityThreshold)
private val PillSlideSpringSpec = floatingSpatialSpring(IntOffset.VisibilityThreshold)
private val PillContentCrossfadeSpec = FloatingEnterEffectSpec
