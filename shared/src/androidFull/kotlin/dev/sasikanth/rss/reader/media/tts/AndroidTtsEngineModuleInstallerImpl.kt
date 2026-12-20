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

package dev.sasikanth.rss.reader.media.tts

import android.content.Context
import co.touchlab.kermit.Logger
import com.google.android.play.core.splitcompat.SplitCompat
import com.google.android.play.core.splitinstall.SplitInstallException
import com.google.android.play.core.splitinstall.SplitInstallManagerFactory
import com.google.android.play.core.splitinstall.SplitInstallRequest
import com.google.android.play.core.splitinstall.SplitInstallStateUpdatedListener
import com.google.android.play.core.splitinstall.model.SplitInstallErrorCode
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus
import dev.sasikanth.rss.reader.di.scopes.AppScope
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.suspendCancellableCoroutine
import me.tatarka.inject.annotations.Inject

@Inject
@AppScope
class AndroidTtsEngineModuleInstallerImpl(private val context: Context) :
  AndroidTtsEngineModuleInstaller {

  private val splitInstallManager by lazy { SplitInstallManagerFactory.create(context) }

  override fun isEngineInstalled(): Boolean {
    return isFactoryClassLoadable() || TTS_MODULE_NAME in splitInstallManager.installedModules
  }

  override suspend fun ensureEngineInstalled(
    onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
  ) {
    if (isFactoryClassLoadable()) return
    if (TTS_MODULE_NAME in splitInstallManager.installedModules) {
      SplitCompat.install(context)
      if (isFactoryClassLoadable()) return
    }

    suspendCancellableCoroutine { continuation ->
      var sessionId = -1
      var finished = false
      var confirmationRequested = false

      lateinit var listener: SplitInstallStateUpdatedListener

      fun cleanup() {
        splitInstallManager.unregisterListener(listener)
      }

      listener = SplitInstallStateUpdatedListener { state ->
        if (finished) return@SplitInstallStateUpdatedListener
        if (sessionId != -1 && state.sessionId() != sessionId) {
          return@SplitInstallStateUpdatedListener
        }

        when (state.status()) {
          SplitInstallSessionStatus.DOWNLOADING -> {
            onProgress(state.bytesDownloaded(), state.totalBytesToDownload())
          }
          SplitInstallSessionStatus.REQUIRES_USER_CONFIRMATION -> {
            if (!confirmationRequested) {
              confirmationRequested = true
              val resolutionIntent = state.resolutionIntent()
              val launched =
                resolutionIntent != null &&
                  AndroidTtsSplitConfirmationBridge.launch(resolutionIntent.intentSender)
              if (!launched) {
                finished = true
                cleanup()
                if (continuation.isActive) {
                  continuation.resumeWithException(
                    IllegalStateException("Confirmation required to download voice engine")
                  )
                }
              }
            }
          }
          SplitInstallSessionStatus.INSTALLED -> {
            SplitCompat.install(context)
            finished = true
            cleanup()
            if (continuation.isActive) {
              continuation.resume(Unit)
            }
          }
          SplitInstallSessionStatus.FAILED -> {
            finished = true
            cleanup()
            if (continuation.isActive) {
              continuation.resumeWithException(mapErrorCode(state.errorCode()))
            }
          }
          SplitInstallSessionStatus.CANCELED -> {
            finished = true
            cleanup()
            if (continuation.isActive) {
              continuation.cancel()
            }
          }
          else -> Unit
        }
      }

      splitInstallManager.registerListener(listener)

      continuation.invokeOnCancellation {
        finished = true
        cleanup()
        if (sessionId != -1) {
          runCatching { splitInstallManager.cancelInstall(sessionId) }
        }
      }

      val request = SplitInstallRequest.newBuilder().addModule(TTS_MODULE_NAME).build()
      splitInstallManager
        .startInstall(request)
        .addOnSuccessListener { id ->
          sessionId = id
          if (id == 0 && !finished) {
            SplitCompat.install(context)
            finished = true
            cleanup()
            if (continuation.isActive) {
              continuation.resume(Unit)
            }
          }
        }
        .addOnFailureListener { error ->
          if (!finished) {
            finished = true
            cleanup()
            val mapped =
              if (error is SplitInstallException) {
                mapErrorCode(error.errorCode)
              } else {
                error
              }
            if (continuation.isActive) {
              continuation.resumeWithException(mapped)
            }
          }
        }
    }
  }

  override fun uninstallIfSupported() {
    runCatching { splitInstallManager.deferredUninstall(listOf(TTS_MODULE_NAME)) }
      .onFailure { Logger.w(it) { "Failed to schedule deferred uninstall for $TTS_MODULE_NAME" } }
  }

  private fun isFactoryClassLoadable(): Boolean {
    return runCatching { Class.forName(SHERPA_ANDROID_ENGINE_FACTORY_CLASS) }.isSuccess
  }

  private fun mapErrorCode(errorCode: Int): IllegalStateException {
    val message =
      when (errorCode) {
        SplitInstallErrorCode.API_NOT_AVAILABLE,
        SplitInstallErrorCode.MODULE_UNAVAILABLE -> "Voice engine download requires Google Play"
        SplitInstallErrorCode.NETWORK_ERROR -> "Network error downloading voice engine"
        SplitInstallErrorCode.INSUFFICIENT_STORAGE -> "Not enough storage to install voice engine"
        else -> "Failed to install voice engine (code $errorCode)"
      }
    return IllegalStateException(message)
  }

  companion object {
    private const val TTS_MODULE_NAME = "tts"
  }
}
