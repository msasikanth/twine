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

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.readValue
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.AVPlayerItem
import platform.AVFoundation.AVPlayerItemDidPlayToEndTimeNotification
import platform.AVFoundation.AVPlayerItemStatusFailed
import platform.AVFoundation.currentItem
import platform.AVFoundation.currentTime
import platform.AVFoundation.duration
import platform.AVFoundation.pause
import platform.AVFoundation.playImmediatelyAtRate
import platform.AVFoundation.replaceCurrentItemWithPlayerItem
import platform.AVFoundation.seekToTime
import platform.AVFoundation.timeControlStatus
import platform.CoreMedia.CMTimeGetSeconds
import platform.CoreMedia.CMTimeMakeWithSeconds
import platform.CoreMedia.kCMTimeZero
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Foundation.numberWithDouble
import platform.MediaPlayer.MPChangePlaybackPositionCommandEvent
import platform.MediaPlayer.MPNowPlayingInfoCenter
import platform.MediaPlayer.MPRemoteCommandCenter
import platform.MediaPlayer.MPRemoteCommandHandlerStatusSuccess
import platform.MediaPlayer.MPSkipIntervalCommandEvent
import platform.darwin.dispatch_async
import platform.darwin.dispatch_queue_attr_make_with_qos_class
import platform.darwin.dispatch_queue_create
import platform.posix.QOS_CLASS_USER_INITIATED

@OptIn(ExperimentalForeignApi::class)
internal interface PlatformAudioPlayer {
  val hasCurrentItem: Boolean
  val isCurrentItemFailed: Boolean
  val timeControlStatus: Long
  val currentItemDurationSeconds: Double
  val currentTimeSeconds: Double

  fun activatePlaybackSession()

  fun replaceCurrentItemWithUrl(url: NSURL?)

  fun pause()

  fun playImmediatelyAtRate(rate: Float)

  fun seekTo(positionMillis: Long, zeroTolerance: Boolean, onComplete: () -> Unit)

  fun observePlaybackEnd(onNotification: (finishedItemMatchesCurrent: () -> Boolean) -> Unit)

  fun setupRemoteCommands(
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onSeekToMillis: (Long) -> Unit,
    onSkipForward: (Double) -> Unit,
    onSkipBackward: (Double) -> Unit,
  )

  fun updateSkipIntervals(backwardSeconds: Double, forwardSeconds: Double)

  fun getNowPlayingInfo(): Map<Any?, Any?>?

  fun setNowPlayingInfo(info: Map<Any?, Any?>?)
}

@OptIn(ExperimentalForeignApi::class)
internal class AvPlatformAudioPlayer : PlatformAudioPlayer {
  private val player = AVPlayer()
  private val audioSessionQueue =
    dispatch_queue_create(
      label = "dev.sasikanth.rss.reader.audio_session",
      attr = dispatch_queue_attr_make_with_qos_class(null, QOS_CLASS_USER_INITIATED, 0),
    )

  override val hasCurrentItem: Boolean
    get() = player.currentItem != null

  override val isCurrentItemFailed: Boolean
    get() = player.currentItem?.status == AVPlayerItemStatusFailed

  override val timeControlStatus: Long
    get() = player.timeControlStatus

  override val currentItemDurationSeconds: Double
    get() = CMTimeGetSeconds(player.currentItem?.duration ?: CMTimeMakeWithSeconds(0.0, 1))

  override val currentTimeSeconds: Double
    get() = CMTimeGetSeconds(player.currentTime())

  override fun activatePlaybackSession() {
    dispatch_async(audioSessionQueue) {
      val audioSession = AVAudioSession.sharedInstance()
      if (audioSession.category != AVAudioSessionCategoryPlayback) {
        audioSession.setCategory(AVAudioSessionCategoryPlayback, null)
      }
      audioSession.setActive(true, null)
    }
  }

  override fun replaceCurrentItemWithUrl(url: NSURL?) {
    player.replaceCurrentItemWithPlayerItem(url?.let { AVPlayerItem(uRL = it) })
  }

  override fun pause() {
    player.pause()
  }

  override fun playImmediatelyAtRate(rate: Float) {
    player.playImmediatelyAtRate(rate)
  }

  override fun seekTo(positionMillis: Long, zeroTolerance: Boolean, onComplete: () -> Unit) {
    val cmTime = CMTimeMakeWithSeconds(positionMillis.toDouble() / 1000.0, 1000)
    if (zeroTolerance) {
      player.seekToTime(
        time = cmTime,
        toleranceBefore = kCMTimeZero.readValue(),
        toleranceAfter = kCMTimeZero.readValue(),
      ) { _ ->
        onComplete()
      }
    } else {
      player.seekToTime(cmTime) { _ -> onComplete() }
    }
  }

  override fun observePlaybackEnd(
    onNotification: (finishedItemMatchesCurrent: () -> Boolean) -> Unit
  ) {
    NSNotificationCenter.defaultCenter.addObserverForName(
      AVPlayerItemDidPlayToEndTimeNotification,
      null,
      null,
    ) { notification ->
      onNotification {
        val currentItem = player.currentItem ?: return@onNotification false
        val finishedItem = notification?.`object` as? AVPlayerItem
        finishedItem == null || finishedItem == currentItem
      }
    }
  }

  override fun setupRemoteCommands(
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onSeekToMillis: (Long) -> Unit,
    onSkipForward: (Double) -> Unit,
    onSkipBackward: (Double) -> Unit,
  ) {
    val commandCenter = MPRemoteCommandCenter.sharedCommandCenter()
    commandCenter.playCommand.setEnabled(true)
    commandCenter.playCommand.addTargetWithHandler {
      onPlay()
      MPRemoteCommandHandlerStatusSuccess
    }

    commandCenter.pauseCommand.setEnabled(true)
    commandCenter.pauseCommand.addTargetWithHandler {
      onPause()
      MPRemoteCommandHandlerStatusSuccess
    }

    commandCenter.changePlaybackPositionCommand.setEnabled(true)
    commandCenter.changePlaybackPositionCommand.addTargetWithHandler { event ->
      val position = (event as? MPChangePlaybackPositionCommandEvent)?.positionTime ?: 0.0
      onSeekToMillis((position * 1000).toLong())
      MPRemoteCommandHandlerStatusSuccess
    }

    commandCenter.skipForwardCommand.setEnabled(true)
    commandCenter.skipForwardCommand.addTargetWithHandler { event ->
      val interval = (event as? MPSkipIntervalCommandEvent)?.interval ?: 0.0
      onSkipForward(interval)
      MPRemoteCommandHandlerStatusSuccess
    }

    commandCenter.skipBackwardCommand.setEnabled(true)
    commandCenter.skipBackwardCommand.addTargetWithHandler { event ->
      val interval = (event as? MPSkipIntervalCommandEvent)?.interval ?: 0.0
      onSkipBackward(interval)
      MPRemoteCommandHandlerStatusSuccess
    }
  }

  override fun updateSkipIntervals(backwardSeconds: Double, forwardSeconds: Double) {
    val commandCenter = MPRemoteCommandCenter.sharedCommandCenter()
    commandCenter.skipBackwardCommand.preferredIntervals =
      listOf(NSNumber.numberWithDouble(backwardSeconds))
    commandCenter.skipForwardCommand.preferredIntervals =
      listOf(NSNumber.numberWithDouble(forwardSeconds))
  }

  override fun getNowPlayingInfo(): Map<Any?, Any?>? =
    MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo

  override fun setNowPlayingInfo(info: Map<Any?, Any?>?) {
    MPNowPlayingInfoCenter.defaultCenter().nowPlayingInfo = info
  }
}
