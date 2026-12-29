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

package dev.sasikanth.rss.reader.reader.page.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Indication
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ColorProducer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.isSecondaryPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.sasikanth.rss.reader.components.ActionTooltip
import dev.sasikanth.rss.reader.data.repository.AudioSeekDuration
import dev.sasikanth.rss.reader.resources.icons.Forward10
import dev.sasikanth.rss.reader.resources.icons.Forward15
import dev.sasikanth.rss.reader.resources.icons.Forward20
import dev.sasikanth.rss.reader.resources.icons.Forward30
import dev.sasikanth.rss.reader.resources.icons.Forward5
import dev.sasikanth.rss.reader.resources.icons.Replay10
import dev.sasikanth.rss.reader.resources.icons.Replay15
import dev.sasikanth.rss.reader.resources.icons.Replay20
import dev.sasikanth.rss.reader.resources.icons.Replay30
import dev.sasikanth.rss.reader.resources.icons.Replay5
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.floatingBorderInnerShadow
import dev.sasikanth.rss.reader.ui.floatingBorderOuterShadow
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.floatingSurfaceDropShadow
import dev.sasikanth.rss.reader.ui.twineSoftPressIndication
import dev.sasikanth.rss.reader.utils.SuppressShortcuts
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import kotlin.math.abs
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.playback_speed
import twine.shared.generated.resources.seek_backward
import twine.shared.generated.resources.seek_duration_seconds
import twine.shared.generated.resources.seek_forward

@Composable
internal fun SeekDurationButton(
  direction: SeekDirection,
  duration: AudioSeekDuration,
  onSeek: () -> Unit,
  onDurationChange: (AudioSeekDuration) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val tintProducer = remember(colorScheme) { ColorProducer { colorScheme.onSurfaceVariant } }
  val indication =
    remember(tintProducer) {
      twineSoftPressIndication(
        bounded = false,
        radius = MediaTransportButtonContainerSize / 2,
        color = tintProducer,
      )
    }

  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
  var previousDuration by remember { mutableStateOf(duration) }
  var rotationDirection by remember {
    mutableFloatStateOf(if (direction == SeekDirection.Forward) 1f else -1f)
  }

  LongPressOptionPickerButton(
    options = AudioSeekDuration.entries,
    selectedOption = duration,
    optionLabel = { option -> stringResource(Res.string.seek_duration_seconds, option.seconds) },
    actionContentDescription = { displayed ->
      when (direction) {
        SeekDirection.Backward -> stringResource(Res.string.seek_backward, displayed.seconds)
        SeekDirection.Forward -> stringResource(Res.string.seek_forward, displayed.seconds)
      }
    },
    segmentWidth = SeekPickerSegmentWidth,
    indication = indication,
    onTap = onSeek,
    onOptionSelect = onDurationChange,
    modifier = modifier.requiredSize(MediaTransportButtonContainerSize),
  ) { displayedDuration ->
    if (displayedDuration != previousDuration) {
      val valueDirection = if (displayedDuration.seconds > previousDuration.seconds) 1f else -1f
      rotationDirection = if (isRtl) -valueDirection else valueDirection
      previousDuration = displayedDuration
    }

    AnimatedContent(
      targetState = displayedDuration,
      contentAlignment = Alignment.Center,
      transitionSpec = {
        (fadeIn(animationSpec = FloatingEnterEffectSpec) +
            scaleIn(initialScale = 0.82f, animationSpec = floatingQuickSpring()))
          .togetherWith(
            fadeOut(animationSpec = FloatingExitEffectSpec) +
              scaleOut(targetScale = 0.82f, animationSpec = floatingQuickSpring())
          )
      },
      label = "SeekDurationIcon($direction)",
    ) { targetDuration ->
      val iconRotation by
        transition.animateFloat(
          transitionSpec = { floatingQuickSpring() },
          label = "SeekDurationIconRotation($direction)",
        ) { enterExitState ->
          when (enterExitState) {
            EnterExitState.PreEnter -> -45f * rotationDirection
            EnterExitState.Visible -> 0f
            EnterExitState.PostExit -> 45f * rotationDirection
          }
        }

      Icon(
        modifier =
          Modifier.requiredSize(MediaTransportButtonIconSize).graphicsLayer {
            rotationZ = iconRotation
          },
        imageVector = targetDuration.iconFor(direction),
        contentDescription = null,
        tint = colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
internal fun PlaybackSpeedButton(
  playbackSpeed: Float,
  onPlaybackSpeedChange: (Float) -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val isActive = abs(playbackSpeed - 1f) > 0.01f
  val contentColorState =
    animateColorAsState(
      targetValue = if (isActive) colorScheme.primary else colorScheme.onSurfaceVariant,
      animationSpec = floatingQuickSpring(),
    )
  val tintProducer = remember(contentColorState) { ColorProducer { contentColorState.value } }
  val indication =
    remember(tintProducer) { twineSoftPressIndication(bounded = true, color = tintProducer) }
  val currentSpeed by rememberUpdatedState(playbackSpeed)

  LongPressOptionPickerButton(
    options = PlaybackSpeedOptions,
    selectedOption = playbackSpeed,
    optionLabel = { option -> stringResource(Res.string.playback_speed, option) },
    actionContentDescription = { displayed ->
      stringResource(Res.string.playback_speed, displayed)
    },
    segmentWidth = SpeedPickerSegmentWidth,
    indication = indication,
    onTap = { onPlaybackSpeedChange(nextPlaybackSpeed(currentSpeed)) },
    onOptionSelect = onPlaybackSpeedChange,
    modifier = modifier.defaultMinSize(minWidth = 48.dp, minHeight = 40.dp).clip(CircleShape),
  ) { displayedSpeed ->
    Box(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
      contentAlignment = Alignment.Center,
    ) {
      AnimatedContent(
        targetState = displayedSpeed,
        contentAlignment = Alignment.Center,
        transitionSpec = {
          (fadeIn(animationSpec = FloatingEnterEffectSpec) +
              scaleIn(initialScale = 0.85f, animationSpec = floatingQuickSpring()) +
              slideInVertically(
                animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold)
              ) {
                -it / 3
              })
            .togetherWith(
              fadeOut(animationSpec = FloatingExitEffectSpec) +
                scaleOut(targetScale = 0.85f, animationSpec = floatingQuickSpring()) +
                slideOutVertically(
                  animationSpec = floatingQuickSpring(IntOffset.VisibilityThreshold)
                ) {
                  it / 3
                }
            )
        },
        label = "PlaybackSpeedLabel",
      ) { targetSpeed ->
        Text(
          text = stringResource(Res.string.playback_speed, targetSpeed),
          style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
          color = { contentColorState.value },
          maxLines = 1,
        )
      }
    }
  }
}

@Composable
private fun <T> LongPressOptionPickerButton(
  options: List<T>,
  selectedOption: T,
  optionLabel: @Composable (T) -> String,
  actionContentDescription: @Composable (T) -> String,
  segmentWidth: Dp,
  indication: Indication,
  onTap: () -> Unit,
  onOptionSelect: (T) -> Unit,
  modifier: Modifier = Modifier,
  content: @Composable (displayedOption: T) -> Unit,
) {
  val haptic = LocalHapticFeedback.current
  val density = LocalDensity.current
  val layoutDirection = LocalLayoutDirection.current
  val isRtl = layoutDirection == LayoutDirection.Rtl

  val currentOption by rememberUpdatedState(selectedOption)
  val currentOnTap by rememberUpdatedState(onTap)
  val currentOnOptionSelected by rememberUpdatedState(onOptionSelect)

  var isPopupOpen by remember { mutableStateOf(false) }
  var isPopupMounted by remember { mutableStateOf(false) }
  var isHoldingGesture by remember { mutableStateOf(false) }
  var highlightedOption by remember { mutableStateOf(selectedOption) }

  if (isPopupOpen) {
    isPopupMounted = true
  }

  val displayedOption = if (isPopupOpen) highlightedOption else selectedOption
  val actionLabel = actionContentDescription(displayedOption)

  val interactionSource = remember { MutableInteractionSource() }
  val dragStepPx = with(density) { DragStepWidth.toPx() }

  ActionTooltip(label = actionLabel, enabled = !isPopupOpen) {
    Box(
      modifier =
        modifier
          .indication(interactionSource = interactionSource, indication = indication)
          .semantics {
            role = Role.Button
            contentDescription = actionLabel
            onClick {
              haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
              currentOnTap()
              true
            }
            onLongClick {
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)
              highlightedOption = currentOption
              isHoldingGesture = false
              isPopupOpen = true
              true
            }
          }
          .onPointerContextMenu {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            highlightedOption = currentOption
            isHoldingGesture = false
            isPopupOpen = true
          }
          .pointerInput(options, isRtl, dragStepPx) {
            awaitEachGesture {
              val down = awaitFirstDown(requireUnconsumed = true)
              if (currentEvent.buttons.isSecondaryPressed) {
                return@awaitEachGesture
              }

              val press = PressInteraction.Press(down.position)
              interactionSource.tryEmit(press)

              val touchSlop = viewConfiguration.touchSlop
              var lastPosition = down.position
              var longPressTriggered = false
              var movedBeforeLongPress = false

              try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                  while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null) {
                      interactionSource.tryEmit(PressInteraction.Cancel(press))
                      return@withTimeout
                    }
                    if (!change.pressed) {
                      change.consume()
                      interactionSource.tryEmit(PressInteraction.Release(press))
                      haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                      currentOnTap()
                      return@withTimeout
                    }
                    lastPosition = change.position
                    if ((change.position - down.position).getDistance() > touchSlop) {
                      movedBeforeLongPress = true
                      interactionSource.tryEmit(PressInteraction.Cancel(press))
                      return@withTimeout
                    }
                  }
                }
              } catch (_: PointerEventTimeoutCancellationException) {
                longPressTriggered = true
              }

              if (!longPressTriggered || movedBeforeLongPress) {
                return@awaitEachGesture
              }

              interactionSource.tryEmit(PressInteraction.Release(press))
              haptic.performHapticFeedback(HapticFeedbackType.LongPress)

              val startOption = currentOption
              val startIndex = options.indexOf(startOption).coerceAtLeast(0)
              val anchorX = lastPosition.x
              var hasDraggedBeyondSlop = false

              highlightedOption = startOption
              isHoldingGesture = true
              isPopupOpen = true

              while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null) {
                  isHoldingGesture = false
                  isPopupOpen = false
                  break
                }
                if (!change.pressed) {
                  change.consume()
                  isHoldingGesture = false
                  if (hasDraggedBeyondSlop) {
                    val committed = highlightedOption
                    if (committed != currentOption) {
                      haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                      currentOnOptionSelected(committed)
                    }
                    isPopupOpen = false
                  }
                  break
                }

                change.consume()
                val deltaX = change.position.x - anchorX
                if (!hasDraggedBeyondSlop && abs(deltaX) > touchSlop) {
                  hasDraggedBeyondSlop = true
                }

                if (hasDraggedBeyondSlop) {
                  val nextOption =
                    resolveOptionForDrag(
                      startIndex = startIndex,
                      deltaX = deltaX,
                      stepPx = dragStepPx,
                      isRtl = isRtl,
                      options = options,
                      fallback = startOption,
                    )
                  if (nextOption != highlightedOption) {
                    highlightedOption = nextOption
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                  }
                }
              }
            }
          },
      contentAlignment = Alignment.Center,
    ) {
      content(displayedOption)

      if (isPopupMounted || isPopupOpen) {
        InlineOptionPickerPopup(
          options = options,
          optionLabel = optionLabel,
          segmentWidth = segmentWidth,
          visible = isPopupOpen,
          isHoldingGesture = isHoldingGesture,
          highlightedOption = highlightedOption,
          onHighlightedOptionChange = { next ->
            if (next != highlightedOption) {
              highlightedOption = next
              haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
          },
          onOptionSelect = { selected ->
            highlightedOption = selected
            if (selected != currentOption) {
              haptic.performHapticFeedback(HapticFeedbackType.Confirm)
              currentOnOptionSelected(selected)
            }
            isPopupOpen = false
          },
          onDismissRequest = {
            isHoldingGesture = false
            isPopupOpen = false
          },
          onExitFinish = {
            if (!isPopupOpen) {
              isPopupMounted = false
            }
          },
        )
      }
    }
  }
}

@Composable
private fun <T> InlineOptionPickerPopup(
  options: List<T>,
  optionLabel: @Composable (T) -> String,
  segmentWidth: Dp,
  visible: Boolean,
  isHoldingGesture: Boolean,
  highlightedOption: T,
  onHighlightedOptionChange: (T) -> Unit,
  onOptionSelect: (T) -> Unit,
  onDismissRequest: () -> Unit,
  onExitFinish: () -> Unit,
) {
  val density = LocalDensity.current
  SuppressShortcuts(enabled = visible && !isHoldingGesture)
  val layoutDirection = LocalLayoutDirection.current
  val isRtl = layoutDirection == LayoutDirection.Rtl
  val colorScheme = AppTheme.colorScheme
  val isDarkTheme = AppTheme.isDark

  val currentOnHighlightedChange by rememberUpdatedState(onHighlightedOptionChange)
  val currentOnOptionSelected by rememberUpdatedState(onOptionSelect)
  val currentOnExitFinished by rememberUpdatedState(onExitFinish)

  val selectedIndex = options.indexOf(highlightedOption).coerceAtLeast(0)

  val appearance = remember { Animatable(0f) }
  LaunchedEffect(visible) {
    if (visible) {
      appearance.animateTo(targetValue = 1f, animationSpec = floatingQuickSpring())
    } else {
      appearance.animateTo(targetValue = 0f, animationSpec = FloatingExitEffectSpec)
      currentOnExitFinished()
    }
  }

  val animatedIndex by
    animateFloatAsState(
      targetValue = selectedIndex.toFloat(),
      animationSpec = floatingQuickSpring(),
      label = "InlineOptionPillOffset",
    )

  var pivotX by remember { mutableFloatStateOf(0.5f) }
  var isPlacedAbove by remember { mutableStateOf(true) }

  val gapPx = with(density) { PickerAnchorGap.roundToPx() }
  val marginPx = with(density) { PickerEdgeMargin.roundToPx() }
  val shadowHorizontalBleedPx = with(density) { ShadowHorizontalBleed.roundToPx() }
  val shadowTopBleedPx = with(density) { ShadowTopBleed.roundToPx() }
  val shadowBottomBleedPx = with(density) { ShadowBottomBleed.roundToPx() }
  val positionProvider =
    remember(gapPx, marginPx, shadowHorizontalBleedPx, shadowTopBleedPx, shadowBottomBleedPx) {
      InlineOptionPopupPositionProvider(
        gapPx = gapPx,
        edgeMarginPx = marginPx,
        shadowHorizontalBleedPx = shadowHorizontalBleedPx,
        shadowTopBleedPx = shadowTopBleedPx,
        shadowBottomBleedPx = shadowBottomBleedPx,
        onPlacementResolved = { resolvedPivotX, placedAbove ->
          pivotX = resolvedPivotX
          isPlacedAbove = placedAbove
        },
      )
    }

  val totalWidth = segmentWidth * options.size + PickerPadding * 2
  val popupRisePx = with(density) { 8.dp.toPx() }

  Popup(
    popupPositionProvider = positionProvider,
    onDismissRequest = onDismissRequest,
    properties =
      PopupProperties(
        focusable = !isHoldingGesture,
        dismissOnBackPress = !isHoldingGesture,
        dismissOnClickOutside = !isHoldingGesture,
        clippingEnabled = false,
      ),
  ) {
    var trackWidthPx by remember { mutableFloatStateOf(0f) }

    Box(
      modifier =
        Modifier.then(
            if (!isHoldingGesture) {
              Modifier.pointerInput(onDismissRequest) {
                detectTapGestures(onTap = { onDismissRequest() })
              }
            } else {
              Modifier
            }
          )
          .graphicsLayer {
            val progress = appearance.value.coerceIn(0f, 1f)
            alpha = progress
            val scale = 0.88f + 0.12f * progress
            scaleX = scale
            scaleY = scale
            translationY = (if (isPlacedAbove) 1f else -1f) * popupRisePx * (1f - progress)
            transformOrigin = TransformOrigin(pivotX, if (isPlacedAbove) 1f else 0f)
          }
          .padding(
            start = ShadowHorizontalBleed,
            top = ShadowTopBleed,
            end = ShadowHorizontalBleed,
            bottom = ShadowBottomBleed,
          )
    ) {
      val pillContainerColor = colorScheme.bottomSheet
      val pillBorderColor = colorScheme.bottomSheetBorder
      val activeContainerColor =
        if (isDarkTheme) colorScheme.inverseSurface else colorScheme.inverseOnSurface
      val selectedTextColor =
        if (isDarkTheme) colorScheme.inverseOnSurface else colorScheme.bottomSheet
      val unselectedTextColor =
        if (isDarkTheme) {
          colorScheme.onSurfaceVariant
        } else {
          colorScheme.inverseOnSurface.copy(alpha = 0.72f)
        }

      Box(
        modifier =
          Modifier.size(width = totalWidth, height = PickerHeight)
            .floatingSurfaceDropShadow(
              shape = CircleShape,
              isDarkTheme = isDarkTheme,
              alphaProvider = { if (isDarkTheme) 0.65f else 0.45f },
            )
            .floatingBorderOuterShadow(
              shape = CircleShape,
              isDarkTheme = isDarkTheme,
              colorProvider = { pillBorderColor },
            )
            .clip(CircleShape)
            .background(color = pillContainerColor, shape = CircleShape)
            .floatingBorderInnerShadow(
              shape = CircleShape,
              isDarkTheme = isDarkTheme,
              colorProvider = { pillBorderColor },
            )
            .padding(PickerPadding)
      ) {
        Row(
          modifier =
            Modifier.fillMaxSize()
              .onSizeChanged { trackWidthPx = it.width.toFloat() }
              .drawBehind {
                if (size.width <= 0f || size.height <= 0f) return@drawBehind
                val cellWidth = size.width / options.size
                val visualIndex =
                  if (layoutDirection == LayoutDirection.Rtl) {
                    options.lastIndex - animatedIndex
                  } else {
                    animatedIndex
                  }
                drawRoundRect(
                  color = activeContainerColor,
                  topLeft = Offset(x = visualIndex * cellWidth, y = 0f),
                  size = Size(width = cellWidth, height = size.height),
                  cornerRadius = CornerRadius(size.height / 2f, size.height / 2f),
                )
              }
              .pointerInput(options, isRtl) {
                awaitEachGesture {
                  val down = awaitFirstDown(requireUnconsumed = false)
                  down.consume()
                  var currentSelection =
                    resolveOptionForTrackPosition(
                      x = down.position.x,
                      trackWidth = trackWidthPx,
                      isRtl = isRtl,
                      options = options,
                      fallback = highlightedOption,
                    )
                  currentOnHighlightedChange(currentSelection)

                  while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    if (!change.pressed) {
                      change.consume()
                      currentOnOptionSelected(currentSelection)
                      break
                    }
                    change.consume()
                    val next =
                      resolveOptionForTrackPosition(
                        x = change.position.x,
                        trackWidth = trackWidthPx,
                        isRtl = isRtl,
                        options = options,
                        fallback = highlightedOption,
                      )
                    if (next != currentSelection) {
                      currentSelection = next
                      currentOnHighlightedChange(next)
                    }
                  }
                }
              },
          verticalAlignment = Alignment.CenterVertically,
        ) {
          options.forEachIndexed { index, option ->
            val isSelected = option == highlightedOption
            val label = optionLabel(option)
            val selectionFraction = (1f - abs(animatedIndex - index)).coerceIn(0f, 1f)
            val textColor =
              lerp(
                start = unselectedTextColor,
                stop = selectedTextColor,
                fraction = selectionFraction,
              )

            Box(
              modifier =
                Modifier.weight(1f).fillMaxHeight().semantics {
                  role = Role.RadioButton
                  selected = isSelected
                  contentDescription = label
                  onClick {
                    currentOnOptionSelected(option)
                    true
                  }
                },
              contentAlignment = Alignment.Center,
            ) {
              Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                color = textColor,
                maxLines = 1,
              )
            }
          }
        }
      }
    }
  }
}

internal enum class SeekDirection {
  Backward,
  Forward,
}

internal fun AudioSeekDuration.iconFor(direction: SeekDirection): ImageVector =
  when (direction) {
    SeekDirection.Backward ->
      when (this) {
        AudioSeekDuration.Five -> TwineIcons.Replay5
        AudioSeekDuration.Ten -> TwineIcons.Replay10
        AudioSeekDuration.Fifteen -> TwineIcons.Replay15
        AudioSeekDuration.Twenty -> TwineIcons.Replay20
        AudioSeekDuration.Thirty -> TwineIcons.Replay30
      }
    SeekDirection.Forward ->
      when (this) {
        AudioSeekDuration.Five -> TwineIcons.Forward5
        AudioSeekDuration.Ten -> TwineIcons.Forward10
        AudioSeekDuration.Fifteen -> TwineIcons.Forward15
        AudioSeekDuration.Twenty -> TwineIcons.Forward20
        AudioSeekDuration.Thirty -> TwineIcons.Forward30
      }
  }

internal fun <T> resolveOptionForDrag(
  startIndex: Int,
  deltaX: Float,
  stepPx: Float,
  isRtl: Boolean,
  options: List<T>,
  fallback: T,
): T {
  if (options.isEmpty()) return fallback
  val safeStep = stepPx.coerceAtLeast(1f)
  val signedDelta = if (isRtl) -deltaX else deltaX
  val stepDelta = (signedDelta / safeStep).roundToInt()
  val targetIndex = (startIndex + stepDelta).coerceIn(0, options.lastIndex)
  return options[targetIndex]
}

internal fun <T> resolveOptionForTrackPosition(
  x: Float,
  trackWidth: Float,
  isRtl: Boolean,
  options: List<T>,
  fallback: T,
): T {
  if (options.isEmpty()) return fallback
  if (trackWidth <= 0f) return options.first()
  val normalized = (x / trackWidth).coerceIn(0f, 0.9999f)
  val adjusted = if (isRtl) 1f - normalized else normalized
  val index = (adjusted * options.size).toInt().coerceIn(0, options.lastIndex)
  return options[index]
}

internal fun resolveSeekDurationForDrag(
  startIndex: Int,
  deltaX: Float,
  stepPx: Float,
  isRtl: Boolean,
  options: List<AudioSeekDuration> = AudioSeekDuration.entries,
): AudioSeekDuration =
  resolveOptionForDrag(
    startIndex = startIndex,
    deltaX = deltaX,
    stepPx = stepPx,
    isRtl = isRtl,
    options = options,
    fallback = AudioSeekDuration.Default,
  )

internal fun resolveSeekDurationForTrackPosition(
  x: Float,
  trackWidth: Float,
  isRtl: Boolean,
  options: List<AudioSeekDuration> = AudioSeekDuration.entries,
): AudioSeekDuration =
  resolveOptionForTrackPosition(
    x = x,
    trackWidth = trackWidth,
    isRtl = isRtl,
    options = options,
    fallback = AudioSeekDuration.Default,
  )

private class InlineOptionPopupPositionProvider(
  private val gapPx: Int,
  private val edgeMarginPx: Int,
  private val shadowHorizontalBleedPx: Int,
  private val shadowTopBleedPx: Int,
  private val shadowBottomBleedPx: Int,
  private val onPlacementResolved: (pivotX: Float, placedAbove: Boolean) -> Unit,
) : PopupPositionProvider {

  override fun calculatePosition(
    anchorBounds: IntRect,
    windowSize: IntSize,
    layoutDirection: LayoutDirection,
    popupContentSize: IntSize,
  ): IntOffset {
    val pillWidth = (popupContentSize.width - shadowHorizontalBleedPx * 2).coerceAtLeast(1)
    val pillHeight =
      (popupContentSize.height - shadowTopBleedPx - shadowBottomBleedPx).coerceAtLeast(1)

    val anchorCenterX = anchorBounds.left + anchorBounds.width / 2
    val maxPillX = (windowSize.width - pillWidth - edgeMarginPx).coerceAtLeast(0)
    val minPillX = edgeMarginPx.coerceAtMost(maxPillX)
    val pillX = (anchorCenterX - pillWidth / 2).coerceIn(minPillX, maxPillX)

    val abovePillY = anchorBounds.top - pillHeight - gapPx
    val placedAbove = abovePillY >= edgeMarginPx
    val pillY =
      if (placedAbove) {
        abovePillY
      } else {
        val belowPillY = anchorBounds.bottom + gapPx
        val maxPillY = (windowSize.height - pillHeight - edgeMarginPx).coerceAtLeast(0)
        belowPillY.coerceAtMost(maxPillY)
      }

    val popupX = pillX - shadowHorizontalBleedPx
    val pivotX =
      if (popupContentSize.width > 0) {
        ((anchorCenterX - popupX).toFloat() / popupContentSize.width.toFloat()).coerceIn(0.1f, 0.9f)
      } else {
        0.5f
      }
    onPlacementResolved(pivotX, placedAbove)

    return IntOffset(x = popupX, y = pillY - shadowTopBleedPx)
  }
}

internal val PlaybackSpeedOptions: List<Float> = listOf(0.5f, 1.0f, 1.25f, 1.5f, 2.0f)
private val SeekPickerSegmentWidth = 56.dp
private val SpeedPickerSegmentWidth = 62.dp
private val PickerPadding = 8.dp
private val PickerHeight = 56.dp
private val PickerAnchorGap = 12.dp
private val PickerEdgeMargin = 16.dp
private val DragStepWidth = 44.dp
private val ShadowHorizontalBleed = 32.dp
private val ShadowTopBleed = 24.dp
private val ShadowBottomBleed = 40.dp
