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

import java.net.SocketTimeoutException
import okhttp3.Interceptor
import okhttp3.Response

internal class LocalNetworkPermissionInterceptor(
  private val checkHost: (String) -> LocalNetworkInterceptorAction
) : Interceptor {

  constructor(manager: AndroidLocalNetworkPermissionManager) : this(manager::checkHostForRequest)

  override fun intercept(chain: Interceptor.Chain): Response {
    val request = chain.request()
    val host = request.url.host

    return when (checkHost(host)) {
      LocalNetworkInterceptorAction.Proceed -> chain.proceed(request)
      LocalNetworkInterceptorAction.Block -> throw LocalNetworkPermissionRequiredException(host)
      LocalNetworkInterceptorAction.ProceedAndMapTimeout -> {
        try {
          chain.proceed(request)
        } catch (e: SocketTimeoutException) {
          throw LocalNetworkPermissionRequiredException(host = host, cause = e)
        }
      }
    }
  }
}
