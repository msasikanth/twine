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
import androidx.compose.ui.graphics.PathFillType.Companion.EvenOdd
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap.Companion.Butt
import androidx.compose.ui.graphics.StrokeJoin.Companion.Miter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.ImageVector.Builder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

public val TwineIcons.NextcloudNews: ImageVector
  get() {
    if (_nextcloudNews != null) {
      return _nextcloudNews!!
    }
    _nextcloudNews =
      Builder(
          name = "NextcloudNews",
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
            pathFillType = EvenOdd,
          ) {
            moveTo(12.0f, 6.656f)
            curveTo(9.575f, 6.656f, 7.517f, 8.295f, 6.871f, 10.52f)
            curveTo(6.31f, 9.351f, 5.123f, 8.531f, 3.75f, 8.531f)
            curveTo(1.847f, 8.531f, 0.281f, 10.097f, 0.281f, 12.0f)
            curveTo(0.281f, 13.904f, 1.847f, 15.469f, 3.75f, 15.469f)
            curveTo(5.123f, 15.469f, 6.31f, 14.649f, 6.871f, 13.48f)
            curveTo(7.517f, 15.705f, 9.575f, 17.344f, 12.0f, 17.344f)
            curveTo(14.425f, 17.344f, 16.483f, 15.705f, 17.129f, 13.48f)
            curveTo(17.69f, 14.649f, 18.877f, 15.469f, 20.25f, 15.469f)
            curveTo(22.154f, 15.469f, 23.719f, 13.904f, 23.719f, 12.0f)
            curveTo(23.719f, 10.096f, 22.154f, 8.531f, 20.25f, 8.531f)
            curveTo(18.877f, 8.531f, 17.69f, 9.351f, 17.129f, 10.52f)
            curveTo(16.483f, 8.295f, 14.425f, 6.656f, 12.0f, 6.656f)
            close()
            moveTo(12.0f, 8.719f)
            curveTo(13.824f, 8.719f, 15.281f, 10.176f, 15.281f, 12.0f)
            curveTo(15.281f, 13.824f, 13.824f, 15.281f, 12.0f, 15.281f)
            curveTo(10.176f, 15.281f, 8.719f, 13.824f, 8.719f, 12.0f)
            curveTo(8.719f, 10.176f, 10.176f, 8.719f, 12.0f, 8.719f)
            close()
            moveTo(3.75f, 10.594f)
            curveTo(4.539f, 10.594f, 5.156f, 11.211f, 5.156f, 12.0f)
            curveTo(5.156f, 12.789f, 4.539f, 13.406f, 3.75f, 13.406f)
            curveTo(2.961f, 13.406f, 2.344f, 12.789f, 2.344f, 12.0f)
            curveTo(2.344f, 11.211f, 2.961f, 10.594f, 3.75f, 10.594f)
            close()
            moveTo(20.25f, 10.594f)
            curveTo(21.039f, 10.594f, 21.656f, 11.211f, 21.656f, 12.0f)
            curveTo(21.656f, 12.789f, 21.039f, 13.406f, 20.25f, 13.406f)
            curveTo(19.461f, 13.406f, 18.844f, 12.789f, 18.844f, 12.0f)
            curveTo(18.844f, 11.211f, 19.461f, 10.594f, 20.25f, 10.594f)
            close()
          }
        }
        .build()
    return _nextcloudNews!!
  }

private var _nextcloudNews: ImageVector? = null
