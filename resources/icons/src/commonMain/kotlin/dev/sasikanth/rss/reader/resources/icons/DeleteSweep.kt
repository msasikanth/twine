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

val TwineIcons.DeleteSweep: ImageVector
  get() {
    if (_deleteSweep != null) {
      return _deleteSweep!!
    }
    _deleteSweep =
      ImageVector.Builder(
          name = "DeleteSweep",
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
            moveTo(5f, 19f)
            quadTo(4.18f, 19f, 3.59f, 18.41f)
            reflectiveQuadTo(3f, 17f)
            verticalLineTo(8f)
            quadTo(2.58f, 8f, 2.29f, 7.71f)
            quadTo(2f, 7.43f, 2f, 7f)
            reflectiveQuadTo(2.29f, 6.29f)
            reflectiveQuadTo(3f, 6f)
            horizontalLineTo(6f)
            verticalLineTo(5.5f)
            quadTo(6f, 5.07f, 6.29f, 4.79f)
            reflectiveQuadTo(7f, 4.5f)
            horizontalLineTo(9f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(10f, 5.5f)
            verticalLineTo(6f)
            horizontalLineToRelative(3f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(14f, 7f)
            reflectiveQuadTo(13.71f, 7.71f)
            reflectiveQuadTo(13f, 8f)
            verticalLineToRelative(9f)
            quadToRelative(0f, 0.82f, -0.59f, 1.41f)
            reflectiveQuadTo(11f, 19f)
            horizontalLineTo(5f)
            close()
            moveTo(16f, 18f)
            quadToRelative(-0.42f, 0f, -0.71f, -0.29f)
            quadTo(15f, 17.43f, 15f, 17f)
            reflectiveQuadToRelative(0.29f, -0.71f)
            reflectiveQuadTo(16f, 16f)
            horizontalLineToRelative(2f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(19f, 17f)
            reflectiveQuadToRelative(-0.29f, 0.71f)
            reflectiveQuadTo(18f, 18f)
            horizontalLineTo(16f)
            close()
            moveToRelative(0f, -4f)
            quadToRelative(-0.42f, 0f, -0.71f, -0.29f)
            quadTo(15f, 13.43f, 15f, 13f)
            reflectiveQuadToRelative(0.29f, -0.71f)
            reflectiveQuadTo(16f, 12f)
            horizontalLineToRelative(4f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(21f, 13f)
            reflectiveQuadToRelative(-0.29f, 0.71f)
            reflectiveQuadTo(20f, 14f)
            horizontalLineTo(16f)
            close()
            moveToRelative(0f, -4f)
            quadTo(15.58f, 10f, 15.29f, 9.71f)
            reflectiveQuadTo(15f, 9f)
            quadTo(15f, 8.57f, 15.29f, 8.29f)
            reflectiveQuadTo(16f, 8f)
            horizontalLineToRelative(5f)
            quadToRelative(0.43f, 0f, 0.71f, 0.29f)
            reflectiveQuadTo(22f, 9f)
            quadToRelative(0f, 0.42f, -0.29f, 0.71f)
            reflectiveQuadTo(21f, 10f)
            horizontalLineTo(16f)
            close()
            moveTo(5f, 8f)
            verticalLineToRelative(9f)
            horizontalLineToRelative(6f)
            verticalLineTo(8f)
            horizontalLineTo(5f)
            close()
          }
        }
        .build()
    return _deleteSweep!!
  }

private var _deleteSweep: ImageVector? = null
