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

package dev.sasikanth.rss.reader

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import dev.sasikanth.rss.reader.commands.AppCommandController
import dev.sasikanth.rss.reader.commands.LocalAppCommandController
import dev.sasikanth.rss.reader.di.ApplicationComponent
import dev.sasikanth.rss.reader.di.DesktopComponent
import dev.sasikanth.rss.reader.di.create
import dev.sasikanth.rss.reader.utils.DesktopWindowChrome
import dev.sasikanth.rss.reader.utils.ExternalUriHandler
import dev.sasikanth.rss.reader.utils.LocalShortcutDispatcher
import dev.sasikanth.rss.reader.utils.ShortcutDispatcher
import java.awt.Color
import java.awt.Desktop
import java.awt.Dimension
import java.awt.Image
import java.awt.color.ICC_ColorSpace
import java.awt.color.ICC_Profile
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.runBlocking

private val isMacOs: Boolean = System.getProperty("os.name").orEmpty().startsWith("Mac")

@OptIn(FlowPreview::class)
fun main() {
  if (isMacOs) {
    System.setProperty("apple.laf.useScreenMenuBar", "true")
    System.setProperty("apple.awt.application.name", "Twine")
  }
  useBundledJnaLibrary()
  useBundledFfmpegLibraries()
  useBundledSherpaOnnxLibraries()

  val applicationComponent = ApplicationComponent::class.create()
  val desktopComponent = DesktopComponent::class.create(applicationComponent)

  applicationComponent.initializers.forEach { it.initialize() }

  try {
    Desktop.getDesktop().setOpenURIHandler { event ->
      ExternalUriHandler.onNewUri(event.uri.toString())
    }
  } catch (e: UnsupportedOperationException) {
    println("setOpenURIHandler is unsupported")
  }

  val windowStateStore = WindowStateStore(applicationComponent.dataStore)
  val initialWindowState = runBlocking { windowStateStore.restore() }

  application {
    val shortcutDispatcher = remember { ShortcutDispatcher() }
    val commandController = remember { AppCommandController() }
    val windowState = remember { initialWindowState }

    LaunchedEffect(windowState) {
      snapshotFlow { if (windowState.isMinimized) null else windowStateStore.snapshot(windowState) }
        .filterNotNull()
        .debounce(500)
        .collect { snapshot -> windowStateStore.save(snapshot) }
    }

    Window(
      state = windowState,
      onCloseRequest = {
        if (!windowState.isMinimized) {
          runBlocking { windowStateStore.save(windowStateStore.snapshot(windowState)) }
        }
        exitApplication()
      },
      title = if (isMacOs) "" else "Twine",
      // Dispatched after the focused component has had the event, so text fields keep their
      // own input instead of losing single-letter keys to shortcuts.
      onKeyEvent = { shortcutDispatcher.dispatch(it) },
    ) {
      // macOS renders the transparent title bar with the window background; other
      // platforms ignore the client property.
      DisposableEffect(Unit) {
        window.iconImages = AppIcon.images
        window.minimumSize =
          Dimension(WindowStateStore.MIN_WIDTH.toInt(), WindowStateStore.MIN_HEIGHT.toInt())
        window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
        DesktopWindowChrome.listener = { argb -> window.background = windowBackgroundColor(argb) }
        onDispose { DesktopWindowChrome.listener = null }
      }

      if (isMacOs) {
        TwineMenuBar(commandController = commandController)
      }

      CompositionLocalProvider(
        LocalShortcutDispatcher provides shortcutDispatcher,
        LocalAppCommandController provides commandController,
      ) {
        desktopComponent.app(
          { /* Handle theme change if needed */ },
          { /* No-op on desktop */ },
          { /* No-op on desktop */ },
        )
      }
    }
  }
}

private fun useBundledJnaLibrary() {
  val resourcesDir = System.getProperty("compose.application.resources.dir") ?: return
  if (!File(resourcesDir, "libjnidispatch.dylib").exists()) return

  System.setProperty("jna.boot.library.path", resourcesDir)
  System.setProperty("jna.nounpack", "true")
}

private fun useBundledFfmpegLibraries() {
  val resourcesDir = System.getProperty("compose.application.resources.dir") ?: return
  if (!File(resourcesDir, "libjnijavacpp.dylib").exists()) return

  val existingLibraryPath = System.getProperty("java.library.path").orEmpty()
  val updatedLibraryPath =
    if (existingLibraryPath.isBlank()) resourcesDir
    else "$resourcesDir${File.pathSeparator}$existingLibraryPath"
  System.setProperty("java.library.path", updatedLibraryPath)
  System.setProperty("org.bytedeco.javacpp.pathsFirst", "true")
  System.setProperty("org.bytedeco.javacpp.cacheLibraries", "false")
}

private fun useBundledSherpaOnnxLibraries() {
  val resourcesDir = System.getProperty("compose.application.resources.dir") ?: return
  if (!File(resourcesDir, "libsherpa-onnx-jni.dylib").exists()) return

  System.setProperty("sherpa_onnx.native.path", resourcesDir)
}

private const val MACOS_GENERIC_RGB_PROFILE =
  "/System/Library/ColorSync/Profiles/Generic RGB Profile.icc"

// AWT on macOS constructs NSWindow.backgroundColor with colorWithCalibratedRed: (Generic RGB),
// while Compose/Skiko renders in sRGB.
private val macOsGenericRgbColorSpace: ICC_ColorSpace? by lazy {
  if (!isMacOs) {
    return@lazy null
  }
  runCatching { ICC_ColorSpace(ICC_Profile.getInstance(MACOS_GENERIC_RGB_PROFILE)) }.getOrNull()
}

private fun windowBackgroundColor(argb: Int): Color {
  val colorSpace = macOsGenericRgbColorSpace ?: return Color(argb, true)
  val alpha = (argb ushr 24) and 0xFF
  val r = ((argb ushr 16) and 0xFF) / 255f
  val g = ((argb ushr 8) and 0xFF) / 255f
  val b = (argb and 0xFF) / 255f
  val calibrated = colorSpace.fromRGB(floatArrayOf(r, g, b))
  return Color(
    (calibrated[0] * 255f).roundToInt().coerceIn(0, 255),
    (calibrated[1] * 255f).roundToInt().coerceIn(0, 255),
    (calibrated[2] * 255f).roundToInt().coerceIn(0, 255),
    alpha,
  )
}

private object AppIcon {

  // Windows requests separate icons for the title bar, taskbar and alt-tab switcher.
  // Supplying each size lets AWT pick an exact match instead of downscaling one large image.
  val images: List<BufferedImage> by lazy {
    val source = ImageIO.read(AppIcon::class.java.getResourceAsStream("/icon.png"))
    listOf(16, 24, 32, 48, 64, 128, 256).map { size ->
      BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB).apply {
        createGraphics().run {
          drawImage(source.getScaledInstance(size, size, Image.SCALE_SMOOTH), 0, 0, null)
          dispose()
        }
      }
    }
  }
}
