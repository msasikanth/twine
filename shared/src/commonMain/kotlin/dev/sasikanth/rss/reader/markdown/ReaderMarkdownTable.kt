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

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.CollectionInfo
import androidx.compose.ui.semantics.CollectionItemInfo
import androidx.compose.ui.semantics.collectionInfo
import androidx.compose.ui.semantics.collectionItemInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.times
import androidx.compose.ui.unit.toSize
import com.mikepenz.markdown.annotator.AnnotatorSettings
import com.mikepenz.markdown.annotator.buildMarkdownAnnotatedString
import com.mikepenz.markdown.compose.LocalImageTransformer
import com.mikepenz.markdown.compose.LocalImageWidth
import com.mikepenz.markdown.compose.LocalMarkdownColors
import com.mikepenz.markdown.compose.LocalMarkdownDimens
import com.mikepenz.markdown.compose.LocalMarkdownInlineContent
import com.mikepenz.markdown.compose.components.MarkdownComponentModel
import com.mikepenz.markdown.compose.elements.MarkdownDivider
import dev.sasikanth.rss.reader.components.HorizontalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.reader.find.ReaderFindLeafMatch
import dev.sasikanth.rss.reader.reader.page.ui.markdownNodeKey
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import org.intellij.markdown.ast.ASTNode
import org.intellij.markdown.ast.findChildOfType
import org.intellij.markdown.ast.getTextInNode
import org.intellij.markdown.flavours.gfm.GFMElementTypes
import org.intellij.markdown.flavours.gfm.GFMTokenTypes

/**
 * The renderer's own table draws fixed width cells on a single ellipsized line and ignores the
 * column alignment. Article tables need all three: cells that wrap, columns that share the reader's
 * width when they fit in it, and the alignment the author set.
 */
@Composable
fun ReaderMarkdownTable(model: MarkdownComponentModel, modifier: Modifier = Modifier) {
  val columnCount =
    remember(model.node) {
      model.node.findChildOfType(GFMElementTypes.HEADER)?.children?.count {
        it.type == GFMTokenTypes.CELL
      } ?: 0
    }
  val rowsCount =
    remember(model.node) { model.node.children.count { it.type == GFMElementTypes.ROW } + 1 }
  val alignments = remember(model.node, model.content) { columnAlignments(model) }
  val weights =
    remember(model.node, model.content, columnCount) { columnWeights(model, columnCount) }
  val dimens = LocalMarkdownDimens.current
  val backgroundColor = LocalMarkdownColors.current.tableBackground
  val annotatorSettings = LocalMarkdownAnnotatorSettings.current ?: rememberAnnotatorSettings()
  val providedWidth = LocalReaderContentWidth.current()
  val density = LocalDensity.current
  val fallbackWidth =
    with(density) {
      (LocalWindowInfo.current.containerSize.width.toDp() - DefaultTableHorizontalPadding)
        .coerceAtLeast(0.dp)
    }
  val maxWidth =
    if (providedWidth != Dp.Unspecified && providedWidth > 0.dp) providedWidth else fallbackWidth

  val evenCellWidth = if (columnCount > 0) (maxWidth - 1.dp) / columnCount else Dp.Unspecified
  val cellWidth =
    if (columnCount > 0 && evenCellWidth >= MinTableCellWidth) evenCellWidth
    else dimens.tableCellWidth
  val cellPadding =
    if (cellWidth < CompactTableCellWidth) CompactTableCellPadding else dimens.tableCellPadding
  val tableWidth = columnCount * cellWidth
  val scrollable = maxWidth <= tableWidth
  val scrollState = if (scrollable) rememberScrollState() else null
  val tableShape =
    remember(dimens.tableCornerSize) { SmoothRoundedCornerShape(dimens.tableCornerSize) }

  Box(
    modifier =
      modifier
        .background(backgroundColor, tableShape)
        .widthIn(max = dimens.tableMaxWidth)
        .semantics {
          collectionInfo = CollectionInfo(rowCount = rowsCount, columnCount = columnCount)
        }
  ) {
    val columnModifier =
      if (scrollState != null) {
        Modifier.horizontalScroll(scrollState).requiredWidth(tableWidth)
      } else {
        Modifier.fillMaxWidth()
      }

    val scrollbarHoverState = if (scrollState != null) rememberScrollbarHoverState() else null
    var horizontalViewportWidthPx by remember { mutableIntStateOf(0) }
    var tableContentCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    Column(
      modifier =
        Modifier.fillMaxWidth()
          .onSizeChanged { horizontalViewportWidthPx = it.width }
          .then(
            if (scrollbarHoverState != null) Modifier.trackScrollbarHover(scrollbarHoverState)
            else Modifier
          )
    ) {
      Column(
        modifier =
          columnModifier.onGloballyPositioned { coords ->
            if (coords.isAttached) {
              tableContentCoordinates = coords
            }
          }
      ) {
        var rowIndex = 1
        model.node.children.forEach { child ->
          when (child.type) {
            GFMElementTypes.HEADER ->
              ReaderTableRow(
                content = model.content,
                row = child,
                tableWidth = tableWidth,
                style = model.typography.table,
                cellPadding = cellPadding,
                alignments = alignments,
                weights = weights,
                rowIndex = 0,
                annotatorSettings = annotatorSettings,
                horizontalScrollState = scrollState,
                horizontalViewportWidthPx = horizontalViewportWidthPx,
                tableContentCoordinatesProvider = { tableContentCoordinates },
              )
            GFMElementTypes.ROW -> {
              ReaderTableRow(
                content = model.content,
                row = child,
                tableWidth = tableWidth,
                style = model.typography.table,
                cellPadding = cellPadding,
                alignments = alignments,
                weights = weights,
                rowIndex = rowIndex,
                annotatorSettings = annotatorSettings,
                horizontalScrollState = scrollState,
                horizontalViewportWidthPx = horizontalViewportWidthPx,
                tableContentCoordinatesProvider = { tableContentCoordinates },
              )
              rowIndex++
            }
            GFMTokenTypes.TABLE_SEPARATOR -> MarkdownDivider()
          }
        }
      }

      if (scrollState != null) {
        HorizontalScrollbar(
          scrollState = scrollState,
          hoverState = scrollbarHoverState,
          modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun ReaderTableRow(
  content: String,
  row: ASTNode,
  tableWidth: Dp,
  style: TextStyle,
  cellPadding: Dp,
  alignments: List<Alignment.Horizontal>,
  weights: List<Float>,
  rowIndex: Int,
  annotatorSettings: AnnotatorSettings,
  horizontalScrollState: ScrollState?,
  horizontalViewportWidthPx: Int,
  tableContentCoordinatesProvider: () -> LayoutCoordinates?,
) {
  val isHeader = rowIndex == 0
  val cellStyle =
    remember(style, isHeader) {
      style.copy(
        fontWeight = if (isHeader) FontWeight.Bold else style.fontWeight,
        hyphens = Hyphens.Auto,
      )
    }
  val cells = remember(row) { row.children.filter { it.type == GFMTokenTypes.CELL } }

  Row(verticalAlignment = Alignment.Top, modifier = Modifier.widthIn(tableWidth)) {
    cells.forEachIndexed { columnIndex, cell ->
      Column(
        modifier =
          Modifier.padding(cellPadding).weight(weights.getOrElse(columnIndex) { 1f }).semantics {
            if (isHeader) heading()
            collectionItemInfo =
              CollectionItemInfo(
                rowIndex = rowIndex,
                rowSpan = 1,
                columnIndex = columnIndex,
                columnSpan = 1,
              )
          },
        horizontalAlignment = alignments.getOrElse(columnIndex) { Alignment.Start },
      ) {
        SafeMarkdownTableCellText(
          content = content,
          cell = cell,
          style = cellStyle,
          annotatorSettings = annotatorSettings,
          horizontalScrollState = horizontalScrollState,
          horizontalViewportWidthPx = horizontalViewportWidthPx,
          tableContentCoordinatesProvider = tableContentCoordinatesProvider,
        )
      }
    }
  }
}

@Composable
private fun SafeMarkdownTableCellText(
  content: String,
  cell: ASTNode,
  style: TextStyle,
  annotatorSettings: AnnotatorSettings,
  horizontalScrollState: ScrollState?,
  horizontalViewportWidthPx: Int,
  tableContentCoordinatesProvider: () -> LayoutCoordinates?,
) {
  val text =
    remember(content, cell, style, annotatorSettings) {
      buildAnnotatedString {
        pushStyle(style.toSpanStyle())
        buildMarkdownAnnotatedString(
          content = content,
          node = cell,
          annotatorSettings = annotatorSettings,
        )
        pop()
      }
    }
  val textColorProducer = LocalMarkdownTextColorProducer.current
  val fallbackColor = LocalMarkdownColors.current.text
  val colorProducer =
    remember(style, textColorProducer, fallbackColor) {
      ColorProducer {
        when {
          style.color.isSpecified -> style.color
          textColorProducer != null -> textColorProducer()
          else -> fallbackColor
        }
      }
    }
  val userInlineContent = LocalMarkdownInlineContent.current.inlineContent
  val imageNodes = remember(cell) { collectImageNodes(cell) }
  val findPresentation = LocalReaderFindPresentation.current
  val cellKey = remember(cell) { cell.markdownNodeKey() }
  val cellFindMatches = findPresentation?.matchesForLeaf(cellKey).orEmpty()

  if (imageNodes.isEmpty()) {
    TableCellBasicText(
      text = text,
      style = style,
      inlineContent = userInlineContent,
      colorProducer = colorProducer,
      findMatches = cellFindMatches,
      findPresentation = findPresentation,
      horizontalScrollState = horizontalScrollState,
      horizontalViewportWidthPx = horizontalViewportWidthPx,
      tableContentCoordinatesProvider = tableContentCoordinatesProvider,
    )
    return
  }

  val transformer = LocalImageTransformer.current
  val inlineImageWidth = LocalImageWidth.current
  val density = LocalDensity.current
  val containerSize = remember { mutableStateOf(Size.Unspecified) }
  val imageSizeByLink = remember { mutableStateMapOf<String, Size>() }
  val resolvedInlineContent by
    remember(text, cell, userInlineContent, transformer, inlineImageWidth, density) {
      derivedStateOf {
        userInlineContent +
          buildImageInlineContent(
            content = text,
            node = cell,
            transformer = transformer,
            density = density,
            containerSize = containerSize.value,
            inlineImageWidth = inlineImageWidth,
            imageSizeByLink = imageSizeByLink,
            inlineImageAsBlock = false,
            imageSizeChanged = { link, size ->
              if (imageSizeByLink[link] != size) {
                imageSizeByLink[link] = size
              }
            },
          )
      }
    }

  TableCellBasicText(
    text = text,
    modifier =
      Modifier.onPlaced { coords ->
        if (!coords.isAttached) return@onPlaced
        coords.parentLayoutCoordinates?.also { parent ->
          if (parent.isAttached) {
            val nextSize = parent.size.toSize()
            if (containerSize.value != nextSize) {
              containerSize.value = nextSize
            }
          }
        }
      },
    style = style,
    inlineContent = resolvedInlineContent,
    colorProducer = colorProducer,
    findMatches = cellFindMatches,
    findPresentation = findPresentation,
    horizontalScrollState = horizontalScrollState,
    horizontalViewportWidthPx = horizontalViewportWidthPx,
    tableContentCoordinatesProvider = tableContentCoordinatesProvider,
  )
}

@Composable
private fun TableCellBasicText(
  text: androidx.compose.ui.text.AnnotatedString,
  style: TextStyle,
  inlineContent: Map<String, androidx.compose.foundation.text.InlineTextContent>,
  colorProducer: ColorProducer,
  findMatches: List<ReaderFindLeafMatch>,
  findPresentation: ReaderFindPresentation?,
  horizontalScrollState: ScrollState?,
  horizontalViewportWidthPx: Int,
  tableContentCoordinatesProvider: () -> LayoutCoordinates?,
  modifier: Modifier = Modifier,
) {
  if (findPresentation == null || findMatches.isEmpty()) {
    val selectionTracker = rememberSelectionBoundsTracker(text.text)
    BasicText(
      text = text,
      modifier = modifier.then(selectionTracker.modifier),
      style = style,
      maxLines = Int.MAX_VALUE,
      overflow = TextOverflow.Clip,
      inlineContent = inlineContent,
      onTextLayout = selectionTracker.onTextLayout,
      color = colorProducer,
    )
    return
  }

  val activeMatch = findMatches.firstOrNull { it.matchIndex == findPresentation.activeMatchIndex }
  val activeMatchIndex = activeMatch?.matchIndex
  var textLayoutResult by remember(text) { mutableStateOf<TextLayoutResult?>(null) }
  var rootTopPx by remember(activeMatchIndex) { mutableStateOf<Float?>(null) }
  var tableLeftOffsetPx by remember(activeMatchIndex) { mutableFloatStateOf(0f) }
  var lineTopPx by remember(activeMatchIndex, activeMatch?.range) { mutableStateOf<Float?>(null) }
  var lineBottomPx by
    remember(activeMatchIndex, activeMatch?.range) { mutableStateOf<Float?>(null) }
  var leftPx by remember(activeMatchIndex, activeMatch?.range) { mutableFloatStateOf(0f) }
  var rightPx by remember(activeMatchIndex, activeMatch?.range) { mutableFloatStateOf(0f) }

  LaunchedEffect(
    activeMatchIndex,
    findPresentation.onActiveMatchBoundsMeasured,
    rootTopPx,
    tableLeftOffsetPx,
    lineTopPx,
    lineBottomPx,
    leftPx,
    rightPx,
    horizontalViewportWidthPx,
  ) {
    val matchIdx = activeMatchIndex ?: return@LaunchedEffect
    val rTop = rootTopPx ?: return@LaunchedEffect
    val top = lineTopPx ?: return@LaunchedEffect
    val bottom = lineBottomPx ?: return@LaunchedEffect
    findPresentation.onActiveMatchBoundsMeasured(
      ActiveFindMatchBounds(
        matchIndex = matchIdx,
        topInRootPx = rTop + top,
        bottomInRootPx = rTop + bottom,
        horizontalScrollState = horizontalScrollState,
        leftInScrollContentPx = tableLeftOffsetPx + leftPx,
        rightInScrollContentPx = tableLeftOffsetPx + rightPx,
        horizontalViewportWidthPx = horizontalViewportWidthPx,
      )
    )
  }

  val selectionTracker = rememberSelectionBoundsTracker(text.text)
  BasicText(
    text = text,
    modifier =
      modifier
        .then(selectionTracker.modifier)
        .drawWithCache {
          val layout = textLayoutResult
          val findGeometries =
            if (layout != null) {
              buildFindHighlightGeometries(layoutResult = layout, matches = findMatches)
            } else {
              emptyList()
            }
          onDrawBehind {
            if (findGeometries.isNotEmpty()) {
              drawCachedFindHighlights(
                geometries = findGeometries,
                activeMatchIndex = findPresentation.activeMatchIndex,
                passiveColor = findPresentation.passiveHighlightColor,
                activeColor = findPresentation.activeHighlightColor,
              )
            }
          }
        }
        .onGloballyPositioned { coords ->
          if (activeMatchIndex != null && coords.isAttached) {
            rootTopPx = coords.localToRoot(Offset.Zero).y
            val tableCoords = tableContentCoordinatesProvider()
            if (tableCoords != null && tableCoords.isAttached) {
              tableLeftOffsetPx = tableCoords.localPositionOf(coords, Offset.Zero).x
            }
          }
        },
    style = style,
    maxLines = Int.MAX_VALUE,
    overflow = TextOverflow.Clip,
    inlineContent = inlineContent,
    onTextLayout = { result ->
      textLayoutResult = result
      selectionTracker.onTextLayout?.invoke(result)
      if (activeMatch != null && text.isNotEmpty() && !activeMatch.range.isEmpty()) {
        val lastIdx = text.length - 1
        val startOffset = activeMatch.range.first.coerceIn(0, lastIdx)
        val endOffset = activeMatch.range.last.coerceIn(startOffset, lastIdx)
        lineTopPx = result.getLineTop(result.getLineForOffset(startOffset))
        lineBottomPx = result.getLineBottom(result.getLineForOffset(endOffset))
        result.findHorizontalRangeBounds(activeMatch.range)?.let { (left, right) ->
          leftPx = left
          rightPx = right
        }
      }
    },
    color = colorProducer,
  )
}

/** Reads the column alignment out of the table's delimiter row, e.g. `| :--- | ---: |`. */
private fun columnAlignments(model: MarkdownComponentModel): List<Alignment.Horizontal> {
  val separator =
    model.node.children.firstOrNull { it.type == GFMTokenTypes.TABLE_SEPARATOR }
      ?: return emptyList()

  return separator.getTextInNode(model.content).toString().trim().trim('|').split('|').map { column
    ->
    val spec = column.trim()
    when {
      spec.startsWith(':') && spec.endsWith(':') -> Alignment.CenterHorizontally
      spec.endsWith(':') -> Alignment.End
      else -> Alignment.Start
    }
  }
}

/**
 * Columns share the table width in proportion to the longest cell in each, so a column of prose
 * does not end up as narrow as one holding a number. The weights sum to the column count, which
 * keeps the table the same overall width as evenly split columns.
 */
private fun columnWeights(model: MarkdownComponentModel, columnCount: Int): List<Float> {
  if (columnCount <= 0) return emptyList()

  val longest = FloatArray(columnCount)
  fun measure(row: ASTNode) {
    row.children
      .filter { it.type == GFMTokenTypes.CELL }
      .forEachIndexed { columnIndex, cell ->
        if (columnIndex < columnCount) {
          val text =
            cell.getTextInNode(model.content).toString().replace(LinkTargetRegex, "]").trim()
          longest[columnIndex] = maxOf(longest[columnIndex], text.length.toFloat())
        }
      }
  }

  model.node.findChildOfType(GFMElementTypes.HEADER)?.let(::measure)
  model.node.children.filter { it.type == GFMElementTypes.ROW }.forEach(::measure)

  val clamped = longest.map { it.coerceIn(MinColumnChars, MaxColumnChars) }
  val total = clamped.sum()
  return if (total <= 0f) List(columnCount) { 1f } else clamped.map { columnCount * it / total }
}

private val MinTableCellWidth = 72.dp
private const val MinColumnChars = 8f
private const val MaxColumnChars = 28f
private val CompactTableCellWidth = 120.dp
private val CompactTableCellPadding = 8.dp
private val DefaultTableHorizontalPadding = 48.dp
internal val LocalReaderContentWidth = compositionLocalOf<() -> Dp> { { Dp.Unspecified } }
private val LinkTargetRegex = Regex("""\]\([^)]*\)""")
