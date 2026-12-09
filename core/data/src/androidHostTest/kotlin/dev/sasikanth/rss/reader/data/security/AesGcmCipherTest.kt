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

import java.security.GeneralSecurityException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlin.io.encoding.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals

class AesGcmCipherTest {

  private fun generateKey(): SecretKey {
    return KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
  }

  @Test
  fun encryptAndDecryptRoundTrip() {
    val key = generateKey()
    val plaintext = "Basic YWxpY2U6cEBzczp3b3JkIeKckw=="

    val encrypted = AesGcmCipher.encrypt(plaintext, key)
    val decrypted = AesGcmCipher.decrypt(encrypted, key)

    assertNotEquals(plaintext, encrypted)
    assertEquals(plaintext, decrypted)
  }

  @Test
  fun encryptProducesRandomizedCiphertextForSamePlaintext() {
    val key = generateKey()
    val plaintext = "my-api-key-123"

    val first = AesGcmCipher.encrypt(plaintext, key)
    val second = AesGcmCipher.encrypt(plaintext, key)

    assertNotEquals(first, second)
    assertEquals(plaintext, AesGcmCipher.decrypt(first, key))
    assertEquals(plaintext, AesGcmCipher.decrypt(second, key))
  }

  @Test
  fun decryptRejectsTamperedCiphertext() {
    val key = generateKey()
    val encrypted = AesGcmCipher.encrypt("secret-token", key)
    val bytes = Base64.decode(encrypted)
    bytes[bytes.lastIndex] = (bytes.last().toInt() xor 0xFF).toByte()
    val tampered = Base64.encode(bytes)

    assertFailsWith<GeneralSecurityException> { AesGcmCipher.decrypt(tampered, key) }
  }
}
