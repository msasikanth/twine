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

package dev.sasikanth.rss.reader.data.security

import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlin.io.encoding.Base64

internal object AesGcmCipher {

  private const val TRANSFORMATION = "AES/GCM/NoPadding"
  private const val IV_SIZE_BYTES = 12
  private const val TAG_LENGTH_BITS = 128

  fun encrypt(plaintext: String, key: SecretKey): String {
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.ENCRYPT_MODE, key)
    val iv = cipher.iv
    val ciphertext = cipher.doFinal(plaintext.encodeToByteArray())
    return Base64.encode(iv + ciphertext)
  }

  fun decrypt(payload: String, key: SecretKey): String {
    val bytes = Base64.decode(payload)
    require(bytes.size > IV_SIZE_BYTES) { "Invalid encrypted payload length" }
    val iv = bytes.copyOfRange(0, IV_SIZE_BYTES)
    val ciphertext = bytes.copyOfRange(IV_SIZE_BYTES, bytes.size)
    val cipher = Cipher.getInstance(TRANSFORMATION)
    cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_LENGTH_BITS, iv))
    return cipher.doFinal(ciphertext).decodeToString()
  }
}
