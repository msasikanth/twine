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

package dev.sasikanth.rss.reader.feedhealth

import androidx.compose.runtime.Composable
import dev.sasikanth.rss.reader.core.model.local.FeedFetchErrorType
import dev.sasikanth.rss.reader.core.model.local.FeedPostingRate
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import kotlin.time.Clock
import kotlin.time.Instant
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.feedHealthErrorHttpOther
import twine.shared.generated.resources.feedHealthErrorNetwork
import twine.shared.generated.resources.feedHealthErrorNotFound
import twine.shared.generated.resources.feedHealthErrorParse
import twine.shared.generated.resources.feedHealthErrorRateLimited
import twine.shared.generated.resources.feedHealthErrorServer
import twine.shared.generated.resources.feedHealthErrorServerParsing
import twine.shared.generated.resources.feedHealthErrorSync
import twine.shared.generated.resources.feedHealthErrorTimeout
import twine.shared.generated.resources.feedHealthErrorTooManyRedirects
import twine.shared.generated.resources.feedHealthErrorUnauthorized
import twine.shared.generated.resources.feedHealthErrorUnknown
import twine.shared.generated.resources.feedHealthErrorUnsupportedFormat
import twine.shared.generated.resources.feedHealthPostsPerDay
import twine.shared.generated.resources.feedHealthPostsPerWeek
import twine.shared.generated.resources.feedHealthRelativeAgo

@Composable
internal fun FeedFetchErrorType?.toDisplayMessage(): String {
  return when (this) {
    FeedFetchErrorType.NETWORK -> stringResource(Res.string.feedHealthErrorNetwork)
    FeedFetchErrorType.TIMEOUT -> stringResource(Res.string.feedHealthErrorTimeout)
    FeedFetchErrorType.HTTP_UNAUTHORIZED -> stringResource(Res.string.feedHealthErrorUnauthorized)
    FeedFetchErrorType.HTTP_NOT_FOUND -> stringResource(Res.string.feedHealthErrorNotFound)
    FeedFetchErrorType.HTTP_RATE_LIMITED -> stringResource(Res.string.feedHealthErrorRateLimited)
    FeedFetchErrorType.HTTP_SERVER_ERROR -> stringResource(Res.string.feedHealthErrorServer)
    FeedFetchErrorType.HTTP_OTHER -> stringResource(Res.string.feedHealthErrorHttpOther)
    FeedFetchErrorType.TOO_MANY_REDIRECTS ->
      stringResource(Res.string.feedHealthErrorTooManyRedirects)
    FeedFetchErrorType.UNSUPPORTED_FORMAT ->
      stringResource(Res.string.feedHealthErrorUnsupportedFormat)
    FeedFetchErrorType.PARSE_ERROR -> stringResource(Res.string.feedHealthErrorParse)
    FeedFetchErrorType.SYNC_ERROR -> stringResource(Res.string.feedHealthErrorSync)
    FeedFetchErrorType.SERVER_PARSING_ERROR ->
      stringResource(Res.string.feedHealthErrorServerParsing)
    FeedFetchErrorType.UNKNOWN,
    null -> stringResource(Res.string.feedHealthErrorUnknown)
  }
}

@Composable
internal fun Instant.formatHealthTime(): String {
  val formatted = formatRelativeTime()
  val days = (Clock.System.now() - this).inWholeDays
  return if (days < 7) {
    stringResource(Res.string.feedHealthRelativeAgo, formatted)
  } else {
    formatted
  }
}

@Composable
internal fun FeedPostingRate.toDisplayLabel(): String {
  return when (this) {
    is FeedPostingRate.PerDay ->
      pluralStringResource(Res.plurals.feedHealthPostsPerDay, count, count)
    is FeedPostingRate.PerWeek ->
      pluralStringResource(Res.plurals.feedHealthPostsPerWeek, count, count)
  }
}
