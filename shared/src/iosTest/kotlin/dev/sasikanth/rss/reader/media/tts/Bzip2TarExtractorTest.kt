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

package dev.sasikanth.rss.reader.media.tts

import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.test.runTest
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUUID
import platform.Foundation.dataWithBytes
import platform.Foundation.stringWithContentsOfFile
import platform.Foundation.writeToFile

@OptIn(ExperimentalEncodingApi::class, ExperimentalForeignApi::class)
class Bzip2TarExtractorTest {

  @Test
  fun extractsValidTarBz2StrippingTopLevelDirectory() = runTest {
    val fileManager = NSFileManager.defaultManager
    val baseDir = "${NSTemporaryDirectory()}twine-bz2-test-${NSUUID().UUIDString}"
    val archivePath = "$baseDir/sample.tar.bz2"
    val targetDir = "$baseDir/out"
    fileManager.createDirectoryAtPath(baseDir, true, null, null)

    try {
      val bytes = Base64.decode(VALID_TAR_BZ2_BASE64)
      bytes.toNSData().writeToFile(archivePath, true)

      Bzip2TarExtractor.extract(archivePath = archivePath, targetDirPath = targetDir)

      val content =
        NSString.stringWithContentsOfFile(
          path = "$targetDir/hello.txt",
          encoding = NSUTF8StringEncoding,
          error = null,
        )
      assertEquals("hello twine tts", content)
    } finally {
      fileManager.removeItemAtPath(baseDir, null)
    }
  }

  @Test
  fun rejectsZipSlipEntry() = runTest {
    val fileManager = NSFileManager.defaultManager
    val baseDir = "${NSTemporaryDirectory()}twine-bz2-slip-${NSUUID().UUIDString}"
    val archivePath = "$baseDir/slip.tar.bz2"
    val targetDir = "$baseDir/out"
    fileManager.createDirectoryAtPath(baseDir, true, null, null)

    try {
      val bytes = Base64.decode(ZIPSLIP_TAR_BZ2_BASE64)
      bytes.toNSData().writeToFile(archivePath, true)

      assertFailsWith<IllegalStateException> {
        Bzip2TarExtractor.extract(archivePath = archivePath, targetDirPath = targetDir)
      }
    } finally {
      fileManager.removeItemAtPath(baseDir, null)
    }
  }

  private fun ByteArray.toNSData(): NSData = usePinned { pinned ->
    NSData.dataWithBytes(pinned.addressOf(0), size.toULong())
  }

  companion object {
    private const val VALID_TAR_BZ2_BASE64 =
      "QlpoOTFBWSZTWRyJ0j0AAHf7gMqACABAAfeAEABiZZ7ACAggAHUNKYmhpoDT1DTMkEkoaAGgAeoHz1kiEDzIQi540mVlVCBDAxs5bGAoMINhCTd4RNz3mwQpMW9XgIEuHfSUitr6umFs0SIiD8XckU4UJAcidI9A"
    private const val ZIPSLIP_TAR_BZ2_BASE64 =
      "QlpoOTFBWSZTWcXUf/IAAHV9gMmAAADAAe8AAAF+AN5ACAggAFQyppoA9QZNMNT1BJJDQGm1AAH3dxBCDalCET6ewe+2tAhgYnPiUHiKLCEXEOgO7kimJ9nuy1WEleLS+bDSbJ0SQPxdyRThQkMXUf/I"
  }
}
