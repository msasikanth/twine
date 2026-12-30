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

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.ArticleShortcut
import dev.sasikanth.rss.reader.resources.icons.OpenBrowser
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.Settings
import dev.sasikanth.rss.reader.resources.icons.Share
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.E_INK_BOTTOM_BAR_HEIGHT
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.cdLoadFullArticle
import twine.shared.generated.resources.cdWatchVideo
import twine.shared.generated.resources.keyboardShortcutsNextPost
import twine.shared.generated.resources.keyboardShortcutsPreviousPost
import twine.shared.generated.resources.openWebsite
import twine.shared.generated.resources.readerSettings
import twine.shared.generated.resources.share

internal enum class EInkTapZone {
  PreviousPage,
  NextPage,
  ToggleChrome,
}

@Immutable
internal data class EInkReaderBottomBarActions(
  val onPreviousArticle: () -> Unit,
  val onNextArticle: () -> Unit,
  val onOpenInBrowser: () -> Unit,
  val onShare: () -> Unit,
  val onToggleFullArticle: () -> Unit,
  val onWatchVideo: () -> Unit,
  val onOpenSettings: () -> Unit,
)

@Composable
internal fun EInkReaderBottomBar(
  currentPage: Int,
  totalPageCount: Int,
  isVideo: Boolean,
  canLoadFullArticle: Boolean,
  showFullArticle: Boolean,
  actions: EInkReaderBottomBarActions,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val canGoPrevious = currentPage > 0
  val canGoNext = currentPage < totalPageCount - 1
  val previousLabel = stringResource(Res.string.keyboardShortcutsPreviousPost)
  val nextLabel = stringResource(Res.string.keyboardShortcutsNextPost)

  Column(
    modifier =
      modifier
        .fillMaxWidth()
        .background(colorScheme.backdrop)
        .windowInsetsPadding(WindowInsets.navigationBars)
  ) {
    HorizontalDivider(thickness = 1.dp, color = colorScheme.outlineVariant)

    Box(
      modifier =
        Modifier.fillMaxWidth().height(E_INK_READER_STATUS_BAR_HEIGHT).padding(horizontal = 8.dp)
    ) {
      EInkBarNavButton(
        enabled = canGoPrevious,
        contentDescription = previousLabel,
        rotationDegrees = 90f,
        onClick = actions.onPreviousArticle,
        modifier = Modifier.align(Alignment.CenterStart),
      )

      Row(
        modifier = Modifier.align(Alignment.Center),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (isVideo) {
          EInkBarActionButton(
            icon = TwineIcons.Share,
            label = stringResource(Res.string.share),
            onClick = actions.onShare,
          )
          EInkBarActionButton(
            icon = TwineIcons.Play,
            label = stringResource(Res.string.cdWatchVideo),
            onClick = actions.onWatchVideo,
          )
        } else {
          EInkBarActionButton(
            icon = TwineIcons.OpenBrowser,
            label = stringResource(Res.string.openWebsite),
            onClick = actions.onOpenInBrowser,
          )
          EInkBarActionButton(
            icon = TwineIcons.ArticleShortcut,
            label = stringResource(Res.string.cdLoadFullArticle),
            enabled = canLoadFullArticle,
            active = showFullArticle,
            onClick = actions.onToggleFullArticle,
          )
        }

        EInkBarActionButton(
          icon = TwineIcons.Settings,
          label = stringResource(Res.string.readerSettings),
          onClick = actions.onOpenSettings,
        )
      }

      EInkBarNavButton(
        enabled = canGoNext,
        contentDescription = nextLabel,
        rotationDegrees = -90f,
        onClick = actions.onNextArticle,
        modifier = Modifier.align(Alignment.CenterEnd),
      )
    }
  }
}

@Composable
private fun EInkBarActionButton(
  icon: ImageVector,
  label: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = true,
  active: Boolean = false,
) {
  val colorScheme = AppTheme.colorScheme
  val iconTint =
    when {
      !enabled -> colorScheme.outlineVariant
      active -> colorScheme.onPrimary
      else -> colorScheme.onSurface
    }

  ActionTooltip(label = label, modifier = modifier) {
    Box(
      modifier =
        Modifier.size(width = 48.dp, height = E_INK_READER_STATUS_BAR_HEIGHT)
          .semantics {
            this.role = Role.Button
            this.contentDescription = label
            if (active) this.selected = true
          }
          .clickable(enabled = enabled, onClick = onClick),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.size(36.dp)
            .clip(CircleShape)
            .then(if (active && enabled) Modifier.background(colorScheme.primary) else Modifier),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = iconTint,
          modifier = Modifier.size(20.dp),
        )
      }
    }
  }
}

@Composable
private fun EInkBarNavButton(
  enabled: Boolean,
  contentDescription: String,
  rotationDegrees: Float,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  ActionTooltip(label = contentDescription, modifier = modifier) {
    Box(
      modifier =
        Modifier.size(width = 48.dp, height = E_INK_READER_STATUS_BAR_HEIGHT)
          .semantics {
            this.role = Role.Button
            this.contentDescription = contentDescription
          }
          .clickable(enabled = enabled, onClick = onClick),
      contentAlignment = Alignment.Center,
    ) {
      Icon(
        imageVector = TwineIcons.ArrowDown,
        contentDescription = null,
        tint = if (enabled) colorScheme.onSurface else colorScheme.outlineVariant,
        modifier = Modifier.size(18.dp).rotate(rotationDegrees),
      )
    }
  }
}

internal fun classifyEInkTapZone(
  position: Offset,
  size: IntSize,
  layoutDirection: LayoutDirection = LayoutDirection.Ltr,
): EInkTapZone {
  if (size.width <= 0 || size.height <= 0) return EInkTapZone.ToggleChrome

  val rawXFraction = (position.x / size.width.toFloat()).coerceIn(0f, 1f)
  val xFraction = if (layoutDirection == LayoutDirection.Rtl) 1f - rawXFraction else rawXFraction
  val yFraction = (position.y / size.height.toFloat()).coerceIn(0f, 1f)

  return when {
    xFraction < TAP_ZONE_HORIZONTAL_EDGE_FRACTION -> EInkTapZone.PreviousPage
    xFraction > 1f - TAP_ZONE_HORIZONTAL_EDGE_FRACTION -> EInkTapZone.NextPage
    yFraction < TAP_ZONE_TOP_EDGE_FRACTION -> EInkTapZone.PreviousPage
    yFraction > 1f - TAP_ZONE_BOTTOM_EDGE_FRACTION -> EInkTapZone.NextPage
    else -> EInkTapZone.ToggleChrome
  }
}

internal fun Modifier.eInkReaderTapZones(
  enabled: Boolean,
  tapToPage: Boolean,
  layoutDirection: LayoutDirection,
  onPreviousPage: () -> Unit,
  onNextPage: () -> Unit,
  onToggleChrome: () -> Unit,
): Modifier {
  return this.pointerInput(
    enabled,
    tapToPage,
    layoutDirection,
    onPreviousPage,
    onNextPage,
    onToggleChrome,
  ) {
    if (!enabled) return@pointerInput
    val touchSlop = viewConfiguration.touchSlop
    val longPressTimeoutMs = viewConfiguration.longPressTimeoutMillis

    awaitEachGesture {
      val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
      val downPosition = down.position
      val downTime = down.uptimeMillis
      var exceededSlop = false

      while (true) {
        val event = awaitPointerEvent(PointerEventPass.Final)
        val change = event.changes.firstOrNull { it.id == down.id } ?: break
        if ((change.position - downPosition).getDistance() > touchSlop) {
          exceededSlop = true
        }
        if (change.changedToUpIgnoreConsumed()) {
          val elapsed = change.uptimeMillis - downTime
          if (!exceededSlop && !change.isConsumed && elapsed < longPressTimeoutMs) {
            when (classifyEInkTapZone(change.position, size, layoutDirection)) {
              EInkTapZone.PreviousPage -> if (tapToPage) onPreviousPage() else onToggleChrome()
              EInkTapZone.NextPage -> if (tapToPage) onNextPage() else onToggleChrome()
              EInkTapZone.ToggleChrome -> onToggleChrome()
            }
          }
          break
        }
      }
    }
  }
}

internal fun computeReaderScrollProgressPercent(
  layoutInfo: LazyListLayoutInfo,
  firstVisibleItemIndex: Int,
  firstVisibleItemScrollOffset: Int,
  canScrollForward: Boolean,
): Int {
  val totalItems = layoutInfo.totalItemsCount
  val visibleItems = layoutInfo.visibleItemsInfo
  if (totalItems == 0 || visibleItems.isEmpty()) return 0
  if (!canScrollForward) return 100
  if (firstVisibleItemIndex == 0 && firstVisibleItemScrollOffset <= 0) return 0

  val averageItemSize =
    visibleItems.sumOf { it.size }.toFloat() / visibleItems.size.coerceAtLeast(1)
  if (averageItemSize <= 0f) return 0

  val estimatedTotalPx = averageItemSize * totalItems
  val viewportPx = layoutInfo.viewportSize.height.toFloat().coerceAtLeast(0f)
  val scrollablePx = (estimatedTotalPx - viewportPx).coerceAtLeast(1f)
  val scrolledPx = (firstVisibleItemIndex * averageItemSize) + firstVisibleItemScrollOffset
  return ((scrolledPx / scrollablePx) * 100f).roundToInt().coerceIn(1, 99)
}

internal val E_INK_READER_STATUS_BAR_HEIGHT = E_INK_BOTTOM_BAR_HEIGHT
private const val TAP_ZONE_HORIZONTAL_EDGE_FRACTION = 0.25f
private const val TAP_ZONE_TOP_EDGE_FRACTION = 0.15f
private const val TAP_ZONE_BOTTOM_EDGE_FRACTION = 0.20f
