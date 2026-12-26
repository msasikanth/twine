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

package dev.sasikanth.rss.reader.markdown

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.DisableSelection
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.image.AsyncImage
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.cdWatchVideo

@Composable
internal fun ReaderMarkdownVideoCard(
  video: MarkdownVideo,
  onVideoClick: (MarkdownVideo) -> Unit,
  modifier: Modifier = Modifier,
) {
  val watchLabel = stringResource(Res.string.cdWatchVideo)
  val shouldBlockImage = LocalBlockImage.current
  val thumbnailUrl =
    remember(video.poster, video.src) {
      video.poster?.takeIf { it.isNotBlank() && !UrlUtils.isDirectVideoUrl(it) }
        ?: UrlUtils.youTubeThumbnail(video.src)
    }
  val providerLabel = remember(video.src) { UrlUtils.videoProviderName(video.src) ?: "Video" }

  DisableSelection {
    Box(
      modifier =
        modifier
          .padding(vertical = 8.dp)
          .widthIn(max = 840.dp)
          .fillMaxWidth()
          .aspectRatio(16f / 9f)
          .clip(VideoCardShape)
          .background(Color.Black)
          .semantics { role = Role.Button }
          .clickable(onClickLabel = video.title ?: watchLabel) { onVideoClick(video) }
    ) {
      if (!thumbnailUrl.isNullOrBlank() && !shouldBlockImage) {
        AsyncImage(
          url = thumbnailUrl,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.fillMaxSize(),
        )
      }

      Box(modifier = Modifier.fillMaxSize().background(VideoCardScrim))

      Box(
        modifier =
          Modifier.align(Alignment.Center)
            .size(56.dp)
            .clip(CircleShape)
            .background(VideoPlayButtonBackground)
            .border(width = 1.dp, color = VideoPlayButtonBorder, shape = CircleShape),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          modifier = Modifier.size(28.dp),
          imageVector = TwineIcons.Play,
          contentDescription = watchLabel,
          tint = Color.White,
        )
      }

      Row(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth()
            .background(VideoCardBottomScrim)
            .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.Bottom,
      ) {
        if (!video.title.isNullOrBlank()) {
          Text(
            text = video.title,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )
        } else {
          Spacer(modifier = Modifier.weight(1f))
        }

        Box(
          modifier =
            Modifier.clip(CircleShape)
              .background(VideoProviderBadgeBackground)
              .padding(horizontal = 10.dp, vertical = 4.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = providerLabel,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White,
            maxLines = 1,
          )
        }
      }
    }
  }
}

@Immutable
@Serializable
internal data class MarkdownVideo(
  val src: String,
  val poster: String? = null,
  val title: String? = null,
  val isDirect: Boolean = false,
)

internal fun parseMarkdownVideo(language: String?, code: String): MarkdownVideo? {
  if (!language?.trim().equals(TWINE_VIDEO_FENCE_LANGUAGE, ignoreCase = true)) return null

  val parsed =
    runCatching { VideoCardJson.decodeFromString<MarkdownVideo>(code.trim()) }.getOrNull()
  val trimmedSrc = parsed?.src?.trim().orEmpty()
  if (
    !trimmedSrc.startsWith("http://", ignoreCase = true) &&
      !trimmedSrc.startsWith("https://", ignoreCase = true)
  ) {
    return null
  }

  return parsed?.copy(
    src = trimmedSrc,
    poster = parsed.poster?.trim()?.ifBlank { null },
    title = parsed.title?.trim()?.ifBlank { null },
  )
}

internal const val TWINE_VIDEO_FENCE_LANGUAGE = "twine-video"
private val VideoCardJson = Json { ignoreUnknownKeys = true }
private val VideoCardShape = SmoothRoundedCornerShape(16.dp)
private val VideoCardScrim = Color.Black.copy(alpha = 0.18f)
private val VideoCardBottomScrim =
  Brush.verticalGradient(colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f)))
private val VideoPlayButtonBackground = Color.Black.copy(alpha = 0.62f)
private val VideoPlayButtonBorder = Color.White.copy(alpha = 0.24f)
private val VideoProviderBadgeBackground = Color.Black.copy(alpha = 0.72f)
internal val LocalOnVideoClick = compositionLocalOf<(MarkdownVideo) -> Unit> { {} }
