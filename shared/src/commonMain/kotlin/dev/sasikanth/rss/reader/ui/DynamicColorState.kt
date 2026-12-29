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
package dev.sasikanth.rss.reader.ui

import androidx.collection.lruCache
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate as animateValue
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.sasikanth.rss.reader.utils.Constants.EPSILON
import kotlin.math.absoluteValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun rememberDynamicColorState(
  defaultLightAppColorScheme: AppColorValues,
  defaultDarkAppColorScheme: AppColorValues,
  scheme: TwineDynamicColors.Scheme = TwineDynamicColors.Scheme.TonalSpot,
): DynamicColorState {
  return remember(defaultLightAppColorScheme, defaultDarkAppColorScheme, scheme) {
    DynamicColorState(
      defaultLightValues = defaultLightAppColorScheme,
      defaultDarkValues = defaultDarkAppColorScheme,
      scheme = scheme,
    )
  }
}

@Stable
internal class DynamicColorState(
  private val defaultLightValues: AppColorValues,
  private val defaultDarkValues: AppColorValues,
  private val scheme: TwineDynamicColors.Scheme,
) {
  val lightAppColorScheme = AppColorScheme(defaultLightValues)
  val darkAppColorScheme = AppColorScheme(defaultDarkValues)

  private var lastFromSeedColor: Color? = null
  private var lastToSeedColor: Color? = null
  private var lastProgress: Float = 0f
  private var lightSynced: Boolean = true
  private var forceRecomputeSeeds: Boolean = false

  private var startLight: AppColorValues = defaultLightValues
  private var startDark: AppColorValues = defaultDarkValues
  private var endLight: AppColorValues = defaultLightValues
  private var endDark: AppColorValues = defaultDarkValues

  private val cache = lruCache<Long, AppColorValues>(maxSize = 64)

  suspend fun animate(
    fromSeedColor: Color?,
    toSeedColor: Color?,
    progress: Float,
    includeLight: Boolean = true,
  ) {
    val seedColorsChanged = fromSeedColor != lastFromSeedColor || toSeedColor != lastToSeedColor
    val isSettled = fromSeedColor == toSeedColor || progress <= EPSILON || progress >= 1f - EPSILON
    val wasSettled =
      lastFromSeedColor == lastToSeedColor ||
        lastProgress <= EPSILON ||
        lastProgress >= 1f - EPSILON
    val needsLightSync = includeLight && !lightSynced
    if (
      !seedColorsChanged &&
        !forceRecomputeSeeds &&
        !needsLightSync &&
        isSettled == wasSettled &&
        (progress - lastProgress).absoluteValue < 0.02f
    ) {
      return
    }

    lastFromSeedColor = fromSeedColor
    lastToSeedColor = toSeedColor
    lastProgress = progress

    if (seedColorsChanged || forceRecomputeSeeds || needsLightSync) {
      val cachedStartDark = resolveCachedColorValues(fromSeedColor, useDarkTheme = true)
      val cachedEndDark = resolveCachedColorValues(toSeedColor, useDarkTheme = true)
      val cachedStartLight =
        if (includeLight) resolveCachedColorValues(fromSeedColor, useDarkTheme = false) else null
      val cachedEndLight =
        if (includeLight) resolveCachedColorValues(toSeedColor, useDarkTheme = false) else null

      val allDarkCached = cachedStartDark != null && cachedEndDark != null
      val allLightCached = !includeLight || (cachedStartLight != null && cachedEndLight != null)

      if (allDarkCached && allLightCached) {
        startDark = cachedStartDark
        endDark = cachedEndDark
        if (includeLight) {
          startLight = cachedStartLight!!
          endLight = cachedEndLight!!
        }
      } else {
        withContext(Dispatchers.Default) {
          startDark = cachedStartDark ?: resolveOrComputeColorValues(fromSeedColor, true)
          endDark = cachedEndDark ?: resolveOrComputeColorValues(toSeedColor, true)
          if (includeLight) {
            startLight = cachedStartLight ?: resolveOrComputeColorValues(fromSeedColor, false)
            endLight = cachedEndLight ?: resolveOrComputeColorValues(toSeedColor, false)
          }
        }
      }

      lightSynced = includeLight
      forceRecomputeSeeds = false
    }

    val easedProgress = ease(progress)
    val interpolatedDark =
      when {
        easedProgress < EPSILON -> startDark
        easedProgress > 1f - EPSILON -> endDark
        else -> startDark.lerp(to = endDark, fraction = easedProgress)
      }
    val interpolatedLight =
      if (includeLight) {
        when {
          easedProgress < EPSILON -> startLight
          easedProgress > 1f - EPSILON -> endLight
          else -> startLight.lerp(to = endLight, fraction = easedProgress)
        }
      } else {
        null
      }

    val isAnimating = !isSettled
    withContext(Dispatchers.Main.immediate) {
      darkAppColorScheme.updateFromWithAnimationState(
        values = interpolatedDark,
        isAnimating = isAnimating,
      )
      if (interpolatedLight != null) {
        lightAppColorScheme.updateFromWithAnimationState(
          values = interpolatedLight,
          isAnimating = isAnimating,
        )
      }
    }
  }

  suspend fun syncLightIfNeeded() {
    if (lightSynced) return

    val fromSeed = lastFromSeedColor
    val toSeed = lastToSeedColor
    val cachedStartLight = resolveCachedColorValues(fromSeed, useDarkTheme = false)
    val cachedEndLight = resolveCachedColorValues(toSeed, useDarkTheme = false)
    if (cachedStartLight != null && cachedEndLight != null) {
      startLight = cachedStartLight
      endLight = cachedEndLight
    } else {
      withContext(Dispatchers.Default) {
        startLight = cachedStartLight ?: resolveOrComputeColorValues(fromSeed, false)
        endLight = cachedEndLight ?: resolveOrComputeColorValues(toSeed, false)
      }
    }

    val easedProgress = ease(lastProgress)
    val interpolatedLight =
      when {
        easedProgress < EPSILON -> startLight
        easedProgress > 1f - EPSILON -> endLight
        else -> startLight.lerp(to = endLight, fraction = easedProgress)
      }

    withContext(Dispatchers.Main.immediate) {
      lightAppColorScheme.updateFromWithAnimationState(
        values = interpolatedLight,
        isAnimating = false,
      )
    }
    lightSynced = true
  }

  suspend fun animateTo(
    targetSeedColor: Color?,
    durationMillis: Int = 350,
    includeLight: Boolean = true,
  ) {
    val fromDark = darkAppColorScheme.peekValues()
    val fromLight = if (includeLight) lightAppColorScheme.peekValues() else defaultLightValues

    val cachedToDark = resolveCachedColorValues(targetSeedColor, useDarkTheme = true)
    val cachedToLight =
      if (includeLight) resolveCachedColorValues(targetSeedColor, useDarkTheme = false) else null

    val toDark: AppColorValues
    val toLight: AppColorValues
    if (cachedToDark != null && (!includeLight || cachedToLight != null)) {
      toDark = cachedToDark
      toLight = cachedToLight ?: defaultLightValues
    } else {
      var computedDark: AppColorValues = defaultDarkValues
      var computedLight: AppColorValues = defaultLightValues
      withContext(Dispatchers.Default) {
        computedDark = cachedToDark ?: resolveOrComputeColorValues(targetSeedColor, true)
        if (includeLight) {
          computedLight = cachedToLight ?: resolveOrComputeColorValues(targetSeedColor, false)
        }
      }
      toDark = computedDark
      toLight = computedLight
    }

    lightSynced = includeLight
    lastFromSeedColor = targetSeedColor
    lastToSeedColor = targetSeedColor
    lastProgress = 1f
    startDark = toDark
    endDark = toDark
    if (includeLight) {
      startLight = toLight
      endLight = toLight
    }

    if (durationMillis <= 0 || (fromDark == toDark && (!includeLight || fromLight == toLight))) {
      withContext(Dispatchers.Main.immediate) {
        darkAppColorScheme.updateFromWithAnimationState(values = toDark, isAnimating = false)
        if (includeLight) {
          lightAppColorScheme.updateFromWithAnimationState(values = toLight, isAnimating = false)
        }
      }
      forceRecomputeSeeds = false
      return
    }

    forceRecomputeSeeds = true
    withContext(Dispatchers.Main.immediate) {
      animateValue(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = tween(durationMillis = durationMillis, easing = FastOutSlowInEasing),
      ) { value, _ ->
        val isAnimating = value < 1f - EPSILON
        val currentDark = if (!isAnimating) toDark else fromDark.lerp(to = toDark, fraction = value)
        darkAppColorScheme.updateFromWithAnimationState(
          values = currentDark,
          isAnimating = isAnimating,
        )
        if (includeLight) {
          val currentLight =
            if (!isAnimating) toLight else fromLight.lerp(to = toLight, fraction = value)
          lightAppColorScheme.updateFromWithAnimationState(
            values = currentLight,
            isAnimating = isAnimating,
          )
        }
      }
    }
    forceRecomputeSeeds = false
  }

  private fun resolveCachedColorValues(seedColor: Color?, useDarkTheme: Boolean): AppColorValues? {
    if (seedColor == null) return if (useDarkTheme) defaultDarkValues else defaultLightValues
    return cache[cacheKey(seedColor, useDarkTheme)]
  }

  private fun resolveOrComputeColorValues(
    seedColor: Color?,
    useDarkTheme: Boolean,
  ): AppColorValues {
    if (seedColor == null) return if (useDarkTheme) defaultDarkValues else defaultLightValues
    val key = cacheKey(seedColor, useDarkTheme)
    return cache[key]
      ?: TwineDynamicColors.calculateColorScheme(
          seedColor = seedColor,
          useDarkTheme = useDarkTheme,
          scheme = scheme,
        )
        .also { cache.put(key, it) }
  }

  private fun cacheKey(seedColor: Color, useDarkTheme: Boolean): Long {
    val argb = seedColor.toArgb().toLong() and 0xFFFFFFFFL
    return if (useDarkTheme) argb or (1L shl 32) else argb
  }

  suspend fun refresh() {
    animate(lastFromSeedColor, lastToSeedColor, lastProgress)
  }

  fun reset() {
    lastFromSeedColor = null
    lastToSeedColor = null
    lastProgress = 0f
    lightSynced = true
    forceRecomputeSeeds = false
    startLight = defaultLightValues
    startDark = defaultDarkValues
    endLight = defaultLightValues
    endDark = defaultDarkValues
    lightAppColorScheme.updateFrom(defaultLightValues)
    darkAppColorScheme.updateFrom(defaultDarkValues)
  }

  private fun ease(progress: Float): Float {
    return FastOutSlowInEasing.transform(progress)
  }
}

internal val LocalDynamicColorState =
  staticCompositionLocalOf<DynamicColorState> {
    DynamicColorState(
      defaultLightValues = lightAppColorScheme(),
      defaultDarkValues = darkAppColorScheme(),
      scheme = TwineDynamicColors.Scheme.TonalSpot,
    )
  }
