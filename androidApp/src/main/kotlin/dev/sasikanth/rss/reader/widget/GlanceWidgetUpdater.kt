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

package dev.sasikanth.rss.reader.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.util.Log
import androidx.core.content.edit
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import dev.sasikanth.rss.reader.ReaderApplication
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

object GlanceWidgetUpdater {

  private const val TAG = "GlanceWidgetUpdater"
  private const val COALESCE_WINDOW_MS = 2_000L
  private const val PREVIEW_UPDATE_INTERVAL_MS = 3_600_000L
  private const val PREVIEW_PREFS_NAME = "twine_widget_previews"
  private const val KEY_LAST_UPDATE_MS_PREFIX = "key_last_update_ms_"
  private const val KEY_LAST_SIGNATURE_PREFIX = "key_last_signature_"
  private const val MOCK_SIGNATURE = "mock"
  private const val SIGNATURE_POST_COUNT = 4

  private val previewReceivers =
    listOf(
      TwineUnreadSmallWidgetReceiver::class,
      TwineUnreadMediumWidgetReceiver::class,
      TwineUnreadLargeWidgetReceiver::class,
    )

  private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
  private val lock = Any()
  private val previewMutex = Mutex()
  private var lastUpdateElapsedMs: Long = -1L
  private var trailingJob: Job? = null

  fun update(context: Context) {
    val appContext = context.applicationContext
    var fireImmediately = false

    synchronized(lock) {
      val now = SystemClock.elapsedRealtime()
      val elapsed = if (lastUpdateElapsedMs < 0L) Long.MAX_VALUE else now - lastUpdateElapsedMs
      if (elapsed >= COALESCE_WINDOW_MS) {
        lastUpdateElapsedMs = now
        trailingJob?.cancel()
        trailingJob = null
        fireImmediately = true
      } else if (trailingJob?.isActive != true) {
        val remaining = (COALESCE_WINDOW_MS - elapsed).coerceAtLeast(0L)
        trailingJob =
          scope.launch {
            delay(remaining)
            if (!isActive) return@launch
            synchronized(lock) {
              lastUpdateElapsedMs = SystemClock.elapsedRealtime()
              trailingJob = null
            }
            performUpdate(appContext)
          }
      }
    }

    if (fireImmediately) {
      scope.launch { performUpdate(appContext) }
    }
  }

  fun updatePreviewsAsync(context: Context) {
    val appContext = context.applicationContext
    scope.launch { updatePreviews(appContext) }
  }

  suspend fun updatePreviews(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return

    val appContext = context.applicationContext
    previewMutex.withLock {
      val prefs = appContext.getSharedPreferences(PREVIEW_PREFS_NAME, Context.MODE_PRIVATE)
      val appWidgetManager = AppWidgetManager.getInstance(appContext)
      val providersByClass =
        appWidgetManager.getInstalledProvidersForPackage(appContext.packageName, null).associateBy {
          it.provider.className
        }

      val widgetDataRepository = (appContext as ReaderApplication).appComponent.widgetDataRepository
      val unreadPosts = widgetDataRepository.unreadPostsBlocking(SIGNATURE_POST_COUNT)
      val currentSignature =
        if (unreadPosts.isEmpty()) {
          MOCK_SIGNATURE
        } else {
          unreadPosts.joinToString(",") { "${it.id}:${it.image.orEmpty()}" }
        }

      val glanceAppWidgetManager = GlanceAppWidgetManager(appContext)
      val nowMs = System.currentTimeMillis()

      for (receiver in previewReceivers) {
        val receiverName = receiver.simpleName.orEmpty()
        val providerInfo = providersByClass[receiver.java.name]
        val hasSystemPreview =
          ((providerInfo?.generatedPreviewCategories ?: 0) and
            AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN) != 0
        val lastUpdateMs = prefs.getLong("$KEY_LAST_UPDATE_MS_PREFIX$receiverName", 0L)
        val lastSignature = prefs.getString("$KEY_LAST_SIGNATURE_PREFIX$receiverName", null)
        val isMockToRealUpgrade =
          lastSignature == MOCK_SIGNATURE && currentSignature != MOCK_SIGNATURE
        val intervalElapsed = (nowMs - lastUpdateMs) >= PREVIEW_UPDATE_INTERVAL_MS

        val shouldPush =
          !hasSystemPreview ||
            (currentSignature != lastSignature && (isMockToRealUpgrade || intervalElapsed))
        if (!shouldPush) continue

        try {
          val result = glanceAppWidgetManager.setWidgetPreviews(receiver)
          if (result == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS) {
            prefs.edit {
              putLong("$KEY_LAST_UPDATE_MS_PREFIX$receiverName", nowMs)
              putString("$KEY_LAST_SIGNATURE_PREFIX$receiverName", currentSignature)
            }
          } else {
            Log.w(TAG, "setWidgetPreviews rate-limited for $receiverName (result=$result)")
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          Log.e(TAG, "Failed to update widget preview for $receiverName", e)
        }
      }
    }
  }

  private suspend fun performUpdate(context: Context) {
    TwineUnreadSmallWidget().updateAll(context)
    TwineUnreadMediumWidget().updateAll(context)
    TwineUnreadLargeWidget().updateAll(context)
    updatePreviews(context)
  }
}
