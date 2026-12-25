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
import androidx.compose.runtime.Immutable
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round
import kotlin.math.sin
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.settingsSyncStatusFailure

internal val PULL_CAVITY_HOLD_HEIGHT = 34.dp
internal val PULL_CAVITY_MAX_HEIGHT = 46.dp
internal val FLOATING_PILL_WIDTH = 72.dp
internal val FLOATING_PILL_HEIGHT = 34.dp
internal val FLOATING_PILL_TOP_OFFSET = 14.dp

internal const val SHOELACE_SCROLL_COLS_PER_SEC = 1.5f
internal const val SHOELACE_SCROLL_RAMP_SEC = 0.24f
internal const val PULL_FINISH_DURATION_SEC = 0.82f
internal const val PULL_FINISH_RELEASE_DELAY_MS = 295L
internal const val PILL_FINISH_DURATION_SEC = 0.54f
internal const val PILL_FINISH_RELEASE_DELAY_MS = 295L

internal const val PULL_REFRESH_MIN_DISPLAY_DURATION_MS = 1_000L
internal const val PILL_REFRESH_MIN_DISPLAY_DURATION_MS = 450L
private const val SYNC_ERROR_PILL_DISPLAY_DURATION_MS = 5_000L

internal const val LACE_A_ALPHA = 0.62f
internal const val LACE_B_ALPHA = 0.40f
internal const val DOT_UNLACED_ALPHA = 0.26f
internal const val DOT_LACED_ALPHA = 0.38f

private const val SHOELACE_SAMPLES_PER_CELL = 32
private const val SHOELACE_TAIL_OFFSET_CELLS = 1.5f

@Immutable
internal data class ShoelaceSpec(
  val cellWidthDp: Float,
  val halfHeightDp: Float,
  val arcRadiusDp: Float,
  val strokeMinDp: Float,
  val strokeMaxDp: Float,
  val dotRadiusDp: Float,
  val edgeFadeFraction: Float,
) {
  val alphaRad: Float = atan2(halfHeightDp, cellWidthDp * 0.5f)
  val yCenterDp: Float = halfHeightDp - arcRadiusDp / cos(alphaRad)
  val yApexDp: Float = yCenterDp + arcRadiusDp
  val tangentOffsetCells: Float = (arcRadiusDp * sin(alphaRad)) / cellWidthDp
}

internal val CAVITY_SHOELACE_SPEC =
  ShoelaceSpec(
    cellWidthDp = 21.0f,
    halfHeightDp = 9.5f,
    arcRadiusDp = 6.2f,
    strokeMinDp = 1.7f,
    strokeMaxDp = 2.5f,
    dotRadiusDp = 1.9f,
    edgeFadeFraction = 0.07f,
  )

internal val PILL_SHOELACE_SPEC =
  ShoelaceSpec(
    cellWidthDp = 14.0f,
    halfHeightDp = 6.4f,
    arcRadiusDp = 4.2f,
    strokeMinDp = 1.45f,
    strokeMaxDp = 2.0f,
    dotRadiusDp = 1.4f,
    edgeFadeFraction = 0.18f,
  )

internal enum class ShoelaceRefreshMode {
  Idle,
  PullCavity,
  FloatingPill,
}

@Immutable
internal data class ShoelaceFrame(
  val sTail: Float,
  val sHead: Float,
  val yScale: Float,
  val strokeWidthDp: Float,
  val dotRadiusDp: Float,
  val colorProgress: Float,
  val laceAAlpha: Float,
  val laceBAlpha: Float,
  val dotAlphaScale: Float,
  val masterAlpha: Float,
  val worldScrollCols: Float,
)

internal fun resolveShoelaceRefreshMode(
  isRefreshing: Boolean,
  isFinishing: Boolean,
  distanceFraction: Float,
  isPullInitiated: Boolean,
  pullEnabled: Boolean,
): ShoelaceRefreshMode {
  return when {
    isPullInitiated && (isRefreshing || isFinishing || distanceFraction > 0.001f) ->
      ShoelaceRefreshMode.PullCavity
    !isRefreshing && !isFinishing && pullEnabled && distanceFraction > 0.001f ->
      ShoelaceRefreshMode.PullCavity
    isRefreshing && !isPullInitiated -> ShoelaceRefreshMode.FloatingPill
    else -> ShoelaceRefreshMode.Idle
  }
}

internal fun computeRemainingMinDisplayDelayMs(elapsedMs: Long, minDisplayDurationMs: Long): Long =
  (minDisplayDurationMs - elapsedMs).coerceAtLeast(0L)

internal fun computePullCavityOffsetPx(
  distanceFraction: Float,
  holdHeightPx: Float,
  maxHeightPx: Float,
): Float {
  if (distanceFraction <= 0f) return 0f
  if (distanceFraction <= 1f) return distanceFraction * holdHeightPx
  val extra = distanceFraction - 1f
  return holdHeightPx + (maxHeightPx - holdHeightPx) * (1f - 1f / (1f + extra * 1.4f))
}

internal fun computeShoelacePointDp(
  s: Float,
  polarity: Float,
  spec: ShoelaceSpec,
  yScale: Float,
): Offset {
  val kv = round(s).toInt()
  val d = s - kv

  if (abs(d) < spec.tangentOffsetCells) {
    val phi = (d / spec.tangentOffsetCells) * spec.alphaRad
    val ySign = shoelaceYSign(kv, polarity)
    return Offset(
      x = kv * spec.cellWidthDp + spec.arcRadiusDp * sin(phi),
      y = ySign * (spec.yCenterDp + spec.arcRadiusDp * cos(phi)) * yScale,
    )
  }

  val k = floor(s).toInt()
  val f = s - k
  val y0 = shoelaceYSign(k, polarity) * spec.halfHeightDp
  return Offset(x = (k + f) * spec.cellWidthDp, y = lerpFloat(y0, -y0, f) * yScale)
}

internal fun computeShoelaceScrollVelocityColsPerSec(
  isRefreshing: Boolean,
  isFinishing: Boolean,
  refreshAgeSec: Float,
  finishProgress: Float,
  maxColsPerSec: Float = SHOELACE_SCROLL_COLS_PER_SEC,
): Float {
  return when {
    isFinishing -> {
      val remaining = 1f - finishProgress.coerceIn(0f, 1f)
      maxColsPerSec * remaining * remaining
    }
    isRefreshing -> {
      maxColsPerSec * easeOutCubic((refreshAgeSec / SHOELACE_SCROLL_RAMP_SEC).coerceIn(0f, 1f))
    }
    else -> 0f
  }
}

internal fun computeCrossingPresence(
  distPx: Float,
  gapWidthPx: Float,
  strokeWidthPx: Float,
): Float {
  val halfGapPx = gapWidthPx * 0.5f
  val fadeBandPx = strokeWidthPx * 1.25f
  if (fadeBandPx <= 0f) return 0f
  return smoothstep((distPx - halfGapPx) / fadeBandPx)
}

internal fun computeShoelaceFrame(
  widthDp: Float,
  spec: ShoelaceSpec,
  distanceFraction: Float,
  isRefreshing: Boolean,
  isFinishing: Boolean,
  hasEnteredRefresh: Boolean,
  worldScrollCols: Float,
  finishProgress: Float,
  isFloatingPill: Boolean,
): ShoelaceFrame {
  if (!isFloatingPill && !isRefreshing && !isFinishing && !hasEnteredRefresh) {
    val pNorm = distanceFraction.coerceIn(0f, 1f)
    val eased = easeOutCubic(pNorm)
    val yScale = smoothstep((pNorm - 0.08f) / 0.72f)
    return ShoelaceFrame(
      sTail = -SHOELACE_TAIL_OFFSET_CELLS,
      sHead = (widthDp * 0.5f / spec.cellWidthDp) * pNorm,
      yScale = yScale,
      strokeWidthDp = lerpFloat(spec.strokeMinDp, spec.strokeMaxDp, eased),
      dotRadiusDp = spec.dotRadiusDp,
      colorProgress = smoothstep((pNorm - 0.15f) / 0.85f),
      laceAAlpha = if (pNorm > 0.01f) lerpFloat(0.32f, LACE_A_ALPHA, pNorm) else 0f,
      laceBAlpha = lerpFloat(0f, LACE_B_ALPHA, smoothstep(yScale / 0.35f)),
      dotAlphaScale = smoothstep((pNorm - 0.15f) / 0.65f),
      masterAlpha = smoothstep(pNorm / 0.10f),
      worldScrollCols = 0f,
    )
  }

  if (!isFinishing && (isRefreshing || isFloatingPill) && finishProgress <= 0f) {
    return ShoelaceFrame(
      sTail = worldScrollCols - SHOELACE_TAIL_OFFSET_CELLS,
      sHead = worldScrollCols + (widthDp * 0.5f / spec.cellWidthDp),
      yScale = 1f,
      strokeWidthDp = spec.strokeMaxDp,
      dotRadiusDp = spec.dotRadiusDp,
      colorProgress = 1f,
      laceAAlpha = LACE_A_ALPHA,
      laceBAlpha = LACE_B_ALPHA,
      dotAlphaScale = 1f,
      masterAlpha = 1f,
      worldScrollCols = worldScrollCols,
    )
  }

  val u = finishProgress.coerceIn(0f, 1f)
  val headEndDp =
    if (isFloatingPill) widthDp + spec.cellWidthDp else widthDp + spec.cellWidthDp * 1.5f
  val headScreenDp =
    lerpFloat(widthDp * 0.5f, headEndDp, easeInOutCubic((u / 0.72f).coerceIn(0f, 1f)))
  val tighten = easeInOutCubic(((u - 0.04f) / 0.68f).coerceIn(0f, 1f))
  val yScale = lerpFloat(1f, 0.04f, tighten)
  val laceBAlpha = lerpFloat(0f, LACE_B_ALPHA, smoothstep((yScale - 0.04f) / 0.31f))
  val masterAlpha =
    if (isFloatingPill) {
      1f - smoothstep((u - 0.22f) / 0.60f)
    } else {
      val timeFade = 1f - smoothstep((u - 0.18f) / 0.58f)
      val cavityFade = smoothstep((distanceFraction - 0.18f) / 0.55f)
      timeFade * cavityFade
    }

  return ShoelaceFrame(
    sTail = worldScrollCols - SHOELACE_TAIL_OFFSET_CELLS,
    sHead = worldScrollCols + headScreenDp / spec.cellWidthDp,
    yScale = yScale,
    strokeWidthDp = lerpFloat(spec.strokeMaxDp, spec.strokeMinDp, tighten),
    dotRadiusDp = lerpFloat(spec.dotRadiusDp, spec.dotRadiusDp * 0.65f, tighten),
    colorProgress = 1f,
    laceAAlpha = LACE_A_ALPHA,
    laceBAlpha = laceBAlpha,
    dotAlphaScale = 1f,
    masterAlpha = masterAlpha,
    worldScrollCols = worldScrollCols,
  )
}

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
  val latestOnRefresh by rememberUpdatedState(onRefresh)
  val latestOnErrorDismiss by rememberUpdatedState(onErrorDismiss)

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

private fun DrawScope.drawShoelace(
  frame: ShoelaceFrame,
  spec: ShoelaceSpec,
  primaryColor: Color,
  mutedColor: Color,
  clipHeightPx: Float,
  path: Path,
  layerPaint: Paint,
) {
  if (frame.masterAlpha <= 0.005f || clipHeightPx <= 0.5f) return

  val cellWPx = spec.cellWidthDp * density
  val strokeWidthPx = frame.strokeWidthDp * density
  val dotRadiusPx = frame.dotRadiusDp * density
  val yApexPx = spec.yApexDp * density * frame.yScale
  val worldScrollPx = frame.worldScrollCols * cellWPx
  val cy = clipHeightPx * 0.5f

  val companionBase = lerp(primaryColor, mutedColor, 0.5f)
  val colorA = lerp(mutedColor, primaryColor, frame.colorProgress)
  val colorB = lerp(mutedColor, companionBase, frame.colorProgress)

  val dotOverlapScale = lerpFloat(0.55f, 1f, smoothstep(frame.yScale / 0.2f))

  clipRect(left = 0f, top = 0f, right = size.width, bottom = clipHeightPx) {
    val kMin = floor((worldScrollPx - cellWPx * 1.2f) / cellWPx).toInt()
    val kMax = ceil((worldScrollPx + size.width + cellWPx * 1.2f) / cellWPx).toInt()

    if (frame.dotAlphaScale > 0.005f) {
      for (k in kMin..kMax) {
        val x = k * cellWPx - worldScrollPx
        if (x < -dotRadiusPx * 4f || x > size.width + dotRadiusPx * 4f) continue

        val lacedT = smoothstep((frame.sHead - k + 0.12f) / 0.28f)
        val dotColor = lerp(mutedColor, primaryColor, lacedT)
        val dotAlpha =
          lerpFloat(DOT_UNLACED_ALPHA, DOT_LACED_ALPHA, lacedT) *
            frame.masterAlpha *
            dotOverlapScale *
            frame.dotAlphaScale
        val resolvedDotColor = dotColor.copy(alpha = dotColor.alpha * dotAlpha)

        drawCircle(color = resolvedDotColor, radius = dotRadiusPx, center = Offset(x, cy - yApexPx))
        drawCircle(color = resolvedDotColor, radius = dotRadiusPx, center = Offset(x, cy + yApexPx))
      }
    }

    if (frame.laceAAlpha > 0.005f && frame.sHead > frame.sTail + 0.02f) {
      val canvas = drawContext.canvas
      canvas.saveLayer(Rect(0f, 0f, size.width, clipHeightPx), layerPaint)
      try {
        translate(left = -worldScrollPx, top = cy) {
          if (frame.laceBAlpha > 0.005f) {
            drawLacePath(
              sTail = frame.sTail,
              sHead = frame.sHead,
              polarity = -1f,
              spec = spec,
              yScale = frame.yScale,
              color = colorB.copy(alpha = colorB.alpha * frame.laceBAlpha * frame.masterAlpha),
              strokeWidthPx = strokeWidthPx,
              path = path,
            )
          }
          drawLacePath(
            sTail = frame.sTail,
            sHead = frame.sHead,
            polarity = 1f,
            spec = spec,
            yScale = frame.yScale,
            color = colorA.copy(alpha = colorA.alpha * frame.laceAAlpha * frame.masterAlpha),
            strokeWidthPx = strokeWidthPx,
            path = path,
          )

          val gapPresenceScale = smoothstep((frame.yScale - 0.18f) / 0.25f)
          if (gapPresenceScale > 0.02f && frame.laceBAlpha > 0.005f) {
            val gapWidthPx = strokeWidthPx * 1.92f
            val bridgeHalfPx = strokeWidthPx * 0.95f
            val diagLenPx = hypot(cellWPx, 2f * spec.halfHeightDp * density * frame.yScale)
            val cStart = floor(frame.sTail).toInt()
            val cEnd = floor(frame.sHead).toInt()

            for (k in cStart..cEnd) {
              val sc = k + 0.5f
              val distCells = min(sc - frame.sTail, frame.sHead - sc)
              if (distCells <= 0f) continue

              val presence =
                computeCrossingPresence(
                  distPx = distCells * diagLenPx,
                  gapWidthPx = gapWidthPx,
                  strokeWidthPx = strokeWidthPx,
                ) * gapPresenceScale
              if (presence <= 0.02f) continue

              val laceAOnTop = ((k % 2) + 2) % 2 == 0
              val polarity = if (laceAOnTop) 1f else -1f
              val topColor = if (laceAOnTop) colorA else colorB
              val topAlpha =
                (if (laceAOnTop) frame.laceAAlpha else frame.laceBAlpha) * frame.masterAlpha
              val ds = (bridgeHalfPx * presence) / max(1f, diagLenPx)
              val s0 = max(frame.sTail, sc - ds)
              val s1 = min(frame.sHead, sc + ds)
              if (s1 <= s0 + 0.002f) continue

              val p0Dp = computeShoelacePointDp(s0, polarity, spec, frame.yScale)
              val p1Dp = computeShoelacePointDp(s1, polarity, spec, frame.yScale)
              val p0 = Offset(p0Dp.x * density, p0Dp.y * density)
              val p1 = Offset(p1Dp.x * density, p1Dp.y * density)

              drawLine(
                color = Color.Transparent,
                start = p0,
                end = p1,
                strokeWidth = gapWidthPx,
                cap = StrokeCap.Butt,
                blendMode = BlendMode.Clear,
              )
              drawLine(
                color = topColor.copy(alpha = topColor.alpha * topAlpha),
                start = p0,
                end = p1,
                strokeWidth = strokeWidthPx,
                cap = StrokeCap.Round,
              )
            }
          }
        }
      } finally {
        canvas.restore()
      }
    }

    drawRect(
      brush =
        Brush.horizontalGradient(
          0f to Color.Transparent,
          spec.edgeFadeFraction to Color.Black,
          (1f - spec.edgeFadeFraction) to Color.Black,
          1f to Color.Transparent,
          startX = 0f,
          endX = size.width,
        ),
      topLeft = Offset.Zero,
      size = Size(size.width, clipHeightPx),
      blendMode = BlendMode.DstIn,
    )
  }
}

private fun DrawScope.drawLacePath(
  sTail: Float,
  sHead: Float,
  polarity: Float,
  spec: ShoelaceSpec,
  yScale: Float,
  color: Color,
  strokeWidthPx: Float,
  path: Path,
) {
  if (sHead <= sTail + 0.005f || color.alpha <= 0.005f) return
  val steps = max(12, ceil((sHead - sTail) * SHOELACE_SAMPLES_PER_CELL).toInt())
  path.reset()
  for (i in 0..steps) {
    val s = lerpFloat(sTail, sHead, i.toFloat() / steps)
    val ptDp = computeShoelacePointDp(s, polarity, spec, yScale)
    val x = ptDp.x * density
    val y = ptDp.y * density
    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
  }
  drawPath(
    path = path,
    color = color,
    style = Stroke(width = strokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round),
  )
}

private fun shoelaceYSign(vertexIndex: Int, polarity: Float): Float =
  polarity * (if (((vertexIndex % 2) + 2) % 2 == 0) -1f else 1f)

private fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
  start + (stop - start) * fraction

private fun smoothstep(t: Float): Float {
  val c = t.coerceIn(0f, 1f)
  return c * c * (3f - 2f * c)
}

private fun easeInOutCubic(t: Float): Float {
  val c = t.coerceIn(0f, 1f)
  return if (c < 0.5f) {
    4f * c * c * c
  } else {
    val inv = -2f * c + 2f
    1f - (inv * inv * inv) / 2f
  }
}

private fun easeOutCubic(t: Float): Float {
  val c = t.coerceIn(0f, 1f)
  val inv = 1f - c
  return 1f - inv * inv * inv
}

@Preview
@Composable
private fun TwinePullToRefreshPreviewDark() {
  AppTheme(useDarkTheme = true) { ShoelacePreviewRow() }
}

@Preview
@Composable
private fun TwinePullToRefreshPreviewLight() {
  AppTheme(useDarkTheme = false) { ShoelacePreviewRow() }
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
