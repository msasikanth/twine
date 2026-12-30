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

import kotlin.concurrent.Volatile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val ANDROID_APP_ICON_BASE_PACKAGE = "dev.sasikanth.rss.reader"

internal const val MANIFEST_DEFAULT_ENABLED_ALIAS =
  "$ANDROID_APP_ICON_BASE_PACKAGE.MainActivityDarkJade"

private fun aliasFor(name: String) = "$ANDROID_APP_ICON_BASE_PACKAGE.MainActivity$name"

private fun allAppIconAliases(): List<String> =
  AppIcon.entries.map { aliasFor(it.name) } + LegacyAppIcon.entries.map { aliasFor(it.name) }

internal fun isAppIconActive(target: AppIcon, isAliasEnabled: (alias: String) -> Boolean): Boolean {
  val activeAliases = allAppIconAliases().filter(isAliasEnabled)
  if (activeAliases.size != 1) return false

  val activeAlias = activeAliases.single()
  val targetAlias = aliasFor(target.name)
  return activeAlias == targetAlias ||
    (target == AppIcon.Default && activeAlias == MANIFEST_DEFAULT_ENABLED_ALIAS)
}

internal fun applyAppIconAliases(
  target: AppIcon,
  isAliasEnabled: (alias: String) -> Boolean,
  setAliasEnabled: (alias: String, enabled: Boolean) -> Unit,
): Boolean {
  if (isAppIconActive(target, isAliasEnabled)) return true

  val enabledAlias = aliasFor(target.name)
  if (!isAliasEnabled(enabledAlias)) {
    if (!runCatching { setAliasEnabled(enabledAlias, true) }.isSuccess) {
      return false
    }
  }

  allAppIconAliases().forEach { alias ->
    if (alias != enabledAlias && isAliasEnabled(alias)) {
      runCatching { setAliasEnabled(alias, false) }
    }
  }

  return true
}

internal class DebouncedAppIconUpdater(
  private val scope: CoroutineScope,
  private val ioDispatcher: CoroutineDispatcher,
  private val debounceDelayMs: Long = DEFAULT_ICON_SWITCH_DEBOUNCE_MS,
  private val isAliasEnabled: (alias: String) -> Boolean,
  private val setAliasEnabled: (alias: String, enabled: Boolean) -> Unit,
) {

  private val mutex = Mutex()
  @Volatile private var pendingIcon: AppIcon? = null
  private var debounceJob: Job? = null

  fun hasPendingIcon(): Boolean = pendingIcon != null

  suspend fun setIcon(icon: AppIcon): Boolean =
    withContext(ioDispatcher) {
      mutex.withLock {
        debounceJob?.cancel()
        debounceJob = null

        if (isAppIconActive(icon, isAliasEnabled)) {
          pendingIcon = null
        } else {
          pendingIcon = icon
          scheduleDebouncedApplyLocked()
        }
        true
      }
    }

  suspend fun restoreIcon(icon: AppIcon) {
    withContext(ioDispatcher) {
      mutex.withLock {
        if (pendingIcon == null && !isAppIconActive(icon, isAliasEnabled)) {
          pendingIcon = icon
          debounceJob?.cancel()
          scheduleDebouncedApplyLocked()
        }
      }
    }
  }

  suspend fun applyPendingIcon() {
    withContext(ioDispatcher) {
      mutex.withLock {
        debounceJob?.cancel()
        debounceJob = null
        applyPendingIconLocked()
      }
    }
  }

  private fun scheduleDebouncedApplyLocked() {
    debounceJob =
      scope.launch {
        delay(debounceDelayMs)
        mutex.withLock {
          debounceJob = null
          applyPendingIconLocked()
        }
      }
  }

  private fun applyPendingIconLocked() {
    val target = pendingIcon ?: return
    var allSucceeded = true
    val applied =
      applyAppIconAliases(
        target = target,
        isAliasEnabled = isAliasEnabled,
        setAliasEnabled = { alias, enabled ->
          runCatching { setAliasEnabled(alias, enabled) }
            .onFailure {
              allSucceeded = false
              throw it
            }
        },
      )
    if (applied && allSucceeded) {
      pendingIcon = null
    }
  }

  companion object {
    const val DEFAULT_ICON_SWITCH_DEBOUNCE_MS = 400L
  }
}
