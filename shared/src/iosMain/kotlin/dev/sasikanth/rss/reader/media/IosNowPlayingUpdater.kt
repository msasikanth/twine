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
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.AVFoundation.AVPlayerTimeControlStatusPlaying
import platform.Foundation.NSData
import platform.Foundation.NSURL
import platform.Foundation.NSURLSession
import platform.Foundation.dataTaskWithURL
import platform.Foundation.dataWithBytes
import platform.MediaPlayer.MPMediaItemArtwork
import platform.MediaPlayer.MPMediaItemPropertyArtist
import platform.MediaPlayer.MPMediaItemPropertyArtwork
import platform.MediaPlayer.MPMediaItemPropertyPlaybackDuration
import platform.MediaPlayer.MPMediaItemPropertyTitle
import platform.MediaPlayer.MPNowPlayingInfoPropertyElapsedPlaybackTime
import platform.MediaPlayer.MPNowPlayingInfoPropertyPlaybackRate
import platform.UIKit.UIImage
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@OptIn(ExperimentalForeignApi::class)
internal class IosNowPlayingUpdater(
  private val scope: CoroutineScope,
  private val dispatchersProvider: DispatchersProvider,
  private val platformPlayer: PlatformAudioPlayer,
  private val loadCachedArtworkBytes: (String) -> ByteArray?,
  private val currentCoverUrl: () -> String?,
) {
  fun update(
    title: String,
    artist: String,
    coverUrl: String?,
    playbackSpeed: Float,
    initialPositionMillis: Long = 0L,
  ) {
    val nowPlayingInfo = mutableMapOf<Any?, Any?>()
    nowPlayingInfo[MPMediaItemPropertyTitle] = title
    nowPlayingInfo[MPMediaItemPropertyArtist] = artist

    val durationSeconds = platformPlayer.currentItemDurationSeconds
    if (!durationSeconds.isNaN() && durationSeconds > 0) {
      nowPlayingInfo[MPMediaItemPropertyPlaybackDuration] = durationSeconds
    }

    val currentPositionSeconds =
      if (initialPositionMillis > 0L) {
        initialPositionMillis.toDouble() / 1000.0
      } else {
        val raw = platformPlayer.currentTimeSeconds
        if (raw.isNaN() || raw < 0.0) 0.0 else raw
      }
    nowPlayingInfo[MPNowPlayingInfoPropertyElapsedPlaybackTime] = currentPositionSeconds
    nowPlayingInfo[MPNowPlayingInfoPropertyPlaybackRate] =
      if (platformPlayer.timeControlStatus == AVPlayerTimeControlStatusPlaying) {
        playbackSpeed.toDouble()
      } else {
        0.0
      }

    platformPlayer.setNowPlayingInfo(nowPlayingInfo)

    if (coverUrl != null) {
      loadArtwork(coverUrl)
    }
  }

  fun syncPlaybackState(
    currentPositionSeconds: Double,
    durationSeconds: Double,
    isActivelyPlaying: Boolean,
    playbackSpeed: Float,
  ) {
    val nowPlayingInfo =
      (platformPlayer.getNowPlayingInfo() ?: emptyMap<Any?, Any?>()).toMutableMap()
    nowPlayingInfo[MPNowPlayingInfoPropertyElapsedPlaybackTime] = currentPositionSeconds
    if (!durationSeconds.isNaN() && durationSeconds > 0) {
      nowPlayingInfo[MPMediaItemPropertyPlaybackDuration] = durationSeconds
    }
    nowPlayingInfo[MPNowPlayingInfoPropertyPlaybackRate] =
      if (isActivelyPlaying) playbackSpeed.toDouble() else 0.0
    platformPlayer.setNowPlayingInfo(nowPlayingInfo)
  }

  fun clear() {
    platformPlayer.setNowPlayingInfo(null)
  }

  private fun loadArtwork(url: String) {
    scope.launch {
      val cachedData =
        withContext(dispatchersProvider.io) {
          loadCachedArtworkBytes(url)?.takeIf { it.isNotEmpty() }?.toNSData()
        }
      if (cachedData != null) {
        if (currentCoverUrl() != url) return@launch
        val image = UIImage.imageWithData(cachedData)
        if (image != null) {
          val artwork = MPMediaItemArtwork(image.size) { _ -> image }
          val nowPlayingInfo =
            (platformPlayer.getNowPlayingInfo() ?: emptyMap<Any?, Any?>()).toMutableMap()
          nowPlayingInfo[MPMediaItemPropertyArtwork] = artwork
          platformPlayer.setNowPlayingInfo(nowPlayingInfo)
          return@launch
        }
      }

      val nsUrl = NSURL.URLWithString(url) ?: return@launch
      val task =
        NSURLSession.sharedSession.dataTaskWithURL(nsUrl) { data, _, _ ->
          if (data != null) {
            val image = UIImage.imageWithData(data)
            if (image != null) {
              val artwork = MPMediaItemArtwork(image.size) { _ -> image }
              dispatch_async(dispatch_get_main_queue()) {
                if (currentCoverUrl() != url) return@dispatch_async
                val nowPlayingInfo =
                  (platformPlayer.getNowPlayingInfo() ?: emptyMap<Any?, Any?>()).toMutableMap()
                nowPlayingInfo[MPMediaItemPropertyArtwork] = artwork
                platformPlayer.setNowPlayingInfo(nowPlayingInfo)
              }
            }
          }
        }
      task.resume()
    }
  }

  private fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned ->
      NSData.dataWithBytes(bytes = pinned.addressOf(0), length = size.toULong())
    }
  }
}
