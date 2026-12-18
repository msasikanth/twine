/*
 * Copyright 2026 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 */

package dev.sasikanth.rss.reader.app

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import java.awt.Toolkit

/**
 * Minimal Objective-C bridge to the AppKit APIs used for alternate app icons:
 * `NSApplication.applicationIconImage` for the running Dock tile and
 * `NSWorkspace.setIcon(_:forFile:options:)` for the icon stored on the app bundle.
 */
internal object MacOsAppKit {

  private val runtime: ObjCRuntime by lazy {
    // AWT links AppKit, so initialising the toolkit first guarantees the AppKit classes are
    // registered and that NSApp is AWT's own NSApplication subclass.
    Toolkit.getDefaultToolkit()
    Native.load("objc", ObjCRuntime::class.java)
  }

  fun <T> withAutoreleasePool(block: () -> T): T {
    val pool = runtime.objc_autoreleasePoolPush()
    try {
      return block()
    } finally {
      runtime.objc_autoreleasePoolPop(pool)
    }
  }

  /** Returns a retained `NSImage`, which must be passed to [release]. */
  fun createImage(bytes: ByteArray): Pointer? {
    val data =
      runtime.objc_msgSend(cls("NSData"), sel("dataWithBytes:length:"), bytes, bytes.size.toLong())
        ?: return null
    val image = runtime.objc_msgSend(cls("NSImage"), sel("alloc")) ?: return null
    return runtime.objc_msgSend(image, sel("initWithData:"), data)
  }

  fun release(obj: Pointer) {
    runtime.objc_msgSend(obj, sel("release"))
  }

  /** Passing `null` restores the icon from the app bundle. */
  fun setApplicationIconImage(image: Pointer?) {
    val application = runtime.objc_msgSend(cls("NSApplication"), sel("sharedApplication")) ?: return
    runtime.objc_msgSend(
      application,
      sel("performSelectorOnMainThread:withObject:waitUntilDone:"),
      sel("setApplicationIconImage:"),
      image,
      0,
    )
  }

  /** Passing `null` removes the custom icon from [path]. */
  fun setWorkspaceIcon(image: Pointer?, path: String): Boolean {
    val workspace = runtime.objc_msgSend(cls("NSWorkspace"), sel("sharedWorkspace")) ?: return false
    val nsPath =
      runtime.objc_msgSend(
        cls("NSString"),
        sel("stringWithUTF8String:"),
        path.encodeToByteArray() + 0.toByte(),
      ) ?: return false
    val result = runtime.objc_msgSend(workspace, sel("setIcon:forFile:options:"), image, nsPath, 0L)
    return result != 0.toByte()
  }

  private fun cls(name: String): Pointer =
    requireNotNull(runtime.objc_getClass(name)) { "Objective-C class $name is not loaded" }

  private fun sel(name: String): Pointer = runtime.sel_registerName(name)

  // objc_msgSend must be called with the exact, non-variadic signature of each method, so every
  // shape used above gets its own overload.
  private interface ObjCRuntime : Library {
    fun objc_getClass(name: String): Pointer?

    fun sel_registerName(name: String): Pointer

    fun objc_autoreleasePoolPush(): Pointer

    fun objc_autoreleasePoolPop(pool: Pointer)

    fun objc_msgSend(receiver: Pointer, selector: Pointer): Pointer?

    fun objc_msgSend(receiver: Pointer, selector: Pointer, arg: Pointer?): Pointer?

    fun objc_msgSend(receiver: Pointer, selector: Pointer, cString: ByteArray): Pointer?

    fun objc_msgSend(receiver: Pointer, selector: Pointer, bytes: ByteArray, length: Long): Pointer?

    fun objc_msgSend(
      receiver: Pointer,
      selector: Pointer,
      aSelector: Pointer,
      arg: Pointer?,
      wait: Byte,
    ): Pointer?

    fun objc_msgSend(
      receiver: Pointer,
      selector: Pointer,
      image: Pointer?,
      path: Pointer,
      options: Long,
    ): Byte
  }
}
