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

package dev.sasikanth.rss.reader.nextcloudnews

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NextcloudNewsLoginStateTest {

  @Test
  fun canLoginRequiresNonBlankUrlAndValidUsernameAndNonEmptyPassword() {
    val valid =
      NextcloudNewsLoginState.DEFAULT.copy(
        url = "https://cloud.example.com",
        username = "alice",
        password = "app-password",
      )
    assertTrue(valid.canLogin)
    assertTrue(valid.copy(password = " ").canLogin)
    assertFalse(valid.copy(url = "   ").canLogin)
    assertFalse(valid.copy(username = "   ").canLogin)
    assertFalse(valid.copy(username = "alice:bob").canLogin)
    assertFalse(valid.copy(password = "").canLogin)
    assertFalse(valid.copy(isLoading = true).canLogin)
  }
}
