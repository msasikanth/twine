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
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.resources.icons.SyncError
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.eInkSyncing
import twine.shared.generated.resources.settingsSyncStatusFailure

@Composable
internal fun TwinePullToRefreshBox(
  isRefreshing: Boolean,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
  state: PullToRefreshState = rememberPullToRefreshState(),
  enabled: Boolean = true,
  isError: Boolean = false,
  errorKey: Any? = null,
  onErrorClick: (() -> Unit)? = null,
  onErrorDismiss: (() -> Unit)? = null,
  indicatorTopPadding: Dp = 0.dp,
  indicatorHorizontalPadding: Dp = 16.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val density = LocalDensity.current
  val haptic = LocalHapticFeedback.current
  val colorScheme = AppTheme.colorScheme
  val isEInkMode = LocalEInkMode.current.enabled
  val latestOnRefresh by rememberUpdatedState(onRefresh)
  val latestOnErrorDismiss by rememberUpdatedState(onErrorDismiss)

  if (isEInkMode) {
    LaunchedEffect(isError, isRefreshing, errorKey) {
      if (isError && !isRefreshing && latestOnErrorDismiss != null) {
        delay(SYNC_ERROR_PILL_DISPLAY_DURATION_MS)
        latestOnErrorDismiss?.invoke()
      }
    }

    Box(modifier = modifier) {
      content()

      if (isRefreshing) {
        EInkSyncStatusStrip(
          text = stringResource(Res.string.eInkSyncing),
          onClick = null,
          modifier =
            Modifier.align(Alignment.TopCenter)
              .padding(top = indicatorTopPadding + FLOATING_PILL_TOP_OFFSET),
        )
      } else if (isError) {
        EInkSyncStatusStrip(
          text = stringResource(Res.string.settingsSyncStatusFailure),
          onClick = onErrorClick,
          isError = true,
          modifier =
            Modifier.align(Alignment.TopCenter)
              .padding(top = indicatorTopPadding + FLOATING_PILL_TOP_OFFSET),
        )
      }
    }
    return
  }

  var displayedIsRefreshing by remember { mutableStateOf(isRefreshing) }
  var refreshStartMark by remember {
    mutableStateOf<TimeMark?>(if (isRefreshing) TimeSource.Monotonic.markNow() else null)
  }

  var isPullInitiated by remember { mutableStateOf(false) }
  var hasEnteredRefresh by remember { mutableStateOf(false) }
  var isFinishing by remember { mutableStateOf(false) }
  var hasTriggeredThresholdHaptic by remember { mutableStateOf(false) }
  var refreshAgeSec by remember { mutableFloatStateOf(0f) }
  var finishAgeSec by remember { mutableFloatStateOf(0f) }
  var worldScrollCols by remember { mutableFloatStateOf(0f) }
  var refreshGeneration by remember { mutableIntStateOf(0) }

  val holdHeightPx = with(density) { PULL_CAVITY_HOLD_HEIGHT.toPx() }
  val maxHeightPx = with(density) { PULL_CAVITY_MAX_HEIGHT.toPx() }
  val lacePath = remember { Path() }
  val layerPaint = remember { Paint() }

  LaunchedEffect(isRefreshing, refreshGeneration) {
    if (isRefreshing) {
      isFinishing = false
      finishAgeSec = 0f
      if (!displayedIsRefreshing) {
        refreshStartMark = TimeSource.Monotonic.markNow()
        refreshAgeSec = 0f
        worldScrollCols = 0f
        refreshGeneration += 1
        displayedIsRefreshing = true
      }
      if (isPullInitiated) {
        hasEnteredRefresh = true
      }
    } else if (displayedIsRefreshing) {
      val minDurationMs =
        if (isPullInitiated) {
          PULL_REFRESH_MIN_DISPLAY_DURATION_MS
        } else {
          PILL_REFRESH_MIN_DISPLAY_DURATION_MS
        }
      val elapsedMs = refreshStartMark?.elapsedNow()?.inWholeMilliseconds ?: minDurationMs
      val remainingMs = computeRemainingMinDisplayDelayMs(elapsedMs, minDurationMs)
      if (remainingMs > 0L) delay(remainingMs)

      isFinishing = true
      finishAgeSec = 0f
      val releaseDelayMs =
        if (isPullInitiated) PULL_FINISH_RELEASE_DELAY_MS else PILL_FINISH_RELEASE_DELAY_MS
      delay(releaseDelayMs)

      displayedIsRefreshing = false
      refreshStartMark = null
    }
  }

  LaunchedEffect(state, enabled) {
    snapshotFlow {
        Triple(state.distanceFraction, displayedIsRefreshing, isPullInitiated to isFinishing)
      }
      .collect { (fraction, refreshing, flags) ->
        val (pullInitiated, finishing) = flags
        if (
          enabled && !refreshing && !finishing && fraction >= 1f && !hasTriggeredThresholdHaptic
        ) {
          haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
          hasTriggeredThresholdHaptic = true
        } else if (fraction < 0.85f || refreshing) {
          hasTriggeredThresholdHaptic = false
        }

        if (!refreshing && pullInitiated && fraction <= 0.001f) {
          isPullInitiated = false
          hasEnteredRefresh = false
          isFinishing = false
          refreshAgeSec = 0f
          finishAgeSec = 0f
          worldScrollCols = 0f
        }
      }
  }

  val isClockRunning = displayedIsRefreshing || isFinishing

  LaunchedEffect(isClockRunning, refreshGeneration) {
    if (!isClockRunning) {
      refreshAgeSec = 0f
      finishAgeSec = 0f
      worldScrollCols = 0f
      return@LaunchedEffect
    }
    if (isPullInitiated && displayedIsRefreshing) {
      hasEnteredRefresh = true
    }

    var lastFrameNanos = 0L
    while (true) {
      var doneFinishing = false
      withFrameNanos { frameNanos ->
        if (lastFrameNanos != 0L) {
          val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
          val finishDurationSec =
            if (isPullInitiated) PULL_FINISH_DURATION_SEC else PILL_FINISH_DURATION_SEC

          if (isFinishing) {
            finishAgeSec += dt
            val progress = (finishAgeSec / finishDurationSec).coerceIn(0f, 1f)
            val velocity =
              computeShoelaceScrollVelocityColsPerSec(
                isRefreshing = false,
                isFinishing = true,
                refreshAgeSec = refreshAgeSec,
                finishProgress = progress,
              )
            worldScrollCols += velocity * dt
            if (finishAgeSec >= finishDurationSec) {
              doneFinishing = true
            }
          } else if (displayedIsRefreshing) {
            refreshAgeSec += dt
            val velocity =
              computeShoelaceScrollVelocityColsPerSec(
                isRefreshing = true,
                isFinishing = false,
                refreshAgeSec = refreshAgeSec,
                finishProgress = 0f,
              )
            worldScrollCols += velocity * dt
          }
        }
        lastFrameNanos = frameNanos
      }
      if (doneFinishing) {
        isFinishing = false
        break
      }
    }
  }

  val mode by
    remember(state, enabled) {
      derivedStateOf {
        resolveShoelaceRefreshMode(
          isRefreshing = displayedIsRefreshing,
          isFinishing = isFinishing,
          distanceFraction = state.distanceFraction,
          isPullInitiated = isPullInitiated,
          pullEnabled = enabled,
        )
      }
    }

  val isPullCavityRefreshing = displayedIsRefreshing && isPullInitiated
  val isFloatingPillActive = !isPullInitiated && (displayedIsRefreshing || isFinishing)
  val showErrorPill =
    isError && mode == ShoelaceRefreshMode.Idle && !displayedIsRefreshing && !isFinishing

  LaunchedEffect(showErrorPill, errorKey) {
    if (showErrorPill && latestOnErrorDismiss != null) {
      delay(SYNC_ERROR_PILL_DISPLAY_DURATION_MS)
      latestOnErrorDismiss?.invoke()
    }
  }

  PullToRefreshBox(
    modifier = modifier,
    state = state,
    isRefreshing = isPullCavityRefreshing,
    onRefresh = {
      isPullInitiated = true
      hasEnteredRefresh = true
      isFinishing = false
      finishAgeSec = 0f
      if (!displayedIsRefreshing) {
        refreshStartMark = TimeSource.Monotonic.markNow()
        refreshAgeSec = 0f
        worldScrollCols = 0f
        refreshGeneration += 1
        displayedIsRefreshing = true
      }
      latestOnRefresh()
    },
    enabled = enabled && !isFloatingPillActive,
    indicator = {},
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize().graphicsLayer {
          translationY =
            if (mode == ShoelaceRefreshMode.PullCavity) {
              computePullCavityOffsetPx(state.distanceFraction, holdHeightPx, maxHeightPx)
            } else {
              0f
            }
        },
      content = content,
    )

    if (mode == ShoelaceRefreshMode.PullCavity) {
      Canvas(
        modifier =
          Modifier.align(Alignment.TopCenter)
            .padding(
              start = indicatorHorizontalPadding,
              top = indicatorTopPadding,
              end = indicatorHorizontalPadding,
            )
            .fillMaxWidth()
            .height(PULL_CAVITY_MAX_HEIGHT)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
      ) {
        val cavityPx = computePullCavityOffsetPx(state.distanceFraction, holdHeightPx, maxHeightPx)
        if (cavityPx <= 0.5f) return@Canvas

        val finishProgress =
          when {
            isFinishing -> (finishAgeSec / PULL_FINISH_DURATION_SEC).coerceIn(0f, 1f)
            hasEnteredRefresh && !displayedIsRefreshing -> 1f
            else -> 0f
          }
        val frame =
          computeShoelaceFrame(
            widthDp = size.width / density.density,
            spec = CAVITY_SHOELACE_SPEC,
            distanceFraction = state.distanceFraction,
            isRefreshing = displayedIsRefreshing,
            isFinishing = isFinishing,
            hasEnteredRefresh = hasEnteredRefresh,
            worldScrollCols = worldScrollCols,
            finishProgress = finishProgress,
            isFloatingPill = false,
          )
        drawShoelace(
          frame = frame,
          spec = CAVITY_SHOELACE_SPEC,
          primaryColor = colorScheme.primary,
          mutedColor = colorScheme.onSurfaceVariant,
          clipHeightPx = cavityPx,
          path = lacePath,
          layerPaint = layerPaint,
        )
      }
    }

    AnimatedFloatingPillContainer(
      visible = mode == ShoelaceRefreshMode.FloatingPill,
      modifier =
        Modifier.align(Alignment.TopCenter)
          .padding(top = indicatorTopPadding + FLOATING_PILL_TOP_OFFSET),
    ) {
      FloatingShoelacePill(
        worldScrollCols = { worldScrollCols },
        finishProgress = {
          when {
            isFinishing -> (finishAgeSec / PILL_FINISH_DURATION_SEC).coerceIn(0f, 1f)
            !displayedIsRefreshing -> 1f
            else -> 0f
          }
        },
        isFinishing = { isFinishing },
      )
    }

    AnimatedFloatingPillContainer(
      visible = showErrorPill,
      modifier =
        Modifier.align(Alignment.TopCenter)
          .padding(top = indicatorTopPadding + FLOATING_PILL_TOP_OFFSET),
    ) {
      FloatingSyncErrorPill(onClick = onErrorClick)
    }
  }
}

@Composable
private fun AnimatedFloatingPillContainer(
  visible: Boolean,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  val shape = CircleShape
  AnimatedVisibility(
    visible = visible,
    enter = EnterTransition.None,
    exit = ExitTransition.None,
    modifier = modifier,
  ) {
    val alpha by
      transition.animateFloat(
        transitionSpec = {
          if (targetState == EnterExitState.Visible) {
            FloatingEnterEffectSpec
          } else {
            FloatingExitEffectSpec
          }
        },
        label = "FloatingPillAlpha",
      ) { state ->
        when (state) {
          EnterExitState.Visible -> 1f
          EnterExitState.PreEnter,
          EnterExitState.PostExit -> 0f
        }
      }
    val scale by
      transition.animateFloat(
        transitionSpec = { floatingQuickSpring() },
        label = "FloatingPillScale",
      ) { state ->
        when (state) {
          EnterExitState.Visible -> 1f
          EnterExitState.PreEnter,
          EnterExitState.PostExit -> 0.78f
        }
      }
    val offsetY by
      transition.animateDp(
        transitionSpec = { floatingSpatialSpring(Dp.VisibilityThreshold) },
        label = "FloatingPillOffsetY",
      ) { state ->
        when (state) {
          EnterExitState.PreEnter -> -FLOATING_PILL_HEIGHT / 2
          EnterExitState.Visible,
          EnterExitState.PostExit -> 0.dp
        }
      }

    Box(
      modifier =
        Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            translationY = offsetY.toPx()
          }
          .dropShadow(shape = shape) {
            color = Color.Black.copy(alpha = 0.14f * alpha)
            offset = Offset(0f, 4.dp.toPx())
            radius = 12.dp.toPx()
            spread = 0f
          }
          .dropShadow(shape = shape) {
            color = Color.Black.copy(alpha = 0.08f * alpha)
            offset = Offset(0f, 1.dp.toPx())
            radius = 3.dp.toPx()
            spread = 0f
          }
    ) {
      Box(modifier = Modifier.graphicsLayer { this.alpha = alpha }) { content() }
    }
  }
}

@Composable
private fun EInkSyncStatusStrip(
  text: String,
  onClick: (() -> Unit)?,
  modifier: Modifier = Modifier,
  isError: Boolean = false,
) {
  val colorScheme = AppTheme.colorScheme
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = { onClick?.invoke() },
      enabled = onClick != null,
      modifier = modifier.height(FLOATING_PILL_HEIGHT),
      shape = CircleShape,
      color = colorScheme.surface,
      border = BorderStroke(1.dp, colorScheme.outlineVariant),
      shadowElevation = 0.dp,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        if (isError) {
          Icon(
            imageVector = TwineIcons.SyncError,
            contentDescription = null,
            tint = colorScheme.error,
            modifier = Modifier.size(16.dp),
          )
        }
        Text(
          text = text,
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun FloatingSyncErrorPill(onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
    Surface(
      onClick = { onClick?.invoke() },
      enabled = onClick != null,
      modifier = modifier.height(FLOATING_PILL_HEIGHT),
      shape = CircleShape,
      color = colorScheme.surfaceContainerHigh,
      shadowElevation = 0.dp,
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        Icon(
          imageVector = TwineIcons.SyncError,
          contentDescription = null,
          tint = colorScheme.error,
          modifier = Modifier.size(16.dp),
        )
        Text(
          text = stringResource(Res.string.settingsSyncStatusFailure),
          style = MaterialTheme.typography.labelMedium,
          color = colorScheme.onSurface,
        )
      }
    }
  }
}

@Composable
private fun FloatingShoelacePill(
  worldScrollCols: () -> Float,
  finishProgress: () -> Float,
  isFinishing: () -> Boolean,
  modifier: Modifier = Modifier,
) {
  val density = LocalDensity.current
  val colorScheme = AppTheme.colorScheme
  val lacePath = remember { Path() }
  val layerPaint = remember { Paint() }

  Surface(
    modifier = modifier.size(width = FLOATING_PILL_WIDTH, height = FLOATING_PILL_HEIGHT),
    shape = CircleShape,
    color = colorScheme.surfaceContainerHigh,
    shadowElevation = 0.dp,
  ) {
    Canvas(
      modifier =
        Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
      val scrollCols = worldScrollCols()
      val frame =
        computeShoelaceFrame(
          widthDp = size.width / density.density,
          spec = PILL_SHOELACE_SPEC,
          distanceFraction = 1f,
          isRefreshing = !isFinishing(),
          isFinishing = isFinishing(),
          hasEnteredRefresh = true,
          worldScrollCols = scrollCols,
          finishProgress = finishProgress(),
          isFloatingPill = true,
        )
      drawShoelace(
        frame = frame,
        spec = PILL_SHOELACE_SPEC,
        primaryColor = colorScheme.primary,
        mutedColor = colorScheme.onSurfaceVariant,
        clipHeightPx = size.height,
        path = lacePath,
        layerPaint = layerPaint,
      )
    }
  }
}

@Composable
private fun ShoelacePreviewRow() {
  val colorScheme = AppTheme.colorScheme
  val density = LocalDensity.current
  val path = remember { Path() }
  val layerPaint = remember { Paint() }

  Row(
    modifier = Modifier.background(colorScheme.backdrop).padding(24.dp),
    horizontalArrangement = Arrangement.spacedBy(24.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Canvas(
      modifier =
        Modifier.size(width = 160.dp, height = PULL_CAVITY_HOLD_HEIGHT).graphicsLayer {
          compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
      val frame =
        computeShoelaceFrame(
          widthDp = size.width / density.density,
          spec = CAVITY_SHOELACE_SPEC,
          distanceFraction = 0.72f,
          isRefreshing = false,
          isFinishing = false,
          hasEnteredRefresh = false,
          worldScrollCols = 0f,
          finishProgress = 0f,
          isFloatingPill = false,
        )
      drawShoelace(
        frame = frame,
        spec = CAVITY_SHOELACE_SPEC,
        primaryColor = colorScheme.primary,
        mutedColor = colorScheme.onSurfaceVariant,
        clipHeightPx = size.height,
        path = path,
        layerPaint = layerPaint,
      )
    }

    Canvas(
      modifier =
        Modifier.size(width = 160.dp, height = PULL_CAVITY_HOLD_HEIGHT).graphicsLayer {
          compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
      val frame =
        computeShoelaceFrame(
          widthDp = size.width / density.density,
          spec = CAVITY_SHOELACE_SPEC,
          distanceFraction = 1f,
          isRefreshing = true,
          isFinishing = false,
          hasEnteredRefresh = true,
          worldScrollCols = 1.4f,
          finishProgress = 0f,
          isFloatingPill = false,
        )
      drawShoelace(
        frame = frame,
        spec = CAVITY_SHOELACE_SPEC,
        primaryColor = colorScheme.primary,
        mutedColor = colorScheme.onSurfaceVariant,
        clipHeightPx = size.height,
        path = path,
        layerPaint = layerPaint,
      )
    }

    FloatingShoelacePill(
      worldScrollCols = { 1.2f },
      finishProgress = { 0f },
      isFinishing = { false },
    )
  }
}

internal val PULL_CAVITY_HOLD_HEIGHT = 34.dp
internal val PULL_CAVITY_MAX_HEIGHT = 46.dp
internal val FLOATING_PILL_WIDTH = 72.dp
internal val FLOATING_PILL_HEIGHT = 34.dp
internal val FLOATING_PILL_TOP_OFFSET = 14.dp
private const val SYNC_ERROR_PILL_DISPLAY_DURATION_MS = 5_000L

@Preview
@Composable
private fun TwinePullToRefreshDarkPreview() {
  AppTheme(useDarkTheme = true) { ShoelacePreviewRow() }
}

@Preview
@Composable
private fun TwinePullToRefreshLightPreview() {
  AppTheme(useDarkTheme = false) { ShoelacePreviewRow() }
}
