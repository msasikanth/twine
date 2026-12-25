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

import dev.sasikanth.rss.reader.di.scopes.AppScope
import java.awt.Desktop
import java.net.URI
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

actual val isNotificationsSupported: Boolean = true

private val isMacOs: Boolean = System.getProperty("os.name").orEmpty().startsWith("Mac")
private val isLinux: Boolean = System.getProperty("os.name").orEmpty().contains("Linux", true)
private val isWindows: Boolean = System.getProperty("os.name").orEmpty().startsWith("Win")

internal fun shouldDisplayNotification(
  supportsGrouping: Boolean,
  groupId: String?,
  isSummary: Boolean,
): Boolean {
  return if (supportsGrouping) {
    !isSummary
  } else if (groupId != null) {
    isSummary
  } else {
    !isSummary
  }
}

@Inject
@AppScope
class JvmNotifier : Notifier {

  override suspend fun show(
    title: String,
    content: String,
    notificationId: Int,
    groupId: String?,
    isSummary: Boolean,
    playSound: Boolean,
  ) {
    val supportsGrouping = isMacOs && MacOsUserNotificationCenter.isAvailable()
    if (!shouldDisplayNotification(supportsGrouping, groupId, isSummary)) return

    withContext(Dispatchers.IO) {
      when {
        isMacOs -> {
          if (MacOsUserNotificationCenter.isAvailable()) {
            MacOsUserNotificationCenter.show(title, content, notificationId, groupId)
          } else {
            DesktopNotificationBridge.showTrayNotification?.invoke(title, content)
          }
        }
        isLinux -> {
          if (!showLinuxNotification(title, content)) {
            DesktopNotificationBridge.showTrayNotification?.invoke(title, content)
          }
        }
        else -> {
          DesktopNotificationBridge.showTrayNotification?.invoke(title, content)
        }
      }
    }
  }

  override suspend fun requestPermission(): Boolean {
    return if (isMacOs && MacOsUserNotificationCenter.isAvailable()) {
      MacOsUserNotificationCenter.requestPermission()
    } else {
      true
    }
  }

  override fun openSettings() {
    when {
      isMacOs -> MacOsUserNotificationCenter.openSettings()
      isWindows -> runCatching { Desktop.getDesktop().browse(URI("ms-settings:notifications")) }
      else -> Unit
    }
  }

  private fun showLinuxNotification(title: String, content: String): Boolean {
    return runCatching {
        val process =
          ProcessBuilder("notify-send", "--app-name=Twine", "--", title, content)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .redirectError(ProcessBuilder.Redirect.DISCARD)
            .start()
        val finished = process.waitFor(NOTIFY_SEND_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        if (!finished) {
          process.destroyForcibly()
          false
        } else {
          process.exitValue() == 0
        }
      }
      .getOrDefault(false)
  }

  private companion object {
    const val NOTIFY_SEND_TIMEOUT_SECONDS = 3L
  }
}
