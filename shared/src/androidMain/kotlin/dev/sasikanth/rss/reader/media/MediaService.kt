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
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.FlagSet
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.Player
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.FileDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.CacheBitmapLoader
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import coil3.ImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.SettableFuture
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import java.util.concurrent.CopyOnWriteArraySet
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
class MediaService : MediaSessionService() {

  private var mediaSession: MediaSession? = null
  private var exoPlayerWrapper: DynamicSeekForwardingPlayer? = null
  private var speechPlayer: AndroidSpeechMediaPlayer? = null
  private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

  override fun onCreate() {
    super.onCreate()
    val cacheDataSourceFactory =
      CacheDataSource.Factory()
        .setCache(AudioCacheProvider.cache)
        .setUpstreamDataSourceFactory(
          DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).setUserAgent("Twine")
        )

    val mediaDataSourceFactory = LocalOrCachedDataSourceFactory(cacheDataSourceFactory)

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
        .setMediaSourceFactory(DefaultMediaSourceFactory(mediaDataSourceFactory))
        .build()

    val player = DynamicSeekForwardingPlayer(exoPlayer)
    exoPlayerWrapper = player

    val localSpeechPlayer =
      MediaServiceDependencies.speechSynthesizer?.let { synthesizer ->
        AndroidSpeechMediaPlayer(
          context = this,
          synthesizer = synthesizer,
          initialSeekBackIncrementMs = AudioSeekDuration.Default.millis,
          initialSeekForwardIncrementMs = AudioSeekDuration.Default.millis,
        )
      }
    speechPlayer = localSpeechPlayer

    MediaServiceDependencies.articleTtsManager?.addBeforeDeleteHook {
      serviceScope.launch {
        localSpeechPlayer?.stopSpeech()
        if (mediaSession?.player === localSpeechPlayer) {
          mediaSession?.setPlayer(player)
        }
      }
    }

    val sessionActivityIntent =
      Intent(Intent.ACTION_VIEW, Uri.parse("twine://reader/currently-playing")).apply {
        setPackage(packageName)
        resolveDeepLinkComponent(this)?.let { component = it }
      }

    val sessionCallback =
      object : MediaSession.Callback {
        override fun onConnectAsync(
          session: MediaSession,
          controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.ConnectionResult> {
          val builder = MediaSession.ConnectionResult.AcceptedResultBuilder(session, controller)
          if (controller.isTrusted) {
            val baseResult = builder.build()
            val sessionCommands =
              baseResult.availableSessionCommands
                .buildUpon()
                .add(SessionCommand(CMD_PLAY_SPEECH, Bundle.EMPTY))
                .add(SessionCommand(CMD_SET_SPEECH_VOICE, Bundle.EMPTY))
                .add(SessionCommand(CMD_USE_EXO_PLAYER, Bundle.EMPTY))
                .build()
            builder.setAvailableSessionCommands(sessionCommands)
          }
          return Futures.immediateFuture(builder.build())
        }

        override fun onCustomCommand(
          session: MediaSession,
          controller: MediaSession.ControllerInfo,
          customCommand: SessionCommand,
          args: Bundle,
        ): ListenableFuture<SessionResult> {
          when (customCommand.customAction) {
            CMD_PLAY_SPEECH -> {
              val activeSpeech = localSpeechPlayer
              if (activeSpeech == null) {
                return Futures.immediateFuture(
                  SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED)
                )
              }
              val postId = args.getString(ARG_POST_ID).orEmpty()
              val title = args.getString(ARG_TITLE).orEmpty()
              val artist = args.getString(ARG_ARTIST).orEmpty()
              val coverUrl = args.getString(ARG_COVER_URL)
              val segments = args.getStringArrayList(ARG_SEGMENTS)?.toList().orEmpty()
              val voiceId = args.getInt(ARG_VOICE_ID, 0)
              val speed = args.getFloat(ARG_SPEED, 1f)
              exoPlayer.pause()
              exoPlayer.clearMediaItems()
              activeSpeech.startSpeech(
                postId = postId,
                title = title,
                artist = artist,
                coverUrl = coverUrl,
                segments = segments,
                voiceId = voiceId,
                speed = speed,
              )
              session.setPlayer(activeSpeech)
              return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            CMD_SET_SPEECH_VOICE -> {
              val voiceId = args.getInt(ARG_VOICE_ID, 0)
              localSpeechPlayer?.setVoice(voiceId)
              return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
            CMD_USE_EXO_PLAYER -> {
              localSpeechPlayer?.stopSpeech()
              if (session.player !== player) {
                session.setPlayer(player)
              }
              return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
            }
          }
          return super.onCustomCommand(session, controller, customCommand, args)
        }
      }

    val sessionBuilder =
      MediaSession.Builder(this, player)
        .setCallback(sessionCallback)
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
    MediaServiceDependencies.imageLoader?.let { imageLoader ->
      sessionBuilder.setBitmapLoader(
        CacheBitmapLoader(
          CoilBitmapLoader(
            context = this,
            imageLoader = imageLoader,
            scope = serviceScope,
            delegate = DataSourceBitmapLoader.Builder(this).build(),
          )
        )
      )
    }
    val session = sessionBuilder.build()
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
            localSpeechPlayer?.updateSeekIncrements(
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
    speechPlayer?.stopSpeech()
    speechPlayer = null
    mediaSession?.run {
      release()
      mediaSession = null
    }
    exoPlayerWrapper?.release()
    exoPlayerWrapper = null
    super.onDestroy()
  }

  override fun onTaskRemoved(rootIntent: Intent?) {
    stopSelf()
  }

  companion object {
    const val CMD_PLAY_SPEECH = "dev.sasikanth.rss.reader.CMD_PLAY_SPEECH"
    const val CMD_SET_SPEECH_VOICE = "dev.sasikanth.rss.reader.CMD_SET_SPEECH_VOICE"
    const val CMD_USE_EXO_PLAYER = "dev.sasikanth.rss.reader.CMD_USE_EXO_PLAYER"
    const val ARG_POST_ID = "post_id"
    const val ARG_TITLE = "title"
    const val ARG_ARTIST = "artist"
    const val ARG_COVER_URL = "cover_url"
    const val ARG_SEGMENTS = "segments"
    const val ARG_VOICE_ID = "voice_id"
    const val ARG_SPEED = "speed"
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

@OptIn(UnstableApi::class)
private class LocalOrCachedDataSourceFactory(
  private val remoteDataSourceFactory: DataSource.Factory
) : DataSource.Factory {
  override fun createDataSource(): DataSource = LocalOrCachedDataSource(remoteDataSourceFactory)
}

@OptIn(UnstableApi::class)
private class LocalOrCachedDataSource(private val remoteDataSourceFactory: DataSource.Factory) :
  DataSource {
  private val transferListeners = mutableListOf<TransferListener>()
  private var activeDataSource: DataSource? = null

  override fun addTransferListener(transferListener: TransferListener) {
    transferListeners.add(transferListener)
    activeDataSource?.addTransferListener(transferListener)
  }

  override fun open(dataSpec: DataSpec): Long {
    val dataSource =
      if (dataSpec.uri.scheme == "file") {
        FileDataSource()
      } else {
        remoteDataSourceFactory.createDataSource()
      }
    transferListeners.forEach { dataSource.addTransferListener(it) }
    activeDataSource = dataSource
    return dataSource.open(dataSpec)
  }

  override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
    return activeDataSource?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT
  }

  override fun getUri(): Uri? = activeDataSource?.uri

  override fun getResponseHeaders(): Map<String, List<String>> =
    activeDataSource?.responseHeaders ?: emptyMap()

  override fun close() {
    try {
      activeDataSource?.close()
    } finally {
      activeDataSource = null
    }
  }
}

@OptIn(UnstableApi::class)
private class CoilBitmapLoader(
  private val context: Context,
  private val imageLoader: ImageLoader,
  private val scope: CoroutineScope,
  private val delegate: DataSourceBitmapLoader,
) : BitmapLoader {

  override fun supportsMimeType(mimeType: String): Boolean = delegate.supportsMimeType(mimeType)

  override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = delegate.decodeBitmap(data)

  override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
    val future = SettableFuture.create<Bitmap>()
    val uriString = uri.toString()
    scope.launch(Dispatchers.IO) {
      try {
        val request =
          ImageRequest.Builder(context)
            .data(uriString)
            .diskCacheKey(uriString)
            .allowHardware(false)
            .build()
        when (val result = imageLoader.execute(request)) {
          is SuccessResult -> future.set(result.image.toBitmap())
          is ErrorResult -> future.setException(result.throwable)
        }
      } catch (e: CancellationException) {
        future.cancel(false)
        throw e
      } catch (t: Throwable) {
        future.setException(t)
      }
    }
    return future
  }
}
