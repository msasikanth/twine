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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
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
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.E_INK_BOTTOM_BAR_HEIGHT
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.cdLoadFullArticle
import twine.shared.generated.resources.keyboardShortcutsNextPost
import twine.shared.generated.resources.keyboardShortcutsPreviousPost

internal enum class EInkTapZone {
  PreviousPage,
  NextPage,
  ToggleChrome,
}

@Composable
internal fun EInkReaderStatusBar(
  progressPercent: Int,
  currentPage: Int,
  totalPageCount: Int,
  onPreviousArticle: () -> Unit,
  onNextArticle: () -> Unit,
  modifier: Modifier = Modifier,
  canLoadFullArticle: Boolean = false,
  showFullArticle: Boolean = false,
  onToggleFullArticle: (() -> Unit)? = null,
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
      EInkStatusNavButton(
        enabled = canGoPrevious,
        contentDescription = previousLabel,
        rotationDegrees = 90f,
        onClick = onPreviousArticle,
        modifier = Modifier.align(Alignment.CenterStart),
      )

      Text(
        text = "${progressPercent.coerceIn(0, 100)}%",
        style = MaterialTheme.typography.labelMedium,
        color = colorScheme.onSurface,
        modifier = Modifier.align(Alignment.Center),
      )

      Row(
        modifier = Modifier.align(Alignment.CenterEnd),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
      ) {
        if (canLoadFullArticle && onToggleFullArticle != null) {
          EInkStatusFullArticleButton(active = showFullArticle, onClick = onToggleFullArticle)
        }

        EInkStatusNavButton(
          enabled = canGoNext,
          contentDescription = nextLabel,
          rotationDegrees = -90f,
          onClick = onNextArticle,
        )
      }
    }
  }
}

@Composable
private fun EInkStatusFullArticleButton(
  active: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val label = stringResource(Res.string.cdLoadFullArticle)

  ActionTooltip(label = label) {
    Box(
      modifier =
        modifier
          .size(width = 48.dp, height = E_INK_READER_STATUS_BAR_HEIGHT)
          .semantics {
            this.role = Role.Button
            this.contentDescription = label
            this.selected = active
          }
          .clickable(onClick = onClick),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.size(30.dp)
            .clip(CircleShape)
            .then(if (active) Modifier.background(colorScheme.primary) else Modifier),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          imageVector = TwineIcons.ArticleShortcut,
          contentDescription = null,
          tint = if (active) colorScheme.onPrimary else colorScheme.onSurface,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun EInkStatusNavButton(
  enabled: Boolean,
  contentDescription: String,
  rotationDegrees: Float,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  Box(
    modifier =
      modifier
        .size(width = 48.dp, height = E_INK_READER_STATUS_BAR_HEIGHT)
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
