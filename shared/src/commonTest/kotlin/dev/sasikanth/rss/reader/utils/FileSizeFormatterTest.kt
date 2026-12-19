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

import kotlin.test.Test
import kotlin.test.assertEquals

class FileSizeFormatterTest {

  @Test
  fun formatsZeroBytesKilobytesMegabytesAndGigabytes() {
    assertEquals("0 B", formatFileSize(-5L))
    assertEquals("0 B", formatFileSize(0L))
    assertEquals("512 B", formatFileSize(512L))
    assertEquals("1 KB", formatFileSize(1024L))
    assertEquals("42 KB", formatFileSize(42L * 1024L))
    assertEquals("1 MB", formatFileSize(1024L * 1024L))
    assertEquals("12.5 MB", formatFileSize((12.5 * 1024 * 1024).toLong()))
    assertEquals("128 MB", formatFileSize(128L * 1024L * 1024L))
    assertEquals("1.5 GB", formatFileSize((1.5 * 1024 * 1024 * 1024).toLong()))
  }
}
