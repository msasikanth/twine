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

val TwineIcons.Storage: ImageVector
  get() {
    if (_Storage != null) {
      return _Storage!!
    }
    _Storage =
      ImageVector.Builder(
          name = "Storage",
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
            moveTo(3.75f, 5.25f)
            arcTo(6.25f, 2.25f, 0f, false, true, 16.25f, 5.25f)
            arcTo(6.25f, 2.25f, 0f, false, true, 3.75f, 5.25f)
            moveTo(3.75f, 5.25f)
            verticalLineTo(14.75f)
            arcTo(6.25f, 2.25f, 0f, false, false, 16.25f, 14.75f)
            verticalLineTo(5.25f)
            moveTo(3.75f, 10f)
            arcTo(6.25f, 2.25f, 0f, false, false, 16.25f, 10f)
          }
        }
        .build()

    return _Storage!!
  }

@Suppress("ObjectPropertyName") private var _Storage: ImageVector? = null
