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

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isUnspecified
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.mikepenz.markdown.compose.LocalImageTransformer
import com.mikepenz.markdown.model.ImageTransformer
import com.mikepenz.markdown.model.ImageWidth
import com.mikepenz.markdown.model.MarkdownAnnotatorConfig
import com.mikepenz.markdown.utils.MARKDOWN_TAG_IMAGE_URL
import org.intellij.markdown.MarkdownElementTypes
import org.intellij.markdown.ast.ASTNode

@Composable
internal fun BlockFallbackImage(url: String, modifier: Modifier = Modifier) {
  LocalImageTransformer.current.transform(url)?.let { imageData ->
    Image(
      painter = imageData.painter,
      contentDescription = imageData.contentDescription,
      modifier = modifier.then(imageData.modifier),
      alignment = imageData.alignment,
      contentScale = imageData.contentScale,
      alpha = imageData.alpha,
      colorFilter = imageData.colorFilter,
    )
  }
}

@Composable
private fun MarkdownInlineImageWithSize(
  link: String,
  transformer: ImageTransformer,
  onSizeDetect: (Size) -> Unit,
) {
  val imageData = transformer.transform(link) ?: return
  val intrinsicSize = transformer.intrinsicSize(imageData.painter)
  if (intrinsicSize != Size.Unspecified) {
    SideEffect(intrinsicSize) { onSizeDetect(intrinsicSize) }
  }

  Image(
    painter = imageData.painter,
    contentDescription = imageData.contentDescription,
    modifier = Modifier.fillMaxSize().then(imageData.modifier),
    alignment = imageData.alignment,
    contentScale = imageData.contentScale,
    alpha = imageData.alpha,
    colorFilter = imageData.colorFilter,
  )
}

internal fun MutableState<Size>.updateFromParent(coordinates: LayoutCoordinates) {
  if (!coordinates.isAttached) return
  coordinates.parentLayoutCoordinates?.also { parentCoordinates ->
    if (parentCoordinates.isAttached) {
      val nextSize = parentCoordinates.size.toSize()
      if (value != nextSize) {
        value = nextSize
      }
    }
  }
}

internal fun collectImageNodes(root: ASTNode): List<ASTNode> {
  val list = mutableListOf<ASTNode>()

  fun visit(node: ASTNode) {
    if (node.type == MarkdownElementTypes.IMAGE) list += node
    node.children.forEach { visit(it) }
  }

  visit(root)
  return list
}

internal data class BlockImageRange(
  val url: String,
  val start: Int,
  val end: Int,
  val imageNode: ASTNode?,
)

internal fun buildImageInlineContent(
  content: AnnotatedString,
  node: ASTNode,
  transformer: ImageTransformer,
  density: Density,
  containerSize: Size,
  inlineImageWidth: ImageWidth,
  imageSizeByLink: Map<String, Size>,
  defaultImageSize: Size = Size.Unspecified,
  lineHeightPx: Float = 0f,
  inlineImageAsBlock: Boolean = true,
  imageNodes: List<ASTNode> = emptyList(),
  onBlockImage: ((BlockImageRange) -> Unit)? = null,
  imageSizeChanged: ((link: String, Size) -> Unit)? = null,
): Map<String, InlineTextContent> {
  val annotations =
    content
      .getStringAnnotations(0, content.length)
      .filter { it.item.startsWith("${MARKDOWN_TAG_IMAGE_URL}_") }
      .sortedBy { it.start }

  fun shouldPromote(url: String): Boolean {
    val imageSize = imageSizeByLink[url] ?: defaultImageSize
    return inlineImageAsBlock &&
      lineHeightPx > 0f &&
      !imageSize.isUnspecified &&
      imageSize.height > lineHeightPx * MarkdownAnnotatorConfig.BLOCK_FALLBACK_LINE_MULTIPLIER
  }

  annotations.forEachIndexed { index, annotation ->
    val url = annotation.item.removePrefix("${MARKDOWN_TAG_IMAGE_URL}_")
    if (shouldPromote(url)) {
      onBlockImage?.invoke(
        BlockImageRange(
          url = url,
          start = annotation.start,
          end = annotation.end,
          imageNode = imageNodes.getOrNull(index),
        )
      )
    }
  }

  return annotations
    .groupBy { it.item }
    .mapNotNull { (tag, _) ->
      val url = tag.removePrefix("${MARKDOWN_TAG_IMAGE_URL}_")
      if (shouldPromote(url)) return@mapNotNull null

      val imageSize = imageSizeByLink[url] ?: defaultImageSize
      val config =
        transformer.placeholderConfig(
          url,
          density,
          containerSize,
          inlineImageWidth,
          imageSize,
          imageSizeChanged,
        )

      tag to
        InlineTextContent(
          Placeholder(
            width = with(density) { config.size.width.dp.toSp() },
            height = with(density) { config.size.height.dp.toSp() },
            placeholderVerticalAlign = config.verticalAlign,
          )
        ) { link ->
          MarkdownInlineImageWithSize(
            link = link,
            transformer = transformer,
            onSizeDetect = { detectedSize -> imageSizeChanged?.invoke(url, detectedSize) },
          )
        }
    }
    .toMap()
}

internal fun Density.toPxOrZero(unit: TextUnit, relativeToPx: Float = 0f): Float =
  when (unit.type) {
    TextUnitType.Sp -> unit.toPx()
    TextUnitType.Em -> unit.value * relativeToPx
    else -> 0f
  }
