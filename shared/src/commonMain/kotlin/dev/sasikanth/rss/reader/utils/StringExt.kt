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

package dev.sasikanth.rss.reader.utils

import kotlinx.serialization.json.Json

val String?.asJSString: String
  get() {
    val data = Json.encodeToString(this.orEmpty())
    return data
  }

private val lineBreakRegex = Regex("[\\r\\n]+")

fun String.removeLineBreaks(): String {
  return this.replace(lineBreakRegex, " ")
}

internal const val DEFAULT_DISPLAY_TEXT_MAX_LENGTH = 500

fun String.truncateForDisplay(maxLength: Int = DEFAULT_DISPLAY_TEXT_MAX_LENGTH): String {
  if (maxLength <= 0) return ""
  if (length <= maxLength) return this

  var endIndex = maxLength
  if (this[endIndex - 1].isHighSurrogate()) {
    endIndex--
  }
  val truncated = substring(0, endIndex).trimEnd()
  return if (truncated.isEmpty()) "" else "$truncated\u2026"
}
