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

package dev.sasikanth.rss.reader.core.network.localnetwork

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.InetAddresses
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import dev.sasikanth.rss.reader.di.scopes.AppScope
import dev.sasikanth.rss.reader.notifications.PermissionRequestBridge
import dev.sasikanth.rss.reader.util.DispatchersProvider
import java.net.InetAddress
import kotlinx.coroutines.withContext
import me.tatarka.inject.annotations.Inject

internal enum class LocalNetworkInterceptorAction {
  Proceed,
  Block,
  ProceedAndMapTimeout,
}

@Inject
@AppScope
class AndroidLocalNetworkPermissionManager(
  private val context: Context,
  private val dispatchersProvider: DispatchersProvider,
) : LocalNetworkPermissionManager {

  private data class NetworkTransportState(val hasLanTransport: Boolean, val hasVpn: Boolean)

  private fun isPermissionMissing(): Boolean {
    return Build.VERSION.SDK_INT >= 37 &&
      context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) !=
        PackageManager.PERMISSION_GRANTED
  }

  private fun networkTransportState(): NetworkTransportState {
    val capabilities =
      runCatching {
          val connectivityManager =
            context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
          connectivityManager?.getNetworkCapabilities(connectivityManager.activeNetwork)
        }
        .getOrNull()

    if (capabilities == null) {
      return NetworkTransportState(hasLanTransport = true, hasVpn = false)
    }

    val hasLanTransport =
      capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    val hasVpn = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
    return NetworkTransportState(hasLanTransport = hasLanTransport, hasVpn = hasVpn)
  }

  private fun isLocalHost(host: String, includeSharedAddressSpace: Boolean): Boolean {
    val normalized =
      host.removePrefix("[").removeSuffix("]").substringBefore('%').trimEnd('.').lowercase()
    if (normalized.isEmpty()) return false
    if (LocalNetworkAddressClassifier.isMdnsLocalHost(normalized)) return true

    if (Build.VERSION.SDK_INT >= 29 && InetAddresses.isNumericAddress(normalized)) {
      val address = InetAddresses.parseNumericAddress(normalized)
      return LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        bytes = address.address,
        includeSharedAddressSpace = includeSharedAddressSpace,
      )
    }

    val resolvedAddresses = runCatching { InetAddress.getAllByName(normalized) }.getOrNull()
    return resolvedAddresses?.any {
      LocalNetworkAddressClassifier.isLocalNetworkIpBytes(
        bytes = it.address,
        includeSharedAddressSpace = includeSharedAddressSpace,
      )
    } == true
  }

  override suspend fun requiresPermissionForUrl(url: String): Boolean {
    if (!isPermissionMissing()) return false

    val transportState = networkTransportState()
    if (!transportState.hasLanTransport) return false

    val host = LocalNetworkAddressClassifier.extractHost(url) ?: return false
    return withContext(dispatchersProvider.io) {
      isLocalHost(host = host, includeSharedAddressSpace = !transportState.hasVpn)
    }
  }

  internal fun checkHostForRequest(host: String): LocalNetworkInterceptorAction {
    if (!isPermissionMissing()) return LocalNetworkInterceptorAction.Proceed

    val transportState = networkTransportState()
    if (!transportState.hasLanTransport) return LocalNetworkInterceptorAction.Proceed

    if (!isLocalHost(host = host, includeSharedAddressSpace = !transportState.hasVpn)) {
      return LocalNetworkInterceptorAction.Proceed
    }

    return if (transportState.hasVpn) {
      LocalNetworkInterceptorAction.ProceedAndMapTimeout
    } else {
      LocalNetworkInterceptorAction.Block
    }
  }

  override suspend fun requestPermission(): LocalNetworkPermissionResult {
    if (!isPermissionMissing()) return LocalNetworkPermissionResult.Granted

    val result =
      PermissionRequestBridge.requestPermission(Manifest.permission.ACCESS_LOCAL_NETWORK)?.await()
    return when (result) {
      PermissionRequestBridge.PermissionResult.Granted -> LocalNetworkPermissionResult.Granted
      PermissionRequestBridge.PermissionResult.Denied -> LocalNetworkPermissionResult.Denied
      PermissionRequestBridge.PermissionResult.PermanentlyDenied ->
        LocalNetworkPermissionResult.PermanentlyDenied
      null -> LocalNetworkPermissionResult.Denied
    }
  }

  override fun openAppSettings() {
    val intent =
      Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        flags = Intent.FLAG_ACTIVITY_NEW_TASK
      }
    context.startActivity(intent)
  }
}
