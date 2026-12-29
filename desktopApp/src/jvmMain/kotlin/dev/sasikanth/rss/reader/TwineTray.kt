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

package dev.sasikanth.rss.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.TrayState
import dev.sasikanth.rss.reader.commands.rememberAppTrayStrings
import dev.sasikanth.rss.reader.core.model.local.WidgetPost
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.media.PlaybackState
import dev.sasikanth.rss.reader.notifications.DesktopNotificationBridge
import javax.imageio.ImageIO

@Composable
internal fun ApplicationScope.TwineTray(
  isMacOs: Boolean,
  trayState: TrayState,
  isWindowVisible: Boolean,
  unreadCount: Long,
  recentUnreadPosts: List<WidgetPost>,
  syncState: SyncState,
  playbackState: PlaybackState,
  onShowWindow: () -> Unit,
  onHideWindow: () -> Unit,
  onOpenUnreadPost: (index: Int, postId: String) -> Unit,
  onOpenAllUnread: () -> Unit,
  onRefreshFeeds: () -> Unit,
  onToggleAudioPlayback: () -> Unit,
  onStopAudio: () -> Unit,
  onOpenSettings: () -> Unit,
  onQuit: () -> Unit,
) {
  val strings = rememberAppTrayStrings(unreadCount = unreadCount)
  val icon = rememberTrayIconPainter(isMacOs = isMacOs)
  val tooltip = if (unreadCount > 0L) "Twine — ${strings.unreadSummary}" else "Twine"
  val isSyncing = syncState is SyncState.InProgress
  val hasActiveAudio = playbackState.playingPostId != null
  val isAudioActive = playbackState.isPlaying || playbackState.buffering

  DisposableEffect(trayState) {
    DesktopNotificationBridge.showTrayNotification = { title, content ->
      trayState.sendNotification(Notification(title, content, Notification.Type.Info))
    }
    onDispose { DesktopNotificationBridge.showTrayNotification = null }
  }

  Tray(
    icon = icon,
    state = trayState,
    tooltip = tooltip,
    onAction = onShowWindow,
    menu = {
      if (unreadCount > 0L && recentUnreadPosts.isNotEmpty()) {
        Menu(text = strings.unreadSummary) {
          recentUnreadPosts.forEachIndexed { index, post ->
            Item(
              text = formatTrayUnreadPostLabel(post.title, post.feedName),
              onClick = { onOpenUnreadPost(index, post.id) },
            )
          }
          Separator()
          Item(text = strings.viewAllUnread, onClick = onOpenAllUnread)
        }
      } else {
        Item(text = strings.unreadSummary, enabled = false, onClick = {})
      }
      Item(
        text = if (isSyncing) strings.refreshing else strings.refreshFeeds,
        enabled = !isSyncing,
        onClick = onRefreshFeeds,
      )
      Separator()
      if (hasActiveAudio) {
        val truncatedTitle = truncateTrayText(playbackState.title, MAX_TRAY_TITLE_LENGTH)
        if (truncatedTitle != null) {
          Item(text = truncatedTitle, enabled = false, onClick = {})
        }
        Item(
          text = if (isAudioActive) strings.pause else strings.play,
          onClick = onToggleAudioPlayback,
        )
        Item(text = strings.stop, onClick = onStopAudio)
        Separator()
      }
      Item(text = strings.settings, onClick = onOpenSettings)
      Separator()
      Item(
        text = if (isWindowVisible) strings.hideTwine else strings.showTwine,
        onClick = if (isWindowVisible) onHideWindow else onShowWindow,
      )
      Item(text = strings.quitTwine, onClick = onQuit)
    },
  )
}

@Composable
private fun rememberTrayIconPainter(isMacOs: Boolean): Painter {
  if (isMacOs) {
    return remember { TwineWovenTemplatePainter() }
  }

  return remember {
    val image =
      TwineTrayMarker::class.java.getResourceAsStream("/icon.png")?.use { ImageIO.read(it) }
    if (image != null) {
      BitmapPainter(image.toComposeImageBitmap())
    } else {
      error("Missing /icon.png resource for desktop tray icon")
    }
  }
}

private object TwineTrayMarker

internal class TwineWovenTemplatePainter : Painter() {
  override val intrinsicSize: Size = Size(22f, 22f)

  override fun DrawScope.onDraw() {
    val paint = Paint()
    drawContext.canvas.saveLayer(Rect(Offset.Zero, size), paint)
    try {
      val insetX = size.width * ((1f - OPTICAL_SCALE) / 2f)
      val insetY = size.height * ((1f - OPTICAL_SCALE) / 2f)
      translate(left = insetX, top = insetY) {
        scale(
          scaleX = (size.width * OPTICAL_SCALE) / VIEWPORT_SIZE,
          scaleY = (size.height * OPTICAL_SCALE) / VIEWPORT_SIZE,
          pivot = Offset.Zero,
        ) {
          drawRoundRect(
            color = Color.Black,
            topLeft = Offset(SQUIRCLE_INSET, SQUIRCLE_INSET),
            size = Size(SQUIRCLE_SIZE, SQUIRCLE_SIZE),
            cornerRadius = CornerRadius(SQUIRCLE_RADIUS, SQUIRCLE_RADIUS),
          )
          warpPaths.forEach { path ->
            drawPath(path = path, color = Color.Black, alpha = 1f, blendMode = BlendMode.DstOut)
          }
          weftPaths.forEach { path ->
            drawPath(path = path, color = Color.Black, alpha = 0.72f, blendMode = BlendMode.DstOut)
          }
        }
      }
    } finally {
      drawContext.canvas.restore()
    }
  }

  private companion object {
    const val VIEWPORT_SIZE = 1024f
    const val OPTICAL_SCALE = 0.80f
    const val SQUIRCLE_INSET = 64f
    const val SQUIRCLE_SIZE = 896f
    const val SQUIRCLE_RADIUS = 220f

    val warpPaths: List<Path> by lazy {
      listOf(
          "M-317.39,612.68L-208.08,503.37Q-160.00,455.29 -111.92,503.37L165.39,780.68L94.68,851.39L-150.10,606.61Q-160.00,596.71 -169.90,606.61L-246.68,683.39Z",
          "M186.61,943.32L430.68,1187.39L501.39,1116.68L257.32,872.61Z",
          "M18.61,612.68L127.92,503.37Q176.00,455.29 224.08,503.37L501.39,780.68L430.68,851.39L185.90,606.61Q176.00,596.71 166.10,606.61L89.32,683.39Z",
          "M522.61,943.32L766.68,1187.39L837.39,1116.68L593.32,872.61Z",
          "M354.61,612.68L463.92,503.37Q512.00,455.29 560.08,503.37L837.39,780.68L766.68,851.39L521.90,606.61Q512.00,596.71 502.10,606.61L425.32,683.39Z",
          "M858.61,943.32L1102.68,1187.39L1173.39,1116.68L929.32,872.61Z",
          "M690.61,612.68L799.92,503.37Q848.00,455.29 896.08,503.37L1173.39,780.68L1102.68,851.39L857.90,606.61Q848.00,596.71 838.10,606.61L761.32,683.39Z",
        )
        .map { PathParser().parsePathString(it).toPath() }
    }

    val weftPaths: List<Path> by lazy {
      listOf(
          "M-73.32,704.61L-317.39,948.68L-246.68,1019.39L-2.61,775.32Z",
          "M262.68,704.61L18.61,948.68L89.32,1019.39L333.39,775.32Z",
          "M-73.32,1040.61L-241.36,1208.64L-170.64,1279.36L-2.61,1111.32Z",
          "M598.68,704.61L354.61,948.68L425.32,1019.39L669.39,775.32Z",
          "M262.68,1040.61L94.64,1208.64L165.36,1279.36L333.39,1111.32Z",
          "M934.68,704.61L690.61,948.68L761.32,1019.39L1005.39,775.32Z",
          "M598.68,1040.61L430.64,1208.64L501.36,1279.36L669.39,1111.32Z",
          "M934.68,1040.61L766.64,1208.64L837.36,1279.36L1005.39,1111.32Z",
        )
        .map { PathParser().parsePathString(it).toPath() }
    }
  }
}

private const val MAX_TRAY_TITLE_LENGTH = 42
private const val MAX_UNREAD_TITLE_LENGTH = 48
private const val MAX_UNREAD_FEED_NAME_LENGTH = 20
private val WHITESPACE_REGEX = Regex("\\s+")

internal fun formatTrayUnreadPostLabel(title: String?, feedName: String?): String {
  val cleanTitle = truncateTrayText(title, MAX_UNREAD_TITLE_LENGTH)
  val cleanFeedName = truncateTrayText(feedName, MAX_UNREAD_FEED_NAME_LENGTH)
  return when {
    cleanTitle != null && cleanFeedName != null -> "$cleanTitle — $cleanFeedName"
    cleanTitle != null -> cleanTitle
    cleanFeedName != null -> cleanFeedName
    else -> ""
  }
}

private fun truncateTrayText(raw: String?, maxLength: Int): String? {
  val normalized =
    raw?.replace(WHITESPACE_REGEX, " ")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
  return if (normalized.length <= maxLength) {
    normalized
  } else {
    normalized.take(maxLength).trimEnd() + "…"
  }
}
