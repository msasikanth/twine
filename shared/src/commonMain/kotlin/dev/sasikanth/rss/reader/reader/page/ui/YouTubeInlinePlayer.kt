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
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.LocalPlatformContext
import dev.sasikanth.rss.reader.components.TwineLoadingIndicator
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.components.image.resolveCachedImageMemoryKey
import dev.sasikanth.rss.reader.home.ui.postListImageMemoryCacheKey
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.openInYouTube
import twine.shared.generated.resources.videoPlaybackError

internal expect val isInlineYouTubePlayerSupported: Boolean

@Composable
internal fun YouTubeInlinePlayerFrame(
  videoId: String,
  startSeconds: Long?,
  thumbnailUrl: String?,
  cornerRadius: Dp,
  onPlaybackStart: () -> Unit,
  onOpenExternal: (String?) -> Unit,
  modifier: Modifier = Modifier,
  fallbackPlaceholderUrl: String? = null,
) {
  var playerState by
    remember(videoId, startSeconds) { mutableStateOf(YouTubeInlinePlayerState.Loading) }

  LaunchedEffect(videoId, startSeconds) {
    delay(LOADING_OVERLAY_TIMEOUT_MS)
    if (playerState == YouTubeInlinePlayerState.Loading) {
      playerState = YouTubeInlinePlayerState.Ready
    }
  }

  Box(modifier = modifier.background(Color.Black)) {
    if (playerState != YouTubeInlinePlayerState.Error) {
      PlatformYouTubeEmbedWebView(
        videoId = videoId,
        startSeconds = startSeconds,
        cornerRadius = cornerRadius,
        onReady = {
          if (playerState == YouTubeInlinePlayerState.Loading) {
            playerState = YouTubeInlinePlayerState.Ready
          }
        },
        onPlaying = {
          if (playerState == YouTubeInlinePlayerState.Loading) {
            playerState = YouTubeInlinePlayerState.Ready
          }
          onPlaybackStart()
        },
        onError = { playerState = YouTubeInlinePlayerState.Error },
        onOpenExternal = onOpenExternal,
        modifier = Modifier.fillMaxSize(),
      )
    }

    when (playerState) {
      YouTubeInlinePlayerState.Loading -> {
        YouTubeInlineLoadingOverlay(
          thumbnailUrl = thumbnailUrl,
          fallbackPlaceholderUrl = fallbackPlaceholderUrl,
        )
      }
      YouTubeInlinePlayerState.Error -> {
        YouTubeInlineErrorOverlay(
          thumbnailUrl = thumbnailUrl,
          fallbackPlaceholderUrl = fallbackPlaceholderUrl,
          onOpenYouTube = { onOpenExternal(null) },
        )
      }
      YouTubeInlinePlayerState.Ready -> Unit
    }
  }
}

@Composable
internal expect fun PlatformYouTubeEmbedWebView(
  videoId: String,
  startSeconds: Long?,
  cornerRadius: Dp,
  onReady: () -> Unit,
  onPlaying: () -> Unit,
  onError: () -> Unit,
  onOpenExternal: (String?) -> Unit,
  modifier: Modifier = Modifier,
)

@Composable
private fun YouTubeInlineLoadingOverlay(
  thumbnailUrl: String?,
  fallbackPlaceholderUrl: String?,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
    YouTubeBackdropThumbnail(
      thumbnailUrl = thumbnailUrl,
      fallbackPlaceholderUrl = fallbackPlaceholderUrl,
    )

    Box(modifier = Modifier.fillMaxSize().background(LoadingOverlayScrim))

    Box(
      modifier =
        Modifier.align(Alignment.Center)
          .size(64.dp)
          .clip(CircleShape)
          .background(LoadingIndicatorBackground)
          .border(width = 1.dp, color = LoadingIndicatorBorder, shape = CircleShape),
      contentAlignment = Alignment.Center,
    ) {
      TwineLoadingIndicator(color = Color.White, size = 28.dp, strokeWidth = 3.dp)
    }
  }
}

@Composable
private fun YouTubeInlineErrorOverlay(
  thumbnailUrl: String?,
  fallbackPlaceholderUrl: String?,
  onOpenYouTube: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
    YouTubeBackdropThumbnail(
      thumbnailUrl = thumbnailUrl,
      fallbackPlaceholderUrl = fallbackPlaceholderUrl,
    )

    Box(modifier = Modifier.fillMaxSize().background(ErrorOverlayScrim))

    Column(
      modifier = Modifier.align(Alignment.Center).padding(horizontal = 24.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      Text(
        text = stringResource(Res.string.videoPlaybackError),
        style = MaterialTheme.typography.titleSmall,
        color = Color.White,
        textAlign = TextAlign.Center,
      )

      Button(
        onClick = onOpenYouTube,
        colors =
          ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color.Black),
      ) {
        Text(text = stringResource(Res.string.openInYouTube))
      }
    }
  }
}

@Composable
private fun YouTubeBackdropThumbnail(
  thumbnailUrl: String?,
  fallbackPlaceholderUrl: String?,
  modifier: Modifier = Modifier,
) {
  val shouldBlockImage = LocalBlockImage.current
  if (thumbnailUrl.isNullOrBlank() || shouldBlockImage) return

  val context = LocalPlatformContext.current
  val placeholderMemoryCacheKey =
    remember(context, thumbnailUrl, fallbackPlaceholderUrl) {
      resolveCachedImageMemoryKey(
        context = context,
        candidateKeys =
          listOfNotNull(
            thumbnailUrl,
            fallbackPlaceholderUrl?.let(::postListImageMemoryCacheKey),
            fallbackPlaceholderUrl,
          ),
      )
    }

  AsyncImage(
    url = thumbnailUrl,
    contentDescription = null,
    contentScale = ContentScale.Crop,
    placeholderMemoryCacheKey = placeholderMemoryCacheKey,
    modifier = modifier.fillMaxSize(),
  )
}

private enum class YouTubeInlinePlayerState {
  Loading,
  Ready,
  Error,
}

internal const val PAUSE_YOUTUBE_VIDEO_JS = "window.twinePauseVideo && window.twinePauseVideo();"
private const val LOADING_OVERLAY_TIMEOUT_MS = 6_000L
private val LoadingOverlayScrim = Color.Black.copy(alpha = 0.36f)
private val ErrorOverlayScrim = Color.Black.copy(alpha = 0.72f)
private val LoadingIndicatorBackground = Color.Black.copy(alpha = 0.62f)
private val LoadingIndicatorBorder = Color.White.copy(alpha = 0.24f)
