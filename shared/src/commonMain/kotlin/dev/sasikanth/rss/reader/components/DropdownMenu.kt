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

package dev.sasikanth.rss.reader.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.DropdownMenuPopupPositionProvider
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.ElevationTokens
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.floatingBorderInnerShadow
import dev.sasikanth.rss.reader.ui.floatingBorderOuterShadow
import dev.sasikanth.rss.reader.utils.SuppressShortcuts
import kotlin.math.max
import kotlin.math.min

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DropdownMenu(
  expanded: Boolean,
  onDismissRequest: () -> Unit,
  modifier: Modifier = Modifier,
  offset: DpOffset = DpOffset(x = 0.dp, y = 8.dp),
  content: @Composable ColumnScope.() -> Unit,
) {
  val tracker = remember { DropdownExpandTracker(expanded) }
  if (expanded) {
    tracker.everExpanded = true
  }
  if (!tracker.everExpanded) return

  SuppressShortcuts(enabled = expanded)

  val density = LocalDensity.current
  val scrollState = rememberScrollState()
  val shadowPaddingHorizontalPx = with(density) { DropdownMenuShadowPaddingHorizontal.roundToPx() }
  val shadowPaddingVerticalPx = with(density) { DropdownMenuShadowPaddingVertical.roundToPx() }
  val positionProvider =
    remember(offset, density, shadowPaddingHorizontalPx, shadowPaddingVerticalPx) {
      DirectionAwareDropdownMenuPositionProvider(
        contentOffset = offset,
        density = density,
        shadowPaddingHorizontal = shadowPaddingHorizontalPx,
        shadowPaddingVertical = shadowPaddingVerticalPx,
      )
    }

  DropdownMenuPopup(
    expanded = expanded,
    onDismissRequest = onDismissRequest,
    popupPositionProvider = positionProvider,
  ) {
    val menuShape = MaterialTheme.shapes.largeIncreased
    val borderColor = AppTheme.colorScheme.outlineVariant
    val isDark = AppTheme.isDark
    val isEInkMode = LocalEInkMode.current.enabled
    Box(
      modifier =
        modifier
          .pointerInput(onDismissRequest, shadowPaddingHorizontalPx, shadowPaddingVerticalPx) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = false)
              val pos = down.position
              val isInsideSurface =
                pos.x >= shadowPaddingHorizontalPx &&
                  pos.x <= size.width - shadowPaddingHorizontalPx &&
                  pos.y >= shadowPaddingVerticalPx &&
                  pos.y <= size.height - shadowPaddingVerticalPx
              if (!isInsideSurface) {
                onDismissRequest()
              }
            }
          }
          .padding(
            horizontal = DropdownMenuShadowPaddingHorizontal,
            vertical = DropdownMenuShadowPaddingVertical,
          )
    ) {
      Surface(
        modifier =
          Modifier.floatingBorderOuterShadow(
            shape = menuShape,
            isDarkTheme = isDark,
            colorProvider = { borderColor },
          ),
        shape = menuShape,
        color = AppTheme.colorScheme.surfaceContainerLow,
        tonalElevation = ElevationTokens.Level0,
        shadowElevation = if (isEInkMode) ElevationTokens.Level0 else ElevationTokens.Level2,
      ) {
        Column(
          modifier =
            Modifier.floatingBorderInnerShadow(
                shape = menuShape,
                isDarkTheme = isDark,
                colorProvider = { borderColor },
              )
              .sizeIn(minWidth = 216.dp)
              .padding(vertical = 8.dp)
              .width(IntrinsicSize.Max)
              .verticalScroll(scrollState),
          content = content,
        )
      }
    }
  }
}

@Composable
internal fun DropdownMenuItem(
  text: String,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  leadingIcon: ImageVector? = null,
  trailingIcon: ImageVector? = null,
  contentDescription: String? = null,
  enabled: Boolean = true,
  selected: Boolean = false,
) {
  val isEInkMode = LocalEInkMode.current.enabled
  Row(
    modifier =
      modifier
        .clickable(onClickLabel = contentDescription, enabled = enabled, onClick = onClick)
        .padding(vertical = 12.dp, horizontal = 20.dp)
        .fillMaxWidth(),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    val translucentStyle = LocalTranslucentStyles.current
    val contentColor =
      when {
        !enabled -> translucentStyle.default.outline
        selected -> AppTheme.colorScheme.primary
        else -> AppTheme.colorScheme.onSurface
      }
    val iconColor =
      if (enabled) {
        AppTheme.colorScheme.onSurfaceVariant
      } else {
        translucentStyle.default.outline
      }

    CompositionLocalProvider(LocalContentColor provides iconColor) {
      if (leadingIcon != null) {
        Icon(modifier = Modifier.size(20.dp), imageVector = leadingIcon, contentDescription = null)
        Spacer(Modifier.width(12.dp))
      }
    }

    CompositionLocalProvider(LocalContentColor provides contentColor) {
      Text(
        text = text,
        style =
          if (isEInkMode && selected) {
            MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Bold)
          } else {
            MaterialTheme.typography.bodyMedium
          },
      )
    }

    val resolvedTrailingIcon =
      trailingIcon ?: if (isEInkMode && selected) TwineIcons.Check else null
    if (resolvedTrailingIcon != null) {
      Spacer(Modifier.weight(1f))

      CompositionLocalProvider(LocalContentColor provides contentColor) {
        Icon(
          modifier = Modifier.padding(start = 12.dp).size(20.dp),
          imageVector = resolvedTrailingIcon,
          contentDescription = null,
        )
      }
    }
  }
}

@Composable
fun DropdownMenuDivider(modifier: Modifier = Modifier) {
  HorizontalDivider(
    modifier = modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    color = AppTheme.colorScheme.outlineVariant,
  )
}

private class DropdownExpandTracker(var everExpanded: Boolean = false)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal class DirectionAwareDropdownMenuPositionProvider(
  private val contentOffset: DpOffset,
  private val density: Density,
  private val verticalMargin: Int = with(density) { 48.dp.roundToPx() },
  private val horizontalMargin: Int = with(density) { 8.dp.roundToPx() },
  private val shadowPaddingHorizontal: Int = 0,
  private val shadowPaddingVertical: Int = 0,
) : DropdownMenuPopupPositionProvider {

  override var transformOrigin by mutableStateOf(TransformOrigin.Center)
    private set

  override fun calculatePosition(
    anchorBounds: IntRect,
    windowSize: IntSize,
    layoutDirection: LayoutDirection,
    popupContentSize: IntSize,
  ): IntOffset {
    val menuWidth = (popupContentSize.width - shadowPaddingHorizontal * 2).coerceAtLeast(0)
    val menuHeight = (popupContentSize.height - shadowPaddingVertical * 2).coerceAtLeast(0)
    val offsetX =
      with(density) {
        contentOffset.x.roundToPx() * (if (layoutDirection == LayoutDirection.Ltr) 1 else -1)
      }
    val offsetY = with(density) { contentOffset.y.roundToPx() }

    val startAlignedX =
      if (layoutDirection == LayoutDirection.Ltr) {
        anchorBounds.left + offsetX
      } else {
        anchorBounds.right - menuWidth + offsetX
      }
    val endAlignedX =
      if (layoutDirection == LayoutDirection.Ltr) {
        anchorBounds.right - menuWidth + offsetX
      } else {
        anchorBounds.left + offsetX
      }
    val xFallback =
      if (menuWidth >= windowSize.width - 2 * horizontalMargin) {
        (windowSize.width - menuWidth) / 2
      } else if (anchorBounds.center.x < windowSize.width / 2) {
        horizontalMargin
      } else {
        windowSize.width - horizontalMargin - menuWidth
      }
    val x =
      listOf(startAlignedX, endAlignedX).firstOrNull { candidate ->
        candidate >= horizontalMargin &&
          candidate + menuWidth <= windowSize.width - horizontalMargin
      } ?: xFallback

    val belowY = anchorBounds.bottom + offsetY
    val aboveY = anchorBounds.top - menuHeight - offsetY
    val centerToTopY = anchorBounds.top - menuHeight / 2 + offsetY
    val yFallback =
      if (menuHeight >= windowSize.height - 2 * verticalMargin) {
        (windowSize.height - menuHeight) / 2
      } else if (anchorBounds.center.y < windowSize.height / 2) {
        verticalMargin
      } else {
        (windowSize.height - verticalMargin - menuHeight).coerceAtLeast(verticalMargin)
      }
    val y =
      listOf(belowY, aboveY, centerToTopY).firstOrNull { candidate ->
        candidate >= verticalMargin && candidate + menuHeight <= windowSize.height - verticalMargin
      } ?: yFallback

    val menuBounds = IntRect(offset = IntOffset(x, y), size = IntSize(menuWidth, menuHeight))
    val popupOffset = IntOffset(x - shadowPaddingHorizontal, y - shadowPaddingVertical)
    transformOrigin =
      calculateTransformOrigin(
        anchorBounds = anchorBounds,
        menuBounds = menuBounds,
        popupBounds = IntRect(offset = popupOffset, size = popupContentSize),
      )
    return popupOffset
  }

  private fun calculateTransformOrigin(
    anchorBounds: IntRect,
    menuBounds: IntRect,
    popupBounds: IntRect,
  ): TransformOrigin {
    val pivotX =
      when {
        popupBounds.width == 0 -> 0f
        menuBounds.left >= anchorBounds.right ->
          (menuBounds.left - popupBounds.left).toFloat() / popupBounds.width
        menuBounds.right <= anchorBounds.left ->
          (menuBounds.right - popupBounds.left).toFloat() / popupBounds.width
        else -> {
          val intersectionCenter =
            (max(anchorBounds.left, menuBounds.left) + min(anchorBounds.right, menuBounds.right)) /
              2
          (intersectionCenter - popupBounds.left).toFloat() / popupBounds.width
        }
      }
    val pivotY =
      when {
        popupBounds.height == 0 -> 0f
        menuBounds.top >= anchorBounds.bottom ->
          (menuBounds.top - popupBounds.top).toFloat() / popupBounds.height
        menuBounds.bottom <= anchorBounds.top ->
          (menuBounds.bottom - popupBounds.top).toFloat() / popupBounds.height
        else -> {
          val intersectionCenter =
            (max(anchorBounds.top, menuBounds.top) + min(anchorBounds.bottom, menuBounds.bottom)) /
              2
          (intersectionCenter - popupBounds.top).toFloat() / popupBounds.height
        }
      }
    return TransformOrigin(pivotX, pivotY)
  }
}

private val DropdownMenuShadowPaddingHorizontal = 8.dp
private val DropdownMenuShadowPaddingVertical = 12.dp
