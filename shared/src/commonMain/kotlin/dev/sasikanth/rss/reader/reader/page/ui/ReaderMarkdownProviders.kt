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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.contextmenu.provider.LocalTextContextMenuToolbarProvider
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.selection.SelectionState
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.mikepenz.markdown.compose.LocalImageTransformer
import com.mikepenz.markdown.compose.LocalMarkdownAnimations
import com.mikepenz.markdown.compose.LocalMarkdownAnnotator
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownComponents
import com.mikepenz.markdown.compose.LocalMarkdownDimens
import com.mikepenz.markdown.compose.LocalMarkdownPadding
import com.mikepenz.markdown.compose.LocalMarkdownTypography
import com.mikepenz.markdown.compose.LocalReferenceLinkHandler
import com.mikepenz.markdown.compose.MarkdownElement
import com.mikepenz.markdown.compose.components.MarkdownComponents
import com.mikepenz.markdown.compose.components.markdownComponents
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.DefaultMarkdownAnimation
import com.mikepenz.markdown.model.ReferenceLinkHandlerImpl
import com.mikepenz.markdown.model.State
import com.mikepenz.markdown.model.markdownAnnotator
import com.mikepenz.markdown.model.markdownDimens
import com.mikepenz.markdown.model.markdownPadding
import dev.sasikanth.rss.reader.components.TwineLinearLoadingIndicator
import dev.sasikanth.rss.reader.core.model.local.HighlightColor
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.markdown.ActiveSpeechHighlight
import dev.sasikanth.rss.reader.markdown.CoilMarkdownTransformer
import dev.sasikanth.rss.reader.markdown.LocalActiveSpeechHighlight
import dev.sasikanth.rss.reader.markdown.LocalMarkdownAnnotatorSettings
import dev.sasikanth.rss.reader.markdown.LocalMarkdownTextColorProducer
import dev.sasikanth.rss.reader.markdown.LocalOnVideoClick
import dev.sasikanth.rss.reader.markdown.LocalReaderContentWidth
import dev.sasikanth.rss.reader.markdown.LocalReaderFindPresentation
import dev.sasikanth.rss.reader.markdown.LocalReaderHighlightsPresentation
import dev.sasikanth.rss.reader.markdown.LocalReaderSelectionBoundsRegistry
import dev.sasikanth.rss.reader.markdown.MarkdownVideo
import dev.sasikanth.rss.reader.markdown.ReaderFindPresentation
import dev.sasikanth.rss.reader.markdown.ReaderHighlightsPresentation
import dev.sasikanth.rss.reader.markdown.ReaderSelectionBoundsRegistry
import dev.sasikanth.rss.reader.markdown.rememberAnnotatorSettings
import dev.sasikanth.rss.reader.reader.highlights.readerSelectionContextMenu
import dev.sasikanth.rss.reader.reader.ui.ImageClickEvent
import dev.sasikanth.rss.reader.reader.ui.LocalOnImageClick
import dev.sasikanth.rss.reader.reader.ui.ReaderSelectionPillPopup
import dev.sasikanth.rss.reader.reader.ui.rememberReaderTextContextMenuProvider
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareResult
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalImageSharedElementScopeKey
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.toClipEntry
import kotlinx.coroutines.launch
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.highlightAction
import twine.shared.generated.resources.highlightAddNoteAction

@Composable
internal fun ProvideReaderMarkdownLocals(
  markdownComponents: MarkdownComponents,
  onImageClick: (ImageClickEvent) -> Unit,
  modifier: Modifier = Modifier,
  onVideoClick: (MarkdownVideo) -> Unit = {},
  findPresentation: ReaderFindPresentation? = null,
  highlightsPresentation: ReaderHighlightsPresentation? = null,
  selectionState: SelectionState = remember { SelectionState() },
  isDarkTheme: Boolean = AppTheme.isDark,
  lastUsedHighlightColor: HighlightColor = HighlightColor.Amber,
  onHighlightSelection: (HighlightColor, Boolean) -> Unit = { _, _ -> },
  activeHighlightPill: ActiveHighlightPillState? = null,
  onHighlightSelectionForPill: (HighlightColor, Rect, () -> Unit) -> Unit = { color, _, onClosed ->
    onHighlightSelection(color, false)
    onClosed()
  },
  onActiveHighlightColorChange: (HighlightColor) -> Unit = {},
  onActiveHighlightAddNote: (PostHighlight) -> Unit = {},
  onActiveHighlightDelete: (String) -> Unit = {},
  onDismissActiveHighlightPill: () -> Unit = {},
  onSelectionFeedback: (String) -> Unit = {},
  isSelectionToolbarVisible: Boolean = true,
  content: @Composable (updateContentWidth: (Dp) -> Unit) -> Unit,
) {
  val shouldBlockImage = LocalBlockImage.current
  val colorScheme = AppTheme.colorScheme
  val settledPrimary = colorScheme.settledPrimary
  val settledOnSurface = colorScheme.settledOnSurface
  val settledOutlineVariant = colorScheme.settledOutlineVariant

  val textSelectionColors =
    remember(settledPrimary) {
      TextSelectionColors(
        handleColor = settledPrimary,
        backgroundColor = settledPrimary.copy(alpha = 0.4f),
      )
    }
  val referenceLinkHandler = remember { ReferenceLinkHandlerImpl() }
  val padding = markdownPadding(block = 12.dp)
  val dimens = markdownDimens(tableCellWidth = 140.dp, tableCellPadding = 12.dp)
  val annotator =
    remember(shouldBlockImage) {
      markdownAnnotator(
        annotate = { _, node -> node.type == MarkdownElementTypes.IMAGE && shouldBlockImage }
      )
    }
  val colors =
    markdownColor(
      text = settledOnSurface,
      codeBackground = settledOnSurface.copy(alpha = 0.1f),
      dividerColor = settledOutlineVariant,
      tableBackground = settledOnSurface.copy(alpha = 0.02f),
    )
  val materialTypography = MaterialTheme.typography
  val textLinkStyles =
    remember(materialTypography.bodyLarge, settledPrimary) {
      TextLinkStyles(
        materialTypography.bodyLarge
          .copy(
            fontWeight = FontWeight.Bold,
            textDecoration = TextDecoration.Underline,
            color = settledPrimary,
          )
          .toSpanStyle()
      )
    }
  val typography =
    markdownTypography(
      h1 = materialTypography.displaySmall,
      h2 = materialTypography.headlineLarge,
      h3 = materialTypography.headlineMedium,
      h4 = materialTypography.headlineSmall,
      h5 = materialTypography.titleLarge,
      h6 = materialTypography.titleMedium,
      textLink = textLinkStyles,
    )
  val codeSpanStyle =
    remember(typography.inlineCode, colors.inlineCodeBackground) {
      typography.inlineCode.copy(background = colors.inlineCodeBackground).toSpanStyle()
    }
  val highlightSpanStyle =
    remember(colors.highlightText, colors.highlightBackground) {
      SpanStyle(color = colors.highlightText, background = colors.highlightBackground)
    }
  val annotatorSettings =
    rememberAnnotatorSettings(
      linkTextSpanStyle = typography.textLink,
      codeSpanStyle = codeSpanStyle,
      annotator = annotator,
      referenceLinkHandler = referenceLinkHandler,
      highlightSpanStyle = highlightSpanStyle,
    )
  val markdownTextColorProducer = remember(colorScheme) { ColorProducer { colorScheme.onSurface } }
  val readerContentWidth = remember { mutableStateOf(Dp.Unspecified) }
  val readerContentWidthProvider = remember(readerContentWidth) { { readerContentWidth.value } }
  val updateContentWidth =
    remember(readerContentWidth) {
      { widthDp: Dp ->
        if (readerContentWidth.value != widthDp) {
          readerContentWidth.value = widthDp
        }
      }
    }

  val clipboard = LocalClipboard.current
  val shareHandler = LocalShareHandler.current
  val coroutineScope = rememberCoroutineScope()
  val highlightLabel = stringResource(Res.string.highlightAction)
  val addNoteLabel = stringResource(Res.string.highlightAddNoteAction)
  val currentLastUsedColor by rememberUpdatedState(lastUsedHighlightColor)
  val currentOnHighlight by rememberUpdatedState(onHighlightSelection)
  val currentActiveHighlightPill by rememberUpdatedState(activeHighlightPill)
  val currentOnHighlightForPill by rememberUpdatedState(onHighlightSelectionForPill)
  val currentOnActiveHighlightColorChange by rememberUpdatedState(onActiveHighlightColorChange)
  val currentOnActiveHighlightAddNote by rememberUpdatedState(onActiveHighlightAddNote)
  val currentOnActiveHighlightDelete by rememberUpdatedState(onActiveHighlightDelete)
  val currentOnDismissActiveHighlightPill by rememberUpdatedState(onDismissActiveHighlightPill)
  val selectionBoundsRegistry =
    remember(platform) {
      if (platform is Platform.Desktop) ReaderSelectionBoundsRegistry() else null
    }
  var desktopSelectionAnchor by remember { mutableStateOf<Rect?>(null) }
  var lastPointerBoundsInRoot by remember { mutableStateOf<Rect?>(null) }
  var selectionReleaseTick by remember { mutableIntStateOf(0) }
  var containerCoords by remember {
    mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null)
  }
  var lastPointerDownInRoot by remember { mutableStateOf<Offset?>(null) }
  var isPointerPressed by remember { mutableStateOf(false) }

  val selectedPlainText = {
    selectionState.selectedTexts.map { it.text }.filter { it.isNotEmpty() }.joinToString("\n\n")
  }
  val copyText: (String) -> Unit = { text ->
    if (text.isNotEmpty()) {
      coroutineScope.launch { clipboard.setClipEntry(text.toClipEntry()) }
    }
  }
  val shareText: (String) -> Unit = { text ->
    if (text.isNotEmpty()) {
      if (shareHandler.share(text) == ShareResult.CopiedToClipboard) {
        onSelectionFeedback(text)
      }
    }
  }
  val copySelection = { copyText(selectedPlainText()) }
  val shareSelection = { shareText(selectedPlainText()) }

  var toolbarAnchorCoords by remember {
    mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(
      null,
      androidx.compose.runtime.neverEqualPolicy(),
    )
  }

  LaunchedEffect(selectionState.selectedTexts, isPointerPressed, selectionReleaseTick) {
    if (platform !is Platform.Desktop) return@LaunchedEffect
    val selected = selectionState.selectedTexts
    if (selected.isEmpty()) {
      desktopSelectionAnchor = null
    } else if (!isPointerPressed) {
      val pointerHint = lastPointerBoundsInRoot
      val boundsInRoot =
        selectionBoundsRegistry?.resolveSelectionBoundsInRoot(
          selectedTexts = selected,
          pointerBoundsInRoot = pointerHint,
        ) ?: pointerHint
      val anchorOriginInRoot =
        toolbarAnchorCoords?.takeIf { it.isAttached }?.localToRoot(Offset.Zero) ?: Offset.Zero
      desktopSelectionAnchor = boundsInRoot?.translate(-anchorOriginInRoot.x, -anchorOriginInRoot.y)
    }
  }

  val toolbarProvider =
    rememberReaderTextContextMenuProvider { session, dataProvider, anchorLayoutCoordinates ->
      val resolveBoundsInAnchor =
        remember(dataProvider, anchorLayoutCoordinates) {
          {
            val coords = anchorLayoutCoordinates()
            if (coords.isAttached) dataProvider.contentBounds(coords) else Rect.Zero
          }
        }
      ReaderSelectionPillPopup(
        selectionBoundsInAnchor = resolveBoundsInAnchor,
        isDarkTheme = isDarkTheme,
        onColorSelect = { color ->
          currentOnHighlightForPill(color, resolveBoundsInAnchor()) { session.close() }
        },
        onAddNote = {
          currentOnHighlight(currentLastUsedColor, true)
          session.close()
        },
        onCopy = {
          copySelection()
          session.close()
        },
        onShare = {
          shareSelection()
          session.close()
        },
        onDismiss = { session.close() },
        dismissOnOutsideClickAndBack = false,
      )
    }

  LaunchedEffect(isSelectionToolbarVisible) {
    if (!isSelectionToolbarVisible) {
      desktopSelectionAnchor = null
      toolbarProvider.cancel()
    }
  }

  CompositionLocalProvider(
    LocalTextSelectionColors provides textSelectionColors,
    LocalTextContextMenuToolbarProvider provides toolbarProvider,
  ) {
    Box(
      propagateMinConstraints = true,
      modifier = modifier.onGloballyPositioned { toolbarAnchorCoords = it },
    ) {
      SelectionContainer(
        state = selectionState,
        modifier =
          Modifier.onGloballyPositioned { coords -> containerCoords = coords }
            .readerSelectionContextMenu(
              enabled = selectionState.selectedTexts.isNotEmpty(),
              highlightLabel = highlightLabel,
              addNoteLabel = addNoteLabel,
              onHighlight = { currentOnHighlight(currentLastUsedColor, false) },
              onAddNote = { currentOnHighlight(currentLastUsedColor, true) },
            )
            .pointerInput(Unit) {
              awaitPointerEventScope {
                while (true) {
                  val event = awaitPointerEvent(PointerEventPass.Initial)
                  if (
                    (event.type == PointerEventType.Press ||
                      event.type == PointerEventType.Scroll) && currentActiveHighlightPill != null
                  ) {
                    currentOnDismissActiveHighlightPill()
                  }
                  if (platform !is Platform.Desktop) continue
                  val change = event.changes.firstOrNull() ?: continue
                  val coords = containerCoords?.takeIf { it.isAttached } ?: continue
                  val posInRoot = coords.localToRoot(change.position)
                  when (event.type) {
                    PointerEventType.Press -> {
                      isPointerPressed = true
                      lastPointerDownInRoot = posInRoot
                    }
                    PointerEventType.Release -> {
                      isPointerPressed = false
                      val downPos = lastPointerDownInRoot ?: posInRoot
                      lastPointerBoundsInRoot =
                        Rect(
                          left = minOf(downPos.x, posInRoot.x),
                          top = minOf(downPos.y, posInRoot.y),
                          right = maxOf(downPos.x, posInRoot.x),
                          bottom = maxOf(downPos.y, posInRoot.y),
                        )
                      selectionReleaseTick++
                    }
                    PointerEventType.Scroll -> {
                      desktopSelectionAnchor = null
                    }
                    else -> Unit
                  }
                }
              }
            },
      ) {
        CompositionLocalProvider(
          LocalOnImageClick provides onImageClick,
          LocalOnVideoClick provides onVideoClick,
          LocalMarkdownComponents provides markdownComponents,
          LocalReferenceLinkHandler provides referenceLinkHandler,
          LocalMarkdownPadding provides padding,
          LocalMarkdownDimens provides dimens,
          LocalImageTransformer provides CoilMarkdownTransformer,
          LocalMarkdownAnnotator provides annotator,
          LocalMarkdownAnimations provides ReaderMarkdownAnimations,
          LocalMarkdownColors provides colors,
          LocalMarkdownTypography provides typography,
          LocalMarkdownAnnotatorSettings provides annotatorSettings,
          LocalMarkdownTextColorProducer provides markdownTextColorProducer,
          LocalReaderContentWidth provides readerContentWidthProvider,
          LocalReaderFindPresentation provides findPresentation,
          LocalReaderHighlightsPresentation provides highlightsPresentation,
          LocalReaderSelectionBoundsRegistry provides selectionBoundsRegistry,
        ) {
          content(updateContentWidth)
        }
      }

      if (isSelectionToolbarVisible) {
        toolbarProvider.ContextMenu {
          checkNotNull(toolbarAnchorCoords) { "Reader selection anchor coordinates not measured" }
        }
      }

      val showDesktopPill =
        isSelectionToolbarVisible &&
          platform is Platform.Desktop &&
          !isPointerPressed &&
          selectionState.selectedTexts.isNotEmpty() &&
          desktopSelectionAnchor != null

      NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = isSelectionToolbarVisible && (showDesktopPill || toolbarProvider.isActive),
      ) {
        desktopSelectionAnchor = null
        toolbarProvider.cancel()
        selectionState.clear()
      }

      if (showDesktopPill) {
        val currentDesktopAnchor = desktopSelectionAnchor!!
        ReaderSelectionPillPopup(
          selectionBoundsInAnchor = { currentDesktopAnchor },
          isDarkTheme = isDarkTheme,
          onColorSelect = { color ->
            currentOnHighlightForPill(color, currentDesktopAnchor) { desktopSelectionAnchor = null }
          },
          onAddNote = {
            desktopSelectionAnchor = null
            currentOnHighlight(currentLastUsedColor, true)
          },
          onCopy = {
            desktopSelectionAnchor = null
            copySelection()
          },
          onShare = {
            desktopSelectionAnchor = null
            shareSelection()
          },
          onDismiss = {
            desktopSelectionAnchor = null
            selectionState.clear()
          },
        )
      }

      val activePill = activeHighlightPill
      if (
        isSelectionToolbarVisible && activePill != null && selectionState.selectedTexts.isEmpty()
      ) {
        ReaderSelectionPillPopup(
          selectionBoundsInAnchor = { activePill.selectionBoundsInAnchor },
          isDarkTheme = isDarkTheme,
          selectedColor = activePill.highlight.color,
          onColorSelect = currentOnActiveHighlightColorChange,
          onAddNote = { currentOnActiveHighlightAddNote(activePill.highlight) },
          onCopy = {
            copyText(activePill.highlight.exactText)
            currentOnDismissActiveHighlightPill()
          },
          onShare = {
            shareText(activePill.highlight.exactText)
            currentOnDismissActiveHighlightPill()
          },
          onDelete = { currentOnActiveHighlightDelete(activePill.highlight.id) },
          onDismiss = currentOnDismissActiveHighlightPill,
        )
      }
    }
  }
}

@Composable
internal fun ReaderProgressIndicator(modifier: Modifier = Modifier) {
  Box(
    modifier = modifier.fillMaxWidth().padding(vertical = 16.dp),
    contentAlignment = Alignment.Center,
  ) {
    TwineLinearLoadingIndicator(
      trackColor = AppTheme.colorScheme.surfaceContainerLow,
      color = AppTheme.colorScheme.primary,
    )
  }
}

@Immutable
internal data class ActiveHighlightPillState(
  val highlight: PostHighlight,
  val selectionBoundsInAnchor: Rect,
)

internal fun LazyListScope.readerMarkdownItems(
  postId: String,
  markdownContentState: State.Success,
  markdownComponents: MarkdownComponents,
  horizontalPadding: Dp = 24.dp,
  itemModifier: Modifier = Modifier,
  activeSpeechBlockKey: String? = null,
  activeSpeechHighlight: ActiveSpeechHighlight? = null,
) {
  items(
    items = markdownContentState.node.children,
    key = { it.markdownNodeKey() },
    contentType = { it.type.name },
  ) { node ->
    val nodeKey = node.markdownNodeKey()
    val itemHighlight = if (nodeKey == activeSpeechBlockKey) activeSpeechHighlight else null
    CompositionLocalProvider(
      LocalImageSharedElementScopeKey provides "$postId:$nodeKey",
      LocalActiveSpeechHighlight provides itemHighlight,
    ) {
      Box(modifier = Modifier.padding(horizontal = horizontalPadding).then(itemModifier)) {
        MarkdownElement(
          node = node,
          components = markdownComponents,
          content = markdownContentState.content,
          includeSpacer = true,
        )
      }
    }
  }
}

internal fun ASTNode.markdownNodeKey(): String {
  return "${type.name}:$startOffset:$endOffset"
}

private val NoOpAnimateTextSize: Modifier.() -> Modifier = { this }
private val ReaderMarkdownAnimations = DefaultMarkdownAnimation(NoOpAnimateTextSize)
