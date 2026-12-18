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

import co.touchlab.kermit.Logger
import com.sun.jna.Pointer
import dev.sasikanth.rss.reader.di.scopes.ActivityScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import java.io.File
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

/**
 * macOS has no alternate icon API, so the selected icon is applied in two places:
 * - The running Dock tile, which resets on quit and is reapplied by [restoreIcon] on launch.
 * - The app bundle's custom icon, used by Finder, Launchpad and the Dock while the app isn't
 *   running. Only possible outside the App Sandbox and when the bundle is writable, so the App
 *   Store build relies on the Dock tile alone.
 */
@Inject
@ActivityScope
class JvmAppIconManager(private val dispatchersProvider: DispatchersProvider) : AppIconManager {

  private val mutex = Mutex()

  override val isSupported: Boolean = System.getProperty("os.name").orEmpty().startsWith("Mac")

  override suspend fun setIcon(icon: AppIcon): Boolean {
    if (!isSupported) return false

    return runOnAppKit {
      val image = if (icon == AppIcon.Default) null else loadImage(icon) ?: return@runOnAppKit false
      try {
        writableAppBundle()?.let { bundle -> updateBundleIcon(bundle, image) }
        MacOsAppKit.setApplicationIconImage(image)
        true
      } finally {
        image?.let(MacOsAppKit::release)
      }
    } ?: false
  }

  override suspend fun restoreIcon(icon: AppIcon) {
    if (!isSupported) return

    runOnAppKit {
      val bundle = writableAppBundle()
      val hasCustomBundleIcon = bundle != null && File(bundle, CUSTOM_ICON_FILE_NAME).exists()

      if (icon == AppIcon.Default) {
        if (bundle != null && hasCustomBundleIcon) updateBundleIcon(bundle, null)
        return@runOnAppKit
      }

      val image = loadImage(icon) ?: return@runOnAppKit
      try {
        MacOsAppKit.setApplicationIconImage(image)
        // Replacing the app with an update drops the custom icon, so put it back.
        if (bundle != null && !hasCustomBundleIcon) updateBundleIcon(bundle, image)
      } finally {
        MacOsAppKit.release(image)
      }
    }
  }

  private suspend fun <T> runOnAppKit(block: () -> T): T? =
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        try {
          MacOsAppKit.withAutoreleasePool(block)
        } catch (e: Throwable) {
          Logger.e(e) { "Failed to update macOS app icon" }
          null
        }
      }
    }

  private fun loadImage(icon: AppIcon) =
    javaClass
      .getResourceAsStream("/app_icons/macos/${icon.name}.png")
      ?.use { it.readBytes() }
      ?.let(MacOsAppKit::createImage)
      .also { if (it == null) Logger.e { "Missing macOS app icon for ${icon.name}" } }

  private fun updateBundleIcon(bundle: File, image: Pointer?) {
    if (!MacOsAppKit.setWorkspaceIcon(image, bundle.absolutePath)) {
      Logger.w { "Failed to update the app bundle icon at ${bundle.absolutePath}" }
    }
  }

  private fun writableAppBundle(): File? {
    if (System.getenv("APP_SANDBOX_CONTAINER_ID") != null) return null

    // Points at Twine.app/Contents/MacOS/Twine when launched from a packaged app.
    val executable = System.getProperty("jpackage.app-path") ?: return null
    val bundle = File(executable).parentFile?.parentFile?.parentFile ?: return null
    return bundle.takeIf { it.extension == "app" && it.canWrite() }
  }

  private companion object {
    // Created by NSWorkspace inside the bundle when a custom icon is set.
    const val CUSTOM_ICON_FILE_NAME = "Icon\r"
  }
}
