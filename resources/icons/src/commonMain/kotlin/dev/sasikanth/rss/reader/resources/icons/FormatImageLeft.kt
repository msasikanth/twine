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
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val TwineIcons.FormatImageLeft: ImageVector
  get() {
    if (_formatImageLeft != null) {
      return _formatImageLeft!!
    }
    _formatImageLeft =
      ImageVector.Builder(
          name = "FormatImageLeft",
          defaultWidth = 24.dp,
          defaultHeight = 24.dp,
          viewportWidth = 24f,
          viewportHeight = 24f,
        )
        .apply {
          path(
            fill = SolidColor(Color.Black),
            fillAlpha = 1f,
            stroke = null,
            strokeAlpha = 1f,
            strokeLineWidth = 1f,
            strokeLineCap = StrokeCap.Butt,
            strokeLineJoin = StrokeJoin.Bevel,
            strokeLineMiter = 1f,
            pathFillType = PathFillType.Companion.NonZero,
          ) {
            moveTo(4f, 17f)
            quadTo(3.58f, 17f, 3.29f, 16.71f)
            quadTo(3f, 16.43f, 3f, 16f)
            verticalLineTo(8f)
            quadTo(3f, 7.57f, 3.29f, 7.29f)
            reflectiveQuadTo(4f, 7f)
            horizontalLineToRelative(8f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(13f, 8f)
            verticalLineToRelative(8f)
            quadToRelative(0f, 0.43f, -0.29f, 0.71f)
            reflectiveQuadTo(12f, 17f)
            horizontalLineTo(4f)
            close()
            moveTo(5f, 15f)
            horizontalLineToRelative(6f)
            verticalLineTo(9f)
            horizontalLineTo(5f)
            verticalLineToRelative(6f)
            close()
            moveTo(4f, 5f)
            quadTo(3.58f, 5f, 3.29f, 4.71f)
            reflectiveQuadTo(3f, 4f)
            quadTo(3f, 3.57f, 3.29f, 3.29f)
            reflectiveQuadTo(4f, 3f)
            horizontalLineTo(20f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(21f, 4f)
            quadToRelative(0f, 0.42f, -0.29f, 0.71f)
            reflectiveQuadTo(20f, 5f)
            horizontalLineTo(4f)
            close()
            moveTo(16f, 9f)
            quadTo(15.58f, 9f, 15.29f, 8.71f)
            reflectiveQuadTo(15f, 8f)
            quadTo(15f, 7.57f, 15.29f, 7.29f)
            reflectiveQuadTo(16f, 7f)
            horizontalLineToRelative(4f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(21f, 8f)
            quadToRelative(0f, 0.42f, -0.29f, 0.71f)
            reflectiveQuadTo(20f, 9f)
            horizontalLineTo(16f)
            close()
            moveToRelative(0f, 4f)
            quadToRelative(-0.42f, 0f, -0.71f, -0.29f)
            quadTo(15f, 12.43f, 15f, 12f)
            reflectiveQuadToRelative(0.29f, -0.71f)
            reflectiveQuadTo(16f, 11f)
            horizontalLineToRelative(4f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(21f, 12f)
            reflectiveQuadToRelative(-0.29f, 0.71f)
            reflectiveQuadTo(20f, 13f)
            horizontalLineTo(16f)
            close()
            moveToRelative(0f, 4f)
            quadToRelative(-0.42f, 0f, -0.71f, -0.29f)
            quadTo(15f, 16.43f, 15f, 16f)
            reflectiveQuadToRelative(0.29f, -0.71f)
            reflectiveQuadTo(16f, 15f)
            horizontalLineToRelative(4f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(21f, 16f)
            reflectiveQuadToRelative(-0.29f, 0.71f)
            reflectiveQuadTo(20f, 17f)
            horizontalLineTo(16f)
            close()
            moveTo(4f, 21f)
            quadTo(3.58f, 21f, 3.29f, 20.71f)
            quadTo(3f, 20.43f, 3f, 20f)
            reflectiveQuadTo(3.29f, 19.29f)
            reflectiveQuadTo(4f, 19f)
            horizontalLineTo(20f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(21f, 20f)
            reflectiveQuadToRelative(-0.29f, 0.71f)
            reflectiveQuadTo(20f, 21f)
            horizontalLineTo(4f)
            close()
            moveTo(8f, 12f)
            close()
          }
        }
        .build()
    return _formatImageLeft!!
  }

private var _formatImageLeft: ImageVector? = null
