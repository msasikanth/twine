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

import io.ktor.http.Url

object LocalNetworkAddressClassifier {

  fun extractHost(rawUrl: String): String? {
    val trimmed = rawUrl.trim()
    if (trimmed.isEmpty()) return null

    val urlToParse =
      if (trimmed.contains("://")) {
        trimmed
      } else {
        "http://$trimmed"
      }

    val parsed = runCatching { Url(urlToParse) }.getOrNull() ?: return null
    return parsed.host
      .removePrefix("[")
      .removeSuffix("]")
      .substringBefore('%')
      .trimEnd('.')
      .lowercase()
      .takeIf { it.isNotBlank() }
  }

  fun isMdnsLocalHost(host: String): Boolean {
    val normalized = host.trimEnd('.').lowercase()
    return normalized == "local" || normalized.endsWith(".local")
  }

  fun isLocalNetworkIpBytes(bytes: ByteArray, includeSharedAddressSpace: Boolean = true): Boolean {
    return when (bytes.size) {
      4 -> isLocalIpv4Bytes(bytes, includeSharedAddressSpace)
      16 -> isLocalIpv6Bytes(bytes, includeSharedAddressSpace)
      else -> false
    }
  }

  private fun isLocalIpv4Bytes(bytes: ByteArray, includeSharedAddressSpace: Boolean): Boolean {
    val b0 = bytes[0].toInt() and 0xFF
    val b1 = bytes[1].toInt() and 0xFF

    if (b0 == 127 || b0 == 0) return false
    if (b0 == 10) return true
    if (b0 == 172 && b1 in 16..31) return true
    if (b0 == 192 && b1 == 168) return true
    if (b0 == 169 && b1 == 254) return true
    if (includeSharedAddressSpace && b0 == 100 && b1 in 64..127) return true
    if (b0 in 224..239) return true
    if (bytes.all { (it.toInt() and 0xFF) == 0xFF }) return true

    return false
  }

  private fun isLocalIpv6Bytes(bytes: ByteArray, includeSharedAddressSpace: Boolean): Boolean {
    if (isIpv4MappedIpv6(bytes)) {
      return isLocalIpv4Bytes(bytes.copyOfRange(12, 16), includeSharedAddressSpace)
    }

    val isAllZeroPrefix = (0 until 15).all { bytes[it].toInt() == 0 }
    if (isAllZeroPrefix && (bytes[15].toInt() == 0 || bytes[15].toInt() == 1)) {
      return false
    }

    val b0 = bytes[0].toInt() and 0xFF
    val b1 = bytes[1].toInt() and 0xFF

    if ((b0 and 0xFE) == 0xFC) return true
    if (b0 == 0xFE && (b1 and 0xC0) == 0x80) return true
    if (b0 == 0xFF) return true

    return false
  }

  private fun isIpv4MappedIpv6(bytes: ByteArray): Boolean {
    return (0 until 10).all { bytes[it].toInt() == 0 } &&
      (bytes[10].toInt() and 0xFF) == 0xFF &&
      (bytes[11].toInt() and 0xFF) == 0xFF
  }
}
