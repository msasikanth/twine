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

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.IntentSender
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.runtime.CompositionLocalProvider
import androidx.lifecycle.lifecycleScope
import dev.sasikanth.rss.reader.app.App
import dev.sasikanth.rss.reader.app.AppIcon
import dev.sasikanth.rss.reader.di.ApplicationComponent
import dev.sasikanth.rss.reader.di.scopes.ActivityScope
import dev.sasikanth.rss.reader.media.tts.AndroidTtsSplitConfirmationBridge
import dev.sasikanth.rss.reader.notifications.PermissionRequestBridge
import dev.sasikanth.rss.reader.platform.PlatformComponent
import dev.sasikanth.rss.reader.share.ShareComponent
import dev.sasikanth.rss.reader.utils.ExternalUriHandler
import dev.sasikanth.rss.reader.utils.LocalVolumeKeyPagingDispatcher
import dev.sasikanth.rss.reader.utils.VolumeKeyPageDirection
import dev.sasikanth.rss.reader.utils.VolumeKeyPagingDispatcher
import dev.sasikanth.rss.reader.widget.GlanceWidgetUpdater
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.init
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import me.tatarka.inject.annotations.Component
import me.tatarka.inject.annotations.Provides

class MainActivity : ComponentActivity() {

  private var appUseDarkTheme: Boolean? = null
  private var lightStatusBar: Boolean? = null
  private var lightNavBar: Boolean? = null
  private var lastAppliedStatusBarDark: Boolean? = null
  private var lastAppliedNavBarDark: Boolean? = null
  private val volumeKeyPagingDispatcher = VolumeKeyPagingDispatcher()
  private val interceptedVolumeKeyCodes = mutableSetOf<Int>()

  private val permissionLauncher =
    registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      PermissionRequestBridge.onPermissionResult(granted) { permission ->
        shouldShowRequestPermissionRationale(permission)
      }
    }

  private val permissionRequestAction: (String) -> Unit = { permission ->
    runOnUiThread { permissionLauncher.launch(permission) }
  }

  private val splitConfirmationLauncher =
    registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {}

  private val splitConfirmationAction: (IntentSender) -> Unit = { intentSender ->
    runOnUiThread {
      splitConfirmationLauncher.launch(IntentSenderRequest.Builder(intentSender).build())
    }
  }

  override fun attachBaseContext(newBase: Context) {
    super.attachBaseContext(newBase)
    SplitCompatInstaller.installActivity(this)
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    FileKit.init(this)

    PermissionRequestBridge.register(permissionRequestAction)
    AndroidTtsSplitConfirmationBridge.register(splitConfirmationAction)

    restoreSystemBarState(savedInstanceState)
    initializeEdgeToEdge()
    observeAppIconForTaskDescription()

    if (savedInstanceState == null) {
      intent.data?.let {
        ExternalUriHandler.onNewUri(it.toString())
        intent.data = null
      }
    }

    val activityComponent = ActivityComponent::class.create(activity = this)

    setContent {
      CompositionLocalProvider(LocalVolumeKeyPagingDispatcher provides volumeKeyPagingDispatcher) {
        activityComponent.app(
          ::onAppThemeChanged,
          ::onLightStatusBarChanged,
          ::onLightNavBarChanged,
        )
      }
    }
  }

  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    val direction =
      when (event.keyCode) {
        KeyEvent.KEYCODE_VOLUME_UP -> VolumeKeyPageDirection.Up
        KeyEvent.KEYCODE_VOLUME_DOWN -> VolumeKeyPageDirection.Down
        else -> null
      }
    if (direction != null) {
      if (event.action == KeyEvent.ACTION_DOWN) {
        if (event.repeatCount == 0 && volumeKeyPagingDispatcher.dispatchIfActive(direction)) {
          interceptedVolumeKeyCodes.add(event.keyCode)
          return true
        }
      } else if (
        event.action == KeyEvent.ACTION_UP && interceptedVolumeKeyCodes.remove(event.keyCode)
      ) {
        return true
      }
    }
    return super.dispatchKeyEvent(event)
  }

  override fun onSaveInstanceState(outState: Bundle) {
    super.onSaveInstanceState(outState)
    outState.putInt(
      KEY_UI_MODE_NIGHT,
      resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK,
    )
    lightStatusBar?.let { outState.putBoolean(KEY_LIGHT_STATUS_BAR, it) }
    lightNavBar?.let { outState.putBoolean(KEY_LIGHT_NAV_BAR, it) }
  }

  override fun onConfigurationChanged(newConfig: Configuration) {
    super.onConfigurationChanged(newConfig)
    applySystemBarAppearance(force = true)
  }

  override fun onWindowFocusChanged(hasFocus: Boolean) {
    super.onWindowFocusChanged(hasFocus)
    if (hasFocus) {
      applySystemBarAppearance(force = true)
    }
  }

  private fun restoreSystemBarState(savedInstanceState: Bundle?) {
    if (savedInstanceState == null) return
    val savedNightMask =
      savedInstanceState.getInt(KEY_UI_MODE_NIGHT, Configuration.UI_MODE_NIGHT_UNDEFINED)
    val currentNightMask = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    if (savedNightMask != currentNightMask) return

    if (savedInstanceState.containsKey(KEY_LIGHT_STATUS_BAR)) {
      lightStatusBar = savedInstanceState.getBoolean(KEY_LIGHT_STATUS_BAR)
    }
    if (savedInstanceState.containsKey(KEY_LIGHT_NAV_BAR)) {
      lightNavBar = savedInstanceState.getBoolean(KEY_LIGHT_NAV_BAR)
    }
  }

  private fun isNightMode(resources: Resources): Boolean {
    return (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
      Configuration.UI_MODE_NIGHT_YES
  }

  private fun resolveStatusBarDark(resources: Resources): Boolean {
    return lightStatusBar?.not() ?: appUseDarkTheme ?: isNightMode(resources)
  }

  private fun resolveNavBarDark(resources: Resources): Boolean {
    return lightNavBar?.not() ?: appUseDarkTheme ?: isNightMode(resources)
  }

  private fun initializeEdgeToEdge() {
    enableEdgeToEdge(
      statusBarStyle =
        SystemBarStyle.auto(
          lightScrim = Color.TRANSPARENT,
          darkScrim = Color.TRANSPARENT,
          detectDarkMode = ::resolveStatusBarDark,
        ),
      navigationBarStyle =
        SystemBarStyle.auto(
          lightScrim = Color.TRANSPARENT,
          darkScrim = Color.TRANSPARENT,
          detectDarkMode = ::resolveNavBarDark,
        ),
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      window.isNavigationBarContrastEnforced = false
    }
    lastAppliedStatusBarDark = resolveStatusBarDark(resources)
    lastAppliedNavBarDark = resolveNavBarDark(resources)
  }

  private fun applySystemBarAppearance(force: Boolean = false) {
    val statusBarDark = resolveStatusBarDark(resources)
    val navBarDark = resolveNavBarDark(resources)
    if (
      !force && statusBarDark == lastAppliedStatusBarDark && navBarDark == lastAppliedNavBarDark
    ) {
      return
    }
    lastAppliedStatusBarDark = statusBarDark
    lastAppliedNavBarDark = navBarDark
    enableEdgeToEdge(
      statusBarStyle =
        if (statusBarDark) {
          SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
          SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        },
      navigationBarStyle =
        if (navBarDark) {
          SystemBarStyle.dark(Color.TRANSPARENT)
        } else {
          SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
        },
    )
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      window.isNavigationBarContrastEnforced = false
    }
  }

  private fun onAppThemeChanged(useDarkTheme: Boolean) {
    appUseDarkTheme = useDarkTheme
    applySystemBarAppearance()
  }

  private fun onLightStatusBarChanged(isLightStatusBar: Boolean) {
    lightStatusBar = isLightStatusBar
    applySystemBarAppearance()
  }

  private fun onLightNavBarChanged(isLightNavBar: Boolean) {
    lightNavBar = isLightNavBar
    applySystemBarAppearance()
  }

  override fun onNewIntent(intent: android.content.Intent) {
    super.onNewIntent(intent)
    setIntent(intent)
    intent.data?.let {
      ExternalUriHandler.onNewUri(it.toString())
      intent.data = null
    }
  }

  override fun onPause() {
    super.onPause()
    GlanceWidgetUpdater.update(this)
  }

  override fun onStop() {
    super.onStop()
    if (!isChangingConfigurations) {
      val readerApplication = application as ReaderApplication
      readerApplication.pushOnBackgroundIfAutoSyncEnabled()
      if (readerApplication.hasPendingAppIcon()) {
        readerApplication.applyPendingAppIconIfNeeded()
      }
    }
  }

  private fun observeAppIconForTaskDescription() {
    lifecycleScope.launch {
      (application as ReaderApplication)
        .appComponent
        .settingsRepository
        .appIcon
        .distinctUntilChanged()
        .collect(::updateTaskDescription)
    }
  }

  private fun updateTaskDescription(appIcon: AppIcon) {
    val label = getString(R.string.app_name)
    val iconRes = appIcon.mipmapRes()
    val taskDescription =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        ActivityManager.TaskDescription.Builder().setLabel(label).setIcon(iconRes).build()
      } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        @Suppress("DEPRECATION") ActivityManager.TaskDescription(label, iconRes)
      } else {
        @Suppress("DEPRECATION") ActivityManager.TaskDescription(label)
      }
    setTaskDescription(taskDescription)
  }

  @DrawableRes
  private fun AppIcon.mipmapRes(): Int =
    when (this) {
      AppIcon.Default -> R.mipmap.ic_launcher_default
      AppIcon.Amber -> R.mipmap.ic_launcher_amber
      AppIcon.Coral -> R.mipmap.ic_launcher_coral
      AppIcon.Raspberry -> R.mipmap.ic_launcher_raspberry
      AppIcon.Lavender -> R.mipmap.ic_launcher_lavender
      AppIcon.Skyline -> R.mipmap.ic_launcher_skyline
      AppIcon.Aqua -> R.mipmap.ic_launcher_aqua
      AppIcon.Parchment -> R.mipmap.ic_launcher_parchment
      AppIcon.HalftoneLight -> R.mipmap.ic_launcher_halftone_light
      AppIcon.HalftoneDark -> R.mipmap.ic_launcher_halftone_dark
      AppIcon.HalftoneEmerald -> R.mipmap.ic_launcher_halftone_emerald
      AppIcon.HalftoneSolarized -> R.mipmap.ic_launcher_halftone_solarized
      AppIcon.WovenEmerald -> R.mipmap.ic_launcher_woven_emerald
      AppIcon.WovenClassic -> R.mipmap.ic_launcher_woven_classic
      AppIcon.WovenSolarized -> R.mipmap.ic_launcher_woven_solarized
      AppIcon.WovenLight -> R.mipmap.ic_launcher_woven_light
      AppIcon.WovenParchment -> R.mipmap.ic_launcher_woven_parchment
      AppIcon.ClassicOriginal -> R.mipmap.ic_launcher_classic_original
      AppIcon.ClassicEmerald -> R.mipmap.ic_launcher_classic_emerald
      AppIcon.Classic -> R.mipmap.ic_launcher_classic
      AppIcon.ClassicCranberry -> R.mipmap.ic_launcher_classic_cranberry
    }

  override fun onDestroy() {
    PermissionRequestBridge.unregister(permissionRequestAction)
    AndroidTtsSplitConfirmationBridge.unregister(splitConfirmationAction)
    if (!isChangingConfigurations) {
      PermissionRequestBridge.cancelPending()
    }
    super.onDestroy()
  }

  companion object {
    private const val KEY_LIGHT_STATUS_BAR = "twine.light_status_bar"
    private const val KEY_LIGHT_NAV_BAR = "twine.light_nav_bar"
    private const val KEY_UI_MODE_NIGHT = "twine.ui_mode_night"
  }
}

fun ApplicationComponent.Companion.from(activity: Activity) =
  (activity.applicationContext as ReaderApplication).appComponent

@Component
@ActivityScope
abstract class ActivityComponent(
  @get:Provides val activity: ComponentActivity,
  @Component val applicationComponent: ApplicationComponent = ApplicationComponent.from(activity),
) : PlatformComponent, ShareComponent {

  abstract val app: App
}
