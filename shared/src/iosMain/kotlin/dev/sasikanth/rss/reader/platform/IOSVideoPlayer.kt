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

package dev.sasikanth.rss.reader.platform

import dev.sasikanth.rss.reader.di.scopes.ActivityScope
import kotlinx.cinterop.ExperimentalForeignApi
import me.tatarka.inject.annotations.Inject
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.AVFoundation.AVPlayer
import platform.AVFoundation.play
import platform.AVKit.AVPlayerViewController
import platform.Foundation.NSURL
import platform.UIKit.UIViewController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@OptIn(ExperimentalForeignApi::class)
@Inject
@ActivityScope
class IOSVideoPlayer(private val uiViewControllerProvider: () -> UIViewController) : VideoPlayer {

  override fun play(url: String) {
    if (url.isBlank()) return

    dispatch_async(dispatch_get_main_queue()) {
      val nsUrl = NSURL.URLWithString(url) ?: return@dispatch_async

      val audioSession = AVAudioSession.sharedInstance()
      if (audioSession.category != AVAudioSessionCategoryPlayback) {
        audioSession.setCategory(AVAudioSessionCategoryPlayback, null)
      }
      audioSession.setActive(true, null)

      val player = AVPlayer(uRL = nsUrl)
      val playerController = AVPlayerViewController().apply { this.player = player }

      var presenter = uiViewControllerProvider()
      while (presenter.presentedViewController != null) {
        presenter = presenter.presentedViewController!!
      }

      presenter.presentViewController(
        playerController,
        animated = true,
        completion = { player.play() },
      )
    }
  }
}
