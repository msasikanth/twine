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

import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.data.repository.BrowserType
import dev.sasikanth.rss.reader.data.repository.SettingsRepository
import dev.sasikanth.rss.reader.di.scopes.ActivityScope
import kotlinx.coroutines.flow.first
import me.tatarka.inject.annotations.Inject
import platform.Foundation.NSURL
import platform.SafariServices.SFSafariViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIModalPresentationPageSheet
import platform.UIKit.UIViewController
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

@Inject
@ActivityScope
class IOSLinkHandler(
  private val uiViewControllerProvider: () -> UIViewController,
  private val settingsRepository: SettingsRepository,
) : LinkHandler {

  override suspend fun openLink(link: String?, useInAppBrowser: Boolean) {
    if (link.isNullOrBlank()) return

    val resolvedLink = UrlUtils.normalizeYouTubeEmbedUrl(link)
    val browserType = settingsRepository.browserType.first()
    val url = NSURL(string = resolvedLink)

    if (UrlUtils.youTubeVideoId(resolvedLink) != null && isYouTubeAppInstalled()) {
      openBrowser(url)
      return
    }

    when (browserType) {
      BrowserType.Default -> {
        val canOpenUrl = UIApplication.sharedApplication().canOpenURL(url)
        if (canOpenUrl && !useInAppBrowser) {
          openBrowser(url)
        } else {
          inAppBrowser(url)
        }
      }
      BrowserType.InApp -> {
        inAppBrowser(url)
      }
    }
  }

  override suspend fun close() {
    dispatch_async(dispatch_get_main_queue()) {
      var current: UIViewController? = uiViewControllerProvider()
      while (current != null) {
        if (current is SFSafariViewController) {
          current.dismissViewControllerAnimated(flag = true, completion = null)
          break
        }
        current = current.presentedViewController
      }
    }
  }

  private fun isYouTubeAppInstalled(): Boolean {
    return UIApplication.sharedApplication().canOpenURL(NSURL(string = "youtube://"))
  }

  private fun openBrowser(url: NSURL) {
    dispatch_async(dispatch_get_main_queue()) {
      UIApplication.sharedApplication().openURL(url, emptyMap<Any?, Any?>(), {})
    }
  }

  private fun inAppBrowser(url: NSURL) {
    try {
      val safari = SFSafariViewController(url)
      safari.modalPresentationStyle = UIModalPresentationPageSheet

      uiViewControllerProvider().presentViewController(safari, animated = true, completion = null)
    } catch (e: Exception) {
      openBrowser(url)
    }
  }
}
