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

package dev.sasikanth.rss.reader.notifications

import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import com.sun.jna.Structure
import java.awt.Desktop
import java.awt.GraphicsEnvironment
import java.awt.Toolkit
import java.net.URI
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

internal object MacOsUserNotificationCenter {

  private const val USER_NOTIFICATIONS_FRAMEWORK =
    "/System/Library/Frameworks/UserNotifications.framework/UserNotifications"
  private const val NOTIFICATION_SETTINGS_URI_MACOS_13_PLUS =
    "x-apple.systempreferences:com.apple.Notifications-Settings.extension"
  private const val NOTIFICATION_SETTINGS_URI_LEGACY =
    "x-apple.systempreferences:com.apple.preference.notifications"
  private const val DEFAULT_ACTION_IDENTIFIER = "com.apple.UNNotificationDefaultActionIdentifier"
  private const val DELEGATE_CLASS_NAME = "TwineUserNotificationCenterDelegate"

  // UNAuthorizationOptionBadge | UNAuthorizationOptionSound | UNAuthorizationOptionAlert
  private const val AUTH_OPTIONS_BADGE_SOUND_ALERT = 0x07L

  // UNNotificationPresentationOptionSound | List | Banner
  private const val PRESENTATION_OPTIONS = (1L shl 1) or (1L shl 3) or (1L shl 4)

  private const val AUTH_STATUS_NOT_DETERMINED = 0L
  private const val AUTH_STATUS_DENIED = 1L
  private const val AUTH_STATUS_AUTHORIZED = 2L
  private const val AUTH_STATUS_PROVISIONAL = 3L

  // BLOCK_IS_GLOBAL flag for _NSConcreteGlobalBlock literals.
  private const val BLOCK_IS_GLOBAL = 1 shl 28
  private const val PERMISSION_TIMEOUT_MS = 60_000L

  private val delegateLock = Any()
  @Volatile private var delegateRegistered = false
  private val nextBlockId = AtomicLong(1L)
  private val retainedBlocks = ConcurrentHashMap<Long, Any>()
  @Volatile private var retainedDelegateInstance: Pointer? = null

  private val willPresentCallback: WillPresentCallback =
    object : WillPresentCallback {
      override fun invoke(
        self: Pointer,
        cmd: Pointer,
        center: Pointer,
        notification: Pointer,
        completionHandler: Pointer,
      ) {
        val invokePtr = completionHandler.getPointer(2L * Native.POINTER_SIZE)
        Function.getFunction(invokePtr).invokeVoid(arrayOf(completionHandler, PRESENTATION_OPTIONS))
      }
    }

  private val didReceiveResponseCallback: DidReceiveResponseCallback =
    object : DidReceiveResponseCallback {
      override fun invoke(
        self: Pointer,
        cmd: Pointer,
        center: Pointer,
        response: Pointer,
        completionHandler: Pointer,
      ) {
        val shouldHandleClick =
          runCatching {
              withAutoreleasePool {
                val actionIdPtr =
                  objcRuntime.objc_msgSend(response, sel("actionIdentifier"))
                    ?: return@withAutoreleasePool true
                if (actionIdPtr == Pointer.NULL) return@withAutoreleasePool true
                val utf8 =
                  objcRuntime.objc_msgSend(actionIdPtr, sel("UTF8String"))
                    ?: return@withAutoreleasePool true
                if (utf8 == Pointer.NULL) return@withAutoreleasePool true
                utf8.getString(0, "UTF-8") == DEFAULT_ACTION_IDENTIFIER
              }
            }
            .getOrDefault(true)
        if (shouldHandleClick) {
          runCatching { DesktopNotificationBridge.onNotificationClicked?.invoke() }
        }
        val invokePtr = completionHandler.getPointer(2L * Native.POINTER_SIZE)
        Function.getFunction(invokePtr).invokeVoid(arrayOf(completionHandler))
      }
    }

  private val objcRuntime: ObjCRuntime by lazy {
    Toolkit.getDefaultToolkit()
    Native.load("objc", ObjCRuntime::class.java)
  }

  private val objcMsgSendLong: ObjCMsgSendLong by lazy {
    Toolkit.getDefaultToolkit()
    Native.load("objc", ObjCMsgSendLong::class.java)
  }

  private val nsConcreteGlobalBlock: Pointer by lazy {
    NativeLibrary.getInstance("System").getGlobalVariableAddress("_NSConcreteGlobalBlock")
  }

  private val availability: Boolean by lazy {
    val isMac = System.getProperty("os.name").orEmpty().startsWith("Mac")
    if (!isMac || GraphicsEnvironment.isHeadless()) return@lazy false
    if (System.getProperty("jpackage.app-path") == null) return@lazy false

    runCatching {
        withAutoreleasePool {
          val bundleCls = objcRuntime.objc_getClass("NSBundle") ?: return@withAutoreleasePool false
          val mainBundle =
            objcRuntime.objc_msgSend(bundleCls, sel("mainBundle"))
              ?: return@withAutoreleasePool false
          // UNUserNotificationCenter raises an uncatchable NSInternalInconsistencyException
          // when the host process has no .app bundle proxy (e.g. unpackaged dev runs where the
          // JDK binary itself may still expose a non-null bundleIdentifier).
          val bundlePathPtr =
            objcRuntime.objc_msgSend(mainBundle, sel("bundlePath"))
              ?: return@withAutoreleasePool false
          if (bundlePathPtr == Pointer.NULL) return@withAutoreleasePool false
          val bundlePathUtf8 =
            objcRuntime.objc_msgSend(bundlePathPtr, sel("UTF8String"))
              ?: return@withAutoreleasePool false
          if (bundlePathUtf8 == Pointer.NULL) return@withAutoreleasePool false
          val bundlePath = bundlePathUtf8.getString(0, "UTF-8")
          if (!bundlePath.endsWith(".app")) return@withAutoreleasePool false

          val bundleId =
            objcRuntime.objc_msgSend(mainBundle, sel("bundleIdentifier"))
              ?: return@withAutoreleasePool false
          if (bundleId == Pointer.NULL) return@withAutoreleasePool false

          NativeLibrary.getInstance(USER_NOTIFICATIONS_FRAMEWORK)
          objcRuntime.objc_getClass("UNUserNotificationCenter") != null
        }
      }
      .getOrDefault(false)
  }

  fun isAvailable(): Boolean = availability

  fun registerDelegateIfAvailable() {
    if (!isAvailable()) return
    runCatching { withAutoreleasePool { currentNotificationCenter() } }
  }

  suspend fun requestPermission(): Boolean {
    if (!isAvailable()) return true

    val status =
      withTimeoutOrNull(PERMISSION_TIMEOUT_MS) { getAuthorizationStatus() } ?: return false

    return when (status) {
      AUTH_STATUS_AUTHORIZED,
      AUTH_STATUS_PROVISIONAL -> true
      AUTH_STATUS_DENIED -> {
        openSettings()
        false
      }
      AUTH_STATUS_NOT_DETERMINED -> {
        withTimeoutOrNull(PERMISSION_TIMEOUT_MS) { requestAuthorization() } ?: false
      }
      else -> false
    }
  }

  fun show(title: String, content: String, notificationId: Int, groupId: String?) {
    if (!isAvailable()) return

    runCatching {
      withAutoreleasePool {
        val center = currentNotificationCenter() ?: return@withAutoreleasePool
        val mutableContent =
          objcRuntime.objc_msgSend(
            objcRuntime.objc_msgSend(cls("UNMutableNotificationContent"), sel("alloc"))
              ?: return@withAutoreleasePool,
            sel("init"),
          ) ?: return@withAutoreleasePool

        try {
          nsString(title)?.let { objcRuntime.objc_msgSend(mutableContent, sel("setTitle:"), it) }
          nsString(content)?.let { objcRuntime.objc_msgSend(mutableContent, sel("setBody:"), it) }
          val defaultSound =
            objcRuntime.objc_msgSend(cls("UNNotificationSound"), sel("defaultSound"))
          if (defaultSound != null) {
            objcRuntime.objc_msgSend(mutableContent, sel("setSound:"), defaultSound)
          }
          if (groupId != null) {
            nsString(groupId)?.let {
              objcRuntime.objc_msgSend(mutableContent, sel("setThreadIdentifier:"), it)
            }
          }

          val identifier = nsString("twine-$notificationId") ?: return@withAutoreleasePool
          val request =
            objcRuntime.objc_msgSend(
              cls("UNNotificationRequest"),
              sel("requestWithIdentifier:content:trigger:"),
              identifier,
              mutableContent,
              null,
            ) ?: return@withAutoreleasePool

          objcRuntime.objc_msgSend(
            center,
            sel("addNotificationRequest:withCompletionHandler:"),
            request,
            null,
          )
        } finally {
          objcRuntime.objc_msgSend(mutableContent, sel("release"))
        }
      }
    }
  }

  internal fun notificationSettingsUri(
    osVersion: String = System.getProperty("os.version").orEmpty()
  ): String {
    val major = osVersion.substringBefore('.').toIntOrNull()
    return if (major == null || major >= 13) {
      NOTIFICATION_SETTINGS_URI_MACOS_13_PLUS
    } else {
      NOTIFICATION_SETTINGS_URI_LEGACY
    }
  }

  fun openSettings() {
    runCatching { Desktop.getDesktop().browse(URI(notificationSettingsUri())) }
  }

  private suspend fun getAuthorizationStatus(): Long = suspendCancellableCoroutine { continuation ->
    val blockId = nextBlockId.getAndIncrement()
    val callback =
      object : SettingsCompletionCallback {
        override fun invoke(block: Pointer, settings: Pointer?) {
          retainedBlocks.remove(blockId)
          val status =
            if (settings == null || settings == Pointer.NULL) {
              AUTH_STATUS_NOT_DETERMINED
            } else {
              runCatching {
                  withAutoreleasePool {
                    objcMsgSendLong.objc_msgSend(settings, sel("authorizationStatus"))
                  }
                }
                .getOrDefault(AUTH_STATUS_NOT_DETERMINED)
            }
          if (continuation.isActive) {
            continuation.resume(status)
          }
        }
      }

    val holder = createGlobalBlock(callback)
    retainedBlocks[blockId] = holder

    val started =
      runCatching {
          withAutoreleasePool {
            val center = currentNotificationCenter() ?: return@withAutoreleasePool false
            objcRuntime.objc_msgSend(
              center,
              sel("getNotificationSettingsWithCompletionHandler:"),
              holder.literal.pointer,
            )
            true
          }
        }
        .getOrDefault(false)

    if (!started) {
      retainedBlocks.remove(blockId)
      if (continuation.isActive) {
        continuation.resume(AUTH_STATUS_NOT_DETERMINED)
      }
    }
  }

  private suspend fun requestAuthorization(): Boolean =
    suspendCancellableCoroutine { continuation ->
      val blockId = nextBlockId.getAndIncrement()
      val callback =
        object : AuthCompletionCallback {
          override fun invoke(block: Pointer, granted: Byte, error: Pointer?) {
            retainedBlocks.remove(blockId)
            if (continuation.isActive) {
              continuation.resume(granted != 0.toByte())
            }
          }
        }

      val holder = createGlobalBlock(callback)
      retainedBlocks[blockId] = holder

      val started =
        runCatching {
            withAutoreleasePool {
              val center = currentNotificationCenter() ?: return@withAutoreleasePool false
              objcRuntime.objc_msgSend(
                center,
                sel("requestAuthorizationWithOptions:completionHandler:"),
                AUTH_OPTIONS_BADGE_SOUND_ALERT,
                holder.literal.pointer,
              )
              true
            }
          }
          .getOrDefault(false)

      if (!started) {
        retainedBlocks.remove(blockId)
        if (continuation.isActive) {
          continuation.resume(false)
        }
      }
    }

  private fun currentNotificationCenter(): Pointer? {
    val center =
      objcRuntime.objc_msgSend(cls("UNUserNotificationCenter"), sel("currentNotificationCenter"))
        ?: return null
    ensureDelegateRegistered(center)
    return center
  }

  private fun ensureDelegateRegistered(center: Pointer) {
    if (delegateRegistered) return

    synchronized(delegateLock) {
      if (delegateRegistered) return

      val registered =
        runCatching {
            val existingClass = objcRuntime.objc_getClass(DELEGATE_CLASS_NAME)
            val delegateClass =
              existingClass
                ?: run {
                  val nsObject = cls("NSObject")
                  val allocated =
                    objcRuntime.objc_allocateClassPair(nsObject, DELEGATE_CLASS_NAME, 0L)
                      ?: return@runCatching false
                  objcRuntime.objc_getProtocol("UNUserNotificationCenterDelegate")?.let { protocol
                    ->
                    objcRuntime.class_addProtocol(allocated, protocol)
                  }
                  objcRuntime.class_addMethod(
                    allocated,
                    sel("userNotificationCenter:willPresentNotification:withCompletionHandler:"),
                    willPresentCallback,
                    "v@:@@?",
                  )
                  objcRuntime.class_addMethod(
                    allocated,
                    sel(
                      "userNotificationCenter:didReceiveNotificationResponse:withCompletionHandler:"
                    ),
                    didReceiveResponseCallback,
                    "v@:@@?",
                  )
                  objcRuntime.objc_registerClassPair(allocated)
                  allocated
                }

            val instance =
              objcRuntime.objc_msgSend(
                objcRuntime.objc_msgSend(delegateClass, sel("alloc")) ?: return@runCatching false,
                sel("init"),
              ) ?: return@runCatching false

            retainedDelegateInstance = instance
            objcRuntime.objc_msgSend(center, sel("setDelegate:"), instance)
            true
          }
          .getOrDefault(false)

      if (registered) {
        delegateRegistered = true
      }
    }
  }

  private fun createGlobalBlock(callback: Callback): BlockHolder {
    val descriptor =
      BlockDescriptor().apply {
        reserved = 0L
        size = Native.getNativeSize(BlockLiteral::class.java).toLong()
        write()
      }
    val literal =
      BlockLiteral().apply {
        isa = nsConcreteGlobalBlock
        flags = BLOCK_IS_GLOBAL
        reserved = 0
        invoke = callback
        this.descriptor = descriptor.pointer
        write()
      }
    return BlockHolder(callback, descriptor, literal)
  }

  private fun nsString(value: String): Pointer? =
    objcRuntime.objc_msgSend(
      cls("NSString"),
      sel("stringWithUTF8String:"),
      value.encodeToByteArray() + 0.toByte(),
    )

  private fun <T> withAutoreleasePool(block: () -> T): T {
    val pool = objcRuntime.objc_autoreleasePoolPush()
    try {
      return block()
    } finally {
      objcRuntime.objc_autoreleasePoolPop(pool)
    }
  }

  private fun cls(name: String): Pointer =
    requireNotNull(objcRuntime.objc_getClass(name)) { "Objective-C class $name is not loaded" }

  private fun sel(name: String): Pointer = objcRuntime.sel_registerName(name)

  private class BlockHolder(
    @Suppress("unused") val callback: Callback,
    @Suppress("unused") val descriptor: BlockDescriptor,
    val literal: BlockLiteral,
  )

  @Structure.FieldOrder("reserved", "size")
  class BlockDescriptor : Structure() {
    @JvmField var reserved: Long = 0L
    @JvmField var size: Long = 0L
  }

  @Structure.FieldOrder("isa", "flags", "reserved", "invoke", "descriptor")
  class BlockLiteral : Structure() {
    @JvmField var isa: Pointer? = null
    @JvmField var flags: Int = 0
    @JvmField var reserved: Int = 0
    @JvmField var invoke: Callback? = null
    @JvmField var descriptor: Pointer? = null
  }

  interface SettingsCompletionCallback : Callback {
    fun invoke(block: Pointer, settings: Pointer?)
  }

  interface AuthCompletionCallback : Callback {
    fun invoke(block: Pointer, granted: Byte, error: Pointer?)
  }

  interface WillPresentCallback : Callback {
    fun invoke(
      self: Pointer,
      cmd: Pointer,
      center: Pointer,
      notification: Pointer,
      completionHandler: Pointer,
    )
  }

  interface DidReceiveResponseCallback : Callback {
    fun invoke(
      self: Pointer,
      cmd: Pointer,
      center: Pointer,
      response: Pointer,
      completionHandler: Pointer,
    )
  }

  private interface ObjCRuntime : Library {
    fun objc_getClass(name: String): Pointer?

    fun objc_getProtocol(name: String): Pointer?

    fun objc_allocateClassPair(superclass: Pointer, name: String, extraBytes: Long): Pointer?

    fun objc_registerClassPair(cls: Pointer)

    fun class_addProtocol(cls: Pointer, protocol: Pointer): Byte

    fun class_addMethod(cls: Pointer, name: Pointer, imp: Callback, types: String): Byte

    fun sel_registerName(name: String): Pointer

    fun objc_autoreleasePoolPush(): Pointer

    fun objc_autoreleasePoolPop(pool: Pointer)

    fun objc_msgSend(receiver: Pointer, selector: Pointer): Pointer?

    fun objc_msgSend(receiver: Pointer, selector: Pointer, arg: Pointer?): Pointer?

    fun objc_msgSend(receiver: Pointer, selector: Pointer, arg1: Pointer, arg2: Pointer?): Pointer?

    fun objc_msgSend(
      receiver: Pointer,
      selector: Pointer,
      options: Long,
      handler: Pointer,
    ): Pointer?

    fun objc_msgSend(receiver: Pointer, selector: Pointer, cString: ByteArray): Pointer?

    fun objc_msgSend(
      receiver: Pointer,
      selector: Pointer,
      identifier: Pointer,
      content: Pointer,
      trigger: Pointer?,
    ): Pointer?
  }

  private interface ObjCMsgSendLong : Library {
    fun objc_msgSend(receiver: Pointer, selector: Pointer): Long
  }
}
