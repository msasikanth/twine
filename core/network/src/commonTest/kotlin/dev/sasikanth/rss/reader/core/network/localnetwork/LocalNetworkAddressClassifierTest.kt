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

package dev.sasikanth.rss.reader.core.network.localnetwork

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalNetworkAddressClassifierTest {

  @Test
  fun extractHostHandlesSchemesIpv6AndPorts() {
    assertEquals(
      "192.168.1.50",
      LocalNetworkAddressClassifier.extractHost("http://192.168.1.50:8080/api/greader.php"),
    )
    assertEquals(
      "freshrss.local",
      LocalNetworkAddressClassifier.extractHost("FRESHRSS.LOCAL./api/greader.php"),
    )
    assertEquals(
      "fe80::1",
      LocalNetworkAddressClassifier.extractHost("http://[fe80::1%25wlan0]:8080/feed.xml"),
    )
    assertEquals(
      "fd12:3456::1",
      LocalNetworkAddressClassifier.extractHost("https://[FD12:3456::1]/index.php"),
    )
    assertNull(LocalNetworkAddressClassifier.extractHost(""))
    assertNull(LocalNetworkAddressClassifier.extractHost("   "))
  }

  @Test
  fun isMdnsLocalHostDetectsDotLocalDomains() {
    assertTrue(LocalNetworkAddressClassifier.isMdnsLocalHost("nas.local"))
    assertTrue(LocalNetworkAddressClassifier.isMdnsLocalHost("NAS.LOCAL."))
    assertTrue(LocalNetworkAddressClassifier.isMdnsLocalHost("local"))
    assertFalse(LocalNetworkAddressClassifier.isMdnsLocalHost("localhost"))
    assertFalse(LocalNetworkAddressClassifier.isMdnsLocalHost("local.example.com"))
  }

  @Test
  fun isLocalNetworkIpBytesMatchesIpv4RangesAndBoundaries() {
    assertTrue(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(byteArrayOf(10, 0, 0, 1)))
    assertTrue(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(byteArrayOf(172.toByte(), 16, 0, 1))
    )
    assertTrue(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        byteArrayOf(172.toByte(), 31, 255.toByte(), 254.toByte())
      )
    )
    assertFalse(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        byteArrayOf(172.toByte(), 15, 255.toByte(), 254.toByte())
      )
    )
    assertFalse(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(byteArrayOf(172.toByte(), 32, 0, 1))
    )
    assertTrue(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        byteArrayOf(192.toByte(), 168.toByte(), 1, 10)
      )
    )
    assertFalse(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        byteArrayOf(192.toByte(), 169.toByte(), 1, 10)
      )
    )
    assertTrue(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        byteArrayOf(169.toByte(), 254.toByte(), 10, 1)
      )
    )
    assertTrue(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        byteArrayOf(100, 64, 0, 1),
        includeSharedAddressSpace = true,
      )
    )
    assertFalse(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        byteArrayOf(100, 64, 0, 1),
        includeSharedAddressSpace = false,
      )
    )
    assertFalse(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(byteArrayOf(100, 63, 0, 1)))
    assertFalse(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(byteArrayOf(100, 128.toByte(), 0, 1))
    )
    assertTrue(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        byteArrayOf(224.toByte(), 0, 0, 251.toByte())
      )
    )
    assertTrue(
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        byteArrayOf(255.toByte(), 255.toByte(), 255.toByte(), 255.toByte())
      )
    )
    assertFalse(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(byteArrayOf(127, 0, 0, 1)))
    assertFalse(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(byteArrayOf(0, 0, 0, 0)))
    assertFalse(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(byteArrayOf(8, 8, 8, 8)))
  }

  @Test
  fun isLocalNetworkIpBytesMatchesIpv6AndIpv4MappedRanges() {
    val ula =
      ByteArray(16).apply {
        this[0] = 0xFD.toByte()
        this[15] = 1
      }
    val linkLocal =
      ByteArray(16).apply {
        this[0] = 0xFE.toByte()
        this[1] = 0x80.toByte()
        this[15] = 1
      }
    val multicast =
      ByteArray(16).apply {
        this[0] = 0xFF.toByte()
        this[1] = 0x02
        this[15] = 1
      }
    val loopback = ByteArray(16).apply { this[15] = 1 }
    val unspecified = ByteArray(16)
    val global =
      ByteArray(16).apply {
        this[0] = 0x20
        this[1] = 0x01
        this[15] = 1
      }
    val mappedLocal =
      ByteArray(16).apply {
        this[10] = 0xFF.toByte()
        this[11] = 0xFF.toByte()
        this[12] = 192.toByte()
        this[13] = 168.toByte()
        this[14] = 1
        this[15] = 5
      }
    val mappedPublic =
      ByteArray(16).apply {
        this[10] = 0xFF.toByte()
        this[11] = 0xFF.toByte()
        this[12] = 1
        this[13] = 1
        this[14] = 1
        this[15] = 1
      }

    assertTrue(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(ula))
    assertTrue(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(linkLocal))
    assertTrue(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(multicast))
    assertFalse(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(loopback))
    assertFalse(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(unspecified))
    assertFalse(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(global))
    assertTrue(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(mappedLocal))
    assertFalse(LocalNetworkAddressClassifier.isLocalNetworkIpBytes(mappedPublic))
  }

  @Test
  fun isLocalNetworkPermissionRequiredWalksCauseChain() {
    val direct = LocalNetworkPermissionRequiredException("192.168.1.50")
    val wrapped = IllegalStateException("outer", RuntimeException("mid", direct))
    val unrelated = IllegalStateException("other", RuntimeException("inner"))

    assertTrue(direct.isLocalNetworkPermissionRequired())
    assertTrue(wrapped.isLocalNetworkPermissionRequired())
    assertFalse(unrelated.isLocalNetworkPermissionRequired())
  }
}
