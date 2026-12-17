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

public val TwineIcons.MenuOpen: ImageVector
  get() {
    if (_menuOpen != null) {
      return _menuOpen!!
    }
    _menuOpen =
      ImageVector.Builder(
          name = "MenuOpen",
          defaultWidth = 24.0.dp,
          defaultHeight = 24.0.dp,
          viewportWidth = 960.0f,
          viewportHeight = 960.0f,
          autoMirror = true,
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
              moveTo(120.0f, -240.0f)
              verticalLineToRelative(-80.0f)
              horizontalLineToRelative(520.0f)
              verticalLineToRelative(80.0f)
              horizontalLineTo(120.0f)
              close()
              moveToRelative(664.0f, -40.0f)
              lineTo(584.0f, -480.0f)
              lineToRelative(200.0f, -200.0f)
              lineToRelative(56.0f, 56.0f)
              lineToRelative(-144.0f, 144.0f)
              lineToRelative(144.0f, 144.0f)
              lineToRelative(-56.0f, 56.0f)
              close()
              moveTo(120.0f, -440.0f)
              verticalLineToRelative(-80.0f)
              horizontalLineToRelative(400.0f)
              verticalLineToRelative(80.0f)
              horizontalLineTo(120.0f)
              close()
              moveToRelative(0.0f, -200.0f)
              verticalLineToRelative(-80.0f)
              horizontalLineToRelative(520.0f)
              verticalLineToRelative(80.0f)
              horizontalLineTo(120.0f)
              close()
            }
          }
        }
        .build()
    return _menuOpen!!
  }

private var _menuOpen: ImageVector? = null
