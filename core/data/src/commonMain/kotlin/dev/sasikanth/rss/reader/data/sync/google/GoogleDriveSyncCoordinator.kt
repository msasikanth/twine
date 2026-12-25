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
package dev.sasikanth.rss.reader.data.sync.google

import dev.sasikanth.rss.reader.data.refreshpolicy.RefreshPolicy
import dev.sasikanth.rss.reader.data.sync.FileCloudSyncService
import dev.sasikanth.rss.reader.data.sync.SyncCoordinator
import dev.sasikanth.rss.reader.data.sync.SyncState
import dev.sasikanth.rss.reader.data.sync.auth.OAuthSessionExpiredException
import dev.sasikanth.rss.reader.data.sync.local.LocalSyncCoordinator
import dev.sasikanth.rss.reader.di.scopes.AppScope
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class GoogleDriveSyncCoordinator(
  private val fileCloudSyncService: FileCloudSyncService,
  private val googleDriveSyncProvider: GoogleDriveCloudServiceProvider,
  private val localSyncCoordinator: LocalSyncCoordinator,
  private val refreshPolicy: RefreshPolicy,
) : SyncCoordinator {

  private val _syncState = MutableStateFlow<SyncState>(SyncState.Idle)
  override val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

  override suspend fun pull(): Boolean = pull(isManual = false)

  override suspend fun pull(isManual: Boolean): Boolean {
    val hasLastRefreshedAt = refreshPolicy.hasLastRefreshedAt()
    _syncState.value = SyncState.InProgress(0f)
    return try {
      val syncResult =
        try {
          fileCloudSyncService.sync(googleDriveSyncProvider, updateLastSyncedAt = false)
        } catch (e: OAuthSessionExpiredException) {
          _syncState.value = SyncState.Error(e)
          return false
        }
      _syncState.value = SyncState.InProgress(0.5f)
      localSyncCoordinator.pull(isManual)
      if (!hasLastRefreshedAt) {
        refreshPolicy.updateLastRefreshedAt()
      }
      _syncState.value =
        if (syncResult) SyncState.Complete
        else SyncState.Error(Exception("Google Drive sync failed"))
      syncResult
    } catch (e: CancellationException) {
      _syncState.value = SyncState.Idle
      throw e
    }
  }

  override suspend fun pull(feedIds: List<String>): Boolean {
    _syncState.value = SyncState.InProgress(0f)
    return try {
      val result = localSyncCoordinator.pull(feedIds)
      _syncState.value = SyncState.Complete
      result
    } catch (e: CancellationException) {
      _syncState.value = SyncState.Idle
      throw e
    }
  }

  override suspend fun pull(feedId: String): Boolean {
    _syncState.value = SyncState.InProgress(0f)
    return try {
      val result = localSyncCoordinator.pull(feedId)
      _syncState.value = SyncState.Complete
      result
    } catch (e: CancellationException) {
      _syncState.value = SyncState.Idle
      throw e
    }
  }

  override suspend fun push(): Boolean {
    _syncState.value = SyncState.InProgress(0f)
    return try {
      val result =
        try {
          fileCloudSyncService.sync(googleDriveSyncProvider, updateLastSyncedAt = false)
        } catch (e: OAuthSessionExpiredException) {
          _syncState.value = SyncState.Error(e)
          return false
        }
      _syncState.value =
        if (result) SyncState.Complete else SyncState.Error(Exception("Google Drive sync failed"))
      result
    } catch (e: CancellationException) {
      _syncState.value = SyncState.Idle
      throw e
    }
  }
}
