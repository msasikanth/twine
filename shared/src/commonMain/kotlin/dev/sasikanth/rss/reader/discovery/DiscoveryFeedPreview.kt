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

package dev.sasikanth.rss.reader.discovery

import androidx.compose.runtime.Immutable
import dev.sasikanth.rss.reader.addfeed.AddFeedErrorType
import dev.sasikanth.rss.reader.core.model.remote.FeedPayload
import dev.sasikanth.rss.reader.core.model.remote.PostPayload
import dev.sasikanth.rss.reader.core.network.fetcher.FeedFetchResult
import dev.sasikanth.rss.reader.core.network.utils.UrlUtils
import dev.sasikanth.rss.reader.exceptions.XmlParsingError
import io.ktor.client.network.sockets.ConnectTimeoutException
import io.ktor.client.network.sockets.SocketTimeoutException
import io.ktor.http.HttpStatusCode
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

private const val MILLIS_PER_DAY = 86_400_000L
private const val MAX_CADENCE_SAMPLE = 20
private const val MAX_PREVIEW_POSTS = 5

private val mastodonHandleRegex = Regex("^@[A-Za-z0-9_.\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")
private val directDomainRegex = Regex("^[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+([/?#].*)?$")

@Immutable
data class DiscoveryPreviewPost(
  val title: String,
  val description: String,
  val link: String,
  val imageUrl: String?,
  val audioUrl: String?,
  val date: Long,
  val isDateParsedCorrectly: Boolean,
)

@Immutable
sealed interface DiscoveryFeedCadence {
  data class PostsPerDay(val count: Int) : DiscoveryFeedCadence

  data class PostsPerWeek(val count: Int) : DiscoveryFeedCadence

  data class PostsPerMonth(val count: Int) : DiscoveryFeedCadence

  data object Occasional : DiscoveryFeedCadence
}

@Immutable
sealed interface DiscoveryFeedPreviewState {
  data object Loading : DiscoveryFeedPreviewState

  data class Loaded(
    val posts: ImmutableList<DiscoveryPreviewPost>,
    val latestPostDate: Long?,
    val cadence: DiscoveryFeedCadence?,
    val resolvedFeedName: String?,
    val resolvedDescription: String?,
    val resolvedHomepageLink: String?,
    val resolvedFeedLink: String,
    val resolvedIcon: String?,
  ) : DiscoveryFeedPreviewState

  data class Error(val errorType: AddFeedErrorType) : DiscoveryFeedPreviewState
}

internal fun normalizeFeedLink(link: String): String = link.trim().trimEnd('/')

internal fun displayHost(homepageLink: String, feedLink: String): String {
  val target = homepageLink.trim().ifBlank { feedLink.trim() }
  if (target.isBlank()) return ""
  val extracted = runCatching { UrlUtils.extractHost(target) }.getOrDefault(target)
  return extracted.removePrefix("www.")
}

internal fun looksLikeDirectFeedLookupQuery(query: String): Boolean {
  val trimmed = query.trim()
  if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return false
  if (
    trimmed.startsWith("http://", ignoreCase = true) ||
      trimmed.startsWith("https://", ignoreCase = true)
  ) {
    return true
  }
  if (mastodonHandleRegex.matches(trimmed)) {
    return true
  }
  return directDomainRegex.matches(trimmed)
}

internal fun normalizeLookupInput(query: String): String {
  val trimmed = query.trim()
  return if (
    trimmed.startsWith("http://", ignoreCase = true) ||
      trimmed.startsWith("https://", ignoreCase = true) ||
      trimmed.startsWith("@")
  ) {
    trimmed
  } else {
    "https://$trimmed"
  }
}

internal fun calculateFeedCadence(
  postTimestampsMillis: List<Long>,
  nowMillis: Long,
): DiscoveryFeedCadence? {
  val validTimestamps =
    postTimestampsMillis
      .filter { it > 0L && it <= nowMillis + MILLIS_PER_DAY }
      .sortedDescending()
      .take(MAX_CADENCE_SAMPLE)

  if (validTimestamps.size < 2) return null

  val newest = validTimestamps.first()
  val oldest = validTimestamps.last()
  val spanMillis = (newest - oldest).coerceAtLeast(0L)
  val postsPerDay =
    if (spanMillis < MILLIS_PER_DAY) {
      validTimestamps.size.toDouble()
    } else {
      val spanDays = spanMillis.toDouble() / MILLIS_PER_DAY
      (validTimestamps.size - 1) / spanDays
    }

  return when {
    postsPerDay >= 1.0 ->
      DiscoveryFeedCadence.PostsPerDay(postsPerDay.roundToInt().coerceAtLeast(1))
    postsPerDay * 7.0 >= 1.0 ->
      DiscoveryFeedCadence.PostsPerWeek((postsPerDay * 7.0).roundToInt().coerceAtLeast(1))
    postsPerDay * 30.0 >= 1.0 ->
      DiscoveryFeedCadence.PostsPerMonth((postsPerDay * 30.0).roundToInt().coerceAtLeast(1))
    else -> DiscoveryFeedCadence.Occasional
  }
}

internal fun mapFeedFetchResultError(result: FeedFetchResult): AddFeedErrorType {
  return when (result) {
    is FeedFetchResult.Error -> mapThrowableToAddFeedError(result.exception)
    is FeedFetchResult.HttpStatusError -> {
      when (val statusCode = result.statusCode) {
        HttpStatusCode.BadRequest,
        HttpStatusCode.Unauthorized,
        HttpStatusCode.PaymentRequired,
        HttpStatusCode.Forbidden -> AddFeedErrorType.UnAuthorized(statusCode)
        HttpStatusCode.NotFound -> AddFeedErrorType.FeedNotFound(statusCode)
        HttpStatusCode.InternalServerError,
        HttpStatusCode.NotImplemented,
        HttpStatusCode.BadGateway,
        HttpStatusCode.ServiceUnavailable,
        HttpStatusCode.GatewayTimeout -> AddFeedErrorType.ServerError(statusCode)
        else -> AddFeedErrorType.UnknownHttpStatusError(statusCode)
      }
    }
    FeedFetchResult.TooManyRedirects -> AddFeedErrorType.TooManyRedirects
    is FeedFetchResult.Success,
    is FeedFetchResult.NotModified ->
      AddFeedErrorType.Unknown(IllegalStateException("Unexpected success result"))
  }
}

internal fun mapThrowableToAddFeedError(exception: Exception): AddFeedErrorType {
  return when (exception) {
    is UnsupportedOperationException -> AddFeedErrorType.UnknownFeedType
    is XmlParsingError -> AddFeedErrorType.FailedToParseXML
    is ConnectTimeoutException,
    is SocketTimeoutException -> AddFeedErrorType.Timeout
    else -> AddFeedErrorType.Unknown(exception)
  }
}

internal fun buildPreviewLoadedState(
  feedPayload: FeedPayload,
  posts: List<PostPayload>,
  nowMillis: Long,
  maxPreviewPosts: Int = MAX_PREVIEW_POSTS,
): DiscoveryFeedPreviewState.Loaded {
  val sortedPosts =
    posts.sortedWith(
      compareByDescending<PostPayload> { it.isDateParsedCorrectly && it.date > 0L }
        .thenByDescending { it.date }
    )

  val previewPosts =
    sortedPosts
      .take(maxPreviewPosts)
      .map { post ->
        DiscoveryPreviewPost(
          title = post.title.trim(),
          description = post.description.trim(),
          link = post.link.trim(),
          imageUrl = post.imageUrl?.takeIf { it.isNotBlank() },
          audioUrl = post.audioUrl?.takeIf { it.isNotBlank() },
          date = post.date,
          isDateParsedCorrectly = post.isDateParsedCorrectly,
        )
      }
      .toImmutableList()

  val validDates = posts.filter { it.isDateParsedCorrectly && it.date > 0L }.map { it.date }
  val latestPostDate = validDates.maxOrNull()?.takeIf { it <= nowMillis + MILLIS_PER_DAY }
  val cadence = calculateFeedCadence(validDates, nowMillis)

  return DiscoveryFeedPreviewState.Loaded(
    posts = previewPosts,
    latestPostDate = latestPostDate,
    cadence = cadence,
    resolvedFeedName = feedPayload.name.trim().ifBlank { null },
    resolvedDescription = feedPayload.description.trim().ifBlank { null },
    resolvedHomepageLink = feedPayload.homepageLink.trim().ifBlank { null },
    resolvedFeedLink = feedPayload.link.trim(),
    resolvedIcon = feedPayload.icon.trim().ifBlank { null },
  )
}
