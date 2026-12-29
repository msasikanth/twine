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
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.ptr.PointerByReference
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class MacOsKeychainStorage(
  private val dispatchersProvider: DispatchersProvider,
  private val serviceName: String = DEFAULT_SERVICE_NAME,
) : SecureStorage {

  private val mutex = Mutex()
  private var useDataProtectionKeychain: Boolean =
    MacOsSecurityBindings.kSecUseDataProtectionKeychain != null

  override suspend fun get(key: String): String? =
    withContext(dispatchersProvider.io) { mutex.withLock { getInternal(key) } }

  override suspend fun put(key: String, value: String) {
    withContext(dispatchersProvider.io) { mutex.withLock { putInternal(key, value) } }
  }

  override suspend fun delete(key: String) {
    withContext(dispatchersProvider.io) { mutex.withLock { deleteInternal(key) } }
  }

  private fun getInternal(key: String): String? {
    var status = tryGet(key, useDataProtectionKeychain)
    if (useDataProtectionKeychain) {
      when (status.first) {
        ERR_SEC_MISSING_ENTITLEMENT -> {
          useDataProtectionKeychain = false
          status = tryGet(key, false)
        }
        ERR_SEC_ITEM_NOT_FOUND -> {
          status = tryGet(key, false)
        }
      }
    }

    return when (status.first) {
      ERR_SEC_SUCCESS -> status.second
      ERR_SEC_ITEM_NOT_FOUND -> null
      else -> {
        Logger.e { "macOS Keychain read failed with OSStatus=${status.first} for key=$key" }
        null
      }
    }
  }

  private fun tryGet(key: String, dataProtection: Boolean): Pair<Int, String?> {
    val resources = mutableListOf<Pointer>()
    val query = createBaseQuery(key, dataProtection, resources)
    val resultRef = PointerByReference()
    return try {
      CoreFoundation.CFDictionarySetValue(
        query,
        MacOsSecurityBindings.kSecReturnData,
        MacOsSecurityBindings.kCFBooleanTrue,
      )
      CoreFoundation.CFDictionarySetValue(
        query,
        MacOsSecurityBindings.kSecMatchLimit,
        MacOsSecurityBindings.kSecMatchLimitOne,
      )

      val status = Security.SecItemCopyMatching(query, resultRef)
      if (status == ERR_SEC_SUCCESS) {
        val dataRef = resultRef.value
        if (dataRef != null) {
          resources.add(dataRef)
          val length = CoreFoundation.CFDataGetLength(dataRef).toInt()
          val bytes =
            if (length == 0) {
              ByteArray(0)
            } else {
              CoreFoundation.CFDataGetBytePtr(dataRef).getByteArray(0, length)
            }
          status to bytes.decodeToString()
        } else {
          status to null
        }
      } else {
        status to null
      }
    } finally {
      CoreFoundation.CFRelease(query)
      resources.forEach { CoreFoundation.CFRelease(it) }
    }
  }

  private fun putInternal(key: String, value: String) {
    deleteInternal(key)

    var status = tryPut(key, value, useDataProtectionKeychain)
    if (status == ERR_SEC_MISSING_ENTITLEMENT && useDataProtectionKeychain) {
      useDataProtectionKeychain = false
      deleteInternal(key)
      status = tryPut(key, value, false)
    }

    if (status != ERR_SEC_SUCCESS) {
      throw IllegalStateException("Failed to save item to macOS Keychain (OSStatus=$status)")
    }
  }

  private fun tryPut(key: String, value: String, dataProtection: Boolean): Int {
    val resources = mutableListOf<Pointer>()
    val query = createBaseQuery(key, dataProtection, resources)
    return try {
      val bytes = value.encodeToByteArray()
      val dataRef =
        requireNotNull(CoreFoundation.CFDataCreate(null, bytes, bytes.size.toLong())).also {
          resources.add(it)
        }
      CoreFoundation.CFDictionarySetValue(query, MacOsSecurityBindings.kSecValueData, dataRef)
      Security.SecItemAdd(query, null)
    } finally {
      CoreFoundation.CFRelease(query)
      resources.forEach { CoreFoundation.CFRelease(it) }
    }
  }

  private fun deleteInternal(key: String) {
    var status = tryDelete(key, useDataProtectionKeychain)
    if (useDataProtectionKeychain) {
      when (status) {
        ERR_SEC_MISSING_ENTITLEMENT -> {
          useDataProtectionKeychain = false
          status = tryDelete(key, false)
        }
        ERR_SEC_ITEM_NOT_FOUND -> {
          status = tryDelete(key, false)
        }
        ERR_SEC_SUCCESS -> {
          tryDelete(key, false)
        }
      }
    }

    if (status != ERR_SEC_SUCCESS && status != ERR_SEC_ITEM_NOT_FOUND) {
      Logger.e { "macOS Keychain delete failed with OSStatus=$status for key=$key" }
    }
  }

  private fun tryDelete(key: String, dataProtection: Boolean): Int {
    val resources = mutableListOf<Pointer>()
    val query = createBaseQuery(key, dataProtection, resources)
    return try {
      Security.SecItemDelete(query)
    } finally {
      CoreFoundation.CFRelease(query)
      resources.forEach { CoreFoundation.CFRelease(it) }
    }
  }

  private fun createBaseQuery(
    key: String,
    dataProtection: Boolean,
    resources: MutableList<Pointer>,
  ): Pointer {
    val query =
      requireNotNull(
        CoreFoundation.CFDictionaryCreateMutable(
          null,
          0,
          MacOsSecurityBindings.kCFTypeDictionaryKeyCallBacks,
          MacOsSecurityBindings.kCFTypeDictionaryValueCallBacks,
        )
      )
    val serviceRef = cfString(serviceName, resources)
    val accountRef = cfString(key, resources)

    CoreFoundation.CFDictionarySetValue(
      query,
      MacOsSecurityBindings.kSecClass,
      MacOsSecurityBindings.kSecClassGenericPassword,
    )
    CoreFoundation.CFDictionarySetValue(query, MacOsSecurityBindings.kSecAttrService, serviceRef)
    CoreFoundation.CFDictionarySetValue(query, MacOsSecurityBindings.kSecAttrAccount, accountRef)
    if (dataProtection) {
      MacOsSecurityBindings.kSecUseDataProtectionKeychain?.let { attrKey ->
        CoreFoundation.CFDictionarySetValue(query, attrKey, MacOsSecurityBindings.kCFBooleanTrue)
      }
    }
    return query
  }

  private fun cfString(value: String, resources: MutableList<Pointer>): Pointer {
    val nullTerminatedUtf8 = value.encodeToByteArray() + 0.toByte()
    return requireNotNull(
        CoreFoundation.CFStringCreateWithCString(null, nullTerminatedUtf8, CF_STRING_ENCODING_UTF8)
      )
      .also { resources.add(it) }
  }

  private interface CoreFoundationLib : Library {
    fun CFDictionaryCreateMutable(
      allocator: Pointer?,
      capacity: Long,
      keyCallBacks: Pointer,
      valueCallBacks: Pointer,
    ): Pointer?

    fun CFDictionarySetValue(theDict: Pointer, key: Pointer, value: Pointer)

    fun CFStringCreateWithCString(allocator: Pointer?, cStr: ByteArray, encoding: Int): Pointer?

    fun CFDataCreate(allocator: Pointer?, bytes: ByteArray, length: Long): Pointer?

    fun CFDataGetLength(theData: Pointer): Long

    fun CFDataGetBytePtr(theData: Pointer): Pointer

    fun CFRelease(cf: Pointer)
  }

  private interface SecurityLib : Library {
    fun SecItemAdd(attributes: Pointer, result: PointerByReference?): Int

    fun SecItemCopyMatching(query: Pointer, result: PointerByReference): Int

    fun SecItemDelete(query: Pointer): Int
  }

  private object MacOsSecurityBindings {
    val cfLib: NativeLibrary = NativeLibrary.getInstance("CoreFoundation")
    val secLib: NativeLibrary = NativeLibrary.getInstance("Security")
    val coreFoundation: CoreFoundationLib =
      Native.load("CoreFoundation", CoreFoundationLib::class.java)
    val security: SecurityLib = Native.load("Security", SecurityLib::class.java)

    val kCFTypeDictionaryKeyCallBacks: Pointer =
      cfLib.getGlobalVariableAddress("kCFTypeDictionaryKeyCallBacks")
    val kCFTypeDictionaryValueCallBacks: Pointer =
      cfLib.getGlobalVariableAddress("kCFTypeDictionaryValueCallBacks")
    val kCFBooleanTrue: Pointer = cfLib.getGlobalVariableAddress("kCFBooleanTrue").getPointer(0)

    val kSecClass: Pointer = secLib.getGlobalVariableAddress("kSecClass").getPointer(0)
    val kSecClassGenericPassword: Pointer =
      secLib.getGlobalVariableAddress("kSecClassGenericPassword").getPointer(0)
    val kSecAttrService: Pointer = secLib.getGlobalVariableAddress("kSecAttrService").getPointer(0)
    val kSecAttrAccount: Pointer = secLib.getGlobalVariableAddress("kSecAttrAccount").getPointer(0)
    val kSecValueData: Pointer = secLib.getGlobalVariableAddress("kSecValueData").getPointer(0)
    val kSecReturnData: Pointer = secLib.getGlobalVariableAddress("kSecReturnData").getPointer(0)
    val kSecMatchLimit: Pointer = secLib.getGlobalVariableAddress("kSecMatchLimit").getPointer(0)
    val kSecMatchLimitOne: Pointer =
      secLib.getGlobalVariableAddress("kSecMatchLimitOne").getPointer(0)
    val kSecUseDataProtectionKeychain: Pointer? =
      runCatching { secLib.getGlobalVariableAddress("kSecUseDataProtectionKeychain").getPointer(0) }
        .getOrNull()
  }

  private val CoreFoundation: CoreFoundationLib
    get() = MacOsSecurityBindings.coreFoundation

  private val Security: SecurityLib
    get() = MacOsSecurityBindings.security

  companion object {
    const val DEFAULT_SERVICE_NAME = "dev.sasikanth.rss.reader.credentials"
    private const val CF_STRING_ENCODING_UTF8 = 0x08000100
    private const val ERR_SEC_SUCCESS = 0
    private const val ERR_SEC_ITEM_NOT_FOUND = -25300
    private const val ERR_SEC_MISSING_ENTITLEMENT = -34018
  }
}
