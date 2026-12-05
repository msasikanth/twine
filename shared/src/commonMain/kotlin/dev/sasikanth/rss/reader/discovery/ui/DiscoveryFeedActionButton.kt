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

package dev.sasikanth.rss.reader.discovery.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.lavenderColorScheme
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.discoveryAddFeed
import twine.shared.generated.resources.discoveryAddFeedFull
import twine.shared.generated.resources.discoveryAdded
import twine.shared.generated.resources.feedOptionRemove
import twine.shared.generated.resources.removeFeed

private const val LOADING_SPINNER_DEBOUNCE_MS = 120L
private const val SPINNER_FULL_SWEEP = 260f
private const val CHECK_ENTRY_ANGLE_DEGREES = 325.57f
private const val ENTRY_RIBBON_DURATION_MS = 300
private const val ENTRY_JOIN_ANGLE_DEGREES = -66f
private const val ENTRY_JOIN_COS = 0.40673664f
private const val ENTRY_JOIN_SIN = -0.91354546f
private const val ENTRY_TAIL_ARC_SWEEP = 40f
private const val ENTRY_END_HEAD_ANGLE =
  ENTRY_JOIN_ANGLE_DEGREES + ENTRY_TAIL_ARC_SWEEP + SPINNER_FULL_SWEEP
private val EntryRibbonHeadEasing = CubicBezierEasing(0.35f, 0.0f, 0.35f, 0.72f)
private val EntryRibbonTailEasing = CubicBezierEasing(0.45f, 0.0f, 0.58f, 0.60f)
private val RibbonHeadEasing = CubicBezierEasing(0.25f, 0.36f, 0.22f, 1.0f)
private val RibbonTailEasing = CubicBezierEasing(0.42f, 0.30f, 0.20f, 1.0f)

internal enum class DiscoveryFeedActionState {
  Add,
  Loading,
  Added,
  Remove,
}

internal enum class DiscoveryFeedActionSize {
  Compact,
  Large,
}

private enum class FeedActionLabelState {
  Add,
  Added,
  Remove,
}

private data class TwoStrokeGeometry(
  val aStart: Offset,
  val aEnd: Offset,
  val bStart: Offset,
  val bEnd: Offset,
)

private val AddStrokeGeometry =
  TwoStrokeGeometry(
    aStart = Offset(0.18f, 0.50f),
    aEnd = Offset(0.82f, 0.50f),
    bStart = Offset(0.50f, 0.82f),
    bEnd = Offset(0.50f, 0.18f),
  )

private val CheckStrokeGeometry =
  TwoStrokeGeometry(
    aStart = Offset(0.16f, 0.54f),
    aEnd = Offset(0.40f, 0.78f),
    bStart = Offset(0.40f, 0.78f),
    bEnd = Offset(0.85f, 0.26f),
  )

private val RemoveStrokeGeometry =
  TwoStrokeGeometry(
    aStart = Offset(0.18f, 0.50f),
    aEnd = Offset(0.50f, 0.50f),
    bStart = Offset(0.50f, 0.50f),
    bEnd = Offset(0.82f, 0.50f),
  )

internal fun resolveDiscoveryFeedActionState(
  isAdded: Boolean,
  isRecentlyAdded: Boolean,
  isLoading: Boolean,
  allowRemoveState: Boolean,
): DiscoveryFeedActionState =
  when {
    isLoading && !isAdded -> DiscoveryFeedActionState.Loading
    isAdded && (!allowRemoveState || isRecentlyAdded) -> DiscoveryFeedActionState.Added
    isAdded -> DiscoveryFeedActionState.Remove
    else -> DiscoveryFeedActionState.Add
  }

@Composable
internal fun DiscoveryFeedActionButton(
  isAdded: Boolean,
  isRecentlyAdded: Boolean,
  isLoading: Boolean,
  allowRemoveState: Boolean,
  size: DiscoveryFeedActionSize,
  onAdd: () -> Unit,
  onRemove: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val haptic = LocalHapticFeedback.current
  val actionState =
    resolveDiscoveryFeedActionState(
      isAdded = isAdded,
      isRecentlyAdded = isRecentlyAdded,
      isLoading = isLoading,
      allowRemoveState = allowRemoveState,
    )

  DiscoveryFeedActionButton(
    state = actionState,
    size = size,
    enabled = !isLoading,
    onClick = {
      haptic.performHapticFeedback(HapticFeedbackType.LongPress)
      if (isAdded) {
        onRemove()
      } else {
        onAdd()
      }
    },
    modifier = modifier,
  )
}

@Composable
internal fun DiscoveryFeedActionButton(
  state: DiscoveryFeedActionState,
  size: DiscoveryFeedActionSize,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
  enabled: Boolean = state != DiscoveryFeedActionState.Loading,
) {
  val colorScheme = AppTheme.colorScheme
  val interactionSource = remember { MutableInteractionSource() }
  val isPressed by interactionSource.collectIsPressedAsState()

  var showLoadingSpinner by remember { mutableStateOf(false) }
  LaunchedEffect(state) {
    if (state == DiscoveryFeedActionState.Loading) {
      delay(LOADING_SPINNER_DEBOUNCE_MS)
      showLoadingSpinner = true
    } else {
      showLoadingSpinner = false
    }
  }

  val isOutlined =
    state == DiscoveryFeedActionState.Added || state == DiscoveryFeedActionState.Remove

  val hollowProgress = remember { Animatable(if (isOutlined) 1f else 0f) }
  val refillOverlayAlpha by
    animateFloatAsState(
      targetValue = if (isOutlined) 0f else 1f,
      animationSpec = tween(if (isOutlined) 60 else 200),
      label = "DiscoveryFeedActionRefill",
    )

  LaunchedEffect(isOutlined) {
    if (isOutlined) {
      if (hollowProgress.value < 0.99f) {
        hollowProgress.snapTo(0f)
        hollowProgress.animateTo(
          targetValue = 1f,
          animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow),
        )
      }
    } else if (hollowProgress.value > 0.01f) {
      delay(220L)
      hollowProgress.snapTo(0f)
    }
  }

  val pressScale by
    animateFloatAsState(
      targetValue = if (isPressed) 0.96f else 1f,
      animationSpec = spring(stiffness = Spring.StiffnessMedium),
      label = "DiscoveryFeedActionPressScale",
    )

  val colorSpec = spring<Color>(stiffness = Spring.StiffnessMediumLow)
  val ringColor by
    animateColorAsState(
      targetValue =
        when (state) {
          DiscoveryFeedActionState.Add,
          DiscoveryFeedActionState.Loading -> colorScheme.primary
          DiscoveryFeedActionState.Added -> colorScheme.primary.copy(alpha = 0.72f)
          DiscoveryFeedActionState.Remove -> colorScheme.error.copy(alpha = 0.55f)
        },
      animationSpec = colorSpec,
      label = "DiscoveryFeedActionRingColor",
    )
  val tintedInteriorColor by
    animateColorAsState(
      targetValue =
        when (state) {
          DiscoveryFeedActionState.Add,
          DiscoveryFeedActionState.Loading -> Color.Transparent
          DiscoveryFeedActionState.Added -> colorScheme.primary.copy(alpha = 0.12f)
          DiscoveryFeedActionState.Remove -> colorScheme.error.copy(alpha = 0.08f)
        },
      animationSpec = colorSpec,
      label = "DiscoveryFeedActionInteriorColor",
    )
  val contentColor by
    animateColorAsState(
      targetValue =
        when (state) {
          DiscoveryFeedActionState.Add,
          DiscoveryFeedActionState.Loading -> colorScheme.onPrimary
          DiscoveryFeedActionState.Added -> colorScheme.primary
          DiscoveryFeedActionState.Remove -> colorScheme.error
        },
      animationSpec = colorSpec,
      label = "DiscoveryFeedActionContentColor",
    )

  val ringPath = remember { Path() }

  val sizeModifier =
    when (size) {
      DiscoveryFeedActionSize.Compact ->
        Modifier.defaultMinSize(minWidth = 104.dp).requiredHeightIn(min = 36.dp)
      DiscoveryFeedActionSize.Large -> Modifier.fillMaxWidth().requiredHeightIn(min = 52.dp)
    }
  val contentPadding =
    when (size) {
      DiscoveryFeedActionSize.Compact -> Modifier.padding(horizontal = 14.dp)
      DiscoveryFeedActionSize.Large -> Modifier.padding(horizontal = 20.dp)
    }
  val iconSize =
    when (size) {
      DiscoveryFeedActionSize.Compact -> 15.dp
      DiscoveryFeedActionSize.Large -> 18.dp
    }
  val strokeWidthDp =
    when (size) {
      DiscoveryFeedActionSize.Compact -> 1.8.dp
      DiscoveryFeedActionSize.Large -> 2.1.dp
    }
  val spacing =
    when (size) {
      DiscoveryFeedActionSize.Compact -> 6.dp
      DiscoveryFeedActionSize.Large -> 8.dp
    }
  val textStyle =
    when (size) {
      DiscoveryFeedActionSize.Compact -> MaterialTheme.typography.labelMedium
      DiscoveryFeedActionSize.Large -> MaterialTheme.typography.titleMedium
    }

  val labelState =
    when (state) {
      DiscoveryFeedActionState.Add,
      DiscoveryFeedActionState.Loading -> FeedActionLabelState.Add
      DiscoveryFeedActionState.Added -> FeedActionLabelState.Added
      DiscoveryFeedActionState.Remove -> FeedActionLabelState.Remove
    }

  Box(
    modifier =
      modifier
        .graphicsLayer {
          scaleX = pressScale
          scaleY = pressScale
        }
        .then(sizeModifier)
        .clip(CircleShape)
        .drawBehind {
          val outerRadius = this.size.height / 2f
          val p = hollowProgress.value.coerceIn(0f, 1f)
          if (p <= 0.001f) {
            drawRoundRect(color = ringColor, cornerRadius = CornerRadius(outerRadius, outerRadius))
          } else {
            val strokePx = 1.25.dp.toPx()
            val maxCutW = (this.size.width - strokePx * 2f).coerceAtLeast(0f)
            val maxCutH = (this.size.height - strokePx * 2f).coerceAtLeast(0f)
            val cutW = maxCutW * p
            val cutH = maxCutH * p
            val cutLeft = (this.size.width - cutW) / 2f
            val cutTop = (this.size.height - cutH) / 2f
            val cutRadius = cutH / 2f

            if (tintedInteriorColor.alpha > 0.001f) {
              drawRoundRect(
                color = tintedInteriorColor.copy(alpha = tintedInteriorColor.alpha * p),
                topLeft = Offset(cutLeft, cutTop),
                size = Size(cutW, cutH),
                cornerRadius = CornerRadius(cutRadius, cutRadius),
              )
            }

            ringPath.reset()
            ringPath.fillType = PathFillType.EvenOdd
            ringPath.addRoundRect(
              RoundRect(
                left = 0f,
                top = 0f,
                right = this.size.width,
                bottom = this.size.height,
                cornerRadius = CornerRadius(outerRadius, outerRadius),
              )
            )
            ringPath.addRoundRect(
              RoundRect(
                left = cutLeft,
                top = cutTop,
                right = cutLeft + cutW,
                bottom = cutTop + cutH,
                cornerRadius = CornerRadius(cutRadius, cutRadius),
              )
            )
            drawPath(path = ringPath, color = ringColor)

            if (!isOutlined && refillOverlayAlpha > 0.001f) {
              drawRoundRect(
                color = ringColor.copy(alpha = ringColor.alpha * refillOverlayAlpha),
                cornerRadius = CornerRadius(outerRadius, outerRadius),
              )
            }
          }
        }
        .clickable(
          interactionSource = interactionSource,
          indication = null,
          enabled = enabled,
          role = Role.Button,
          onClick = onClick,
        )
        .then(contentPadding),
    contentAlignment = Alignment.Center,
  ) {
    Row(
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(spacing),
    ) {
      MorphingFeedActionIcon(
        state = state,
        showLoadingSpinner = showLoadingSpinner,
        tint = contentColor,
        strokeWidth = strokeWidthDp,
        modifier = Modifier.requiredSize(iconSize),
      )

      AnimatedContent(
        targetState = labelState,
        transitionSpec = {
          ((fadeIn(tween(160, delayMillis = 75)) +
              slideInVertically(tween(180, delayMillis = 75)) { it / 4 }) togetherWith
              (fadeOut(tween(80)) + slideOutVertically(tween(90)) { -it / 4 }))
            .using(SizeTransform(clip = false))
        },
        label = "DiscoveryFeedActionLabel",
      ) { currentLabel ->
        val label =
          when (size) {
            DiscoveryFeedActionSize.Compact ->
              when (currentLabel) {
                FeedActionLabelState.Add -> stringResource(Res.string.discoveryAddFeed)
                FeedActionLabelState.Added -> stringResource(Res.string.discoveryAdded)
                FeedActionLabelState.Remove -> stringResource(Res.string.feedOptionRemove)
              }
            DiscoveryFeedActionSize.Large ->
              when (currentLabel) {
                FeedActionLabelState.Add -> stringResource(Res.string.discoveryAddFeedFull)
                FeedActionLabelState.Added -> stringResource(Res.string.discoveryAdded)
                FeedActionLabelState.Remove -> stringResource(Res.string.removeFeed)
              }
          }

        Text(
          text = label,
          style = textStyle,
          fontWeight = FontWeight.SemiBold,
          color = contentColor,
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun MorphingFeedActionIcon(
  state: DiscoveryFeedActionState,
  showLoadingSpinner: Boolean,
  tint: Color,
  strokeWidth: androidx.compose.ui.unit.Dp,
  modifier: Modifier = Modifier,
) {
  val targetGeometry =
    when (state) {
      DiscoveryFeedActionState.Add,
      DiscoveryFeedActionState.Loading -> AddStrokeGeometry
      DiscoveryFeedActionState.Added -> CheckStrokeGeometry
      DiscoveryFeedActionState.Remove -> RemoveStrokeGeometry
    }

  val offsetSpec = spring<Offset>(dampingRatio = 0.76f, stiffness = Spring.StiffnessMediumLow)
  val aStart by
    animateOffsetAsState(
      targetValue = targetGeometry.aStart,
      animationSpec = offsetSpec,
      label = "IconAStart",
    )
  val aEnd by
    animateOffsetAsState(
      targetValue = targetGeometry.aEnd,
      animationSpec = offsetSpec,
      label = "IconAEnd",
    )
  val bStart by
    animateOffsetAsState(
      targetValue = targetGeometry.bStart,
      animationSpec = offsetSpec,
      label = "IconBStart",
    )
  val bEnd by
    animateOffsetAsState(
      targetValue = targetGeometry.bEnd,
      animationSpec = offsetSpec,
      label = "IconBEnd",
    )

  val spinnerSweep = remember { Animatable(0f) }
  var spinnerHeadAngle by remember { mutableFloatStateOf(-90f) }
  var wasSpinnerVisible by remember { mutableStateOf(false) }
  var isEntryRibbonActive by remember { mutableStateOf(false) }
  val entryRibbonProgress = remember { Animatable(0f) }
  var isRibbonActive by remember { mutableStateOf(false) }
  var ribbonStartAngle by remember { mutableFloatStateOf(0f) }
  var ribbonInitialSweep by remember { mutableFloatStateOf(SPINNER_FULL_SWEEP) }
  var ribbonExtraSweep by remember { mutableFloatStateOf(0f) }
  var ribbonInitialScale by remember { mutableFloatStateOf(1f) }
  val ribbonProgress = remember { Animatable(1f) }
  val arcOnlyPath = remember { Path() }
  val ribbonPath = remember { Path() }
  val ribbonSegmentPath = remember { Path() }
  val pathMeasure = remember { PathMeasure() }

  val isSpinnerActive by remember {
    derivedStateOf { !isEntryRibbonActive && (showLoadingSpinner || spinnerSweep.value > 0.5f) }
  }

  LaunchedEffect(isSpinnerActive) {
    if (!isSpinnerActive) return@LaunchedEffect
    var lastNanos = 0L
    while (true) {
      withFrameNanos { frameNanos ->
        if (lastNanos != 0L) {
          val dtSec = ((frameNanos - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
          val angularSpeed = if (showLoadingSpinner) 480f else 540f
          spinnerHeadAngle = (spinnerHeadAngle + angularSpeed * dtSec) % 360f
        }
        lastNanos = frameNanos
      }
    }
  }

  LaunchedEffect(showLoadingSpinner, state) {
    if (showLoadingSpinner) {
      wasSpinnerVisible = true
      isRibbonActive = false
      if (spinnerSweep.value < 250f) {
        isEntryRibbonActive = true
        entryRibbonProgress.snapTo(0f)
        entryRibbonProgress.animateTo(
          targetValue = 1f,
          animationSpec = tween(durationMillis = ENTRY_RIBBON_DURATION_MS, easing = LinearEasing),
        )
        spinnerHeadAngle = ENTRY_END_HEAD_ANGLE
        spinnerSweep.snapTo(SPINNER_FULL_SWEEP)
        isEntryRibbonActive = false
      }
    } else if (wasSpinnerVisible && state == DiscoveryFeedActionState.Added) {
      wasSpinnerVisible = false
      if (isEntryRibbonActive) {
        val currentEntry = entryRibbonProgress.value
        if (currentEntry < 0.15f) {
          isEntryRibbonActive = false
          entryRibbonProgress.snapTo(0f)
          spinnerSweep.snapTo(0f)
        } else {
          val finishMs = ((1f - currentEntry) * 140f).toInt().coerceAtLeast(40)
          entryRibbonProgress.animateTo(1f, tween(durationMillis = finishMs, easing = LinearEasing))
          isEntryRibbonActive = false
          val liveHead = ((ENTRY_END_HEAD_ANGLE % 360f) + 360f) % 360f
          val extra = ((CHECK_ENTRY_ANGLE_DEGREES - liveHead) % 360f + 360f) % 360f
          ribbonStartAngle = liveHead - SPINNER_FULL_SWEEP
          ribbonInitialSweep = SPINNER_FULL_SWEEP
          ribbonExtraSweep = extra
          ribbonInitialScale = 1f
          isRibbonActive = true
          ribbonProgress.snapTo(0f)
          spinnerSweep.snapTo(0f)
          val durationMs = (360 + ((extra / 360f) * 200f).toInt()).coerceIn(360, 560)
          ribbonProgress.animateTo(1f, tween(durationMillis = durationMs, easing = LinearEasing))
        }
      } else if (spinnerSweep.value >= 25f) {
        val liveSweep = spinnerSweep.value.coerceAtLeast(10f)
        val liveHead = ((spinnerHeadAngle % 360f) + 360f) % 360f
        val extra = ((CHECK_ENTRY_ANGLE_DEGREES - liveHead) % 360f + 360f) % 360f
        ribbonStartAngle = liveHead - liveSweep
        ribbonInitialSweep = liveSweep
        ribbonExtraSweep = extra
        ribbonInitialScale = 0.78f + 0.22f * (liveSweep / SPINNER_FULL_SWEEP).coerceIn(0f, 1f)
        isRibbonActive = true
        ribbonProgress.snapTo(0f)
        spinnerSweep.snapTo(0f)
        val durationMs = (360 + ((extra / 360f) * 200f).toInt()).coerceIn(360, 560)
        ribbonProgress.animateTo(1f, tween(durationMillis = durationMs, easing = LinearEasing))
      }
    } else {
      wasSpinnerVisible = false
      if (isEntryRibbonActive) {
        entryRibbonProgress.animateTo(0f, tween(durationMillis = 180, easing = FastOutSlowInEasing))
        isEntryRibbonActive = false
      }
      if (state != DiscoveryFeedActionState.Added) {
        isRibbonActive = false
        ribbonProgress.snapTo(1f)
      }
      if (spinnerSweep.value > 0f) {
        spinnerSweep.animateTo(0f, tween(durationMillis = 150, easing = FastOutSlowInEasing))
      }
    }
  }

  Canvas(modifier = modifier) {
    val strokePx = strokeWidth.toPx()

    if (isEntryRibbonActive) {
      val p = entryRibbonProgress.value.coerceIn(0f, 1f)
      val hCollapse = FastOutSlowInEasing.transform((p / 0.45f).coerceIn(0f, 1f))
      if (hCollapse < 0.99f) {
        val startX =
          (AddStrokeGeometry.aStart.x + (0.50f - AddStrokeGeometry.aStart.x) * hCollapse) *
            size.width
        val endX =
          (AddStrokeGeometry.aEnd.x + (0.50f - AddStrokeGeometry.aEnd.x) * hCollapse) * size.width
        val hAlpha = (1f - hCollapse * hCollapse).coerceIn(0f, 1f)
        val centerY = 0.50f * size.height
        drawLine(
          color = tint.copy(alpha = tint.alpha * hAlpha),
          start = Offset(startX, centerY),
          end = Offset(endX, centerY),
          strokeWidth = strokePx,
          cap = StrokeCap.Round,
        )
      }

      val inset = strokePx / 2f
      val circleRect = Rect(inset, inset, size.width - inset, size.height - inset)
      val cx = size.width / 2f
      val cy = size.height / 2f
      val rx = (size.width - strokePx) / 2f
      val ry = (size.height - strokePx) / 2f
      val q0 = Offset(cx, AddStrokeGeometry.bEnd.y * size.height)
      val q1 = Offset(cx, cy - ry)
      val q2 = Offset(cx + rx * ENTRY_JOIN_COS, cy + ry * ENTRY_JOIN_SIN)
      val vStartY = AddStrokeGeometry.bStart.y * size.height

      arcOnlyPath.reset()
      arcOnlyPath.moveTo(cx, vStartY)
      arcOnlyPath.lineTo(q0.x, q0.y)
      pathMeasure.setPath(arcOnlyPath, forceClosed = false)
      val initialBarLen = pathMeasure.length
      arcOnlyPath.quadraticTo(q1.x, q1.y, q2.x, q2.y)
      arcOnlyPath.addClockwiseArcChunks(
        rect = circleRect,
        startAngleDegrees = ENTRY_JOIN_ANGLE_DEGREES,
        sweepAngleDegrees = ENTRY_TAIL_ARC_SWEEP,
        forceMoveToFirst = false,
      )
      pathMeasure.setPath(arcOnlyPath, forceClosed = false)
      val tailEndDist = pathMeasure.length

      ribbonPath.reset()
      ribbonPath.moveTo(cx, vStartY)
      ribbonPath.lineTo(q0.x, q0.y)
      ribbonPath.quadraticTo(q1.x, q1.y, q2.x, q2.y)
      ribbonPath.addClockwiseArcChunks(
        rect = circleRect,
        startAngleDegrees = ENTRY_JOIN_ANGLE_DEGREES,
        sweepAngleDegrees = ENTRY_TAIL_ARC_SWEEP + SPINNER_FULL_SWEEP,
        forceMoveToFirst = false,
      )
      pathMeasure.setPath(ribbonPath, forceClosed = false)
      val totalLen = pathMeasure.length

      val headT = EntryRibbonHeadEasing.transform(p)
      val tailT = EntryRibbonTailEasing.transform(p)
      val headDist = initialBarLen + (totalLen - initialBarLen) * headT
      val tailDist = (tailEndDist * tailT).coerceAtMost((headDist - 0.5f).coerceAtLeast(0f))

      ribbonSegmentPath.reset()
      if (
        headDist > tailDist &&
          pathMeasure.getSegment(tailDist, headDist, ribbonSegmentPath, startWithMoveTo = true)
      ) {
        drawPath(
          path = ribbonSegmentPath,
          color = tint,
          style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
      }
    } else if (isRibbonActive) {
      val inset = strokePx / 2f
      val circleRect = Rect(inset, inset, size.width - inset, size.height - inset)
      val totalArcSweep = ribbonInitialSweep + ribbonExtraSweep
      val p0 =
        Offset(
          CheckStrokeGeometry.aStart.x * size.width,
          CheckStrokeGeometry.aStart.y * size.height,
        )
      val p1 =
        Offset(CheckStrokeGeometry.aEnd.x * size.width, CheckStrokeGeometry.aEnd.y * size.height)
      val p2 =
        Offset(CheckStrokeGeometry.bEnd.x * size.width, CheckStrokeGeometry.bEnd.y * size.height)

      arcOnlyPath.reset()
      arcOnlyPath.addClockwiseArcChunks(circleRect, ribbonStartAngle, totalArcSweep)
      pathMeasure.setPath(arcOnlyPath, forceClosed = false)
      val pureArcLen = pathMeasure.length
      val initialArcLen =
        if (totalArcSweep > 0.001f) pureArcLen * (ribbonInitialSweep / totalArcSweep)
        else pureArcLen
      arcOnlyPath.lineTo(p2.x, p2.y)
      pathMeasure.setPath(arcOnlyPath, forceClosed = false)
      val fullArcLen = pathMeasure.length

      ribbonPath.reset()
      ribbonPath.addClockwiseArcChunks(circleRect, ribbonStartAngle, totalArcSweep)
      ribbonPath.lineTo(p2.x, p2.y)
      ribbonPath.lineTo(p1.x, p1.y)
      ribbonPath.lineTo(p0.x, p0.y)
      pathMeasure.setPath(ribbonPath, forceClosed = false)
      val totalLen = pathMeasure.length

      val p = ribbonProgress.value.coerceIn(0f, 1f)
      val headT = RibbonHeadEasing.transform(p)
      val tailT = RibbonTailEasing.transform(p)
      val headDist = initialArcLen + (totalLen - initialArcLen) * headT
      val tailDist = (fullArcLen * tailT).coerceAtMost((headDist - 0.5f).coerceAtLeast(0f))
      val scale = ribbonInitialScale + (1f - ribbonInitialScale) * headT

      ribbonSegmentPath.reset()
      if (
        headDist > tailDist &&
          pathMeasure.getSegment(tailDist, headDist, ribbonSegmentPath, startWithMoveTo = true)
      ) {
        withTransform({ scale(scaleX = scale, scaleY = scale, pivot = center) }) {
          drawPath(
            path = ribbonSegmentPath,
            color = tint,
            style = Stroke(width = strokePx, cap = StrokeCap.Round, join = StrokeJoin.Round),
          )
        }
      }
    } else {
      val sweep = spinnerSweep.value

      if (sweep > 0.5f) {
        val spinnerScale = 0.78f + 0.22f * (sweep / SPINNER_FULL_SWEEP).coerceIn(0f, 1f)
        val arcAlpha = (sweep / 40f).coerceIn(0f, 1f)
        val inset = strokePx / 2f
        withTransform({ scale(scaleX = spinnerScale, scaleY = spinnerScale, pivot = center) }) {
          drawArc(
            color = tint.copy(alpha = tint.alpha * arcAlpha),
            startAngle = spinnerHeadAngle - sweep,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(size.width - strokePx, size.height - strokePx),
            style = Stroke(width = strokePx, cap = StrokeCap.Round),
          )
        }
      }

      val fadeAlpha = (1f - sweep / SPINNER_FULL_SWEEP).coerceIn(0f, 1f)
      if (fadeAlpha > 0.01f) {
        val iconScale = 0.78f + 0.22f * fadeAlpha
        val strokeColor = tint.copy(alpha = tint.alpha * fadeAlpha)
        withTransform({ scale(scaleX = iconScale, scaleY = iconScale, pivot = center) }) {
          drawLine(
            color = strokeColor,
            start = Offset(aStart.x * size.width, aStart.y * size.height),
            end = Offset(aEnd.x * size.width, aEnd.y * size.height),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
          )
          drawLine(
            color = strokeColor,
            start = Offset(bStart.x * size.width, bStart.y * size.height),
            end = Offset(bEnd.x * size.width, bEnd.y * size.height),
            strokeWidth = strokePx,
            cap = StrokeCap.Round,
          )
        }
      }
    }
  }
}

private fun Path.addClockwiseArcChunks(
  rect: Rect,
  startAngleDegrees: Float,
  sweepAngleDegrees: Float,
  forceMoveToFirst: Boolean = true,
) {
  var remaining = sweepAngleDegrees.coerceAtLeast(0f)
  var currentStart = startAngleDegrees
  var isFirst = forceMoveToFirst
  while (remaining > 0.001f) {
    val chunk = remaining.coerceAtMost(180f)
    arcTo(
      rect = rect,
      startAngleDegrees = currentStart,
      sweepAngleDegrees = chunk,
      forceMoveTo = isFirst,
    )
    currentStart += chunk
    remaining -= chunk
    isFirst = false
  }
}

@Preview
@Composable
private fun DiscoveryFeedActionButtonInteractivePreview() {
  AppTheme(useDarkTheme = false, overriddenColorScheme = lavenderColorScheme(isDark = false)) {
    var buttonState by remember { mutableStateOf(DiscoveryFeedActionState.Add) }

    LaunchedEffect(buttonState) {
      when (buttonState) {
        DiscoveryFeedActionState.Loading -> {
          delay(650)
          buttonState = DiscoveryFeedActionState.Added
        }
        DiscoveryFeedActionState.Added -> {
          delay(2000)
          buttonState = DiscoveryFeedActionState.Remove
        }
        else -> Unit
      }
    }

    Box(
      modifier = Modifier.fillMaxSize().background(Color(0xFFF5F5F5)),
      contentAlignment = Alignment.Center,
    ) {
      DiscoveryFeedActionButton(
        state = buttonState,
        size = DiscoveryFeedActionSize.Compact,
        onClick = {
          buttonState =
            when (buttonState) {
              DiscoveryFeedActionState.Add -> DiscoveryFeedActionState.Loading
              DiscoveryFeedActionState.Added,
              DiscoveryFeedActionState.Remove -> DiscoveryFeedActionState.Add
              DiscoveryFeedActionState.Loading -> DiscoveryFeedActionState.Loading
            }
        },
      )
    }
  }
}
