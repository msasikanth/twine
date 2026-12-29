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

package dev.sasikanth.rss.reader

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import dev.sasikanth.rss.reader.commands.AppCommand
import dev.sasikanth.rss.reader.commands.AppCommandController
import dev.sasikanth.rss.reader.commands.CommandSource
import dev.sasikanth.rss.reader.commands.LocalAppCommandController
import dev.sasikanth.rss.reader.commands.rememberAppMenuBarStrings
import dev.sasikanth.rss.reader.commands.rememberAppTrayStrings
import dev.sasikanth.rss.reader.di.ApplicationComponent
import dev.sasikanth.rss.reader.di.DesktopComponent
import dev.sasikanth.rss.reader.di.create
import dev.sasikanth.rss.reader.notifications.DesktopNotificationBridge
import dev.sasikanth.rss.reader.utils.DesktopWindowChrome
import dev.sasikanth.rss.reader.utils.ExternalUriHandler
import dev.sasikanth.rss.reader.utils.LocalShortcutDispatcher
import dev.sasikanth.rss.reader.utils.ShortcutDispatcher
import java.awt.Color
import java.awt.Desktop
import java.awt.Dimension
import java.awt.Image
import java.awt.SystemTray
import java.awt.Toolkit
import java.awt.TrayIcon
import java.awt.color.ICC_ColorSpace
import java.awt.color.ICC_Profile
import java.awt.desktop.AppReopenedListener
import java.awt.desktop.QuitHandler
import java.awt.desktop.SystemSleepEvent
import java.awt.desktop.SystemSleepListener
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.KeyEvent
import java.awt.image.BufferedImage
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.imageio.ImageIO
import javax.swing.JMenu
import javax.swing.JMenuBar
import javax.swing.JMenuItem
import javax.swing.KeyStroke
import javax.swing.SwingUtilities
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

private val isMacOs: Boolean = System.getProperty("os.name").orEmpty().startsWith("Mac")

@OptIn(FlowPreview::class)
fun main() {
  if (isMacOs) {
    System.setProperty("apple.laf.useScreenMenuBar", "true")
    System.setProperty("apple.awt.application.name", "Twine")
    System.setProperty("apple.awt.enableTemplateImages", "true")
  }
  useBundledJnaLibrary()
  useBundledFfmpegLibraries()
  useBundledSherpaOnnxLibraries()

  val applicationComponent = ApplicationComponent::class.create()
  val desktopComponent = DesktopComponent::class.create(applicationComponent)

  val showWindowRef = AtomicReference<(() -> Unit)?>(null)
  DesktopNotificationBridge.onNotificationClicked = { showWindowRef.get()?.invoke() }
  DesktopNotificationBridge.registerDelegate()

  runCatching {
    val desktop = Desktop.getDesktop()
    if (desktop.isSupported(Desktop.Action.APP_OPEN_URI)) {
      desktop.setOpenURIHandler { event ->
        showWindowRef.get()?.invoke()
        ExternalUriHandler.onNewUri(event.uri.toString())
      }
    }
  }

  applicationComponent.initializers.forEach { it.initialize() }

  val windowStateStore = WindowStateStore(applicationComponent.dataStore)
  val (initialWindowState, initialCloseToTray, initialShowUnreadBadge) =
    runBlocking {
      Triple(
        windowStateStore.restore(),
        applicationComponent.settingsRepository.closeToTray.first(),
        applicationComponent.settingsRepository.showUnreadBadge.first(),
      )
    }

  application {
    val appScope = rememberCoroutineScope()
    val shortcutDispatcher = remember { ShortcutDispatcher() }
    val commandController = remember { AppCommandController() }
    val windowState = remember { initialWindowState }
    val trayState = rememberTrayState()
    val isQuitting = remember { AtomicBoolean(false) }

    var isWindowVisible by remember { mutableStateOf(true) }
    var awtWindow by remember { mutableStateOf<ComposeWindow?>(null) }

    val closeToTray by
      applicationComponent.settingsRepository.closeToTray.collectAsState(initialCloseToTray)
    val showUnreadBadge by
      applicationComponent.settingsRepository.showUnreadBadge.collectAsState(initialShowUnreadBadge)
    val unreadCount by applicationComponent.postRepository.unreadPostsCount().collectAsState(0L)
    val recentUnreadPosts by
      applicationComponent.widgetDataRepository
        .unreadPosts(numberOfPosts = MAX_TRAY_UNREAD_POSTS)
        .collectAsState(emptyList())
    val syncState by applicationComponent.syncCoordinator.syncState.collectAsState()
    val playbackState by applicationComponent.audioPlayer.playbackState.collectAsState()

    val saveWindowStateBlocking = {
      if (!windowState.isMinimized) {
        runBlocking { windowStateStore.save(windowStateStore.snapshot(windowState)) }
      }
    }

    val saveWindowStateAsync = {
      if (!windowState.isMinimized) {
        val snapshot = windowStateStore.snapshot(windowState)
        appScope.launch { windowStateStore.save(snapshot) }
      }
    }

    val showWindow = {
      SwingUtilities.invokeLater {
        isWindowVisible = true
        if (windowState.isMinimized) {
          windowState.isMinimized = false
        }
        awtWindow?.let { win ->
          win.toFront()
          win.requestFocus()
        }
        runCatching {
          val desktop = Desktop.getDesktop()
          if (desktop.isSupported(Desktop.Action.APP_REQUEST_FOREGROUND)) {
            desktop.requestForeground(true)
          }
        }
      }
    }

    val hideWindow = {
      saveWindowStateAsync()
      appScope.launch {
        if (applicationComponent.settingsRepository.enableAutoSyncImmediate()) {
          applicationComponent.syncCoordinator.pushOnBackground()
        }
      }
      isWindowVisible = false
    }

    val quitApplication = {
      if (isQuitting.compareAndSet(false, true)) {
        saveWindowStateBlocking()
        runCatching {
          runBlocking {
            withTimeoutOrNull(2_000L) {
              if (applicationComponent.settingsRepository.enableAutoSyncImmediate()) {
                applicationComponent.syncCoordinator.pushOnBackground()
              }
            }
          }
        }
        TransientTrayNotifier.dispose()
        runCatching { applicationComponent.audioPlayer.stop() }
        TaskbarBadgeController.clear(awtWindow)
        exitApplication()
      }
    }

    val canHideToTray by rememberUpdatedState(closeToTray && (isMacOs || isTraySupported))
    LaunchedEffect(canHideToTray) {
      if (!canHideToTray && !isWindowVisible) {
        isWindowVisible = true
      }
    }

    val handleCloseRequest: () -> Unit = {
      if (canHideToTray) {
        hideWindow()
      } else {
        quitApplication()
      }
    }

    val currentShowWindow by rememberUpdatedState(showWindow)
    val currentUnreadCount by rememberUpdatedState(unreadCount)
    val currentShowUnreadBadge by rememberUpdatedState(showUnreadBadge)

    DisposableEffect(Unit) {
      showWindowRef.set { currentShowWindow() }
      val desktop = runCatching { Desktop.getDesktop() }.getOrNull()
      val reopenedListener = AppReopenedListener { currentShowWindow() }
      val sleepListener =
        object : SystemSleepListener {
          override fun systemAboutToSleep(e: SystemSleepEvent) = Unit

          override fun systemAwoke(e: SystemSleepEvent) {
            applicationComponent.feedsRefreshInitializer.onSystemAwoke()
          }
        }
      val quitHandler = QuitHandler { _, response ->
        quitApplication()
        response.performQuit()
      }

      if (desktop != null) {
        runCatching {
          if (desktop.isSupported(Desktop.Action.APP_EVENT_REOPENED)) {
            desktop.addAppEventListener(reopenedListener)
          }
        }
        runCatching {
          if (desktop.isSupported(Desktop.Action.APP_EVENT_SYSTEM_SLEEP)) {
            desktop.addAppEventListener(sleepListener)
          }
        }
        runCatching {
          if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
            desktop.setQuitHandler(quitHandler)
          }
        }
      }

      onDispose {
        showWindowRef.set(null)
        if (desktop != null) {
          runCatching { desktop.removeAppEventListener(reopenedListener) }
          runCatching { desktop.removeAppEventListener(sleepListener) }
        }
      }
    }

    if (isMacOs) {
      val menuStrings = rememberAppMenuBarStrings()
      val trayStrings = rememberAppTrayStrings(unreadCount = 0L)
      DisposableEffect(menuStrings, trayStrings) {
        val desktop = runCatching { Desktop.getDesktop() }.getOrNull()
        val supportsDefaultMenuBar =
          desktop != null &&
            runCatching { desktop.isSupported(Desktop.Action.APP_MENU_BAR) }.getOrDefault(false)
        if (supportsDefaultMenuBar) {
          val shortcutMask =
            runCatching { Toolkit.getDefaultToolkit().menuShortcutKeyMaskEx }
              .getOrDefault(KeyEvent.META_DOWN_MASK)
          val menuBar =
            JMenuBar().apply {
              add(
                JMenu(menuStrings.fileMenu).apply {
                  add(
                    JMenuItem(trayStrings.showTwine).apply {
                      addActionListener { currentShowWindow() }
                    }
                  )
                  addSeparator()
                  add(
                    JMenuItem(menuStrings.refreshFeeds).apply {
                      accelerator = KeyStroke.getKeyStroke(KeyEvent.VK_R, shortcutMask)
                      addActionListener {
                        applicationComponent.syncCoordinator.triggerPull(isManual = true)
                      }
                    }
                  )
                  add(
                    JMenuItem(menuStrings.settings).apply {
                      accelerator = KeyStroke.getKeyStroke(KeyEvent.VK_COMMA, shortcutMask)
                      addActionListener {
                        currentShowWindow()
                        commandController.dispatch(AppCommand.GoSettings, CommandSource.MenuBar)
                      }
                    }
                  )
                }
              )
            }
          runCatching { desktop.setDefaultMenuBar(menuBar) }
        }
        onDispose {
          if (supportsDefaultMenuBar) {
            runCatching { desktop.setDefaultMenuBar(null) }
          }
        }
      }
    }

    val currentIsWindowVisible by rememberUpdatedState(isWindowVisible)
    val currentAwtWindow by rememberUpdatedState(awtWindow)

    DisposableEffect(Unit) {
      DesktopNotificationBridge.isWindowForegroundActive = {
        currentIsWindowVisible && (currentAwtWindow?.isActive == true)
      }
      onDispose { DesktopNotificationBridge.isWindowForegroundActive = null }
    }

    DisposableEffect(isTraySupported, closeToTray) {
      val useTransientTray = !closeToTray && !isMacOs && isTraySupported
      if (useTransientTray) {
        DesktopNotificationBridge.showTrayNotification = { title, content ->
          TransientTrayNotifier.show(
            title = title,
            content = content,
            onClick = { currentShowWindow() },
          )
        }
      }
      onDispose {
        if (useTransientTray) {
          DesktopNotificationBridge.showTrayNotification = null
          TransientTrayNotifier.dispose()
        }
      }
    }

    LaunchedEffect(awtWindow, unreadCount, showUnreadBadge, isWindowVisible) {
      val window = awtWindow
      val count = unreadCount
      val enabled = showUnreadBadge
      SwingUtilities.invokeLater {
        TaskbarBadgeController.update(window = window, unreadCount = count, enabled = enabled)
      }
    }

    LaunchedEffect(windowState) {
      snapshotFlow { if (windowState.isMinimized) null else windowStateStore.snapshot(windowState) }
        .filterNotNull()
        .debounce(500)
        .collect { snapshot -> windowStateStore.save(snapshot) }
    }

    if (isTraySupported && closeToTray) {
      TwineTray(
        isMacOs = isMacOs,
        trayState = trayState,
        isWindowVisible = isWindowVisible,
        unreadCount = unreadCount,
        recentUnreadPosts = recentUnreadPosts,
        syncState = syncState,
        playbackState = playbackState,
        onShowWindow = { showWindow() },
        onHideWindow = hideWindow,
        onOpenUnreadPost = { index, postId ->
          showWindow()
          commandController.dispatch(
            AppCommand.OpenUnreadPost(index, postId),
            CommandSource.MenuBar,
          )
        },
        onOpenAllUnread = {
          showWindow()
          commandController.dispatch(AppCommand.GoHome, CommandSource.MenuBar)
        },
        onRefreshFeeds = { applicationComponent.syncCoordinator.triggerPull(isManual = true) },
        onToggleAudioPlayback = {
          val player = applicationComponent.audioPlayer
          val current = player.playbackState.value
          if (current.playingPostId != null) {
            if (current.isPlaying || current.buffering) {
              player.pause()
            } else {
              player.resume()
            }
          }
        },
        onStopAudio = { applicationComponent.audioPlayer.stop() },
        onOpenSettings = {
          showWindow()
          commandController.dispatch(AppCommand.GoSettings, CommandSource.MenuBar)
        },
        onQuit = quitApplication,
      )
    }

    Window(
      visible = isWindowVisible,
      state = windowState,
      onCloseRequest = handleCloseRequest,
      title = if (isMacOs) "" else "Twine",
      // Dispatched after the focused component has had the event, so text fields keep their
      // own input instead of losing single-letter keys to shortcuts.
      onKeyEvent = { shortcutDispatcher.dispatch(it) },
    ) {
      // macOS renders the transparent title bar with the window background; other
      // platforms ignore the client property.
      DisposableEffect(window) {
        awtWindow = window
        window.iconImages = AppIcon.images
        window.minimumSize =
          Dimension(WindowStateStore.MIN_WIDTH.toInt(), WindowStateStore.MIN_HEIGHT.toInt())
        window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
        DesktopWindowChrome.listener = { argb -> window.background = windowBackgroundColor(argb) }
        val componentListener =
          object : ComponentAdapter() {
            override fun componentShown(e: ComponentEvent) {
              SwingUtilities.invokeLater {
                TaskbarBadgeController.update(
                  window = window,
                  unreadCount = currentUnreadCount,
                  enabled = currentShowUnreadBadge,
                )
              }
            }
          }
        window.addComponentListener(componentListener)
        onDispose {
          window.removeComponentListener(componentListener)
          DesktopWindowChrome.listener = null
          if (awtWindow === window) {
            awtWindow = null
          }
        }
      }

      TwineMenuBar(
        commandController = commandController,
        isMacOs = isMacOs,
        onCloseWindow = handleCloseRequest,
        onQuit = quitApplication,
      )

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

private object TransientTrayNotifier {
  private val scheduler =
    Executors.newSingleThreadScheduledExecutor { runnable ->
      Thread(runnable, "twine-transient-tray").apply { isDaemon = true }
    }
  private var activeIcon: TrayIcon? = null
  private var removalTask: ScheduledFuture<*>? = null
  private val lock = Any()

  fun show(title: String, content: String, onClick: () -> Unit) {
    SwingUtilities.invokeLater {
      runCatching {
        if (!SystemTray.isSupported()) return@runCatching
        val tray = SystemTray.getSystemTray()
        val icon =
          synchronized(lock) {
            removalTask?.cancel(false)
            activeIcon
              ?: run {
                val image = AppIcon.images.firstOrNull { it.width == 24 } ?: AppIcon.images.first()
                TrayIcon(image, "Twine").apply {
                  isImageAutoSize = true
                  addActionListener { onClick() }
                  tray.add(this)
                  activeIcon = this
                }
              }
          }
        icon.displayMessage(title, content, TrayIcon.MessageType.INFO)
        synchronized(lock) {
          removalTask =
            scheduler.schedule(
              { SwingUtilities.invokeLater { disposeIcon() } },
              REMOVAL_DELAY_SECONDS,
              TimeUnit.SECONDS,
            )
        }
      }
    }
  }

  fun dispose() {
    SwingUtilities.invokeLater { disposeIcon() }
  }

  private fun disposeIcon() {
    synchronized(lock) {
      removalTask?.cancel(false)
      removalTask = null
      val icon = activeIcon ?: return
      activeIcon = null
      runCatching { SystemTray.getSystemTray().remove(icon) }
    }
  }

  private const val REMOVAL_DELAY_SECONDS = 8L
}

private const val MAX_TRAY_UNREAD_POSTS = 8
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
