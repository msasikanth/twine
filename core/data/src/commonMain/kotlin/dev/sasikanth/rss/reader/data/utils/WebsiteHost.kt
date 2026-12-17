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

package dev.sasikanth.rss.reader.data.utils

/**
 * Normalized host of a feed's homepage, used to treat feeds from the same website as one source
 * when balancing the home feed. Returns null when the homepage points at a single creator on a
 * shared platform (profiles, channels, communities), so those feeds are never merged.
 *
 * Keep in sync with the backfill in migration 76.sqm.
 */
fun websiteHostOf(homepageLink: String): String? {
  val link = homepageLink.trim().lowercase()
  val rest = link.substringAfter("://", link)
  val authority = rest.substringBefore('/')
  val path = if (rest.contains('/')) rest.substring(authority.length) + "/" else "/"
  val host = authority.substringBefore(':')

  if (host.isEmpty() || creatorPathMarkers.any { path.contains(it) }) return null

  return host.removePrefix("www.")
}

private val creatorPathMarkers =
  listOf("/@", "/~", "/u/", "/user/", "/users/", "/c/", "/channel/", "/r/", "/profile/")
