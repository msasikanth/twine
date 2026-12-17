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
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

public val TwineIcons.Forward5: ImageVector
  get() =
    _forward5
      ?: buildSeekIcon(name = "Forward5", isForward = true) { addDigit5(400f) }
        .also { _forward5 = it }

public val TwineIcons.Forward10: ImageVector
  get() =
    _forward10
      ?: buildSeekIcon(name = "Forward10", isForward = true) {
          addDigit1(320f)
          addDigit0(470f)
        }
        .also { _forward10 = it }

public val TwineIcons.Forward15: ImageVector
  get() =
    _forward15
      ?: buildSeekIcon(name = "Forward15", isForward = true) {
          addDigit1(320f)
          addDigit5(470f)
        }
        .also { _forward15 = it }

public val TwineIcons.Forward20: ImageVector
  get() =
    _forward20
      ?: buildSeekIcon(name = "Forward20", isForward = true) {
          addDigit2(300f)
          addDigit0(500f)
        }
        .also { _forward20 = it }

public val TwineIcons.Replay5: ImageVector
  get() =
    _replay5
      ?: buildSeekIcon(name = "Replay5", isForward = false) { addDigit5(400f) }
        .also { _replay5 = it }

public val TwineIcons.Replay10: ImageVector
  get() =
    _replay10
      ?: buildSeekIcon(name = "Replay10", isForward = false) {
          addDigit1(320f)
          addDigit0(470f)
        }
        .also { _replay10 = it }

public val TwineIcons.Replay15: ImageVector
  get() =
    _replay15
      ?: buildSeekIcon(name = "Replay15", isForward = false) {
          addDigit1(320f)
          addDigit5(470f)
        }
        .also { _replay15 = it }

public val TwineIcons.Replay20: ImageVector
  get() =
    _replay20
      ?: buildSeekIcon(name = "Replay20", isForward = false) {
          addDigit2(300f)
          addDigit0(500f)
        }
        .also { _replay20 = it }

private fun buildSeekIcon(
  name: String,
  isForward: Boolean,
  digits: PathBuilder.() -> Unit,
): ImageVector =
  ImageVector.Builder(
      name = name,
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
          if (isForward) {
            addForwardRing()
          } else {
            addReplayRing()
          }
          digits()
        }
      }
    }
    .build()

private fun PathBuilder.addForwardRing() {
  moveTo(480.0f, -80.0f)
  quadToRelative(-75.0f, 0.0f, -140.5f, -28.5f)
  reflectiveQuadToRelative(-114.0f, -77.0f)
  quadToRelative(-48.5f, -48.5f, -77.0f, -114.0f)
  reflectiveQuadTo(120.0f, -440.0f)
  quadToRelative(0.0f, -75.0f, 28.5f, -140.5f)
  reflectiveQuadToRelative(77.0f, -114.0f)
  quadToRelative(48.5f, -48.5f, 114.0f, -77.0f)
  reflectiveQuadTo(480.0f, -800.0f)
  horizontalLineToRelative(6.0f)
  lineToRelative(-34.0f, -34.0f)
  quadToRelative(-12.0f, -12.0f, -11.5f, -28.0f)
  reflectiveQuadToRelative(11.5f, -28.0f)
  quadToRelative(12.0f, -12.0f, 28.5f, -12.5f)
  reflectiveQuadTo(509.0f, -891.0f)
  lineToRelative(103.0f, 103.0f)
  quadToRelative(12.0f, 12.0f, 12.0f, 28.0f)
  reflectiveQuadToRelative(-12.0f, 28.0f)
  lineTo(509.0f, -629.0f)
  quadToRelative(-12.0f, 12.0f, -28.5f, 11.5f)
  reflectiveQuadTo(452.0f, -630.0f)
  quadToRelative(-11.0f, -12.0f, -11.5f, -28.0f)
  reflectiveQuadToRelative(11.5f, -28.0f)
  lineToRelative(34.0f, -34.0f)
  horizontalLineToRelative(-6.0f)
  quadToRelative(-117.0f, 0.0f, -198.5f, 81.5f)
  reflectiveQuadTo(200.0f, -440.0f)
  quadToRelative(0.0f, 117.0f, 81.5f, 198.5f)
  reflectiveQuadTo(480.0f, -160.0f)
  quadToRelative(117.0f, 0.0f, 198.5f, -81.5f)
  reflectiveQuadTo(760.0f, -440.0f)
  quadToRelative(0.0f, -17.0f, 11.5f, -28.5f)
  reflectiveQuadTo(800.0f, -480.0f)
  quadToRelative(17.0f, 0.0f, 28.5f, 11.5f)
  reflectiveQuadTo(840.0f, -440.0f)
  quadToRelative(0.0f, 75.0f, -28.5f, 140.5f)
  reflectiveQuadToRelative(-77.0f, 114.0f)
  quadToRelative(-48.5f, 48.5f, -114.0f, 77.0f)
  reflectiveQuadTo(480.0f, -80.0f)
  close()
}

private fun PathBuilder.addReplayRing() {
  moveTo(480.0f, -80.0f)
  quadToRelative(-75.0f, 0.0f, -140.5f, -28.5f)
  reflectiveQuadToRelative(-114.0f, -77.0f)
  quadToRelative(-48.5f, -48.5f, -77.0f, -114.0f)
  reflectiveQuadTo(120.0f, -440.0f)
  quadToRelative(0.0f, -17.0f, 11.5f, -28.5f)
  reflectiveQuadTo(160.0f, -480.0f)
  quadToRelative(17.0f, 0.0f, 28.5f, 11.5f)
  reflectiveQuadTo(200.0f, -440.0f)
  quadToRelative(0.0f, 117.0f, 81.5f, 198.5f)
  reflectiveQuadTo(480.0f, -160.0f)
  quadToRelative(117.0f, 0.0f, 198.5f, -81.5f)
  reflectiveQuadTo(760.0f, -440.0f)
  quadToRelative(0.0f, -117.0f, -81.5f, -198.5f)
  reflectiveQuadTo(480.0f, -720.0f)
  horizontalLineToRelative(-6.0f)
  lineToRelative(34.0f, 34.0f)
  quadToRelative(12.0f, 12.0f, 11.5f, 28.0f)
  reflectiveQuadTo(508.0f, -630.0f)
  quadToRelative(-12.0f, 12.0f, -28.5f, 12.5f)
  reflectiveQuadTo(451.0f, -629.0f)
  lineTo(348.0f, -732.0f)
  quadToRelative(-12.0f, -12.0f, -12.0f, -28.0f)
  reflectiveQuadToRelative(12.0f, -28.0f)
  lineToRelative(103.0f, -103.0f)
  quadToRelative(12.0f, -12.0f, 28.5f, -11.5f)
  reflectiveQuadTo(508.0f, -890.0f)
  quadToRelative(11.0f, 12.0f, 11.5f, 28.0f)
  reflectiveQuadTo(508.0f, -834.0f)
  lineToRelative(-34.0f, 34.0f)
  horizontalLineToRelative(6.0f)
  quadToRelative(75.0f, 0.0f, 140.5f, 28.5f)
  reflectiveQuadToRelative(114.0f, 77.0f)
  quadToRelative(48.5f, 48.5f, 77.0f, 114.0f)
  reflectiveQuadTo(840.0f, -440.0f)
  quadToRelative(0.0f, 75.0f, -28.5f, 140.5f)
  reflectiveQuadToRelative(-77.0f, 114.0f)
  quadToRelative(-48.5f, 48.5f, -114.0f, 77.0f)
  reflectiveQuadTo(480.0f, -80.0f)
  close()
}

private fun PathBuilder.addDigit0(x0: Float) {
  moveTo(x0 + 40.0f, -320.0f)
  quadToRelative(-17.0f, 0.0f, -28.5f, -11.5f)
  reflectiveQuadTo(x0, -360.0f)
  verticalLineToRelative(-160.0f)
  quadToRelative(0.0f, -17.0f, 11.5f, -28.5f)
  reflectiveQuadTo(x0 + 40.0f, -560.0f)
  horizontalLineToRelative(80.0f)
  quadToRelative(17.0f, 0.0f, 28.5f, 11.5f)
  reflectiveQuadTo(x0 + 160.0f, -520.0f)
  verticalLineToRelative(160.0f)
  quadToRelative(0.0f, 17.0f, -11.5f, 28.5f)
  reflectiveQuadTo(x0 + 120.0f, -320.0f)
  horizontalLineToRelative(-80.0f)
  close()
  moveTo(x0 + 60.0f, -380.0f)
  horizontalLineToRelative(40.0f)
  verticalLineToRelative(-120.0f)
  horizontalLineToRelative(-40.0f)
  verticalLineToRelative(120.0f)
  close()
}

private fun PathBuilder.addDigit1(x0: Float) {
  moveTo(x0 + 70.0f, -320.0f)
  quadTo(x0 + 40.0f, -320.0f, x0 + 40.0f, -350.0f)
  lineTo(x0 + 40.0f, -500.0f)
  lineTo(x0 + 30.0f, -500.0f)
  quadTo(x0, -500.0f, x0, -530.0f)
  quadTo(x0, -560.0f, x0 + 30.0f, -560.0f)
  lineTo(x0 + 70.0f, -560.0f)
  quadTo(x0 + 100.0f, -560.0f, x0 + 100.0f, -530.0f)
  lineTo(x0 + 100.0f, -350.0f)
  quadTo(x0 + 100.0f, -320.0f, x0 + 70.0f, -320.0f)
  close()
}

private fun PathBuilder.addDigit2(x0: Float) {
  moveTo(x0 + 26.0f, -560.0f)
  lineTo(x0 + 120.0f, -560.0f)
  quadTo(x0 + 160.0f, -560.0f, x0 + 160.0f, -520.0f)
  lineTo(x0 + 160.0f, -454.0f)
  quadTo(x0 + 160.0f, -414.0f, x0 + 120.0f, -414.0f)
  lineTo(x0 + 56.0f, -414.0f)
  lineTo(x0 + 56.0f, -372.0f)
  lineTo(x0 + 134.0f, -372.0f)
  quadTo(x0 + 160.0f, -372.0f, x0 + 160.0f, -346.0f)
  quadTo(x0 + 160.0f, -320.0f, x0 + 134.0f, -320.0f)
  lineTo(x0 + 30.0f, -320.0f)
  quadTo(x0, -320.0f, x0, -350.0f)
  lineTo(x0, -426.0f)
  quadTo(x0, -466.0f, x0 + 40.0f, -466.0f)
  lineTo(x0 + 104.0f, -466.0f)
  lineTo(x0 + 104.0f, -508.0f)
  lineTo(x0 + 26.0f, -508.0f)
  quadTo(x0, -508.0f, x0, -534.0f)
  quadTo(x0, -560.0f, x0 + 26.0f, -560.0f)
  close()
}

private fun PathBuilder.addDigit5(x0: Float) {
  moveTo(x0 + 26.0f, -320.0f)
  quadTo(x0, -320.0f, x0, -346.0f)
  quadTo(x0, -372.0f, x0 + 26.0f, -372.0f)
  lineTo(x0 + 104.0f, -372.0f)
  lineTo(x0 + 104.0f, -414.0f)
  lineTo(x0 + 30.0f, -414.0f)
  quadTo(x0, -414.0f, x0, -444.0f)
  lineTo(x0, -530.0f)
  quadTo(x0, -560.0f, x0 + 30.0f, -560.0f)
  lineTo(x0 + 134.0f, -560.0f)
  quadTo(x0 + 160.0f, -560.0f, x0 + 160.0f, -534.0f)
  quadTo(x0 + 160.0f, -508.0f, x0 + 134.0f, -508.0f)
  lineTo(x0 + 56.0f, -508.0f)
  lineTo(x0 + 56.0f, -466.0f)
  lineTo(x0 + 120.0f, -466.0f)
  quadTo(x0 + 160.0f, -466.0f, x0 + 160.0f, -426.0f)
  lineTo(x0 + 160.0f, -360.0f)
  quadTo(x0 + 160.0f, -320.0f, x0 + 120.0f, -320.0f)
  close()
}

private var _forward5: ImageVector? = null
private var _forward10: ImageVector? = null
private var _forward15: ImageVector? = null
private var _forward20: ImageVector? = null
private var _replay5: ImageVector? = null
private var _replay10: ImageVector? = null
private var _replay15: ImageVector? = null
private var _replay20: ImageVector? = null
