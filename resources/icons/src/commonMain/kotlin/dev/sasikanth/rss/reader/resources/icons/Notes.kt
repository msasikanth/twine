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
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

public val TwineIcons.Notes: ImageVector
  get() {
    if (_notes != null) {
      return _notes!!
    }
    _notes =
      ImageVector.Builder(
          name = "Notes",
          defaultWidth = 24.0.dp,
          defaultHeight = 24.0.dp,
          viewportWidth = 960.0f,
          viewportHeight = 960.0f,
        )
        .apply {
          group(translationX = 0.0f, translationY = 960.0f) {
            path(
              fill = SolidColor(Color(0xFF000000)),
              stroke = null,
              strokeLineWidth = 0.0f,
              strokeLineCap = Butt,
              strokeLineJoin = Miter,
              strokeLineMiter = 4.0f,
              pathFillType = NonZero,
            ) {
              moveTo(200.0f, -200.0f)
              horizontalLineToRelative(360.0f)
              verticalLineToRelative(-200.0f)
              horizontalLineToRelative(200.0f)
              verticalLineToRelative(-360.0f)
              horizontalLineTo(200.0f)
              verticalLineToRelative(560.0f)
              close()
              moveToRelative(0.0f, 80.0f)
              quadToRelative(-33.0f, 0.0f, -56.5f, -23.5f)
              reflectiveQuadTo(120.0f, -200.0f)
              verticalLineToRelative(-560.0f)
              quadToRelative(0.0f, -33.0f, 23.5f, -56.5f)
              reflectiveQuadTo(200.0f, -840.0f)
              horizontalLineToRelative(560.0f)
              quadToRelative(33.0f, 0.0f, 56.5f, 23.5f)
              reflectiveQuadTo(840.0f, -760.0f)
              verticalLineToRelative(400.0f)
              lineTo(600.0f, -120.0f)
              horizontalLineTo(200.0f)
              close()
              moveToRelative(80.0f, -280.0f)
              verticalLineToRelative(-80.0f)
              horizontalLineToRelative(200.0f)
              verticalLineToRelative(80.0f)
              horizontalLineTo(280.0f)
              close()
              moveToRelative(0.0f, -160.0f)
              verticalLineToRelative(-80.0f)
              horizontalLineToRelative(400.0f)
              verticalLineToRelative(80.0f)
              horizontalLineTo(280.0f)
              close()
            }
          }
        }
        .build()
    return _notes!!
  }

private var _notes: ImageVector? = null
