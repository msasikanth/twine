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

package dev.sasikanth.rss.reader.feed.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.Button
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.feed.FeedUrlUpdateError
import dev.sasikanth.rss.reader.feedhealth.toDisplayMessage
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.feedEditUrlDuplicate
import twine.shared.generated.resources.feedEditUrlHint
import twine.shared.generated.resources.feedEditUrlInvalid
import twine.shared.generated.resources.feedEditUrlSave
import twine.shared.generated.resources.feedEditUrlTitle
import twine.shared.generated.resources.feedFetchErrorTitle
import twine.shared.generated.resources.feedHealthOpenDashboard
import twine.shared.generated.resources.feedHealthRetry
import twine.shared.generated.resources.feedSyncErrorDescription
import twine.shared.generated.resources.feedSyncErrorTitle

@Composable
internal fun EditFeedUrlStep(
  feed: Feed,
  isUpdatingUrl: Boolean,
  urlUpdateError: FeedUrlUpdateError?,
  onClearError: () -> Unit,
  onCancel: () -> Unit,
  onSave: (String) -> Unit,
  modifier: Modifier = Modifier,
) {
  val urlInput = remember(feed.id, feed.link) { TextFieldState(feed.link) }
  val focusManager = LocalFocusManager.current
  val textSelectionColors =
    TextSelectionColors(
      handleColor = AppTheme.colorScheme.primary,
      backgroundColor = AppTheme.colorScheme.primary.copy(0.4f),
    )

  val currentOnClearError by rememberUpdatedState(onClearError)

  LaunchedEffect(urlInput) {
    snapshotFlow { urlInput.text.toString() }.drop(1).collectLatest { currentOnClearError() }
  }

  Column(
    modifier =
      modifier.fillMaxWidth().padding(horizontal = HORIZONTAL_PADDING).padding(bottom = 24.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Text(
      text = stringResource(Res.string.feedEditUrlTitle),
      style = MaterialTheme.typography.titleLarge,
      color = AppTheme.colorScheme.onSurface,
    )

    Column(
      modifier =
        Modifier.fillMaxWidth()
          .clip(MaterialTheme.shapes.largeIncreased)
          .background(AppTheme.colorScheme.surfaceContainerLow)
          .padding(horizontal = 16.dp, vertical = 12.dp),
      verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
      Text(
        text = stringResource(Res.string.feedEditUrlHint),
        style = MaterialTheme.typography.labelSmall,
        color = AppTheme.colorScheme.onSurfaceVariant,
      )

      CompositionLocalProvider(LocalTextSelectionColors provides textSelectionColors) {
        BasicTextField(
          modifier = Modifier.fillMaxWidth(),
          state = urlInput,
          enabled = !isUpdatingUrl,
          keyboardOptions =
            KeyboardOptions(
              autoCorrectEnabled = false,
              keyboardType = KeyboardType.Uri,
              imeAction = ImeAction.Done,
            ),
          onKeyboardAction = {
            focusManager.clearFocus()
            onSave(urlInput.text.toString())
          },
          lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 3),
          textStyle =
            MaterialTheme.typography.bodyMedium.copy(color = AppTheme.colorScheme.onSurface),
          cursorBrush = SolidColor(AppTheme.colorScheme.onSurface),
        )
      }
    }

    if (urlUpdateError != null) {
      val errorMessage =
        when (urlUpdateError) {
          FeedUrlUpdateError.InvalidUrl -> stringResource(Res.string.feedEditUrlInvalid)
          FeedUrlUpdateError.DuplicateUrl -> stringResource(Res.string.feedEditUrlDuplicate)
          is FeedUrlUpdateError.FetchFailed -> {
            val base = urlUpdateError.errorType.toDisplayMessage()
            if (!urlUpdateError.detail.isNullOrBlank()) "$base (${urlUpdateError.detail})" else base
          }
        }
      Text(
        text = errorMessage,
        style = MaterialTheme.typography.bodySmall,
        color = AppTheme.colorScheme.error,
      )
    }

    Spacer(Modifier.requiredHeight(4.dp))

    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
      TranslucentButton(
        modifier = Modifier.weight(1f),
        text = stringResource(Res.string.buttonCancel),
        enabled = !isUpdatingUrl,
        onClick = onCancel,
      )

      Spacer(Modifier.requiredWidth(16.dp))

      Button(
        modifier = Modifier.weight(1f),
        enabled = !isUpdatingUrl && urlInput.text.isNotBlank(),
        shape = RoundedCornerShape(50),
        colors =
          ButtonDefaults.buttonColors(
            containerColor = AppTheme.colorScheme.inverseSurface,
            contentColor = AppTheme.colorScheme.inverseOnSurface,
            disabledContainerColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.12f),
            disabledContentColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.38f),
          ),
        onClick = {
          focusManager.clearFocus()
          onSave(urlInput.text.toString())
        },
      ) {
        if (isUpdatingUrl) {
          CircularProgressIndicator(
            modifier = Modifier.requiredSize(18.dp),
            strokeWidth = 2.dp,
            color = AppTheme.colorScheme.inverseOnSurface,
          )
        } else {
          Text(
            text = stringResource(Res.string.feedEditUrlSave),
            style = MaterialTheme.typography.labelLarge,
          )
        }
      }
    }
  }
}

@Composable
internal fun FeedHealthErrorBanner(
  feed: Feed,
  isRetrying: Boolean,
  canRetry: Boolean,
  onRetryClick: () -> Unit,
  onOpenFeedHealth: (() -> Unit)?,
  modifier: Modifier = Modifier,
) {
  val isSyncError = feed.syncError != null
  val title =
    if (isSyncError) {
      stringResource(Res.string.feedSyncErrorTitle)
    } else {
      stringResource(Res.string.feedFetchErrorTitle)
    }
  val summary =
    if (isSyncError) {
      stringResource(Res.string.feedSyncErrorDescription)
    } else {
      feed.lastFetchErrorType.toDisplayMessage()
    }
  val detail = feed.syncError ?: feed.lastFetchErrorMessage

  val hasActions = canRetry || onOpenFeedHealth != null

  Column(
    modifier =
      modifier
        .clip(MaterialTheme.shapes.large)
        .background(AppTheme.colorScheme.surfaceContainerHigh)
        .padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = if (hasActions) 4.dp else 12.dp),
    verticalArrangement = Arrangement.spacedBy(4.dp),
  ) {
    Text(
      text = title,
      color = AppTheme.colorScheme.error,
      style = MaterialTheme.typography.labelLarge,
    )

    Text(
      text = summary,
      color = AppTheme.colorScheme.onSurface,
      style = MaterialTheme.typography.bodySmall,
    )

    if (!detail.isNullOrBlank()) {
      Text(
        text = detail,
        color = AppTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
      )
    }

    if (hasActions) {
      Row(
        modifier = Modifier.offset(x = (-12).dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        if (canRetry) {
          TextButton(
            enabled = !isRetrying,
            onClick = onRetryClick,
            shape = MaterialTheme.shapes.medium,
            colors =
              ButtonDefaults.textButtonColors(
                contentColor = AppTheme.colorScheme.primary,
                disabledContentColor = AppTheme.colorScheme.onSurface.copy(alpha = 0.38f),
              ),
          ) {
            if (isRetrying) {
              CircularProgressIndicator(
                modifier = Modifier.requiredSize(16.dp),
                strokeWidth = 2.dp,
                color = AppTheme.colorScheme.primary,
              )
            } else {
              Icon(
                modifier = Modifier.requiredSize(16.dp),
                imageVector = TwineIcons.Refresh,
                contentDescription = null,
              )
            }
            Spacer(Modifier.requiredWidth(6.dp))
            Text(
              text = stringResource(Res.string.feedHealthRetry),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }

        if (onOpenFeedHealth != null) {
          TextButton(
            onClick = onOpenFeedHealth,
            shape = MaterialTheme.shapes.medium,
            colors = ButtonDefaults.textButtonColors(contentColor = AppTheme.colorScheme.onSurface),
          ) {
            Text(
              text = stringResource(Res.string.feedHealthOpenDashboard),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }
    }
  }
}
