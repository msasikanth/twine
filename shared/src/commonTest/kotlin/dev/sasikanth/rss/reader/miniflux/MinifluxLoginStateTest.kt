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

package dev.sasikanth.rss.reader.miniflux

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MinifluxLoginStateTest {

  @Test
  fun apiKeyModeRequiresNonBlankUrlAndApiKey() {
    val valid =
      MinifluxLoginState.DEFAULT.copy(
        url = "https://miniflux.example.com",
        authMethod = MinifluxAuthMethod.ApiKey,
        apiKey = "secret-key",
      )
    assertTrue(valid.canLogin)
    assertFalse(valid.copy(url = "   ").canLogin)
    assertFalse(valid.copy(apiKey = "   ").canLogin)
    assertFalse(valid.copy(isLoading = true).canLogin)
  }

  @Test
  fun passwordModeRequiresNonBlankUrlAndUsernameAndNonEmptyPassword() {
    val valid =
      MinifluxLoginState.DEFAULT.copy(
        url = "https://miniflux.example.com",
        authMethod = MinifluxAuthMethod.Password,
        username = "alice",
        password = "secret",
      )
    assertTrue(valid.canLogin)
    assertTrue(valid.copy(password = "  secret  ").canLogin)
    assertTrue(valid.copy(password = " ").canLogin)
    assertFalse(valid.copy(url = "").canLogin)
    assertFalse(valid.copy(username = "   ").canLogin)
    assertFalse(valid.copy(username = "alice:bob").canLogin)
    assertFalse(valid.copy(password = "").canLogin)
    assertFalse(valid.copy(isLoading = true).canLogin)
  }
}
