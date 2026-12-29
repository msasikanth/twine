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

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.util.DispatchersProvider
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

@AppScope
@Inject
class AndroidAppIconManager(
  private val context: Context,
  private val dispatchersProvider: DispatchersProvider,
) : AppIconManager {

  private val mutex = Mutex()
  @Volatile private var pendingIcon: AppIcon? = null

  fun hasPendingIcon(): Boolean = pendingIcon != null

  override suspend fun setIcon(icon: AppIcon): Boolean =
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        pendingIcon = if (isAppIconActive(icon, ::isAliasEffectivelyEnabled)) null else icon
        true
      }
    }

  override suspend fun restoreIcon(icon: AppIcon) {
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        if (pendingIcon == null && !isAppIconActive(icon, ::isAliasEffectivelyEnabled)) {
          pendingIcon = icon
        }
      }
    }
  }

  suspend fun applyPendingIcon() {
    withContext(dispatchersProvider.io) {
      mutex.withLock {
        val target = pendingIcon ?: return@withLock
        var allSucceeded = true
        val applied =
          applyAppIconAliases(
            target = target,
            isAliasEnabled = ::isAliasEffectivelyEnabled,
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
    }
  }

  private fun isAliasEffectivelyEnabled(alias: String): Boolean {
    val component = ComponentName(context.packageName, alias)
    val packageManager = context.packageManager
    return when (packageManager.getComponentEnabledSetting(component)) {
      PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
      PackageManager.COMPONENT_ENABLED_STATE_DEFAULT ->
        isManifestEnabled(packageManager, component, alias)
      else -> false
    }
  }

  private fun isManifestEnabled(
    packageManager: PackageManager,
    component: ComponentName,
    alias: String,
  ): Boolean =
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
          packageManager
            .getActivityInfo(
              component,
              PackageManager.ComponentInfoFlags.of(
                PackageManager.MATCH_DISABLED_COMPONENTS.toLong()
              ),
            )
            .enabled
        } else {
          @Suppress("DEPRECATION")
          packageManager
            .getActivityInfo(component, PackageManager.MATCH_DISABLED_COMPONENTS)
            .enabled
        }
      }
      .getOrDefault(alias == MANIFEST_DEFAULT_ENABLED_ALIAS)

  private fun setAliasEnabled(alias: String, enabled: Boolean) {
    val newState =
      if (enabled) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED
      } else {
        PackageManager.COMPONENT_ENABLED_STATE_DISABLED
      }

    context.packageManager.setComponentEnabledSetting(
      ComponentName(context.packageName, alias),
      newState,
      PackageManager.DONT_KILL_APP,
    )
  }
}
