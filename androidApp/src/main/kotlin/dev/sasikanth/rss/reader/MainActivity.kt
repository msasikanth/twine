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
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import dev.sasikanth.rss.reader.app.App
import dev.sasikanth.rss.reader.di.ApplicationComponent
import dev.sasikanth.rss.reader.di.scopes.ActivityScope
import dev.sasikanth.rss.reader.media.tts.AndroidTtsSplitConfirmationBridge
import dev.sasikanth.rss.reader.notifications.PermissionRequestBridge
import dev.sasikanth.rss.reader.platform.PlatformComponent
import dev.sasikanth.rss.reader.share.ShareComponent
import dev.sasikanth.rss.reader.utils.ExternalUriHandler
import dev.sasikanth.rss.reader.widget.GlanceWidgetUpdater
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.dialogs.init
import me.tatarka.inject.annotations.Component
import me.tatarka.inject.annotations.Provides

class MainActivity : ComponentActivity() {

  private var hasOutgoingActivityLaunch = false
  private var appUseDarkTheme: Boolean? = null
  private var lightStatusBar: Boolean? = null
  private var lightNavBar: Boolean? = null
  private var lastAppliedStatusBarDark: Boolean? = null
  private var lastAppliedNavBarDark: Boolean? = null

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

    if (savedInstanceState == null) {
      intent.data?.let {
        ExternalUriHandler.onNewUri(it.toString())
        intent.data = null
      }
    }

    val activityComponent = ActivityComponent::class.create(activity = this)

    setContent {
      activityComponent.app(::onAppThemeChanged, ::onLightStatusBarChanged, ::onLightNavBarChanged)
    }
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

  override fun onResume() {
    super.onResume()
    hasOutgoingActivityLaunch = false
  }

  @Deprecated("Deprecated in Java")
  override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
    hasOutgoingActivityLaunch = true
    try {
      @Suppress("DEPRECATION") super.startActivityForResult(intent, requestCode, options)
    } catch (e: Throwable) {
      hasOutgoingActivityLaunch = false
      throw e
    }
  }

  @Deprecated("Deprecated in Java")
  override fun startIntentSenderForResult(
    intent: IntentSender,
    requestCode: Int,
    fillInIntent: Intent?,
    flagsMask: Int,
    flagsValues: Int,
    extraFlags: Int,
    options: Bundle?,
  ) {
    hasOutgoingActivityLaunch = true
    try {
      @Suppress("DEPRECATION")
      super.startIntentSenderForResult(
        intent,
        requestCode,
        fillInIntent,
        flagsMask,
        flagsValues,
        extraFlags,
        options,
      )
    } catch (e: Throwable) {
      hasOutgoingActivityLaunch = false
      throw e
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
      if (readerApplication.hasPendingAppIcon() && shouldFlushPendingAppIcon()) {
        readerApplication.applyPendingAppIconIfNeeded()
      }
    }
  }

  private fun shouldFlushPendingAppIcon(): Boolean {
    if (isFinishing) return true
    if (hasOutgoingActivityLaunch) return false

    val powerManager = getSystemService(PowerManager::class.java)
    val keyguardManager = getSystemService(KeyguardManager::class.java)
    if (powerManager?.isInteractive == false || keyguardManager?.isKeyguardLocked == true) {
      return false
    }

    return isSoleActivityInOwnTask()
  }

  private fun isSoleActivityInOwnTask(): Boolean {
    val activityManager = getSystemService(ActivityManager::class.java) ?: return true
    val appTasks = runCatching { activityManager.appTasks }.getOrNull() ?: return true
    val matchingTaskInfo =
      appTasks
        .asSequence()
        .mapNotNull { runCatching { it.taskInfo }.getOrNull() }
        .firstOrNull { info ->
          val id =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
              info.taskId
            } else {
              @Suppress("DEPRECATION") info.id
            }
          id == taskId
        } ?: return true

    val topPackage = matchingTaskInfo.topActivity?.packageName
    return matchingTaskInfo.numActivities <= 1 && (topPackage == null || topPackage == packageName)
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
