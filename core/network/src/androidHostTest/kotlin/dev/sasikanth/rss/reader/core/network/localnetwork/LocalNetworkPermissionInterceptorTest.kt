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
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

class LocalNetworkPermissionInterceptorTest {

  private fun okResponse(request: Request): Response {
    return Response.Builder()
      .request(request)
      .protocol(Protocol.HTTP_1_1)
      .code(200)
      .message("OK")
      .body("ok".toResponseBody())
      .build()
  }

  @Test
  fun proceedDelegatesToNextInterceptor() {
    var proceeded = false
    val client =
      OkHttpClient.Builder()
        .addInterceptor(LocalNetworkPermissionInterceptor { LocalNetworkInterceptorAction.Proceed })
        .addInterceptor { chain ->
          proceeded = true
          okResponse(chain.request())
        }
        .build()

    val response =
      client.newCall(Request.Builder().url("https://example.com/feed.xml").build()).execute()

    assertTrue(proceeded)
    assertEquals(200, response.code)
  }

  @Test
  fun blockThrowsWithoutProceeding() {
    var proceeded = false
    val client =
      OkHttpClient.Builder()
        .addInterceptor(LocalNetworkPermissionInterceptor { LocalNetworkInterceptorAction.Block })
        .addInterceptor { chain ->
          proceeded = true
          okResponse(chain.request())
        }
        .build()

    val exception =
      assertFailsWith<LocalNetworkPermissionRequiredException> {
        client
          .newCall(Request.Builder().url("http://192.168.1.50/api/greader.php").build())
          .execute()
      }

    assertFalse(proceeded)
    assertEquals("192.168.1.50", exception.host)
  }

  @Test
  fun proceedAndMapTimeoutSucceedsWhenCallSucceeds() {
    var proceeded = false
    val client =
      OkHttpClient.Builder()
        .addInterceptor(
          LocalNetworkPermissionInterceptor { LocalNetworkInterceptorAction.ProceedAndMapTimeout }
        )
        .addInterceptor { chain ->
          proceeded = true
          okResponse(chain.request())
        }
        .build()

    val response =
      client.newCall(Request.Builder().url("http://192.168.1.50/api/greader.php").build()).execute()

    assertTrue(proceeded)
    assertEquals(200, response.code)
  }

  @Test
  fun proceedAndMapTimeoutMapsSocketTimeoutToPermissionException() {
    val client =
      OkHttpClient.Builder()
        .addInterceptor(
          LocalNetworkPermissionInterceptor { LocalNetworkInterceptorAction.ProceedAndMapTimeout }
        )
        .addInterceptor { throw SocketTimeoutException("connect timed out") }
        .build()

    val exception =
      assertFailsWith<LocalNetworkPermissionRequiredException> {
        client
          .newCall(Request.Builder().url("http://192.168.1.50/api/greader.php").build())
          .execute()
      }

    assertEquals("192.168.1.50", exception.host)
    assertIs<SocketTimeoutException>(exception.cause)
  }
}
