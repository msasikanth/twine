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

import kotlin.math.roundToLong

private const val BYTES_PER_KB = 1024L
private const val BYTES_PER_MB = BYTES_PER_KB * 1024L
private const val BYTES_PER_GB = BYTES_PER_MB * 1024L

internal fun formatFileSize(bytes: Long): String {
  if (bytes <= 0L) return "0 B"
  return when {
    bytes < BYTES_PER_KB -> "$bytes B"
    bytes < BYTES_PER_MB -> "${bytes / BYTES_PER_KB} KB"
    bytes < 100L * BYTES_PER_MB -> "${formatOneDecimal(bytes.toDouble() / BYTES_PER_MB)} MB"
    bytes < BYTES_PER_GB -> "${(bytes.toDouble() / BYTES_PER_MB).roundToLong()} MB"
    else -> "${formatOneDecimal(bytes.toDouble() / BYTES_PER_GB)} GB"
  }
}

private fun formatOneDecimal(value: Double): String {
  val tenths = (value * 10.0).roundToLong()
  val whole = tenths / 10L
  val remainder = tenths % 10L
  return if (remainder == 0L) "$whole" else "$whole.$remainder"
}
