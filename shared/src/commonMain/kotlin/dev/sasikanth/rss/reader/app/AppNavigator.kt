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

package dev.sasikanth.rss.reader.app

import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import dev.sasikanth.rss.reader.settings.ui.SettingsSection
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.mapNotNull

/** Identifies a navigation result of type [T], so results can be set and read without casts. */
class NavResultKey<T : Any>(val name: String)

internal val MAIN_TRIGGER_SYNC_KEY = NavResultKey<Boolean>("dev.sasikanth.twine.MAIN_TRIGGER_SYNC")

class AppNavigator(val backStack: NavBackStack<NavKey>) {
  private val results = MutableStateFlow<Map<String, Any>>(emptyMap())

  fun <T : Any> setResult(key: NavResultKey<T>, value: T) {
    results.value += (key.name to value)
  }

  /** Emits the results set for [key], until they are consumed with [consumeResult]. */
  fun <T : Any> result(key: NavResultKey<T>): Flow<T> =
    results.mapNotNull {
      @Suppress("UNCHECKED_CAST")
      it[key.name] as T?
    }

  fun consumeResult(key: NavResultKey<*>) {
    results.value -= key.name
  }

  fun navigate(route: NavKey) {
    if (backStack.lastOrNull() == route) return

    // In split mode the list stays interactive beside the detail pane; opening another
    // item swaps the detail pane instead of stacking sibling entries.
    if (route is Screen.Reader && backStack.lastOrNull() is Screen.Reader) {
      backStack.removeLastOrNull()
    } else if (route.isPrimarySettingsDetailRoute()) {
      while (backStack.lastOrNull().isSettingsDetailRoute()) {
        backStack.removeLastOrNull()
      }
    }
    backStack.add(route)
  }

  fun goBack(): Boolean {
    if (backStack.size > 1) {
      backStack.removeLastOrNull()
      return true
    }
    return false
  }

  fun popUpTo(routeClass: kotlin.reflect.KClass<out NavKey>, inclusive: Boolean = false): Boolean {
    val index = backStack.indexOfLast { routeClass.isInstance(it) }
    if (index != -1) {
      val targetSize = if (inclusive) index else index + 1
      while (backStack.size > targetSize) {
        backStack.removeAt(backStack.lastIndex)
      }
      return true
    }
    return false
  }

  fun navigateToReader(readerScreenArgs: dev.sasikanth.rss.reader.reader.ReaderScreenArgs) {
    val route = Screen.Reader(readerScreenArgs)
    val mainIndex = backStack.indexOfLast { it is Screen.Main }
    if (mainIndex != -1) {
      // Pop to Main (exclusive)
      while (backStack.size > mainIndex + 1) {
        backStack.removeAt(backStack.lastIndex)
      }
    } else {
      // Clear and add Main
      backStack.clear()
      backStack.add(Screen.Main())
    }
    backStack.add(route)
  }

  fun navigateToMain(startTab: String? = null, triggerSync: Boolean = false) {
    results.value = emptyMap()
    if (triggerSync) {
      setResult(MAIN_TRIGGER_SYNC_KEY, true)
    }
    backStack.clear()
    backStack.add(Screen.Main(startTab = startTab))
  }

  fun navigateToOnboarding() {
    results.value = emptyMap()
    backStack.clear()
    backStack.add(Screen.Onboarding)
  }
}

internal fun NavKey?.isPrimarySettingsDetailRoute(): Boolean =
  when (this) {
    is Screen.SettingsAppearance,
    is Screen.SettingsBehavior,
    is Screen.SettingsServices,
    is Screen.SettingsData,
    is Screen.SettingsAppInfo,
    is Screen.SettingsDebug -> true
    else -> false
  }

internal fun NavKey?.isSettingsDetailRoute(): Boolean =
  isPrimarySettingsDetailRoute() || this is Screen.BlockedWords || this is Screen.Downloads

internal fun NavKey?.isBottomSheetOverlay(): Boolean = this is Modals || this is Screen.AddFeed

internal fun isFloatingDeckHostBackStack(backStack: List<NavKey>): Boolean {
  val topNonSheet = backStack.lastOrNull { !it.isBottomSheetOverlay() }
  return topNonSheet is Screen.Main ||
    topNonSheet is Screen.Reader ||
    topNonSheet.isSettingsDetailRoute()
}

internal fun NavKey?.toSettingsSection(): SettingsSection? =
  when (this) {
    is Screen.SettingsAppearance -> SettingsSection.Appearance
    is Screen.SettingsBehavior,
    is Screen.BlockedWords -> SettingsSection.Behavior
    is Screen.SettingsServices -> SettingsSection.Services
    is Screen.SettingsData,
    is Screen.Downloads -> SettingsSection.Data
    is Screen.SettingsAppInfo -> SettingsSection.AppInfo
    is Screen.SettingsDebug -> SettingsSection.Debug
    else -> null
  }
