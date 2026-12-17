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
import androidx.compose.ui.graphics.StrokeCap.Companion.Butt
import androidx.compose.ui.graphics.StrokeJoin.Companion.Miter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

public val TwineIcons.ModeHeat: ImageVector
  get() {
    if (_modeHeat != null) {
      return _modeHeat!!
    }
    _modeHeat =
      Builder(
          name = "ModeHeat",
          defaultWidth = 24.0.dp,
          defaultHeight = 24.0.dp,
          viewportWidth = 24.0f,
          viewportHeight = 24.0f,
        )
        .apply {
          path(
            fill = SolidColor(Color(0xFF000000)),
            stroke = null,
            strokeLineWidth = 0.0f,
            strokeLineCap = Butt,
            strokeLineJoin = Miter,
            strokeLineMiter = 4.0f,
            pathFillType = NonZero,
          ) {
            moveTo(4.0f, 14.0f)
            quadToRelative(0.0f, -2.625f, 1.25f, -4.675f)
            reflectiveQuadTo(8.0f, 5.875f)
            reflectiveQuadToRelative(2.75f, -2.138f)
            lineTo(12.0f, 3.0f)
            verticalLineToRelative(3.3f)
            quadToRelative(0.0f, 0.925f, 0.625f, 1.462f)
            reflectiveQuadToRelative(1.4f, 0.538f)
            quadToRelative(0.425f, 0.0f, 0.813f, -0.175f)
            reflectiveQuadToRelative(0.712f, -0.575f)
            lineTo(16.0f, 7.0f)
            quadToRelative(1.8f, 1.05f, 2.9f, 2.912f)
            reflectiveQuadTo(20.0f, 14.0f)
            quadToRelative(0.0f, 2.2f, -1.075f, 4.013f)
            reflectiveQuadTo(16.1f, 20.874f)
            quadToRelative(0.425f, -0.6f, 0.663f, -1.312f)
            reflectiveQuadTo(17.0f, 18.05f)
            quadToRelative(0.0f, -1.0f, -0.375f, -1.888f)
            reflectiveQuadToRelative(-1.075f, -1.587f)
            lineTo(12.0f, 11.1f)
            lineToRelative(-3.525f, 3.475f)
            quadToRelative(-0.725f, 0.725f, -1.1f, 1.6f)
            reflectiveQuadTo(7.0f, 18.05f)
            quadToRelative(0.0f, 0.8f, 0.238f, 1.513f)
            reflectiveQuadToRelative(0.662f, 1.312f)
            quadToRelative(-1.75f, -1.05f, -2.825f, -2.863f)
            reflectiveQuadTo(4.0f, 14.0f)
            close()
            moveTo(12.0f, 13.9f)
            lineToRelative(2.125f, 2.075f)
            quadToRelative(0.425f, 0.425f, 0.65f, 0.95f)
            reflectiveQuadTo(15.0f, 18.05f)
            quadToRelative(0.0f, 1.225f, -0.875f, 2.088f)
            reflectiveQuadTo(12.0f, 21.0f)
            reflectiveQuadToRelative(-2.125f, -0.862f)
            reflectiveQuadTo(9.0f, 18.05f)
            quadToRelative(0.0f, -0.575f, 0.225f, -1.112f)
            reflectiveQuadToRelative(0.65f, -0.963f)
            close()
          }
        }
        .build()
    return _modeHeat!!
  }

private var _modeHeat: ImageVector? = null
