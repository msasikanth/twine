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

import kotlinx.coroutines.CompletableDeferred

object PermissionRequestBridge {
  private var requestAction: ((String) -> Unit)? = null
  private var pendingPermission: String? = null
  private var pendingDeferred: CompletableDeferred<PermissionResult>? = null

  @Synchronized
  fun register(action: (String) -> Unit) {
    requestAction = action
  }

  @Synchronized
  fun unregister(action: (String) -> Unit) {
    if (requestAction === action) {
      requestAction = null
    }
  }

  fun requestPermission(permission: String): CompletableDeferred<PermissionResult>? {
    val action: (String) -> Unit
    val deferred: CompletableDeferred<PermissionResult>
    synchronized(this) {
      action = requestAction ?: return null
      pendingDeferred?.cancel()
      deferred = CompletableDeferred()
      pendingPermission = permission
      pendingDeferred = deferred
    }
    action(permission)
    return deferred
  }

  fun onPermissionResult(granted: Boolean, shouldShowRationale: (String) -> Boolean) {
    val permission: String?
    val deferred: CompletableDeferred<PermissionResult>?
    synchronized(this) {
      permission = pendingPermission
      deferred = pendingDeferred
      pendingPermission = null
      pendingDeferred = null
    }
    if (deferred == null || permission == null) return

    val result =
      if (granted) {
        PermissionResult.Granted
      } else if (shouldShowRationale(permission)) {
        PermissionResult.Denied
      } else {
        PermissionResult.PermanentlyDenied
      }
    deferred.complete(result)
  }

  @Synchronized
  fun cancelPending() {
    pendingDeferred?.cancel()
    pendingPermission = null
    pendingDeferred = null
  }

  sealed interface PermissionResult {
    data object Granted : PermissionResult

    data object Denied : PermissionResult

    data object PermanentlyDenied : PermissionResult
  }
}
