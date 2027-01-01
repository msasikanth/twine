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

import android.annotation.SuppressLint
import android.app.Dialog
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Outline
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.createBitmap
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlin.math.abs

internal actual val isInlineYouTubePlayerSupported: Boolean = true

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
  val cornerRadiusPx = with(LocalDensity.current) { cornerRadius.toPx() }
  val mainHandler = remember { Handler(Looper.getMainLooper()) }
  val fullscreenHost = remember { AndroidFullscreenVideoHost() }
  var webViewRef by remember { mutableStateOf<WebView?>(null) }

  LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
    webViewRef?.let { webView ->
      webView.evaluateJavascript(PAUSE_YOUTUBE_VIDEO_JS, null)
      webView.onPause()
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { webViewRef?.onResume() }

  DisposableEffect(fullscreenHost) { onDispose { fullscreenHost.dismiss() } }

  key(videoId, startSeconds) {
    AndroidView(
      modifier = modifier,
      factory = { context ->
        val origin = normalizeYouTubeEmbedOrigin(context.packageName)
        val html =
          buildYouTubeEmbedHtml(
            videoId = videoId,
            origin = origin,
            bridgePostExpression = ANDROID_BRIDGE_POST_EXPRESSION,
            startSeconds = startSeconds,
          )

        createYouTubeWebView(
            context = context,
            origin = origin,
            cornerRadiusPx = cornerRadiusPx,
            fullscreenHost = fullscreenHost,
            mainHandler = mainHandler,
            onReady = { currentOnReady() },
            onPlaying = { currentOnPlaying() },
            onError = { currentOnError() },
            onOpenExternal = { url -> currentOnOpenExternal(url) },
          )
          .also { webView ->
            webViewRef = webView
            webView.loadDataWithBaseURL(origin, html, "text/html", "UTF-8", null)
          }
      },
      update = { webView ->
        webViewRef = webView
        webView.applyRoundedOutline(cornerRadiusPx)
      },
      onRelease = { webView ->
        if (webViewRef === webView) {
          webViewRef = null
        }
        fullscreenHost.dismiss()
        destroyYouTubeWebView(webView)
      },
    )
  }
}

@SuppressLint("SetJavaScriptEnabled")
private fun createYouTubeWebView(
  context: Context,
  origin: String,
  cornerRadiusPx: Float,
  fullscreenHost: AndroidFullscreenVideoHost,
  mainHandler: Handler,
  onReady: () -> Unit,
  onPlaying: () -> Unit,
  onError: () -> Unit,
  onOpenExternal: (String?) -> Unit,
): YouTubeEmbedWebView {
  return YouTubeEmbedWebView(context).apply {
    layoutParams =
      ViewGroup.LayoutParams(
        ViewGroup.LayoutParams.MATCH_PARENT,
        ViewGroup.LayoutParams.MATCH_PARENT,
      )
    setBackgroundColor(AndroidColor.BLACK)
    isVerticalScrollBarEnabled = false
    isHorizontalScrollBarEnabled = false
    overScrollMode = View.OVER_SCROLL_NEVER
    applyRoundedOutline(cornerRadiusPx)

    settings.apply {
      javaScriptEnabled = true
      domStorageEnabled = true
      mediaPlaybackRequiresUserGesture = false
      loadsImagesAutomatically = true
      setSupportMultipleWindows(false)
      allowFileAccess = false
      allowContentAccess = false
    }

    CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

    addJavascriptInterface(
      AndroidYouTubeJsBridge(
        mainHandler = mainHandler,
        onReady = onReady,
        onPlaying = onPlaying,
        onError = onError,
      ),
      YOUTUBE_BRIDGE_NAME,
    )

    webViewClient =
      object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
          val url = request.url?.toString()
          if (request.isForMainFrame) {
            if (shouldInterceptYouTubeMainFrameNavigation(url, origin)) {
              onOpenExternal(url)
              return true
            }
            return false
          }

          if (request.hasGesture() && isExternalYouTubeLink(url)) {
            onOpenExternal(url)
            return true
          }
          return false
        }

        override fun onReceivedError(
          view: WebView,
          request: WebResourceRequest,
          error: WebResourceError,
        ) {
          if (request.isForMainFrame || isFatalYouTubeEmbedErrorUrl(request.url?.toString())) {
            onError()
          }
        }

        override fun onReceivedHttpError(
          view: WebView,
          request: WebResourceRequest,
          errorResponse: WebResourceResponse,
        ) {
          if (
            errorResponse.statusCode >= 400 && isFatalYouTubeEmbedErrorUrl(request.url?.toString())
          ) {
            onError()
          }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
          onError()
          return true
        }
      }

    webChromeClient =
      object : WebChromeClient() {
        override fun getDefaultVideoPoster(): Bitmap {
          return createBitmap(1, 1).apply { eraseColor(AndroidColor.BLACK) }
        }

        override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
          if (view == null || callback == null) return
          fullscreenHost.show(context = context, customView = view, callback = callback)
        }

        override fun onHideCustomView() {
          fullscreenHost.dismiss()
        }
      }
  }
}

private fun View.applyRoundedOutline(cornerRadiusPx: Float) {
  clipToOutline = cornerRadiusPx > 0f
  outlineProvider =
    object : ViewOutlineProvider() {
      override fun getOutline(view: View, outline: Outline) {
        outline.setRoundRect(0, 0, view.width, view.height, cornerRadiusPx)
      }
    }
}

private fun destroyYouTubeWebView(webView: WebView) {
  try {
    webView.stopLoading()
    webView.loadUrl("about:blank")
    webView.removeJavascriptInterface(YOUTUBE_BRIDGE_NAME)
    webView.webChromeClient = null
    webView.webViewClient = WebViewClient()
    webView.onPause()
    (webView.parent as? ViewGroup)?.removeView(webView)
    webView.destroy()
  } catch (_: Throwable) {}
}

private class YouTubeEmbedWebView(context: Context) : WebView(context) {
  private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
  private var downX = 0f
  private var downY = 0f
  private var gestureDecided = false

  @SuppressLint("ClickableViewAccessibility")
  override fun onTouchEvent(event: MotionEvent): Boolean {
    when (event.actionMasked) {
      MotionEvent.ACTION_DOWN -> {
        downX = event.x
        downY = event.y
        gestureDecided = false
        parent?.requestDisallowInterceptTouchEvent(true)
      }
      MotionEvent.ACTION_MOVE -> {
        if (!gestureDecided) {
          val dx = abs(event.x - downX)
          val dy = abs(event.y - downY)
          if (dx > touchSlop || dy > touchSlop) {
            gestureDecided = true
            if (dy > dx) {
              parent?.requestDisallowInterceptTouchEvent(false)
            }
          }
        }
      }
      MotionEvent.ACTION_UP,
      MotionEvent.ACTION_CANCEL -> {
        gestureDecided = false
        parent?.requestDisallowInterceptTouchEvent(false)
      }
    }
    return super.onTouchEvent(event)
  }
}

private class AndroidYouTubeJsBridge(
  private val mainHandler: Handler,
  private val onReady: () -> Unit,
  private val onPlaying: () -> Unit,
  private val onError: () -> Unit,
) {
  @JavascriptInterface
  fun postMessage(rawMessage: String) {
    val event = parseYouTubeBridgeEvent(rawMessage) ?: return
    mainHandler.post {
      when (event.type) {
        YouTubeBridgeEventType.Ready -> onReady()
        YouTubeBridgeEventType.Playing -> onPlaying()
        YouTubeBridgeEventType.Error -> onError()
      }
    }
  }
}

private class AndroidFullscreenVideoHost {
  private var dialog: Dialog? = null
  private var customView: View? = null
  private var customViewCallback: WebChromeClient.CustomViewCallback? = null
  private var isDismissing = false

  fun show(context: Context, customView: View, callback: WebChromeClient.CustomViewCallback) {
    if (this.customView != null) {
      callback.onCustomViewHidden()
      return
    }

    val container =
      FrameLayout(context).apply {
        setBackgroundColor(AndroidColor.BLACK)
        addView(
          customView,
          FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT,
          ),
        )
      }

    val fullscreenDialog =
      Dialog(context, android.R.style.Theme_Black_NoTitleBar_Fullscreen).apply {
        setContentView(container)
        setCancelable(true)
        setOnDismissListener { dismiss() }
      }

    this.customView = customView
    this.customViewCallback = callback
    this.dialog = fullscreenDialog

    fullscreenDialog.window?.let { window ->
      WindowCompat.setDecorFitsSystemWindows(window, false)
      window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
      WindowInsetsControllerCompat(window, window.decorView).apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        hide(WindowInsetsCompat.Type.systemBars())
      }
    }

    fullscreenDialog.show()
  }

  fun dismiss() {
    if (isDismissing) return
    isDismissing = true
    try {
      val activeView = customView
      val activeCallback = customViewCallback
      val activeDialog = dialog
      customView = null
      customViewCallback = null
      dialog = null

      (activeView?.parent as? ViewGroup)?.removeView(activeView)
      if (activeDialog?.isShowing == true) {
        activeDialog.setOnDismissListener(null)
        activeDialog.dismiss()
      }
      activeCallback?.onCustomViewHidden()
    } finally {
      isDismissing = false
    }
  }
}

private const val ANDROID_BRIDGE_POST_EXPRESSION =
  "window.$YOUTUBE_BRIDGE_NAME && window.$YOUTUBE_BRIDGE_NAME.postMessage(msg);"
