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

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class MediaService : MediaSessionService() {

  private var mediaSession: MediaSession? = null
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  override fun onCreate() {
    super.onCreate()
    val cacheDataSourceFactory =
      CacheDataSource.Factory()
        .setCache(AudioCacheProvider.cache)
        .setUpstreamDataSourceFactory(
          DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("Twine")
        )

    val exoPlayer =
      ExoPlayer.Builder(this)
        .setSeekBackIncrementMs(AudioSeekDuration.Default.millis)
        .setSeekForwardIncrementMs(AudioSeekDuration.Default.millis)
        .setAudioAttributes(
          AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
            .setUsage(C.USAGE_MEDIA)
            .build(),
          true,
        )
        .setMediaSourceFactory(DefaultMediaSourceFactory(cacheDataSourceFactory))
        .build()

    val player = DynamicSeekForwardingPlayer(exoPlayer)

    val sessionActivityIntent =
      Intent(Intent.ACTION_VIEW, Uri.parse("twine://reader/currently-playing")).apply {
        setPackage(packageName)
        resolveDeepLinkComponent(this)?.let { component = it }
      }

    val session =
      MediaSession.Builder(this, player)
        .setSessionActivity(
          PendingIntent.getActivity(
            this,
            0,
            sessionActivityIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
          )
        )
        .setMediaButtonPreferences(
          buildSeekButtonPreferences(
            seekBackwardDuration = AudioSeekDuration.Default,
            seekForwardDuration = AudioSeekDuration.Default,
          )
        )
        .build()
    mediaSession = session

    MediaServiceDependencies.settingsRepository?.let { settingsRepository ->
      serviceScope.launch {
        combine(
            settingsRepository.audioSeekBackwardDuration,
            settingsRepository.audioSeekForwardDuration,
          ) { backward, forward ->
            backward to forward
          }
          .collect { (backward, forward) ->
            player.updateSeekIncrements(
              seekBackMs = backward.millis,
              seekForwardMs = forward.millis,
            )
            session.setMediaButtonPreferences(
              buildSeekButtonPreferences(
                seekBackwardDuration = backward,
                seekForwardDuration = forward,
              )
            )
          }
      }
    }
  }

  private fun buildSeekButtonPreferences(
    seekBackwardDuration: AudioSeekDuration,
    seekForwardDuration: AudioSeekDuration,
  ): List<CommandButton> {
    val seekBackIcon =
      when (seekBackwardDuration) {
        AudioSeekDuration.Five -> CommandButton.ICON_SKIP_BACK_5
        AudioSeekDuration.Ten -> CommandButton.ICON_SKIP_BACK_10
        AudioSeekDuration.Fifteen -> CommandButton.ICON_SKIP_BACK_15
        AudioSeekDuration.Twenty -> CommandButton.ICON_SKIP_BACK
        AudioSeekDuration.Thirty -> CommandButton.ICON_SKIP_BACK_30
      }
    val seekForwardIcon =
      when (seekForwardDuration) {
        AudioSeekDuration.Five -> CommandButton.ICON_SKIP_FORWARD_5
        AudioSeekDuration.Ten -> CommandButton.ICON_SKIP_FORWARD_10
        AudioSeekDuration.Fifteen -> CommandButton.ICON_SKIP_FORWARD_15
        AudioSeekDuration.Twenty -> CommandButton.ICON_SKIP_FORWARD
        AudioSeekDuration.Thirty -> CommandButton.ICON_SKIP_FORWARD_30
      }

    return listOf(
      CommandButton.Builder(seekBackIcon)
        .setPlayerCommand(Player.COMMAND_SEEK_BACK)
        .setSlots(CommandButton.SLOT_BACK)
        .setDisplayName("${seekBackwardDuration.seconds}s")
        .build(),
      CommandButton.Builder(seekForwardIcon)
        .setPlayerCommand(Player.COMMAND_SEEK_FORWARD)
        .setSlots(CommandButton.SLOT_FORWARD)
        .setDisplayName("${seekForwardDuration.seconds}s")
        .build(),
    )
  }

  // Resolving the component ourselves instead of using `getLaunchIntentForPackage`, which throws
  // on some devices where the resolved activity info has a null class name.
  private fun resolveDeepLinkComponent(intent: Intent): ComponentName? {
    val activityInfo =
      runCatching { packageManager.resolveActivity(intent, 0)?.activityInfo }.getOrNull()
    val className = activityInfo?.name ?: return null
    return ComponentName(activityInfo.packageName ?: packageName, className)
  }

  override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
    return mediaSession
  }

  override fun onDestroy() {
    serviceScope.cancel()
    mediaSession?.run {
      player.release()
      release()
      mediaSession = null
    }
    super.onDestroy()
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    stopSelf()
  }
}

@OptIn(UnstableApi::class)
internal class DynamicSeekForwardingPlayer(
  player: Player,
  initialSeekBackIncrementMs: Long = AudioSeekDuration.Default.millis,
  initialSeekForwardIncrementMs: Long = AudioSeekDuration.Default.millis,
) : ForwardingPlayer(player) {

  private val listeners = CopyOnWriteArraySet<Player.Listener>()
  private var seekBackIncrementMs: Long = initialSeekBackIncrementMs
  private var seekForwardIncrementMs: Long = initialSeekForwardIncrementMs

  override fun addListener(listener: Player.Listener) {
    listeners.add(listener)
    super.addListener(listener)
  }

  override fun removeListener(listener: Player.Listener) {
    listeners.remove(listener)
    super.removeListener(listener)
  }

  override fun getSeekBackIncrement(): Long = seekBackIncrementMs

  override fun getSeekForwardIncrement(): Long = seekForwardIncrementMs

  override fun seekBack() {
    val target = (currentPosition - seekBackIncrementMs).coerceAtLeast(0L)
    seekTo(target)
  }

  override fun seekForward() {
    val target = currentPosition + seekForwardIncrementMs
    val mediaDuration = duration
    val clamped =
      if (mediaDuration != C.TIME_UNSET && mediaDuration > 0L) {
        target.coerceAtMost(mediaDuration)
      } else {
        target
      }
    seekTo(clamped)
  }

  fun updateSeekIncrements(seekBackMs: Long, seekForwardMs: Long) {
    val backChanged = seekBackIncrementMs != seekBackMs
    val forwardChanged = seekForwardIncrementMs != seekForwardMs
    if (!backChanged && !forwardChanged) return

    seekBackIncrementMs = seekBackMs
    seekForwardIncrementMs = seekForwardMs

    val eventsBuilder = FlagSet.Builder()
    if (backChanged) {
      eventsBuilder.add(Player.EVENT_SEEK_BACK_INCREMENT_CHANGED)
    }
    if (forwardChanged) {
      eventsBuilder.add(Player.EVENT_SEEK_FORWARD_INCREMENT_CHANGED)
    }
    val events = Player.Events(eventsBuilder.build())

    listeners.forEach { listener ->
      if (backChanged) {
        listener.onSeekBackIncrementChanged(seekBackMs)
      }
      if (forwardChanged) {
        listener.onSeekForwardIncrementChanged(seekForwardMs)
      }
      listener.onEvents(this, events)
    }
  }
}
