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

package dev.sasikanth.rss.reader.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.SyncError
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.verticalAlphaEdgeFade
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.settingsSyncSignIn

@Composable
internal fun ServiceLoginScreen(
  icon: ImageVector,
  title: String,
  subtitle: String,
  isLoading: Boolean,
  canSubmit: Boolean,
  errorMessage: String?,
  showConfirmationDialog: Boolean,
  confirmationTitle: String,
  confirmationText: String,
  confirmationConfirmText: String,
  onSubmit: () -> Unit,
  onConfirmClearData: () -> Unit,
  onDismissConfirmation: () -> Unit,
  goBack: () -> Unit,
  modifier: Modifier = Modifier,
  localNetworkPermissionPrompt: LocalNetworkPermissionPrompt? = null,
  onConfirmLocalNetworkPermission: () -> Unit = {},
  onOpenLocalNetworkSettings: () -> Unit = {},
  onDismissLocalNetworkPermission: () -> Unit = {},
  content: @Composable ColumnScope.() -> Unit,
) {
  val colorScheme = AppTheme.colorScheme

  if (showConfirmationDialog) {
    AlertDialog(
      title = confirmationTitle,
      text = confirmationText,
      confirmText = confirmationConfirmText,
      dismissText = stringResource(Res.string.buttonCancel),
      onConfirm = onConfirmClearData,
      onDismiss = onDismissConfirmation,
    )
  }

  LocalNetworkPermissionDialog(
    prompt = localNetworkPermissionPrompt,
    onConfirm = onConfirmLocalNetworkPermission,
    onOpenSettings = onOpenLocalNetworkSettings,
    onDismiss = onDismissLocalNetworkPermission,
  )

  Scaffold(
    modifier = modifier,
    topBar = {
      Box(
        modifier =
          Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp)
      ) {
        CircularIconButton(
          icon = TwineIcons.ArrowBack,
          label = stringResource(Res.string.buttonGoBack),
          onClick = goBack,
        )
      }
    },
    bottomBar = {
      Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Button(
          modifier =
            Modifier.navigationBarsPadding()
              .imePadding()
              .widthIn(max = Constants.MAX_CONTENT_WIDTH)
              .fillMaxWidth()
              .padding(horizontal = 24.dp, vertical = 16.dp)
              .requiredHeight(56.dp),
          colors =
            ButtonDefaults.buttonColors(
              containerColor = colorScheme.primary,
              contentColor = colorScheme.onPrimary,
              disabledContainerColor = colorScheme.onSurface.copy(alpha = 0.12f),
              disabledContentColor = colorScheme.onSurface.copy(alpha = 0.38f),
            ),
          enabled = canSubmit && !isLoading,
          shape = MaterialTheme.shapes.extraLarge,
          onClick = onSubmit,
        ) {
          if (isLoading) {
            CircularProgressIndicator(
              color = colorScheme.primary,
              modifier = Modifier.requiredSize(22.dp),
              strokeWidth = 2.dp,
            )
          } else {
            Text(
              text = stringResource(Res.string.settingsSyncSignIn),
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.SemiBold,
            )
          }
        }
      }
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  ) { padding ->
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val bottomFadePx = remember(density) { with(density) { 32.dp.toPx() } }

    val scrollbarHoverState = rememberScrollbarHoverState()
    Box(
      modifier =
        Modifier.fillMaxSize()
          .padding(padding)
          .trackScrollbarHover(scrollbarHoverState)
          .verticalAlphaEdgeFade(
            bottomFadeHeightPx = bottomFadePx,
            bottomAlphaProvider = { if (scrollState.canScrollForward) 1f else 0f },
          )
    ) {
      Column(
        modifier =
          Modifier.restrictContentWidth()
            .verticalScroll(scrollState)
            .padding(horizontal = 24.dp)
            .padding(top = 8.dp, bottom = 32.dp)
      ) {
        Icon(
          imageVector = icon,
          contentDescription = null,
          tint = colorScheme.onSurface,
          modifier = Modifier.size(32.dp),
        )

        Spacer(Modifier.height(16.dp))

        Text(
          text = title,
          style = MaterialTheme.typography.headlineSmall,
          color = colorScheme.onSurface,
        )

        Spacer(Modifier.height(6.dp))

        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(24.dp))

        Column(
          modifier = Modifier.fillMaxWidth(),
          verticalArrangement = Arrangement.spacedBy(16.dp),
          content = content,
        )

        var displayedError by remember { mutableStateOf<String?>(null) }
        if (errorMessage != null) {
          displayedError = errorMessage
        }

        AnimatedVisibility(
          visible = errorMessage != null,
          enter =
            fadeIn(animationSpec = FloatingEnterEffectSpec) +
              expandVertically(animationSpec = floatingSpatialSpring()),
          exit =
            fadeOut(animationSpec = FloatingExitEffectSpec) +
              shrinkVertically(animationSpec = floatingSpatialSpring()),
        ) {
          Column {
            Spacer(Modifier.height(16.dp))

            Row(
              modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
              horizontalArrangement = Arrangement.spacedBy(10.dp),
              verticalAlignment = Alignment.CenterVertically,
            ) {
              Icon(
                imageVector = TwineIcons.SyncError,
                contentDescription = null,
                tint = colorScheme.error,
                modifier = Modifier.size(18.dp),
              )

              Text(
                text = displayedError.orEmpty(),
                style = MaterialTheme.typography.bodySmall,
                color = colorScheme.error,
              )
            }
          }
        }
      }

      VerticalScrollbar(
        scrollState = scrollState,
        hoverState = scrollbarHoverState,
        modifier =
          Modifier.align(Alignment.CenterEnd)
            .fillMaxHeight()
            .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
      )
    }
  }
}

internal val LoginFieldShape = RoundedCornerShape(50)
