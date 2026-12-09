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

import co.touchlab.kermit.Logger
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRef
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.create
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecItemNotFound
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.posix.memcpy

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
internal class IosSecureStorage(
  private val dispatchersProvider: DispatchersProvider,
  private val serviceName: String = SERVICE_NAME,
) : SecureStorage {

  private val mutex = Mutex()

  override suspend fun get(key: String): String? =
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        val retainedRefs = mutableListOf<CFTypeRef>()
        val query = createBaseQuery(key, retainedRefs)
        try {
          CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
          CFDictionaryAddValue(query, kSecMatchLimit, kSecMatchLimitOne)

          memScoped {
            val result = alloc<CFTypeRefVar>()
            val status = SecItemCopyMatching(query, result.ptr)
            when (status) {
              errSecSuccess -> {
                val data = CFBridgingRelease(result.value) as? NSData
                data?.toByteArray()?.decodeToString()
              }
              errSecItemNotFound -> null
              else -> {
                Logger.e { "Keychain read failed with OSStatus=$status for key=$key" }
                null
              }
            }
          }
        } finally {
          CFRelease(query)
          retainedRefs.forEach { CFRelease(it) }
        }
      }
    }

  override suspend fun put(key: String, value: String) {
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        deleteInternal(key)

        val retainedRefs = mutableListOf<CFTypeRef>()
        val query = createBaseQuery(key, retainedRefs)
        try {
          val dataRef = retainObj(value.encodeToByteArray().toNSData(), retainedRefs)
          CFDictionaryAddValue(query, kSecValueData, dataRef)
          CFDictionaryAddValue(
            query,
            kSecAttrAccessible,
            kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly,
          )

          val status = SecItemAdd(query, null)
          if (status != errSecSuccess) {
            throw IllegalStateException("Failed to save item to Keychain (OSStatus=$status)")
          }
        } finally {
          CFRelease(query)
          retainedRefs.forEach { CFRelease(it) }
        }
      }
    }
  }

  override suspend fun delete(key: String) {
    withContext(dispatchersProvider.io) { mutex.withLock { deleteInternal(key) } }
  }

  private fun deleteInternal(key: String) {
    val retainedRefs = mutableListOf<CFTypeRef>()
    val query = createBaseQuery(key, retainedRefs)
    try {
      val status = SecItemDelete(query)
      if (status != errSecSuccess && status != errSecItemNotFound) {
        Logger.e { "Keychain delete failed with OSStatus=$status for key=$key" }
      }
    } finally {
      CFRelease(query)
      retainedRefs.forEach { CFRelease(it) }
    }
  }

  private fun createBaseQuery(
    key: String,
    retainedRefs: MutableList<CFTypeRef>,
  ): CFMutableDictionaryRef {
    val query =
      requireNotNull(
        CFDictionaryCreateMutable(
          null,
          0,
          kCFTypeDictionaryKeyCallBacks.ptr,
          kCFTypeDictionaryValueCallBacks.ptr,
        )
      )
    CFDictionaryAddValue(query, kSecClass, kSecClassGenericPassword)
    CFDictionaryAddValue(query, kSecAttrService, retainObj(serviceName, retainedRefs))
    CFDictionaryAddValue(query, kSecAttrAccount, retainObj(key, retainedRefs))
    return query
  }

  private fun retainObj(obj: Any, retainedRefs: MutableList<CFTypeRef>): CFTypeRef {
    return requireNotNull(CFBridgingRetain(obj)).also { retainedRefs.add(it) }
  }

  private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
      NSData.create(bytes = pinned.addressOf(0), length = size.toULong())
    }
  }

  private fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    if (size == 0) return ByteArray(0)
    return ByteArray(size).apply {
      usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, length) }
    }
  }

  private companion object {
    const val SERVICE_NAME = "dev.sasikanth.rss.reader.credentials"
  }
}
