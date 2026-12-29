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

package dev.sasikanth.rss.reader.media

import dev.sasikanth.rss.reader.util.DispatchersProvider
import dev.sasikanth.rss.reader.util.nameBasedUuidOf
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSFileManager
import platform.Foundation.NSHTTPURLResponse
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.NSURLSessionDownloadTask
import platform.Foundation.NSUserDomainMask
import platform.Foundation.downloadTaskWithURL

@OptIn(ExperimentalForeignApi::class)
internal class IosAudioCacheDownloader(
  private val scope: CoroutineScope,
  private val dispatchersProvider: DispatchersProvider,
) {
  private val fileManager = NSFileManager.defaultManager
  private val cacheDirectory =
    fileManager.URLsForDirectory(NSCachesDirectory, NSUserDomainMask).first() as NSURL

  private var downloadTask: NSURLSessionDownloadTask? = null
  private var downloadDelayJob: Job? = null

  suspend fun cachedFileUrlIfExists(remoteUrl: String): NSURL? {
    val localUrl = cacheFileUrl(remoteUrl)
    val path = localUrl.path ?: return null
    val exists = withContext(dispatchersProvider.io) { fileManager.fileExistsAtPath(path) }
    return if (exists) localUrl else null
  }

  fun startBackgroundDownload(
    remoteUrl: String,
    isStillActive: () -> Boolean,
    onReady: (remoteUrl: String, localUrl: NSURL) -> Unit,
  ): NSURL? {
    val nsUrl = NSURL.URLWithString(remoteUrl) ?: return null
    val localUrl = cacheFileUrl(remoteUrl)
    cancel()

    val task =
      NSURLSession.sharedSession.downloadTaskWithURL(nsUrl) { location, response, error ->
        val statusValid =
          (response as? NSHTTPURLResponse)?.statusCode?.let { it in 200..299 } ?: true
        if (error != null || !statusValid || location == null) return@downloadTaskWithURL

        val localPath = localUrl.path
        if (localPath != null && fileManager.fileExistsAtPath(localPath)) {
          fileManager.removeItemAtURL(localUrl, null)
        }
        val moved = fileManager.moveItemAtURL(location, localUrl, null)
        if (!moved) return@downloadTaskWithURL

        scope.launch { onReady(remoteUrl, localUrl) }
      }
    task.priority = 0.0f
    downloadTask = task

    downloadDelayJob =
      scope.launch {
        delay(DOWNLOAD_START_DELAY_MS)
        if (isStillActive() && downloadTask === task) {
          task.resume()
        }
      }

    return nsUrl
  }

  fun cancel() {
    downloadDelayJob?.cancel()
    downloadDelayJob = null
    downloadTask?.cancel()
    downloadTask = null
  }

  private fun cacheFileUrl(remoteUrl: String): NSURL {
    val fileName = "${nameBasedUuidOf(remoteUrl)}.mp3"
    return cacheDirectory.URLByAppendingPathComponent(fileName)!!
  }

  private companion object {
    const val DOWNLOAD_START_DELAY_MS = 3_000L
  }
}
