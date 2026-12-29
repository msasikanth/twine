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

internal const val MANIFEST_DEFAULT_ENABLED_ALIAS =
  "$ANDROID_APP_ICON_BASE_PACKAGE.MainActivityDarkJade"

private fun aliasFor(name: String) = "$ANDROID_APP_ICON_BASE_PACKAGE.MainActivity$name"

private fun allAppIconAliases(): List<String> =
  AppIcon.entries.map { aliasFor(it.name) } + LegacyAppIcon.entries.map { aliasFor(it.name) }

internal fun isAppIconActive(target: AppIcon, isAliasEnabled: (alias: String) -> Boolean): Boolean {
  val activeAliases = allAppIconAliases().filter(isAliasEnabled)
  if (activeAliases.size != 1) return false

  val activeAlias = activeAliases.single()
  val targetAlias = aliasFor(target.name)
  return activeAlias == targetAlias ||
    (target == AppIcon.Default && activeAlias == MANIFEST_DEFAULT_ENABLED_ALIAS)
}

internal fun applyAppIconAliases(
  target: AppIcon,
  isAliasEnabled: (alias: String) -> Boolean,
  setAliasEnabled: (alias: String, enabled: Boolean) -> Unit,
): Boolean {
  if (isAppIconActive(target, isAliasEnabled)) return true

  val enabledAlias = aliasFor(target.name)
  if (!isAliasEnabled(enabledAlias)) {
    if (!runCatching { setAliasEnabled(enabledAlias, true) }.isSuccess) {
      return false
    }
  }

  allAppIconAliases().forEach { alias ->
    if (alias != enabledAlias && isAliasEnabled(alias)) {
      runCatching { setAliasEnabled(alias, false) }
    }
  }

  return true
}
