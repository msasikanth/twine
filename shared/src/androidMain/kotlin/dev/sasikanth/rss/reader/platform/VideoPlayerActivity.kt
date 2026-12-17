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

import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.net.toUri
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonClose
import twine.shared.generated.resources.openInBrowser
import twine.shared.generated.resources.videoPlaybackError

private val CloseButtonScrim = Color.Black.copy(alpha = 0.65f)

class VideoPlayerActivity : ComponentActivity() {

  private var exoPlayer: ExoPlayer? = null
  private var controlsVisible by mutableStateOf(true)
  private var playbackFailed by mutableStateOf(false)

  @OptIn(UnstableApi::class)
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)

    val videoUrl = intent.getStringExtra(EXTRA_VIDEO_URL)
    if (videoUrl.isNullOrBlank()) {
      finish()
      return
    }

    enableEdgeToEdge(
      statusBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
      navigationBarStyle = SystemBarStyle.dark(AndroidColor.TRANSPARENT),
    )

    val insetsController =
      WindowInsetsControllerCompat(window, window.decorView).apply {
        systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
      }

    val httpDataSourceFactory = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
    val mediaSourceFactory = DefaultMediaSourceFactory(httpDataSourceFactory)
    val audioAttributes =
      AudioAttributes.Builder()
        .setUsage(C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

    val player =
      ExoPlayer.Builder(this)
        .setMediaSourceFactory(mediaSourceFactory)
        .setAudioAttributes(audioAttributes, true)
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
          addListener(
            object : Player.Listener {
              override fun onPlayerError(error: PlaybackException) {
                playbackFailed = true
                controlsVisible = true
                insetsController.show(WindowInsetsCompat.Type.systemBars())
              }
            }
          )
          setMediaItem(MediaItem.fromUri(videoUrl))
          playWhenReady = true
          prepare()
        }
    exoPlayer = player

    setContent {
      AppTheme(useDarkTheme = true) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
          AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
              PlayerView(context).apply {
                this.player = player
                keepScreenOn = true
                useController = true
                setShowNextButton(false)
                setShowPreviousButton(false)
                setControllerVisibilityListener(
                  PlayerView.ControllerVisibilityListener { visibility ->
                    val isVisible = visibility == View.VISIBLE
                    controlsVisible = isVisible
                    if (isVisible) {
                      insetsController.show(WindowInsetsCompat.Type.systemBars())
                    } else {
                      insetsController.hide(WindowInsetsCompat.Type.systemBars())
                    }
                  }
                )
              }
            },
          )

          if (playbackFailed) {
            Column(
              modifier = Modifier.align(Alignment.Center).padding(24.dp),
              horizontalAlignment = Alignment.CenterHorizontally,
              verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
              Text(
                text = stringResource(Res.string.videoPlaybackError),
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
              )

              Button(
                onClick = {
                  runCatching { startActivity(Intent(Intent.ACTION_VIEW, videoUrl.toUri())) }
                  finish()
                },
                colors =
                  ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black,
                  ),
              ) {
                Text(text = stringResource(Res.string.openInBrowser))
              }
            }
          }

          AnimatedVisibility(
            visible = controlsVisible || playbackFailed,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier =
              Modifier.align(Alignment.TopStart)
                .statusBarsPadding()
                .displayCutoutPadding()
                .padding(16.dp),
          ) {
            CircularIconButton(
              icon = TwineIcons.Close,
              label = stringResource(Res.string.buttonClose),
              backgroundColor = CloseButtonScrim,
              contentColor = Color.White,
              onClick = ::finish,
            )
          }
        }
      }
    }
  }

  override fun onPause() {
    super.onPause()
    exoPlayer?.pause()
  }

  override fun onDestroy() {
    exoPlayer?.release()
    exoPlayer = null
    super.onDestroy()
  }

  companion object {
    private const val EXTRA_VIDEO_URL = "extra_video_url"

    fun createIntent(context: Context, url: String): Intent {
      return Intent(context, VideoPlayerActivity::class.java).putExtra(EXTRA_VIDEO_URL, url)
    }
  }
}
