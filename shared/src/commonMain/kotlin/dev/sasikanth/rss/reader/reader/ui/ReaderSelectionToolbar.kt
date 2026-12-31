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

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.contextmenu.data.TextContextMenuSession
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuDataProvider
import androidx.compose.foundation.text.contextmenu.provider.TextContextMenuProvider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.reader.highlights.onSwatchColor
import dev.sasikanth.rss.reader.reader.highlights.swatchColor
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Copy
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.Share
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.floatingBorderInnerShadow
import dev.sasikanth.rss.reader.ui.floatingBorderOuterShadow
import dev.sasikanth.rss.reader.ui.floatingSurfaceDropShadow
import dev.sasikanth.rss.reader.utils.hasAnyShortcutModifierPressed
import dev.sasikanth.rss.reader.utils.matchesPrimaryShortcut
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.highlightAddNoteAction
import twine.shared.generated.resources.highlightColorAmber
import twine.shared.generated.resources.highlightColorBlue
import twine.shared.generated.resources.highlightColorGreen
import twine.shared.generated.resources.highlightColorRose
import twine.shared.generated.resources.highlightDelete
import twine.shared.generated.resources.highlightsActionBarCopy
import twine.shared.generated.resources.share

@Composable
internal fun rememberReaderTextContextMenuProvider(
  contextMenu:
    @Composable
    (
      session: TextContextMenuSession,
      dataProvider: TextContextMenuDataProvider,
      anchorLayoutCoordinates: () -> LayoutCoordinates,
    ) -> Unit
): ReaderTextContextMenuProvider {
  val currentContextMenu by rememberUpdatedState(contextMenu)
  val provider = remember {
    ReaderTextContextMenuProvider { session, dataProvider, anchorLayoutCoordinates ->
      currentContextMenu(session, dataProvider, anchorLayoutCoordinates)
    }
  }
  DisposableEffect(provider) { onDispose { provider.cancel() } }
  return provider
}

@Composable
internal fun ReaderSelectionPillPopup(
  selectionBoundsInAnchor: () -> Rect,
  isDarkTheme: Boolean,
  onColorSelect: (HighlightColor) -> Unit,
  onAddNote: () -> Unit,
  onCopy: () -> Unit,
  onShare: () -> Unit,
  onDismiss: () -> Unit,
  selectedColor: HighlightColor? = null,
  onDelete: (() -> Unit)? = null,
  dismissOnOutsideClickAndBack: Boolean = true,
) {
  val density = LocalDensity.current
  val currentSelectionBoundsInAnchor by rememberUpdatedState(selectionBoundsInAnchor)
  val positionProvider =
    remember(density) {
      ReaderSelectionPillPositionProvider(
        density = density,
        selectionBoundsInAnchor = { currentSelectionBoundsInAnchor() },
      )
    }

  Popup(
    popupPositionProvider = positionProvider,
    onDismissRequest = onDismiss,
    properties =
      PopupProperties(
        focusable = dismissOnOutsideClickAndBack,
        dismissOnBackPress = dismissOnOutsideClickAndBack,
        dismissOnClickOutside = dismissOnOutsideClickAndBack,
        clippingEnabled = false,
      ),
  ) {
    Box(
      modifier =
        Modifier.then(
            if (dismissOnOutsideClickAndBack) {
              Modifier.onPreviewKeyEvent { event ->
                  if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                  when {
                    event.key == Key.Escape && !event.hasAnyShortcutModifierPressed -> {
                      onDismiss()
                      true
                    }
                    event.matchesPrimaryShortcut(Key.C, requireShift = false) -> {
                      onCopy()
                      true
                    }
                    else -> false
                  }
                }
                .pointerInput(onDismiss) { detectTapGestures(onTap = { onDismiss() }) }
            } else {
              Modifier
            }
          )
          .padding(
            start = ShadowHorizontalBleed,
            top = ShadowTopBleed,
            end = ShadowHorizontalBleed,
            bottom = ShadowBottomBleed,
          )
    ) {
      ReaderSelectionPill(
        isDarkTheme = isDarkTheme,
        selectedColor = selectedColor,
        onColorSelect = onColorSelect,
        onAddNote = onAddNote,
        onCopy = onCopy,
        onShare = onShare,
        onDelete = onDelete,
      )
    }
  }
}

@Composable
internal fun ReaderSelectionPill(
  isDarkTheme: Boolean,
  onColorSelect: (HighlightColor) -> Unit,
  onAddNote: () -> Unit,
  onCopy: () -> Unit,
  onShare: () -> Unit,
  modifier: Modifier = Modifier,
  selectedColor: HighlightColor? = null,
  onDelete: (() -> Unit)? = null,
) {
  val colorScheme = AppTheme.colorScheme
  val pillSurface =
    if (isDarkTheme) colorScheme.surfaceContainerHigh else colorScheme.surfaceContainerLowest

  Row(
    modifier =
      modifier
        .floatingSurfaceDropShadow(
          shape = SelectionPillShape,
          isDarkTheme = isDarkTheme,
          alphaProvider = { if (isDarkTheme) 0.65f else 0.45f },
        )
        .floatingBorderOuterShadow(
          shape = SelectionPillShape,
          isDarkTheme = isDarkTheme,
          colorProvider = { colorScheme.outlineVariant },
        )
        .clip(SelectionPillShape)
        .drawBehind { drawRect(pillSurface) }
        .floatingBorderInnerShadow(
          shape = SelectionPillShape,
          isDarkTheme = isDarkTheme,
          colorProvider = { colorScheme.outlineVariant },
        )
        .clickable(
          interactionSource = remember { MutableInteractionSource() },
          indication = null,
          onClick = {},
        )
        .padding(horizontal = 10.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(0.dp),
  ) {
    HighlightColorPicker(
      selectedColor = selectedColor,
      isDarkTheme = isDarkTheme,
      onColorSelect = onColorSelect,
      horizontalSpacing = 2.dp,
    )

    Box(
      modifier =
        Modifier.padding(horizontal = 4.dp)
          .width(1.dp)
          .height(22.dp)
          .background(colorScheme.outlineVariant)
    )

    IconButton(
      icon = TwineIcons.Edit,
      contentDescription = stringResource(Res.string.highlightAddNoteAction),
      size = IconButtonSize.Default,
      tint = colorScheme.onSurface,
      onClick = onAddNote,
    )
    IconButton(
      icon = TwineIcons.Copy,
      contentDescription = stringResource(Res.string.highlightsActionBarCopy),
      size = IconButtonSize.Default,
      tint = colorScheme.onSurface,
      onClick = onCopy,
    )
    IconButton(
      icon = TwineIcons.Share,
      contentDescription = stringResource(Res.string.share),
      size = IconButtonSize.Default,
      tint = colorScheme.onSurface,
      onClick = onShare,
    )
    if (onDelete != null) {
      IconButton(
        icon = TwineIcons.DeleteOutline,
        contentDescription = stringResource(Res.string.highlightDelete),
        size = IconButtonSize.Default,
        tint = colorScheme.error,
        onClick = onDelete,
      )
    }
  }
}

@Composable
internal fun HighlightColorPicker(
  selectedColor: HighlightColor?,
  isDarkTheme: Boolean,
  onColorSelect: (HighlightColor) -> Unit,
  modifier: Modifier = Modifier,
  horizontalSpacing: Dp = 4.dp,
) {
  Row(
    modifier = modifier,
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
  ) {
    HighlightColor.entries.forEach { color ->
      HighlightColorSwatch(
        color = color,
        selected = color == selectedColor,
        isDarkTheme = isDarkTheme,
        onClick = { onColorSelect(color) },
      )
    }
  }
}

@Composable
internal fun HighlightColor.labelString(): String =
  when (this) {
    HighlightColor.Amber -> stringResource(Res.string.highlightColorAmber)
    HighlightColor.Green -> stringResource(Res.string.highlightColorGreen)
    HighlightColor.Blue -> stringResource(Res.string.highlightColorBlue)
    HighlightColor.Rose -> stringResource(Res.string.highlightColorRose)
  }

@Composable
private fun HighlightColorSwatch(
  color: HighlightColor,
  selected: Boolean,
  isDarkTheme: Boolean,
  onClick: () -> Unit,
) {
  val label = color.labelString()
  val borderWidth by animateDpAsState(if (selected) 2.dp else 1.dp)
  val borderColor by
    animateColorAsState(
      if (selected) AppTheme.colorScheme.outline else AppTheme.colorScheme.outlineVariant
    )

  ActionTooltip(label = label) {
    Box(
      modifier =
        Modifier.size(36.dp)
          .clip(CircleShape)
          .semantics {
            role = Role.RadioButton
            this.selected = selected
            contentDescription = label
          }
          .clickable(onClick = onClick),
      contentAlignment = Alignment.Center,
    ) {
      Box(
        modifier =
          Modifier.size(30.dp)
            .then(
              if (selected) {
                Modifier.border(borderWidth, borderColor, CircleShape)
              } else {
                Modifier
              }
            ),
        contentAlignment = Alignment.Center,
      ) {
        Box(
          modifier =
            Modifier.size(22.dp)
              .clip(CircleShape)
              .background(color.swatchColor(isDarkTheme))
              .then(
                if (!selected) {
                  Modifier.border(borderWidth, borderColor, CircleShape)
                } else {
                  Modifier
                }
              ),
          contentAlignment = Alignment.Center,
        ) {
          if (selected) {
            Icon(
              imageVector = TwineIcons.Check,
              contentDescription = null,
              tint = color.onSwatchColor(isDarkTheme),
              modifier = Modifier.size(14.dp),
            )
          }
        }
      }
    }
  }
}

internal class ReaderTextContextMenuProvider(
  private val contextMenuBlock:
    @Composable
    (
      session: TextContextMenuSession,
      dataProvider: TextContextMenuDataProvider,
      anchorLayoutCoordinates: () -> LayoutCoordinates,
    ) -> Unit
) : TextContextMenuProvider {
  private val mutatorMutex = MutatorMutex()
  private var activeSession: SessionImpl? by mutableStateOf(null)

  val isActive: Boolean
    get() = activeSession != null

  override suspend fun showTextContextMenu(dataProvider: TextContextMenuDataProvider) {
    val localSession = SessionImpl(dataProvider)
    mutatorMutex.mutate {
      try {
        activeSession = localSession
        localSession.awaitClose()
      } finally {
        activeSession = null
      }
    }
  }

  @Composable
  fun ContextMenu(anchorLayoutCoordinates: () -> LayoutCoordinates) {
    val currentSession = activeSession ?: return
    contextMenuBlock(currentSession, currentSession.dataProvider, anchorLayoutCoordinates)
  }

  fun cancel() {
    activeSession?.close()
  }

  private class SessionImpl(val dataProvider: TextContextMenuDataProvider) :
    TextContextMenuSession {
    private val channel = Channel<Unit>(capacity = Channel.CONFLATED)

    override fun close() {
      channel.trySend(Unit)
    }

    suspend fun awaitClose() {
      channel.receive()
    }
  }
}

internal class ReaderSelectionPillPositionProvider(
  density: Density,
  private val selectionBoundsInAnchor: () -> Rect,
) : PopupPositionProvider {
  private val marginPx = with(density) { 8.dp.roundToPx() }
  private val screenPadPx = with(density) { 12.dp.roundToPx() }
  private val shadowHorizontalBleedPx = with(density) { ShadowHorizontalBleed.roundToPx() }
  private val shadowTopBleedPx = with(density) { ShadowTopBleed.roundToPx() }
  private val shadowBottomBleedPx = with(density) { ShadowBottomBleed.roundToPx() }

  override fun calculatePosition(
    anchorBounds: IntRect,
    windowSize: IntSize,
    layoutDirection: LayoutDirection,
    popupContentSize: IntSize,
  ): IntOffset {
    val localBounds = selectionBoundsInAnchor()
    val selectionLeft = anchorBounds.left + localBounds.left
    val selectionRight = anchorBounds.left + localBounds.right
    val selectionTop = anchorBounds.top + localBounds.top
    val selectionBottom = anchorBounds.top + localBounds.bottom

    val pillWidth = (popupContentSize.width - shadowHorizontalBleedPx * 2).coerceAtLeast(1)
    val pillHeight =
      (popupContentSize.height - shadowTopBleedPx - shadowBottomBleedPx).coerceAtLeast(1)

    val centerX = ((selectionLeft + selectionRight) / 2f).roundToInt()
    val windowMinX = screenPadPx
    val windowMaxX = (windowSize.width - pillWidth - screenPadPx).coerceAtLeast(windowMinX)
    val anchorMinX = (anchorBounds.left + screenPadPx).coerceIn(windowMinX, windowMaxX)
    val anchorMaxX = (anchorBounds.right - pillWidth - screenPadPx).coerceIn(windowMinX, windowMaxX)
    val pillX =
      if (anchorMinX <= anchorMaxX) {
        (centerX - pillWidth / 2).coerceIn(anchorMinX, anchorMaxX)
      } else {
        ((anchorBounds.left + anchorBounds.right - pillWidth) / 2).coerceIn(windowMinX, windowMaxX)
      }

    val windowMinY = screenPadPx
    val windowMaxY = (windowSize.height - pillHeight - screenPadPx).coerceAtLeast(windowMinY)
    val minY = maxOf(windowMinY, anchorBounds.top + screenPadPx).coerceAtMost(windowMaxY)
    val maxY = minOf(windowMaxY, anchorBounds.bottom - pillHeight - screenPadPx).coerceAtLeast(minY)
    val aboveY = selectionTop.roundToInt() - pillHeight - marginPx
    val belowY = selectionBottom.roundToInt() + marginPx
    val pillY =
      if (aboveY >= minY) {
        aboveY.coerceAtMost(maxY)
      } else {
        belowY.coerceIn(minY, maxY)
      }

    return IntOffset(pillX - shadowHorizontalBleedPx, pillY - shadowTopBleedPx)
  }
}

private val SelectionPillShape = RoundedCornerShape(50)
private val ShadowHorizontalBleed = 32.dp
private val ShadowTopBleed = 24.dp
private val ShadowBottomBleed = 40.dp
