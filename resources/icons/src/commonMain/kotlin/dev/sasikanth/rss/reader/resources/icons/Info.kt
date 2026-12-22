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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val TwineIcons.Info: ImageVector
  get() {
    if (_Info != null) {
      return _Info!!
    }
    _Info =
      ImageVector.Builder(
          name = "Info",
          defaultWidth = 20.dp,
          defaultHeight = 20.dp,
          viewportWidth = 20f,
          viewportHeight = 20f,
        )
        .apply {
          path(
            fill = null,
            stroke = SolidColor(Color(0xFF161D1C)),
            strokeLineWidth = 1.5f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
          ) {
            moveTo(10f, 2.75f)
            arcTo(7.25f, 7.25f, 0f, false, true, 10f, 17.25f)
            arcTo(7.25f, 7.25f, 0f, false, true, 10f, 2.75f)
            moveTo(10f, 9.25f)
            verticalLineTo(13.75f)
          }
          path(fill = SolidColor(Color(0xFF161D1C))) {
            moveTo(10f, 5.75f)
            arcTo(0.9f, 0.9f, 0f, false, true, 10f, 7.55f)
            arcTo(0.9f, 0.9f, 0f, false, true, 10f, 5.75f)
            close()
          }
        }
        .build()

    return _Info!!
  }

@Suppress("ObjectPropertyName") private var _Info: ImageVector? = null
