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

package dev.sasikanth.rss.reader.feedhealth.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.core.model.local.FeedHealthItem
import dev.sasikanth.rss.reader.core.model.local.FeedHealthStatus
import dev.sasikanth.rss.reader.feedhealth.formatHealthTime
import dev.sasikanth.rss.reader.feedhealth.toDisplayLabel
import dev.sasikanth.rss.reader.feedhealth.toDisplayMessage
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Pause
import dev.sasikanth.rss.reader.resources.icons.Play
import dev.sasikanth.rss.reader.resources.icons.Refresh
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.feedHealthErrorSync
import twine.shared.generated.resources.feedHealthInactiveNote
import twine.shared.generated.resources.feedHealthLastAttempt
import twine.shared.generated.resources.feedHealthLastPost
import twine.shared.generated.resources.feedHealthLastUpdated
import twine.shared.generated.resources.feedHealthNeverSucceeded
import twine.shared.generated.resources.feedHealthNeverUpdatedNote
import twine.shared.generated.resources.feedHealthNotUpdatedYet
import twine.shared.generated.resources.feedHealthPause
import twine.shared.generated.resources.feedHealthResume
import twine.shared.generated.resources.feedHealthRetry
import twine.shared.generated.resources.feedHealthRetrying
import twine.shared.generated.resources.feedHealthStatusFailures
import twine.shared.generated.resources.feedHealthStatusInactive
import twine.shared.generated.resources.feedHealthStatusNeverUpdated
import twine.shared.generated.resources.feedHealthStatusPaused
import twine.shared.generated.resources.feedHealthStatusSyncError
import twine.shared.generated.resources.feedOptionRemove

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FeedHealthRow(
  item: FeedHealthItem,
  isRetrying: Boolean,
  canRetry: Boolean,
  canPause: Boolean,
  onClick: () -> Unit,
  onRetryClick: () -> Unit,
  onTogglePauseClick: () -> Unit,
  onRemoveClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val showActions = item.status != FeedHealthStatus.Healthy
  val showTimestamps =
    item.status != FeedHealthStatus.NeverUpdated || item.lastFetchAttemptAt != null
  val statusDetail =
    when (item.status) {
      FeedHealthStatus.Issues -> {
        val diagnosis =
          if (item.syncError != null) {
            stringResource(Res.string.feedHealthErrorSync)
          } else {
            item.lastFetchErrorType.toDisplayMessage()
          }
        FeedHealthStatusDetail.Issues(
          diagnosis = diagnosis,
          detail = item.syncError ?: item.lastFetchErrorMessage,
        )
      }
      FeedHealthStatus.Inactive -> FeedHealthStatusDetail.Inactive
      FeedHealthStatus.NeverUpdated -> FeedHealthStatusDetail.NeverUpdated
      FeedHealthStatus.Paused,
      FeedHealthStatus.Healthy -> FeedHealthStatusDetail.None
    }

  Column(
    modifier =
      modifier
        .clickable(onClick = onClick)
        .padding(top = 16.dp, bottom = if (showActions) 8.dp else 16.dp)
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 24.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
      FeedIcon(
        icon = item.icon,
        homepageLink = item.homepageLink,
        showFeedFavIcon = item.showFeedFavIcon,
        contentDescription = null,
        modifier = Modifier.requiredSize(32.dp),
        contentScale = ContentScale.Crop,
      )

      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
          text = item.name,
          style = MaterialTheme.typography.titleSmall,
          color = colorScheme.onSurface,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )

        Text(
          text = item.link,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.MiddleEllipsis,
        )
      }

      FeedHealthStatusLabel(item = item)
    }

    AnimatedContent(
      targetState = statusDetail,
      transitionSpec = {
        fadeIn(animationSpec = FloatingEnterEffectSpec)
          .togetherWith(fadeOut(animationSpec = FloatingExitEffectSpec))
          .using(
            SizeTransform(clip = true) { _, _ ->
              floatingSpatialSpring(IntSize.VisibilityThreshold)
            }
          )
      },
      label = "FeedHealthStatusDetail",
    ) { detailState ->
      when (detailState) {
        is FeedHealthStatusDetail.Issues -> {
          Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
          ) {
            Text(
              text = detailState.diagnosis,
              style = MaterialTheme.typography.labelMedium,
              color = colorScheme.error,
            )

            if (!detailState.detail.isNullOrBlank()) {
              Text(
                text = detailState.detail,
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
              )
            }
          }
        }
        FeedHealthStatusDetail.Inactive -> {
          Text(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp),
            text = stringResource(Res.string.feedHealthInactiveNote),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
        FeedHealthStatusDetail.NeverUpdated -> {
          Text(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(top = 8.dp),
            text = stringResource(Res.string.feedHealthNeverUpdatedNote),
            style = MaterialTheme.typography.bodySmall,
            color = colorScheme.onSurfaceVariant,
          )
        }
        FeedHealthStatusDetail.None -> Spacer(Modifier.fillMaxWidth().height(0.dp))
      }
    }

    AnimatedVisibility(
      visible = showTimestamps,
      enter =
        fadeIn(animationSpec = FloatingEnterEffectSpec) +
          expandVertically(animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)),
      exit =
        fadeOut(animationSpec = FloatingExitEffectSpec) +
          shrinkVertically(animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)),
    ) {
      FeedHealthTimestamps(
        item = item,
        modifier = Modifier.padding(horizontal = 24.dp).padding(top = 8.dp),
      )
    }

    AnimatedVisibility(
      visible = showActions,
      enter =
        fadeIn(animationSpec = FloatingEnterEffectSpec) +
          expandVertically(animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)),
      exit =
        fadeOut(animationSpec = FloatingExitEffectSpec) +
          shrinkVertically(animationSpec = floatingSpatialSpring(IntSize.VisibilityThreshold)),
    ) {
      FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp).padding(top = 4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        if (canPause) {
          FeedHealthActionButton(
            modifier = Modifier.padding(end = 4.dp),
            label =
              if (item.isPaused) {
                stringResource(Res.string.feedHealthResume)
              } else {
                stringResource(Res.string.feedHealthPause)
              },
            icon = if (item.isPaused) TwineIcons.Play else TwineIcons.Pause,
            contentColor = colorScheme.onSurface,
            onClick = onTogglePauseClick,
          )
        }

        val showRetry =
          canRetry &&
            (item.status == FeedHealthStatus.Issues || item.status == FeedHealthStatus.NeverUpdated)
        AnimatedVisibility(
          visible = showRetry,
          enter =
            fadeIn(animationSpec = FloatingEnterEffectSpec) +
              expandHorizontally(
                animationSpec = floatingQuickSpring(IntSize.VisibilityThreshold),
                expandFrom = Alignment.Start,
              ),
          exit =
            fadeOut(animationSpec = FloatingExitEffectSpec) +
              shrinkHorizontally(
                animationSpec = floatingQuickSpring(IntSize.VisibilityThreshold),
                shrinkTowards = Alignment.Start,
              ),
        ) {
          FeedHealthActionButton(
            modifier = Modifier.padding(end = 4.dp),
            label =
              if (isRetrying) {
                stringResource(Res.string.feedHealthRetrying)
              } else {
                stringResource(Res.string.feedHealthRetry)
              },
            icon = TwineIcons.Refresh,
            loading = isRetrying,
            contentColor = colorScheme.primary,
            onClick = onRetryClick,
          )
        }

        FeedHealthActionButton(
          label = stringResource(Res.string.feedOptionRemove),
          icon = TwineIcons.DeleteOutline,
          contentColor = colorScheme.error,
          onClick = onRemoveClick,
        )
      }
    }
  }
}

@Composable
private fun FeedHealthStatusLabel(item: FeedHealthItem, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val statusPair =
    when (item.status) {
      FeedHealthStatus.Issues -> {
        val text =
          if (item.syncError != null && item.consecutiveFetchErrors <= 0) {
            stringResource(Res.string.feedHealthStatusSyncError)
          } else {
            val count = item.consecutiveFetchErrors.coerceAtLeast(1).toInt()
            pluralStringResource(Res.plurals.feedHealthStatusFailures, count, count)
          }
        text to colorScheme.error
      }
      FeedHealthStatus.Inactive ->
        stringResource(Res.string.feedHealthStatusInactive) to colorScheme.onSurfaceVariant
      FeedHealthStatus.NeverUpdated ->
        stringResource(Res.string.feedHealthStatusNeverUpdated) to colorScheme.onSurfaceVariant
      FeedHealthStatus.Paused ->
        stringResource(Res.string.feedHealthStatusPaused) to colorScheme.onSurfaceVariant
      FeedHealthStatus.Healthy -> null
    }

  if (statusPair == null) return

  val (label, targetContentColor) = statusPair
  val colorSpec = remember { tween<Color>(durationMillis = 180, easing = FastOutSlowInEasing) }
  val contentColor by
    animateColorAsState(
      targetValue = targetContentColor,
      animationSpec = colorSpec,
      label = "StatusLabelColor",
    )

  AnimatedContent(
    modifier = modifier,
    targetState = label,
    transitionSpec = {
      fadeIn(
          animationSpec =
            tween(durationMillis = 150, delayMillis = 50, easing = FastOutSlowInEasing)
        )
        .togetherWith(
          fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing))
        )
        .using(
          SizeTransform(clip = false) { _, _ -> floatingQuickSpring(IntSize.VisibilityThreshold) }
        )
    },
    contentAlignment = Alignment.CenterEnd,
    label = "StatusLabel",
  ) { targetLabel ->
    Text(
      text = targetLabel,
      style = MaterialTheme.typography.labelMedium,
      color = contentColor,
      maxLines = 1,
    )
  }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedHealthTimestamps(item: FeedHealthItem, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  val primaryTimestamp =
    when {
      item.lastSuccessfulFetchAt != null ->
        stringResource(
          Res.string.feedHealthLastUpdated,
          item.lastSuccessfulFetchAt!!.formatHealthTime(),
        )
      item.lastFetchAttemptAt != null ->
        stringResource(
          Res.string.feedHealthLastAttempt,
          item.lastFetchAttemptAt!!.formatHealthTime(),
        )
      else -> stringResource(Res.string.feedHealthNotUpdatedYet)
    }
  val secondaryPart =
    when {
      item.lastPostDate != null ->
        stringResource(Res.string.feedHealthLastPost, item.lastPostDate!!.formatHealthTime())
      item.lastSuccessfulFetchAt == null && item.lastFetchAttemptAt != null ->
        stringResource(Res.string.feedHealthNeverSucceeded)
      else -> null
    }

  val timestampText =
    if (secondaryPart != null) {
      "$primaryTimestamp · $secondaryPart"
    } else {
      primaryTimestamp
    }
  val postingRateLabel = item.postingRate?.toDisplayLabel()

  FlowRow(
    modifier = modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalArrangement = Arrangement.spacedBy(4.dp),
    itemVerticalAlignment = Alignment.CenterVertically,
  ) {
    Text(
      modifier =
        if (postingRateLabel != null) {
          Modifier.padding(end = 12.dp)
        } else {
          Modifier
        },
      text = timestampText,
      style = MaterialTheme.typography.bodySmall,
      color = colorScheme.onSurfaceVariant,
    )

    if (postingRateLabel != null) {
      Text(
        text = postingRateLabel,
        style = MaterialTheme.typography.labelMedium,
        color = colorScheme.onSurface,
        maxLines = 1,
      )
    }
  }
}

@Composable
private fun FeedHealthActionButton(
  label: String,
  icon: ImageVector,
  contentColor: Color,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  loading: Boolean = false,
) {
  TextButton(
    modifier = modifier,
    enabled = !loading,
    onClick = onClick,
    shape = RoundedCornerShape(50),
    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
    colors =
      ButtonDefaults.textButtonColors(
        contentColor = contentColor,
        disabledContentColor = contentColor.copy(alpha = 0.6f),
      ),
  ) {
    AnimatedContent(
      targetState = loading to icon,
      transitionSpec = {
        (fadeIn(
            animationSpec =
              tween(durationMillis = 150, delayMillis = 50, easing = FastOutSlowInEasing)
          ) + scaleIn(initialScale = 0.85f, animationSpec = floatingQuickSpring()))
          .togetherWith(
            fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)) +
              scaleOut(targetScale = 0.85f, animationSpec = floatingQuickSpring())
          )
      },
      contentAlignment = Alignment.Center,
      label = "ActionButtonIcon",
    ) { (isLoading, targetIcon) ->
      if (isLoading) {
        CircularProgressIndicator(
          modifier = Modifier.requiredSize(16.dp),
          strokeWidth = 2.dp,
          color = contentColor,
        )
      } else {
        Icon(
          modifier = Modifier.requiredSize(16.dp),
          imageVector = targetIcon,
          contentDescription = null,
        )
      }
    }

    Spacer(Modifier.requiredWidth(6.dp))

    AnimatedContent(
      targetState = label,
      transitionSpec = {
        (fadeIn(
            animationSpec =
              tween(durationMillis = 150, delayMillis = 50, easing = FastOutSlowInEasing)
          ) +
            slideInVertically(animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold)) {
              -it / 2
            })
          .togetherWith(
            fadeOut(animationSpec = tween(durationMillis = 90, easing = FastOutSlowInEasing)) +
              slideOutVertically(
                animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold)
              ) {
                it / 2
              }
          )
          .using(
            SizeTransform(clip = false) { _, _ -> floatingQuickSpring(IntSize.VisibilityThreshold) }
          )
      },
      contentAlignment = Alignment.CenterStart,
      label = "ActionButtonLabel",
    ) { targetLabel ->
      Text(text = targetLabel, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
  }
}

private sealed interface FeedHealthStatusDetail {
  data class Issues(val diagnosis: String, val detail: String?) : FeedHealthStatusDetail

  data object Inactive : FeedHealthStatusDetail

  data object NeverUpdated : FeedHealthStatusDetail

  data object None : FeedHealthStatusDetail
}
