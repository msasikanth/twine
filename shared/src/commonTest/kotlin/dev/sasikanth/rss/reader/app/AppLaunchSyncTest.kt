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

import dev.sasikanth.rss.reader.data.sync.SyncState
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class AppLaunchSyncTest {

  @Test
  fun shouldTriggerLaunchSync_returnsTrueWhenEnabledAndNotExpiredWithoutCheckingExpiry() = runTest {
    var expiryChecked = false

    val result =
      shouldTriggerLaunchSync(
        syncOnAppLaunch = true,
        hasRefreshPolicyExpired = {
          expiryChecked = true
          false
        },
        syncState = SyncState.Idle,
      )

    assertTrue(result)
    assertFalse(expiryChecked)
  }

  @Test
  fun shouldTriggerLaunchSync_returnsFalseWhenDisabledAndNotExpired() = runTest {
    val result =
      shouldTriggerLaunchSync(
        syncOnAppLaunch = false,
        hasRefreshPolicyExpired = { false },
        syncState = SyncState.Idle,
      )

    assertFalse(result)
  }

  @Test
  fun shouldTriggerLaunchSync_returnsTrueWhenDisabledAndExpired() = runTest {
    val result =
      shouldTriggerLaunchSync(
        syncOnAppLaunch = false,
        hasRefreshPolicyExpired = { true },
        syncState = SyncState.Idle,
      )

    assertTrue(result)
  }

  @Test
  fun shouldTriggerLaunchSync_returnsFalseWhenSyncInProgress() = runTest {
    val result =
      shouldTriggerLaunchSync(
        syncOnAppLaunch = true,
        hasRefreshPolicyExpired = { true },
        syncState = SyncState.InProgress(0.5f),
      )

    assertFalse(result)
  }

  @Test
  fun shouldTriggerLaunchSync_returnsTrueWhenEnabledAfterCompleteOrError() = runTest {
    assertTrue(
      shouldTriggerLaunchSync(
        syncOnAppLaunch = true,
        hasRefreshPolicyExpired = { false },
        syncState = SyncState.Complete,
      )
    )
    assertTrue(
      shouldTriggerLaunchSync(
        syncOnAppLaunch = true,
        hasRefreshPolicyExpired = { false },
        syncState = SyncState.Error(RuntimeException("boom")),
      )
    )
  }
}
