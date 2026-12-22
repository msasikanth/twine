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
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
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
import androidx.compose.material3.Surface
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.ElevationTokens
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.delay

internal val PULL_CAVITY_HOLD_HEIGHT = 54.dp
internal val PULL_CAVITY_MAX_HEIGHT = 74.dp
internal val FLOATING_PILL_SIZE = 40.dp
internal val FLOATING_PILL_TOP_OFFSET = 14.dp

internal const val WARP_SPACING_LOOSE_DP = 8.25f
internal const val WARP_SPACING_TAUT_DP = 6.75f
internal const val SWATCH_HALF_LEN_DP = 13.5f
internal const val SWATCH_STROKE_MIN_DP = 1.2f
internal const val SWATCH_STROKE_MAX_DP = 2.1f

internal const val PILL_WEAVE_HALF_LEN_DP = 10.4f
internal const val PILL_WEAVE_SPACING_DP = 5.2f
internal const val PILL_WEAVE_STROKE_DP = 1.9f

internal const val WEAVE_SHUTTLE_CYCLE_SEC = 2.0f
internal const val WEAVE_CINCH_DURATION_SEC = 0.22f
internal const val WEAVE_ROTATE_DURATION_SEC = 0.26f
internal val WEAVE_WEFT_ENTRY_STARTS = floatArrayOf(0.16f, 0.21f, 0.26f)
internal const val WEAVE_WEFT_ENTRY_DURATION_SEC = 0.18f
internal const val WEAVE_WEFT_ENTRY_END_SEC = 0.44f
internal const val WEAVE_SHUTTLE_START_SEC = 0.52f

internal const val PULL_REFRESH_MIN_DISPLAY_DURATION_MS = 1_000L
internal const val PILL_REFRESH_MIN_DISPLAY_DURATION_MS = 450L

internal val WEAVE_INTERLEAVED_ORDER = intArrayOf(0, 3, 1, 4, 2, 5)

@Immutable internal data class StrandSegment(val start: Float, val end: Float)

internal enum class WeaveRefreshMode {
  Idle,
  PullCavity,
  FloatingPill,
}

@Immutable
internal data class WeaveLoomFrame(
  val rotationDegrees: Float,
  val spacingDp: Float,
  val strokeWidthDp: Float,
  val halfWarpDp: Float,
  val halfWeftDp: Float,
  val colorProgress: Float,
  val alpha: Float,
  val scale: Float,
  val warpSegments: List<StrandSegment>,
  val weftSegments: List<StrandSegment>,
)

private val FULL_STRAND = StrandSegment(0f, 1f)
private val EMPTY_STRAND = StrandSegment(0f, 0f)
private val FULL_AXIS = listOf(FULL_STRAND, FULL_STRAND, FULL_STRAND)
private val EMPTY_AXIS = listOf(EMPTY_STRAND, EMPTY_STRAND, EMPTY_STRAND)

internal fun resolveWeaveRefreshMode(
  isRefreshing: Boolean,
  distanceFraction: Float,
  isPullInitiated: Boolean,
  pullEnabled: Boolean,
): WeaveRefreshMode {
  return when {
    isPullInitiated && (isRefreshing || distanceFraction > 0.001f) -> WeaveRefreshMode.PullCavity
    !isRefreshing && pullEnabled && distanceFraction > 0.001f -> WeaveRefreshMode.PullCavity
    isRefreshing && !isPullInitiated -> WeaveRefreshMode.FloatingPill
    else -> WeaveRefreshMode.Idle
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

internal fun computeWeaveShuttleSegments(
  phase: Float
): Pair<List<StrandSegment>, List<StrandSegment>> {
  val u = phase - kotlin.math.floor(phase)
  val warp = Array(3) { FULL_STRAND }
  val weft = Array(3) { FULL_STRAND }

  for (rank in WEAVE_INTERLEAVED_ORDER.indices) {
    val idx = WEAVE_INTERLEAVED_ORDER[rank]
    val exitStart = 0.04f + rank * 0.06f
    val exitEnd = exitStart + 0.22f
    val enterStart = 0.32f + rank * 0.06f
    val enterEnd = enterStart + 0.24f

    val segment =
      when {
        u < exitStart -> FULL_STRAND
        u < exitEnd -> StrandSegment(easeInOutCubic((u - exitStart) / 0.22f), 1f)
        u < enterStart -> EMPTY_STRAND
        u < enterEnd -> StrandSegment(0f, easeOutCubic((u - enterStart) / 0.24f))
        else -> FULL_STRAND
      }

    if (idx < 3) {
      warp[idx] = segment
    } else {
      weft[idx - 3] = segment
    }
  }

  return warp.toList() to weft.toList()
}

internal fun computePullHalfWarpDp(distanceFraction: Float, cavityHeightDp: Float): Float {
  if (cavityHeightDp <= 0f) return 0f
  val pNorm = distanceFraction.coerceIn(0f, 1f)
  val eased = easeOutCubic(pNorm)
  val baseHalf = lerpFloat(5f, SWATCH_HALF_LEN_DP + 4f, eased)
  val overscrollDp = (cavityHeightDp - PULL_CAVITY_HOLD_HEIGHT.value).coerceAtLeast(0f)
  val target = baseHalf + overscrollDp * 0.25f
  return min(target, cavityHeightDp * 0.42f)
}

internal fun computeCrossingPresence(
  overDistPx: Float,
  underDistPx: Float,
  gapWidthPx: Float,
  strokeWidthPx: Float,
): Float {
  val halfGapPx = gapWidthPx * 0.5f
  val fadeBandPx = strokeWidthPx * 1.25f
  if (fadeBandPx <= 0f) return 0f
  return smoothstep((overDistPx - halfGapPx) / fadeBandPx) *
    smoothstep((underDistPx - halfGapPx) / fadeBandPx)
}

internal fun computeStrandAlphaFactor(segment: StrandSegment): Float {
  val span = (segment.end - segment.start).coerceIn(0f, 1f)
  return smoothstep((span - 0.06f) / 0.14f)
}

internal fun computeWeaveLoomFrame(
  distanceFraction: Float,
  cavityHeightDp: Float,
  isRefreshing: Boolean,
  hasEnteredRefresh: Boolean,
  refreshAgeSec: Float,
  shuttlePhase: Float,
): WeaveLoomFrame {
  if (!isRefreshing && !hasEnteredRefresh) {
    val pNorm = distanceFraction.coerceIn(0f, 1f)
    val eased = easeOutCubic(pNorm)
    return WeaveLoomFrame(
      rotationDegrees = 0f,
      spacingDp = lerpFloat(WARP_SPACING_LOOSE_DP, WARP_SPACING_TAUT_DP, eased),
      strokeWidthDp = lerpFloat(SWATCH_STROKE_MIN_DP, SWATCH_STROKE_MAX_DP, eased),
      halfWarpDp = computePullHalfWarpDp(distanceFraction, cavityHeightDp),
      halfWeftDp = SWATCH_HALF_LEN_DP,
      colorProgress = pNorm,
      alpha = lerpFloat(0.42f, 1f, pNorm),
      scale = 1f,
      warpSegments = FULL_AXIS,
      weftSegments = EMPTY_AXIS,
    )
  }

  val age = refreshAgeSec.coerceAtLeast(0f)
  val cinch = easeOutCubic((age / WEAVE_CINCH_DURATION_SEC).coerceIn(0f, 1f))
  val rotationDegrees = easeInOutCubic((age / WEAVE_ROTATE_DURATION_SEC).coerceIn(0f, 1f)) * 45f
  val pullHalfWarp =
    max(SWATCH_HALF_LEN_DP, computePullHalfWarpDp(distanceFraction, cavityHeightDp))
  val halfWarpDp = lerpFloat(pullHalfWarp, SWATCH_HALF_LEN_DP, cinch)

  val (warpSegments, weftSegments) =
    when {
      age < WEAVE_WEFT_ENTRY_END_SEC -> {
        val weft =
          WEAVE_WEFT_ENTRY_STARTS.map { start ->
            val local = ((age - start) / WEAVE_WEFT_ENTRY_DURATION_SEC).coerceIn(0f, 1f)
            StrandSegment(0f, easeOutCubic(local))
          }
        FULL_AXIS to weft
      }
      age < WEAVE_SHUTTLE_START_SEC -> FULL_AXIS to FULL_AXIS
      else -> computeWeaveShuttleSegments(shuttlePhase)
    }

  val alpha = if (isRefreshing) 1f else ((cavityHeightDp - 10f) / 30f).coerceIn(0f, 1f)
  val scale = if (isRefreshing) 1f else lerpFloat(0.86f, 1f, alpha)

  return WeaveLoomFrame(
    rotationDegrees = rotationDegrees,
    spacingDp = WARP_SPACING_TAUT_DP,
    strokeWidthDp = SWATCH_STROKE_MAX_DP,
    halfWarpDp = halfWarpDp,
    halfWeftDp = SWATCH_HALF_LEN_DP,
    colorProgress = 1f,
    alpha = alpha,
    scale = scale,
    warpSegments = warpSegments,
    weftSegments = weftSegments,
  )
}

@Composable
internal fun TwinePullToRefreshBox(
  isRefreshing: Boolean,
  onRefresh: () -> Unit,
  modifier: Modifier = Modifier,
  state: PullToRefreshState = rememberPullToRefreshState(),
  enabled: Boolean = true,
  indicatorTopPadding: Dp = 0.dp,
  content: @Composable BoxScope.() -> Unit,
) {
  val density = LocalDensity.current
  val haptic = LocalHapticFeedback.current
  val colorScheme = AppTheme.colorScheme
  val latestOnRefresh by rememberUpdatedState(onRefresh)

  var displayedIsRefreshing by remember { mutableStateOf(isRefreshing) }
  var refreshStartMark by remember {
    mutableStateOf<TimeMark?>(if (isRefreshing) TimeSource.Monotonic.markNow() else null)
  }
  val latestDisplayedIsRefreshing by rememberUpdatedState(displayedIsRefreshing)

  var isPullInitiated by remember { mutableStateOf(false) }
  var hasEnteredRefresh by remember { mutableStateOf(false) }
  var hasTriggeredThresholdHaptic by remember { mutableStateOf(false) }
  var refreshAgeSec by remember { mutableFloatStateOf(0f) }
  var shuttlePhase by remember { mutableFloatStateOf(0f) }
  var refreshGeneration by remember { mutableIntStateOf(0) }
  val latestIsPullInitiated by rememberUpdatedState(isPullInitiated)

  val holdHeightPx = with(density) { PULL_CAVITY_HOLD_HEIGHT.toPx() }
  val maxHeightPx = with(density) { PULL_CAVITY_MAX_HEIGHT.toPx() }

  LaunchedEffect(isRefreshing, displayedIsRefreshing) {
    if (isRefreshing) {
      if (!displayedIsRefreshing) {
        refreshStartMark = TimeSource.Monotonic.markNow()
        refreshAgeSec = 0f
        shuttlePhase = 0f
        refreshGeneration += 1
        displayedIsRefreshing = true
      }
      if (latestIsPullInitiated) {
        hasEnteredRefresh = true
      }
    } else if (displayedIsRefreshing) {
      val minDurationMs =
        if (latestIsPullInitiated) {
          PULL_REFRESH_MIN_DISPLAY_DURATION_MS
        } else {
          PILL_REFRESH_MIN_DISPLAY_DURATION_MS
        }
      val elapsedMs = refreshStartMark?.elapsedNow()?.inWholeMilliseconds ?: minDurationMs
      val remainingMs = computeRemainingMinDisplayDelayMs(elapsedMs, minDurationMs)
      if (remainingMs > 0L) delay(remainingMs)
      displayedIsRefreshing = false
      refreshStartMark = null
    }
  }

  LaunchedEffect(state, enabled) {
    snapshotFlow { Triple(state.distanceFraction, latestDisplayedIsRefreshing, isPullInitiated) }
      .collect { (fraction, refreshing, pullInitiated) ->
        if (enabled && !refreshing && fraction >= 1f && !hasTriggeredThresholdHaptic) {
          haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
          hasTriggeredThresholdHaptic = true
        } else if (fraction < 0.85f || refreshing) {
          hasTriggeredThresholdHaptic = false
        }

        if (!refreshing && fraction <= 0.001f && pullInitiated) {
          isPullInitiated = false
          hasEnteredRefresh = false
          refreshAgeSec = 0f
          shuttlePhase = 0f
        }
      }
  }

  val isWeaveClockRunning = displayedIsRefreshing || (hasEnteredRefresh && isPullInitiated)

  LaunchedEffect(isWeaveClockRunning, refreshGeneration) {
    if (!isWeaveClockRunning) return@LaunchedEffect
    if (latestIsPullInitiated && displayedIsRefreshing) {
      hasEnteredRefresh = true
    }
    refreshAgeSec = 0f
    shuttlePhase = 0f

    var lastFrameNanos = 0L
    while (true) {
      withFrameNanos { frameNanos ->
        if (lastFrameNanos != 0L) {
          val dt = ((frameNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
          if (latestIsPullInitiated) {
            refreshAgeSec += dt
            if (refreshAgeSec >= WEAVE_SHUTTLE_START_SEC) {
              shuttlePhase += dt / WEAVE_SHUTTLE_CYCLE_SEC
            }
          } else {
            shuttlePhase += dt / WEAVE_SHUTTLE_CYCLE_SEC
          }
        }
        lastFrameNanos = frameNanos
      }
    }
  }

  val mode by
    remember(state, enabled) {
      derivedStateOf {
        resolveWeaveRefreshMode(
          isRefreshing = latestDisplayedIsRefreshing,
          distanceFraction = state.distanceFraction,
          isPullInitiated = isPullInitiated,
          pullEnabled = enabled,
        )
      }
    }

  PullToRefreshBox(
    modifier = modifier,
    state = state,
    isRefreshing = displayedIsRefreshing,
    onRefresh = {
      isPullInitiated = true
      hasEnteredRefresh = true
      if (!displayedIsRefreshing) {
        refreshStartMark = TimeSource.Monotonic.markNow()
        refreshAgeSec = 0f
        shuttlePhase = 0f
        refreshGeneration += 1
        displayedIsRefreshing = true
      }
      latestOnRefresh()
    },
    enabled = enabled,
    indicator = {},
  ) {
    Box(
      modifier =
        Modifier.fillMaxSize().graphicsLayer {
          translationY =
            if (mode == WeaveRefreshMode.PullCavity) {
              computePullCavityOffsetPx(state.distanceFraction, holdHeightPx, maxHeightPx)
            } else {
              0f
            }
        },
      content = content,
    )

    if (mode == WeaveRefreshMode.PullCavity) {
      Canvas(
        modifier =
          Modifier.align(Alignment.TopCenter)
            .padding(top = indicatorTopPadding)
            .fillMaxWidth()
            .height(PULL_CAVITY_MAX_HEIGHT)
            .clipToBounds()
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
      ) {
        val cavityPx = computePullCavityOffsetPx(state.distanceFraction, holdHeightPx, maxHeightPx)
        if (cavityPx <= 0.5f) return@Canvas

        val cavityDp = cavityPx / density.density
        val frame =
          computeWeaveLoomFrame(
            distanceFraction = state.distanceFraction,
            cavityHeightDp = cavityDp,
            isRefreshing = latestDisplayedIsRefreshing,
            hasEnteredRefresh = hasEnteredRefresh,
            refreshAgeSec = refreshAgeSec,
            shuttlePhase = shuttlePhase,
          )
        val baseColor = lerp(colorScheme.onSurfaceVariant, colorScheme.primary, frame.colorProgress)

        clipRect(left = 0f, top = 0f, right = size.width, bottom = cavityPx) {
          translate(left = size.width * 0.5f, top = cavityPx * 0.5f) {
            drawFlatWeave3x3(frame = frame, color = baseColor)
          }
        }
      }
    }

    AnimatedVisibility(
      visible = mode == WeaveRefreshMode.FloatingPill,
      enter =
        fadeIn(FloatingEnterEffectSpec) +
          scaleIn(animationSpec = floatingQuickSpring(), initialScale = 0.78f) +
          slideInVertically(animationSpec = floatingSpatialSpring()) { -it / 2 },
      exit =
        fadeOut(FloatingExitEffectSpec) +
          scaleOut(animationSpec = floatingQuickSpring(), targetScale = 0.78f),
      modifier =
        Modifier.align(Alignment.TopCenter)
          .padding(top = indicatorTopPadding + FLOATING_PILL_TOP_OFFSET),
    ) {
      FloatingWeavePill(shuttlePhase = { shuttlePhase })
    }
  }
}

@Composable
private fun FloatingWeavePill(shuttlePhase: () -> Float, modifier: Modifier = Modifier) {
  val colorScheme = AppTheme.colorScheme
  Surface(
    modifier = modifier.size(FLOATING_PILL_SIZE),
    shape = CircleShape,
    color = colorScheme.surfaceContainerHigh,
    shadowElevation = ElevationTokens.Level2,
  ) {
    Canvas(
      modifier =
        Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
      val (warpSegments, weftSegments) = computeWeaveShuttleSegments(shuttlePhase())
      val frame =
        WeaveLoomFrame(
          rotationDegrees = 45f,
          spacingDp = PILL_WEAVE_SPACING_DP,
          strokeWidthDp = PILL_WEAVE_STROKE_DP,
          halfWarpDp = PILL_WEAVE_HALF_LEN_DP,
          halfWeftDp = PILL_WEAVE_HALF_LEN_DP,
          colorProgress = 1f,
          alpha = 1f,
          scale = 1f,
          warpSegments = warpSegments,
          weftSegments = weftSegments,
        )
      translate(left = size.width * 0.5f, top = size.height * 0.5f) {
        drawFlatWeave3x3(frame = frame, color = colorScheme.primary)
      }
    }
  }
}

private data class StrandCoords(val x0: Float, val y0: Float, val x1: Float, val y1: Float)

private fun DrawScope.drawFlatWeave3x3(frame: WeaveLoomFrame, color: Color) {
  if (frame.alpha <= 0.01f) return

  val spacingPx = frame.spacingDp * density
  val strokeWidthPx = frame.strokeWidthDp * density
  val halfWarpPx = frame.halfWarpDp * density
  val halfWeftPx = frame.halfWeftDp * density
  val gapWidthPx = strokeWidthPx * 1.92f
  val bridgeHalfPx = strokeWidthPx * 0.90f

  val resolvedColor = color.copy(alpha = color.alpha * frame.alpha)

  val positions = floatArrayOf(-spacingPx, 0f, spacingPx)
  val warpCoords =
    arrayOf(
      StrandCoords(positions[0], -halfWarpPx, positions[0], halfWarpPx),
      StrandCoords(positions[1], halfWarpPx, positions[1], -halfWarpPx),
      StrandCoords(positions[2], -halfWarpPx, positions[2], halfWarpPx),
    )
  val weftCoords =
    arrayOf(
      StrandCoords(-halfWeftPx, positions[0], halfWeftPx, positions[0]),
      StrandCoords(halfWeftPx, positions[1], -halfWeftPx, positions[1]),
      StrandCoords(-halfWeftPx, positions[2], halfWeftPx, positions[2]),
    )

  scale(scale = frame.scale, pivot = Offset.Zero) {
    rotate(degrees = frame.rotationDegrees, pivot = Offset.Zero) {
      for (c in 0..2) {
        val seg = frame.warpSegments[c]
        val strandAlpha = computeStrandAlphaFactor(seg)
        if (strandAlpha <= 0.01f) continue
        val sc = warpCoords[c]
        val start = Offset(sc.x0 + (sc.x1 - sc.x0) * seg.start, sc.y0 + (sc.y1 - sc.y0) * seg.start)
        val end = Offset(sc.x0 + (sc.x1 - sc.x0) * seg.end, sc.y0 + (sc.y1 - sc.y0) * seg.end)
        drawLine(
          color = resolvedColor.copy(alpha = resolvedColor.alpha * strandAlpha),
          start = start,
          end = end,
          strokeWidth = strokeWidthPx,
          cap = StrokeCap.Round,
        )
      }

      for (r in 0..2) {
        val seg = frame.weftSegments[r]
        val strandAlpha = computeStrandAlphaFactor(seg)
        if (strandAlpha <= 0.01f) continue
        val sc = weftCoords[r]
        val start = Offset(sc.x0 + (sc.x1 - sc.x0) * seg.start, sc.y0 + (sc.y1 - sc.y0) * seg.start)
        val end = Offset(sc.x0 + (sc.x1 - sc.x0) * seg.end, sc.y0 + (sc.y1 - sc.y0) * seg.end)
        drawLine(
          color = resolvedColor.copy(alpha = resolvedColor.alpha * strandAlpha),
          start = start,
          end = end,
          strokeWidth = strokeWidthPx,
          cap = StrokeCap.Round,
        )
      }

      for (r in 0..2) {
        for (c in 0..2) {
          val horizOver = (r + c) % 2 == 0
          val overSeg = if (horizOver) frame.weftSegments[r] else frame.warpSegments[c]
          val underSeg = if (horizOver) frame.warpSegments[c] else frame.weftSegments[r]
          val overAlpha = computeStrandAlphaFactor(overSeg)
          val underAlpha = computeStrandAlphaFactor(underSeg)
          if (overAlpha <= 0.01f || underAlpha <= 0.01f) {
            continue
          }

          val overCoord = if (horizOver) weftCoords[r] else warpCoords[c]
          val underCoord = if (horizOver) warpCoords[c] else weftCoords[r]
          val ix = if (horizOver) underCoord.x0 else overCoord.x0
          val iy = if (horizOver) overCoord.y0 else underCoord.y0

          val oDx = overCoord.x1 - overCoord.x0
          val oDy = overCoord.y1 - overCoord.y0
          val oLen = hypot(oDx, oDy)
          if (oLen < 1f) continue
          val tOver =
            if (abs(oDx) > 0.001f) (ix - overCoord.x0) / oDx else (iy - overCoord.y0) / oDy

          val uDx = underCoord.x1 - underCoord.x0
          val uDy = underCoord.y1 - underCoord.y0
          val uLen = hypot(uDx, uDy)
          if (uLen < 1f) continue
          val tUnder =
            if (abs(uDx) > 0.001f) (ix - underCoord.x0) / uDx else (iy - underCoord.y0) / uDy

          val overDistPx = min(tOver - overSeg.start, overSeg.end - tOver) * oLen
          val underDistPx = min(tUnder - underSeg.start, underSeg.end - tUnder) * uLen
          val presence =
            computeCrossingPresence(
              overDistPx = overDistPx,
              underDistPx = underDistPx,
              gapWidthPx = gapWidthPx,
              strokeWidthPx = strokeWidthPx,
            ) * overAlpha * underAlpha
          if (presence <= 0.01f) continue

          val bridgeHalfFrac = (bridgeHalfPx * presence) / oLen
          val fStart = max(overSeg.start, tOver - bridgeHalfFrac)
          val fEnd = min(overSeg.end, tOver + bridgeHalfFrac)
          if (fEnd <= fStart + 0.002f) continue

          val bStart = Offset(overCoord.x0 + oDx * fStart, overCoord.y0 + oDy * fStart)
          val bEnd = Offset(overCoord.x0 + oDx * fEnd, overCoord.y0 + oDy * fEnd)

          drawLine(
            color = Color.Transparent,
            start = bStart,
            end = bEnd,
            strokeWidth = gapWidthPx,
            cap = StrokeCap.Butt,
            blendMode = BlendMode.Clear,
          )

          drawLine(
            color = resolvedColor.copy(alpha = resolvedColor.alpha * overAlpha),
            start = bStart,
            end = bEnd,
            strokeWidth = strokeWidthPx,
            cap = StrokeCap.Round,
          )
        }
      }
    }
  }
}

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
  AppTheme(useDarkTheme = true) { WeavePreviewRow() }
}

@Preview
@Composable
private fun TwinePullToRefreshPreviewLight() {
  AppTheme(useDarkTheme = false) { WeavePreviewRow() }
}

@Composable
private fun WeavePreviewRow() {
  val colorScheme = AppTheme.colorScheme
  Row(
    modifier = Modifier.background(colorScheme.backdrop).padding(24.dp),
    horizontalArrangement = Arrangement.spacedBy(28.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Canvas(
      modifier =
        Modifier.size(width = 64.dp, height = PULL_CAVITY_HOLD_HEIGHT).graphicsLayer {
          compositingStrategy = CompositingStrategy.Offscreen
        }
    ) {
      val frame =
        computeWeaveLoomFrame(
          distanceFraction = 0.72f,
          cavityHeightDp = 42f,
          isRefreshing = false,
          hasEnteredRefresh = false,
          refreshAgeSec = 0f,
          shuttlePhase = 0f,
        )
      translate(left = size.width * 0.5f, top = size.height * 0.5f) {
        drawFlatWeave3x3(
          frame = frame,
          color = lerp(colorScheme.onSurfaceVariant, colorScheme.primary, frame.colorProgress),
        )
      }
    }

    Canvas(
      modifier =
        Modifier.size(64.dp).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
      val frame =
        computeWeaveLoomFrame(
          distanceFraction = 1f,
          cavityHeightDp = 54f,
          isRefreshing = true,
          hasEnteredRefresh = true,
          refreshAgeSec = 1.05f,
          shuttlePhase = 0.22f,
        )
      translate(left = size.width * 0.5f, top = size.height * 0.5f) {
        drawFlatWeave3x3(frame = frame, color = colorScheme.primary)
      }
    }

    FloatingWeavePill(shuttlePhase = { 0.22f })
  }
}
