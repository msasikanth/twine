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

package dev.sasikanth.rss.reader.data.security

import dev.sasikanth.rss.reader.util.DispatchersProvider
import java.io.File

internal fun createJvmSecureStorage(dispatchersProvider: DispatchersProvider): SecureStorage {
  val osName = System.getProperty("os.name").orEmpty().lowercase()
  return when {
    osName.contains("mac") -> MacOsKeychainStorage(dispatchersProvider = dispatchersProvider)
    osName.startsWith("win") ->
      WindowsDpapiSecureStorage(
        file = defaultCredentialsFile(),
        dispatchersProvider = dispatchersProvider,
      )
    else ->
      LinuxSecretServiceStorage(
        fallback =
          OwnerOnlyFileSecureStorage(
            file = defaultCredentialsFile(),
            dispatchersProvider = dispatchersProvider,
          ),
        dispatchersProvider = dispatchersProvider,
      )
  }
}

private fun defaultCredentialsFile(): File {
  return File(System.getProperty("user.home"), ".twine/credentials.dat")
}
