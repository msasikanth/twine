// SPDX-License-Identifier: GPL-3.0
package dev.sasikanth.rss.reader.data.vault

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

internal const val MAX_OBJECT = 8 * 1024 * 1024
private const val MAX_CLEAR = 16 * 1024 * 1024
private val random = SecureRandom()

private fun randomBytes(size: Int) = ByteArray(size).also(random::nextBytes)

internal fun randomId() = randomBytes(16).joinToString("") { "%02x".format(it) }

internal class VaultError(val reason: String, val cooldown: Long = 0) : Exception(reason)

internal fun InputStream.limited(limit: Int): ByteArray {
  val buffer = ByteArray(16384)
  val result = ByteArrayOutputStream()
  while (true) {
    val n = read(buffer)
    if (n < 0) return result.toByteArray()
    if (result.size() + n > limit) throw VaultError("Sync data exceeds the size limit.")
    result.write(buffer, 0, n)
  }
}

internal class VaultCipher(code: String) {
  val id: String
  private val key: SecretKeySpec

  init {
    if (!Regex("tw1-[a-f0-9]{32}-[a-zA-Z0-9_-]{43}").matches(code))
      throw VaultError("Check your recovery code.")
    id = code.substring(4, 36)
    val raw = Base64.getUrlDecoder().decode(code.substring(37))
    if (encode(raw) != code.substring(37)) throw VaultError("Invalid recovery code.")
    key = SecretKeySpec(raw, "AES")
    raw.fill(0)
  }

  private fun cipher(mode: Int, nonce: ByteArray, name: String): Cipher =
    Cipher.getInstance("AES/GCM/NoPadding").apply {
      init(mode, key, GCMParameterSpec(128, nonce))
      updateAAD("twine/v1/$id/$name".encodeToByteArray())
    }

  fun seal(name: String, text: String): ByteArray {
    val plain = text.encodeToByteArray()
    if (plain.size > MAX_CLEAR) throw VaultError("Partition too large to sync.")
    val packed = ByteArrayOutputStream()
    GZIPOutputStream(packed).use { it.write(plain) }
    val nonce = randomBytes(12)
    if (packed.size() + 28 > MAX_OBJECT) throw VaultError("Compressed partition too large.")
    return nonce + cipher(Cipher.ENCRYPT_MODE, nonce, name).doFinal(packed.toByteArray())
  }

  fun open(name: String, data: ByteArray): String {
    if (data.size !in 28..MAX_OBJECT) throw VaultError("Invalid encrypted object size.")
    val packed =
      try {
        cipher(Cipher.DECRYPT_MODE, data.copyOfRange(0, 12), name).doFinal(data, 12, data.size - 12)
      } catch (e: java.security.GeneralSecurityException) {
        throw VaultError("Authentication failed. Check the recovery code or damaged remote data.")
      }
    return GZIPInputStream(packed.inputStream())
      .use { it.limited(MAX_CLEAR) }
      .decodeToString(throwOnInvalidSequence = true)
  }

  companion object {
    private fun encode(bytes: ByteArray) =
      Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun generate() = "tw1-" + randomId() + "-" + encode(randomBytes(32))
  }
}
