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

package dev.sasikanth.rss.reader.app

private const val ANDROID_APP_ICON_BASE_PACKAGE = "dev.sasikanth.rss.reader"

private fun aliasFor(name: String) = "$ANDROID_APP_ICON_BASE_PACKAGE.MainActivity$name"

internal fun applyAppIconAliases(
  target: AppIcon,
  setAliasEnabled: (alias: String, enabled: Boolean) -> Unit,
): Boolean {
  val enabledAlias = aliasFor(target.name)
  val aliases =
    AppIcon.entries.map { aliasFor(it.name) } + LegacyAppIcon.entries.map { aliasFor(it.name) }

  if (!runCatching { setAliasEnabled(enabledAlias, true) }.isSuccess) {
    return false
  }

  aliases.forEach { alias ->
    if (alias != enabledAlias) {
      runCatching { setAliasEnabled(alias, false) }
    }
  }

  return true
}
