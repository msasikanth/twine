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

package dev.sasikanth.rss.reader.resources.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType.Companion.NonZero
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap.Companion.Round
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

public val TwineIcons.Copy: ImageVector
  get() {
    if (copy != null) {
      return copy!!
    }
    copy =
      Builder(
          name = "Copy-stroke-rounded",
          defaultWidth = 24.0.dp,
          defaultHeight = 24.0.dp,
          viewportWidth = 24.0f,
          viewportHeight = 24.0f,
        )
        .apply {
          path(
            fill = SolidColor(Color(0x00000000)),
            stroke = SolidColor(Color(0xFF000000)),
            strokeLineWidth = 1.5f,
            strokeLineCap = Round,
            strokeLineJoin = StrokeJoin.Companion.Round,
            strokeLineMiter = 4.0f,
            pathFillType = NonZero,
          ) {
            moveTo(12.0f, 9.0f)
            horizontalLineTo(18.0f)
            curveTo(19.657f, 9.0f, 21.0f, 10.343f, 21.0f, 12.0f)
            verticalLineTo(18.0f)
            curveTo(21.0f, 19.657f, 19.657f, 21.0f, 18.0f, 21.0f)
            horizontalLineTo(12.0f)
            curveTo(10.343f, 21.0f, 9.0f, 19.657f, 9.0f, 18.0f)
            verticalLineTo(12.0f)
            curveTo(9.0f, 10.343f, 10.343f, 9.0f, 12.0f, 9.0f)
            close()
          }
          path(
            fill = SolidColor(Color(0x00000000)),
            stroke = SolidColor(Color(0xFF000000)),
            strokeLineWidth = 1.5f,
            strokeLineCap = Round,
            strokeLineJoin = StrokeJoin.Companion.Round,
            strokeLineMiter = 4.0f,
            pathFillType = NonZero,
          ) {
            moveTo(15.0f, 9.0f)
            verticalLineTo(6.0f)
            curveTo(15.0f, 4.343f, 13.657f, 3.0f, 12.0f, 3.0f)
            horizontalLineTo(6.0f)
            curveTo(4.343f, 3.0f, 3.0f, 4.343f, 3.0f, 6.0f)
            verticalLineTo(12.0f)
            curveTo(3.0f, 13.657f, 4.343f, 15.0f, 6.0f, 15.0f)
            horizontalLineTo(9.0f)
          }
        }
        .build()
    return copy!!
  }

private var copy: ImageVector? = null
