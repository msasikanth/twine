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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

val TwineIcons.DownloadDone: ImageVector
  get() {
    if (_downloadDone != null) {
      return _downloadDone!!
    }
    _downloadDone =
      ImageVector.Builder(
          name = "DownloadDone",
          defaultWidth = 24.0.dp,
          defaultHeight = 24.0.dp,
          viewportWidth = 24.0f,
          viewportHeight = 24.0f,
        )
        .apply {
          path(fill = SolidColor(Color(0xFF000000))) {
            moveTo(9.55f, 16.0f)
            lineTo(3.85f, 10.3f)
            lineTo(5.275f, 8.875f)
            lineTo(9.55f, 13.15f)
            lineTo(18.725f, 3.975f)
            lineTo(20.15f, 5.4f)
            lineTo(9.55f, 16.0f)
            close()
            moveTo(5.0f, 20.0f)
            verticalLineTo(18.0f)
            horizontalLineTo(19.0f)
            verticalLineTo(20.0f)
            horizontalLineTo(5.0f)
            close()
          }
        }
        .build()
    return _downloadDone!!
  }

private var _downloadDone: ImageVector? = null
