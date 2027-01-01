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

package dev.sasikanth.rss.reader.reader.page.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.UIKitView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCSignatureOverride
import kotlinx.cinterop.readValue
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.setActive
import platform.CoreGraphics.CGRectZero
import platform.Foundation.NSBundle
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.QuartzCore.kCACornerCurveContinuous
import platform.UIKit.UIColor
import platform.WebKit.WKAudiovisualMediaTypeNone
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKNavigationTypeLinkActivated
import platform.WebKit.WKScriptMessage
import platform.WebKit.WKScriptMessageHandlerProtocol
import platform.WebKit.WKUIDelegateProtocol
import platform.WebKit.WKUserContentController
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWindowFeatures
import platform.darwin.NSObject

internal actual val isInlineYouTubePlayerSupported: Boolean = true

@OptIn(ExperimentalForeignApi::class)
@Composable
internal actual fun PlatformYouTubeEmbedWebView(
  videoId: String,
  startSeconds: Long?,
  cornerRadius: Dp,
  onReady: () -> Unit,
  onPlaying: () -> Unit,
  onError: () -> Unit,
  onOpenExternal: (String?) -> Unit,
  modifier: Modifier,
) {
  val currentOnReady by rememberUpdatedState(onReady)
  val currentOnPlaying by rememberUpdatedState(onPlaying)
  val currentOnError by rememberUpdatedState(onError)
  val currentOnOpenExternal by rememberUpdatedState(onOpenExternal)
  var webViewRef by remember { mutableStateOf<WKWebView?>(null) }

  LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { webViewRef?.let(::pauseIosYouTubeWebView) }

  LifecycleEventEffect(Lifecycle.Event.ON_STOP) { webViewRef?.let(::pauseIosYouTubeWebView) }

  key(videoId, startSeconds) {
    val origin = remember { normalizeYouTubeEmbedOrigin(NSBundle.mainBundle.bundleIdentifier) }
    val scriptHandler = remember {
      IosYouTubeScriptMessageHandler(
        onReady = { currentOnReady() },
        onPlaying = {
          activateIosPlaybackAudioSession()
          currentOnPlaying()
        },
        onError = { currentOnError() },
      )
    }
    val navigationDelegate =
      remember(origin) {
        IosYouTubeNavigationDelegate(
          baseOrigin = origin,
          onError = { currentOnError() },
          onOpenExternal = { url -> currentOnOpenExternal(url) },
        )
      }
    val uiDelegate = remember {
      IosYouTubeUiDelegate(onOpenExternal = { url -> currentOnOpenExternal(url) })
    }

    UIKitView(
      modifier = modifier,
      factory = {
        activateIosPlaybackAudioSession()

        val userContentController =
          WKUserContentController().apply {
            addScriptMessageHandler(scriptHandler, YOUTUBE_BRIDGE_NAME)
          }
        val configuration =
          WKWebViewConfiguration().apply {
            this.userContentController = userContentController
            allowsInlineMediaPlayback = true
            allowsPictureInPictureMediaPlayback = false
            mediaTypesRequiringUserActionForPlayback = WKAudiovisualMediaTypeNone
          }

        val webView =
          WKWebView(frame = CGRectZero.readValue(), configuration = configuration).apply {
            opaque = false
            backgroundColor = UIColor.blackColor
            clipsToBounds = true
            layer.cornerRadius = cornerRadius.value.toDouble()
            layer.cornerCurve = kCACornerCurveContinuous
            scrollView.scrollEnabled = false
            scrollView.bounces = false
            scrollView.backgroundColor = UIColor.blackColor
            this.navigationDelegate = navigationDelegate
            this.UIDelegate = uiDelegate
          }

        val html =
          buildYouTubeEmbedHtml(
            videoId = videoId,
            origin = origin,
            bridgePostExpression = IOS_BRIDGE_POST_EXPRESSION,
            startSeconds = startSeconds,
          )
        webView.loadHTMLString(html, baseURL = NSURL(string = origin))
        webViewRef = webView
        webView
      },
      update = { webView ->
        webViewRef = webView
        webView.layer.cornerRadius = cornerRadius.value.toDouble()
      },
      onRelease = { webView ->
        if (webViewRef === webView) {
          webViewRef = null
        }
        scriptHandler.clear()
        navigationDelegate.clear()
        uiDelegate.clear()
        pauseIosYouTubeWebView(webView)
        webView.stopLoading()
        webView.navigationDelegate = null
        webView.UIDelegate = null
        webView.configuration.userContentController.removeScriptMessageHandlerForName(
          YOUTUBE_BRIDGE_NAME
        )
        webView.loadHTMLString("", baseURL = null)
      },
    )
  }
}

private fun pauseIosYouTubeWebView(webView: WKWebView) {
  webView.pauseAllMediaPlaybackWithCompletionHandler(null)
  webView.evaluateJavaScript(PAUSE_YOUTUBE_VIDEO_JS, completionHandler = null)
}

@OptIn(ExperimentalForeignApi::class)
private fun activateIosPlaybackAudioSession() {
  val audioSession = AVAudioSession.sharedInstance()
  if (audioSession.category != AVAudioSessionCategoryPlayback) {
    audioSession.setCategory(AVAudioSessionCategoryPlayback, null)
  }
  audioSession.setActive(true, null)
}

private class IosYouTubeScriptMessageHandler(
  var onReady: (() -> Unit)? = null,
  var onPlaying: (() -> Unit)? = null,
  var onError: (() -> Unit)? = null,
) : NSObject(), WKScriptMessageHandlerProtocol {

  override fun userContentController(
    userContentController: WKUserContentController,
    didReceiveScriptMessage: WKScriptMessage,
  ) {
    val body = didReceiveScriptMessage.body as? String ?: return
    val event = parseYouTubeBridgeEvent(body) ?: return
    when (event.type) {
      YouTubeBridgeEventType.Ready -> onReady?.invoke()
      YouTubeBridgeEventType.Playing -> onPlaying?.invoke()
      YouTubeBridgeEventType.Error -> onError?.invoke()
    }
  }

  fun clear() {
    onReady = null
    onPlaying = null
    onError = null
  }
}

private class IosYouTubeNavigationDelegate(
  private val baseOrigin: String,
  var onError: (() -> Unit)? = null,
  var onOpenExternal: ((String?) -> Unit)? = null,
) : NSObject(), WKNavigationDelegateProtocol {

  override fun webView(
    webView: WKWebView,
    decidePolicyForNavigationAction: WKNavigationAction,
    decisionHandler: (WKNavigationActionPolicy) -> Unit,
  ) {
    val url = decidePolicyForNavigationAction.request.URL?.absoluteString
    val targetFrame = decidePolicyForNavigationAction.targetFrame
    val isMainFrame = targetFrame == null || targetFrame.isMainFrame()

    if (isMainFrame && shouldInterceptYouTubeMainFrameNavigation(url, baseOrigin)) {
      onOpenExternal?.invoke(url)
      decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
      return
    }

    if (
      !isMainFrame &&
        decidePolicyForNavigationAction.navigationType == WKNavigationTypeLinkActivated &&
        isExternalYouTubeLink(url)
    ) {
      onOpenExternal?.invoke(url)
      decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyCancel)
      return
    }

    decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyAllow)
  }

  @ObjCSignatureOverride
  override fun webView(webView: WKWebView, didFailNavigation: WKNavigation?, withError: NSError) {
    if (withError.code != NS_URL_ERROR_CANCELLED) {
      onError?.invoke()
    }
  }

  @ObjCSignatureOverride
  override fun webView(
    webView: WKWebView,
    didFailProvisionalNavigation: WKNavigation?,
    withError: NSError,
  ) {
    if (withError.code != NS_URL_ERROR_CANCELLED) {
      onError?.invoke()
    }
  }

  override fun webViewWebContentProcessDidTerminate(webView: WKWebView) {
    onError?.invoke()
  }

  fun clear() {
    onError = null
    onOpenExternal = null
  }
}

private class IosYouTubeUiDelegate(var onOpenExternal: ((String?) -> Unit)? = null) :
  NSObject(), WKUIDelegateProtocol {

  override fun webView(
    webView: WKWebView,
    createWebViewWithConfiguration: WKWebViewConfiguration,
    forNavigationAction: WKNavigationAction,
    windowFeatures: WKWindowFeatures,
  ): WKWebView? {
    val url = forNavigationAction.request.URL?.absoluteString
    if (!url.isNullOrBlank()) {
      onOpenExternal?.invoke(url)
    }
    return null
  }

  fun clear() {
    onOpenExternal = null
  }
}

private const val NS_URL_ERROR_CANCELLED = -999L
private const val IOS_BRIDGE_POST_EXPRESSION =
  "window.webkit && window.webkit.messageHandlers && window.webkit.messageHandlers.$YOUTUBE_BRIDGE_NAME && window.webkit.messageHandlers.$YOUTUBE_BRIDGE_NAME.postMessage(msg);"
