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
package dev.sasikanth.rss.reader.statistics.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.Button
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.OutlinedButton
import dev.sasikanth.rss.reader.resources.icons.Add
import dev.sasikanth.rss.reader.resources.icons.Remove
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.statisticsDailyGoalClear
import twine.shared.generated.resources.statisticsDailyGoalDecrease
import twine.shared.generated.resources.statisticsDailyGoalIncrease
import twine.shared.generated.resources.statisticsDailyGoalSave
import twine.shared.generated.resources.statisticsDailyGoalSheetSubtitle
import twine.shared.generated.resources.statisticsDailyGoalTitle
import twine.shared.generated.resources.statisticsDailyGoalUnit

private val StepperShape = SmoothRoundedCornerShape(24.dp)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DailyReadingGoalSheet(
  currentGoal: Int,
  onSaveGoal: (Int) -> Unit,
  onClearGoal: () -> Unit,
  onDismiss: () -> Unit,
) {
  AppTheme(useDarkTheme = true) {
    val colorScheme = AppTheme.colorScheme
    var draftGoal by
      remember(currentGoal) { mutableIntStateOf(if (currentGoal > 0) currentGoal else 5) }

    ModalSheet(
      onDismissRequest = onDismiss,
      containerColor = colorScheme.surfaceContainerLowest,
      contentColor = colorScheme.onSurface,
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
      ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
          Text(
            text = stringResource(Res.string.statisticsDailyGoalTitle),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.onSurface,
          )
          Text(
            text = stringResource(Res.string.statisticsDailyGoalSheetSubtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
        }

        Row(
          modifier =
            Modifier.fillMaxWidth()
              .clip(StepperShape)
              .background(colorScheme.surfaceContainerLow)
              .border(1.dp, colorScheme.outlineVariant, StepperShape)
              .padding(horizontal = 20.dp, vertical = 16.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          CircularIconButton(
            icon = TwineIcons.Remove,
            label = stringResource(Res.string.statisticsDailyGoalDecrease),
            enabled = draftGoal > 1,
            onClick = { draftGoal = (draftGoal - 1).coerceAtLeast(1) },
          )

          Column(
            modifier = Modifier.weight(1f),
            horizontalAlignment = Alignment.CenterHorizontally,
          ) {
            AnimatedContent(
              targetState = draftGoal,
              contentAlignment = Alignment.Center,
              label = "DailyGoalCount",
              transitionSpec = {
                val enterOffset: (Int) -> Int =
                  if (targetState > initialState) { height -> height / 2 }
                  else { height -> -height / 2 }
                val exitOffset: (Int) -> Int =
                  if (targetState > initialState) { height -> -height / 2 }
                  else { height -> height / 2 }

                (slideInVertically(
                    animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold),
                    initialOffsetY = enterOffset,
                  ) + fadeIn(animationSpec = FloatingEnterEffectSpec))
                  .togetherWith(
                    slideOutVertically(
                      animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold),
                      targetOffsetY = exitOffset,
                    ) + fadeOut(animationSpec = FloatingExitEffectSpec)
                  )
                  .using(SizeTransform(clip = false))
              },
            ) { count ->
              Text(
                text = count.toString(),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.SemiBold,
                color = colorScheme.primary,
              )
            }
            Text(
              text = pluralStringResource(Res.plurals.statisticsDailyGoalUnit, draftGoal),
              style = MaterialTheme.typography.bodyMedium,
              color = colorScheme.onSurfaceVariant,
            )
          }

          CircularIconButton(
            icon = TwineIcons.Add,
            label = stringResource(Res.string.statisticsDailyGoalIncrease),
            enabled = draftGoal < 100,
            onClick = { draftGoal = (draftGoal + 1).coerceAtMost(100) },
          )
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.spacedBy(12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          if (currentGoal > 0) {
            OutlinedButton(
              modifier = Modifier.weight(1f),
              shape = CircleShape,
              content = { Text(text = stringResource(Res.string.statisticsDailyGoalClear)) },
              onClick = {
                onClearGoal()
                onDismiss()
              },
            )
          }

          Button(
            modifier = Modifier.weight(1f),
            shape = CircleShape,
            onClick = {
              onSaveGoal(draftGoal)
              onDismiss()
            },
          ) {
            Text(text = stringResource(Res.string.statisticsDailyGoalSave))
          }
        }
      }
    }
  }
}
