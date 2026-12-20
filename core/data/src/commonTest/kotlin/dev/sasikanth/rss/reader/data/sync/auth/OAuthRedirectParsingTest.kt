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

package dev.sasikanth.rss.reader.data.sync.auth

import kotlin.test.Test
import kotlin.test.assertEquals

class OAuthRedirectParsingTest {

  @Test
  fun parsesQueryParametersWithoutFragmentCorruption() {
    val params =
      parseOAuthRedirectParameters("twine://oauth?code=auth_code_123&state=nonce_456#section")

    assertEquals("auth_code_123", params["code"])
    assertEquals("nonce_456", params["state"])
  }

  @Test
  fun fallsBackToFragmentParametersWhenQueryAbsent() {
    val params = parseOAuthRedirectParameters("twine://oauth#code=frag_code&state=frag_state")

    assertEquals("frag_code", params["code"])
    assertEquals("frag_state", params["state"])
  }

  @Test
  fun parsesErrorAndDescriptionParameters() {
    val params =
      parseOAuthRedirectParameters(
        "twine://oauth?error=access_denied&error_description=User+denied+access&state=nonce_456"
      )

    assertEquals("access_denied", params["error"])
    assertEquals("User denied access", params["error_description"])
    assertEquals("nonce_456", params["state"])
  }
}
