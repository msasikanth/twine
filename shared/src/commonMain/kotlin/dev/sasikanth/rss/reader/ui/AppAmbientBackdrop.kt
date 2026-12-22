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

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import coil3.compose.AsyncImage as CoilAsyncImage
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import dev.sasikanth.rss.reader.components.AmbientBlurImageSize
import dev.sasikanth.rss.reader.components.AmbientBlurredBackdrop
import dev.sasikanth.rss.reader.components.AmbientTonalFallbackBackdrop
import dev.sasikanth.rss.reader.components.rememberAmbientBlurEffect
import dev.sasikanth.rss.reader.components.rememberAmbientImageColorFilter
import dev.sasikanth.rss.reader.components.shouldRenderBlurredBackdrop
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.home.ui.widthBiasedScale
import dev.sasikanth.rss.reader.reader.ui.ReaderAmbientBackdropSpec
import dev.sasikanth.rss.reader.reader.ui.resolveReaderAmbientBackdropSpec
import dev.sasikanth.rss.reader.util.canBlurImage
import dev.sasikanth.rss.reader.utils.Constants.EPSILON
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.disableAnimation
import dev.sasikanth.rss.reader.utils.smoothVerticalFade
import kotlin.math.floor

private const val HOME_AMBIENT_MAX_ALPHA = 0.75f

@Immutable
internal sealed interface DynamicColorTarget {
  data class Continuous(val fromSeedColor: Color?, val toSeedColor: Color?, val progress: Float) :
    DynamicColorTarget

  data class Animated(val seedColor: Color?) : DynamicColorTarget

  data object KeepCurrent : DynamicColorTarget
}

@Immutable
internal data class AmbientLayerTarget(
  val imageUrl: String?,
  val blurredAlpha: Float,
  val fallbackAlpha: Float,
)

@Immutable internal data class AmbientCompositeLayer(val imageUrl: String, val alpha: Float)

@Immutable
internal data class AmbientCompositeState(
  val containerBlurredAlpha: Float,
  val fallbackAlpha: Float,
  val layers: List<AmbientCompositeLayer>,
) {
  fun imageAlphaForUrl(imageUrl: String): Float =
    layers.firstOrNull { it.imageUrl == imageUrl }?.alpha ?: 0f
}

@Immutable
internal data class AmbientSourceEntry(
  val page: Int,
  val postId: String,
  val spec: ReaderAmbientBackdropSpec,
)

internal fun resolveAmbientCompositeState(
  homeWeight: Float,
  homeTargets: List<AmbientLayerTarget>,
  readerWeight: Float,
  readerTargets: List<AmbientLayerTarget>,
): AmbientCompositeState {
  val hw = homeWeight.coerceIn(0f, 1f)
  val rw = readerWeight.coerceIn(0f, 1f)

  val weightsByUrl = LinkedHashMap<String, Float>()
  var totalBlurredWeight = 0f
  var totalFallbackWeight = 0f

  fun accumulate(targets: List<AmbientLayerTarget>, weight: Float) {
    if (weight <= 0f) return
    for (target in targets) {
      val ba = target.blurredAlpha.coerceIn(0f, 1f) * weight
      val fa = target.fallbackAlpha.coerceIn(0f, 1f) * weight
      totalFallbackWeight += fa
      val url = target.imageUrl?.trim()?.takeIf { it.isNotEmpty() }
      if (url != null && ba > 0f) {
        weightsByUrl[url] = (weightsByUrl[url] ?: 0f) + ba
        totalBlurredWeight += ba
      }
    }
  }

  accumulate(homeTargets, hw)
  accumulate(readerTargets, rw)

  val layers =
    if (weightsByUrl.isEmpty()) {
      emptyList()
    } else {
      val result = ArrayList<AmbientCompositeLayer>(weightsByUrl.size)
      var runningSum = 0f
      for ((url, w) in weightsByUrl) {
        runningSum += w
        val alpha = if (runningSum > 0f) (w / runningSum).coerceIn(0f, 1f) else 0f
        result.add(AmbientCompositeLayer(imageUrl = url, alpha = alpha))
      }
      result
    }

  return AmbientCompositeState(
    containerBlurredAlpha = totalBlurredWeight.coerceIn(0f, 1f),
    fallbackAlpha = totalFallbackWeight.coerceIn(0f, 1f),
    layers = layers,
  )
}

internal fun ResolvedPost.resolveHomeAmbientBackdropSpec(): ReaderAmbientBackdropSpec {
  val articleImage = imageUrl?.trim()?.takeIf { it.isNotEmpty() }
  return ReaderAmbientBackdropSpec(
    imageUrl = articleImage,
    maxAlpha = if (articleImage != null) HOME_AMBIENT_MAX_ALPHA else 0f,
    allowTonalFallback = false,
  )
}

@Stable
internal class AppAmbientBackdropController {
  internal var homeEntries by mutableStateOf<List<AmbientSourceEntry>>(emptyList())
  internal var homeExactPageProvider by mutableStateOf<() -> Float>({ 0f })
  internal var homeScrollVisibilityProvider by mutableStateOf<() -> Float>({ 1f })
  internal var isHomeActive by mutableStateOf(false)

  internal var readerEntries by mutableStateOf<List<AmbientSourceEntry>>(emptyList())
  internal var readerExactPageProvider by mutableStateOf<() -> Float>({ 0f })
  internal var readerScrollVisibilityProviders by
    mutableStateOf<Map<String, () -> Float>>(emptyMap())
  internal var pendingReaderPost by mutableStateOf<ResolvedPost?>(null)
  internal var isReaderActive by mutableStateOf(false)

  private val mainRootWeights = mutableStateMapOf<String, Float>()
  private val readerRootWeights = mutableStateMapOf<String, Float>()

  internal val mainRootWeight: Float
    get() = mainRootWeights.values.maxOrNull() ?: 0f

  internal var mainHomeTabWeight by mutableFloatStateOf(1f)

  internal val readerRootWeight: Float
    get() = readerRootWeights.values.maxOrNull() ?: 0f

  internal var homeSeedFrom by mutableStateOf<Color?>(null)
  internal var homeSeedTo by mutableStateOf<Color?>(null)
  internal var homeSeedProgress by mutableFloatStateOf(0f)

  internal var readerSeedFrom by mutableStateOf<Color?>(null)
  internal var readerSeedTo by mutableStateOf<Color?>(null)
  internal var readerSeedProgress by mutableFloatStateOf(0f)
  internal var pendingReaderSeedColor by mutableStateOf<Color?>(null)

  private var activeReaderOwner: Any? = null
  internal var hasActiveReaderSeed by mutableStateOf(false)
  internal var lastReaderSeedColor by mutableStateOf<Color?>(null)
  internal var isReaderSwiping by mutableStateOf(false)
  private var shouldAnimateReaderSeed by mutableStateOf(false)

  private enum class SeedSource {
    None,
    Home,
    Reader,
  }

  private var lastSeedSource by mutableStateOf(SeedSource.None)

  val homeEffectiveWeight: Float
    get() = if (isHomeActive) (mainRootWeight * mainHomeTabWeight).coerceIn(0f, 1f) else 0f

  val readerEffectiveWeight: Float
    get() =
      if (isReaderActive || pendingReaderPost != null) {
        readerRootWeight.coerceIn(0f, 1f)
      } else {
        0f
      }

  fun updateHomeSource(
    entries: List<AmbientSourceEntry>,
    exactPageProvider: () -> Float,
    scrollVisibilityProvider: () -> Float,
  ) {
    homeEntries = entries
    homeExactPageProvider = exactPageProvider
    homeScrollVisibilityProvider = scrollVisibilityProvider
    isHomeActive = true
  }

  fun clearHomeSource() {
    homeEntries = emptyList()
    homeExactPageProvider = { 0f }
    homeScrollVisibilityProvider = { 1f }
    isHomeActive = false
  }

  fun registerReaderOwner(ownerToken: Any) {
    if (activeReaderOwner !== ownerToken) {
      isReaderSwiping = false
    }
    activeReaderOwner = ownerToken
    isReaderActive = true
  }

  fun updateReaderSource(
    entries: List<AmbientSourceEntry>,
    exactPageProvider: () -> Float,
    scrollVisibilityProviders: Map<String, () -> Float>,
    ownerToken: Any? = null,
  ) {
    if (ownerToken != null) {
      if (activeReaderOwner !== ownerToken) {
        isReaderSwiping = false
      }
      activeReaderOwner = ownerToken
    }
    readerEntries = entries
    readerExactPageProvider = exactPageProvider
    readerScrollVisibilityProviders = scrollVisibilityProviders
    isReaderActive = true
  }

  fun clearReaderSource(ownerToken: Any? = null) {
    if (ownerToken != null && activeReaderOwner !== ownerToken) {
      return
    }
    readerEntries = emptyList()
    readerExactPageProvider = { 0f }
    readerScrollVisibilityProviders = emptyMap()
    isReaderActive = false
    isReaderSwiping = false
    readerSeedFrom = null
    readerSeedTo = null
    readerSeedProgress = 0f
    activeReaderOwner = null
  }

  fun resetReaderSeed() {
    hasActiveReaderSeed = false
    lastReaderSeedColor = null
    isReaderSwiping = false
    shouldAnimateReaderSeed = false
    readerSeedFrom = null
    readerSeedTo = null
    readerSeedProgress = 0f
    pendingReaderSeedColor = null
    lastSeedSource = SeedSource.None
  }

  fun prepareReaderTransition(post: ResolvedPost, cachedSeedColor: Color?) {
    pendingReaderPost = post
    pendingReaderSeedColor = post.seedColor?.let { Color(it) } ?: cachedSeedColor
  }

  fun clearPendingReader() {
    pendingReaderPost = null
    pendingReaderSeedColor = null
  }

  fun updateHomeSeedTransition(fromSeedColor: Color?, toSeedColor: Color?, progress: Float) {
    homeSeedFrom = fromSeedColor
    homeSeedTo = toSeedColor
    homeSeedProgress = progress
    if (homeEntries.isNotEmpty()) {
      lastSeedSource = SeedSource.Home
    }
  }

  fun updateReaderSeedTransition(fromSeedColor: Color?, toSeedColor: Color?, progress: Float) {
    val wasSwiping = isReaderSwiping
    readerSeedFrom = fromSeedColor
    readerSeedTo = toSeedColor
    readerSeedProgress = progress
    val swiping = fromSeedColor != toSeedColor && progress > EPSILON && progress < 1f - EPSILON
    isReaderSwiping = swiping
    if (swiping) {
      shouldAnimateReaderSeed = false
    } else {
      val settledSeed = if (progress >= 1f - EPSILON) toSeedColor else fromSeedColor
      lastReaderSeedColor = settledSeed
      hasActiveReaderSeed = true
      shouldAnimateReaderSeed = !wasSwiping
    }
    lastSeedSource = SeedSource.Reader
  }

  fun updateRootEntryWeight(contentKey: String, isMain: Boolean, isReader: Boolean, weight: Float) {
    val clamped = weight.coerceIn(0f, 1f)
    val map =
      when {
        isMain -> mainRootWeights
        isReader -> readerRootWeights
        else -> return
      }
    if (clamped <= 0f) {
      map.remove(contentKey)
    } else {
      map[contentKey] = clamped
    }
    if (readerRootWeight <= 0.001f && homeEntries.isNotEmpty()) {
      lastSeedSource = SeedSource.Home
    }
  }

  fun updateMainHomeWeight(weight: Float) {
    mainHomeTabWeight = weight.coerceIn(0f, 1f)
  }

  fun resolveDynamicColorParameters(): Triple<Color?, Color?, Float> {
    val rw = readerEffectiveWeight
    val homeEffective = blendOptionalSeedColors(homeSeedFrom, homeSeedTo, homeSeedProgress)
    val readerEffective =
      if (readerEntries.isNotEmpty() || readerSeedFrom != null || readerSeedTo != null) {
        blendOptionalSeedColors(readerSeedFrom, readerSeedTo, readerSeedProgress)
          ?: pendingReaderSeedColor
      } else {
        pendingReaderSeedColor
      }

    return when {
      rw <= 0.001f -> Triple(homeSeedFrom, homeSeedTo, homeSeedProgress)
      rw >= 0.999f && isReaderActive -> Triple(readerSeedFrom, readerSeedTo, readerSeedProgress)
      else -> Triple(homeEffective, readerEffective, rw)
    }
  }

  private fun settledReaderTarget(): DynamicColorTarget =
    if (shouldAnimateReaderSeed) {
      DynamicColorTarget.Animated(lastReaderSeedColor)
    } else {
      DynamicColorTarget.Continuous(lastReaderSeedColor, lastReaderSeedColor, 0f)
    }

  fun resolveDynamicColorTarget(preferReaderOnly: Boolean): DynamicColorTarget {
    if (preferReaderOnly) {
      return when {
        isReaderActive && isReaderSwiping ->
          DynamicColorTarget.Continuous(readerSeedFrom, readerSeedTo, readerSeedProgress)
        hasActiveReaderSeed -> settledReaderTarget()
        else -> DynamicColorTarget.KeepCurrent
      }
    }

    val rw = readerEffectiveWeight
    val homeEffective = blendOptionalSeedColors(homeSeedFrom, homeSeedTo, homeSeedProgress)
    val readerEffective =
      when {
        isReaderActive && isReaderSwiping ->
          blendOptionalSeedColors(readerSeedFrom, readerSeedTo, readerSeedProgress)
            ?: pendingReaderSeedColor
        hasActiveReaderSeed -> lastReaderSeedColor
        else -> pendingReaderSeedColor
      }

    return when {
      rw <= 0.001f -> {
        when {
          homeEntries.isNotEmpty() ->
            DynamicColorTarget.Continuous(homeSeedFrom, homeSeedTo, homeSeedProgress)
          lastSeedSource == SeedSource.Reader && hasActiveReaderSeed -> settledReaderTarget()
          else -> DynamicColorTarget.Continuous(homeSeedFrom, homeSeedTo, homeSeedProgress)
        }
      }
      rw >= 0.999f && isReaderActive -> {
        when {
          isReaderSwiping ->
            DynamicColorTarget.Continuous(readerSeedFrom, readerSeedTo, readerSeedProgress)
          hasActiveReaderSeed -> settledReaderTarget()
          pendingReaderSeedColor != null -> DynamicColorTarget.Animated(pendingReaderSeedColor)
          else -> DynamicColorTarget.KeepCurrent
        }
      }
      else -> DynamicColorTarget.Continuous(homeEffective, readerEffective, rw)
    }
  }
}

private fun blendOptionalSeedColors(from: Color?, to: Color?, progress: Float): Color? {
  val p = progress.coerceIn(0f, 1f)
  return when {
    from == null && to == null -> null
    from != null && to != null -> lerp(from, to, p)
    from != null -> if (p < 0.5f) from else null
    else -> if (p >= 0.5f) to else null
  }
}

internal val LocalAppAmbientBackdropController =
  staticCompositionLocalOf<AppAmbientBackdropController?> { null }

@Composable
internal fun rememberAppAmbientBackdropController(): AppAmbientBackdropController = remember {
  AppAmbientBackdropController()
}

@Composable
internal fun AppAmbientBackdropLayer(
  controller: AppAmbientBackdropController,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
) {
  val shouldBlockImage = LocalBlockImage.current
  val blurEffect = rememberAmbientBlurEffect()
  val colorFilter = rememberAmbientImageColorFilter()
  val rootSizeClass = LocalRootWindowSizeClass.current
  val statusBarTopInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
  val backdropHeight =
    statusBarTopInset +
      if (rootSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_EXPANDED_LOWER_BOUND)) {
        360.dp
      } else {
        320.dp
      }

  val loadedImageUrls = remember { mutableStateMapOf<String, Unit>() }
  val canBlur =
    shouldRenderBlurredBackdrop(
      canBlur = canBlurImage,
      hasBlurEffect = blurEffect != null,
      imageUrl = "placeholder",
      blockImages = shouldBlockImage,
    )

  val candidateEntries by
    remember(controller, isDarkTheme) {
      derivedStateOf {
        val urls = LinkedHashMap<String, AmbientSourceEntry>()
        for (entry in controller.homeEntries) {
          val url = entry.spec.imageUrl?.trim()?.takeIf { it.isNotEmpty() }
          if (url != null) {
            urls[url] = entry
          }
        }
        for (entry in controller.readerEntries) {
          val url = entry.spec.imageUrl?.trim()?.takeIf { it.isNotEmpty() }
          if (url != null) {
            urls[url] = entry
          }
        }
        val pending = controller.pendingReaderPost
        if (pending != null) {
          val pendingSpec = pending.resolveReaderAmbientBackdropSpec(isDarkTheme = isDarkTheme)
          val url = pendingSpec.imageUrl?.trim()?.takeIf { it.isNotEmpty() }
          if (url != null && !urls.containsKey(url)) {
            urls[url] = AmbientSourceEntry(page = 0, postId = pending.id, spec = pendingSpec)
          }
        }
        urls.keys.toList()
      }
    }

  val allowAnyTonalFallback by
    remember(controller, isDarkTheme) {
      derivedStateOf {
        controller.homeEntries.any { it.spec.allowTonalFallback } ||
          controller.readerEntries.any { it.spec.allowTonalFallback } ||
          controller.pendingReaderPost
            ?.resolveReaderAmbientBackdropSpec(isDarkTheme = isDarkTheme)
            ?.allowTonalFallback == true
      }
    }

  val computeCompositeState =
    remember(controller, isDarkTheme, canBlur) {
      {
        val hw = controller.homeEffectiveWeight
        val homeTargets =
          if (hw > 0f && controller.homeEntries.isNotEmpty()) {
            buildPagerTargets(
              entries = controller.homeEntries,
              exactPage = controller.homeExactPageProvider(),
              scrollVisibilityForPost = { controller.homeScrollVisibilityProvider() },
              canBlur = canBlur,
              isImageLoaded = { url -> loadedImageUrls.containsKey(url) },
            )
          } else {
            emptyList()
          }

        val rw = controller.readerEffectiveWeight
        val readerTargets =
          if (rw > 0f) {
            if (controller.readerEntries.isNotEmpty()) {
              buildPagerTargets(
                entries = controller.readerEntries,
                exactPage = controller.readerExactPageProvider(),
                scrollVisibilityForPost = { postId ->
                  controller.readerScrollVisibilityProviders[postId]?.invoke() ?: 1f
                },
                canBlur = canBlur,
                isImageLoaded = { url -> loadedImageUrls.containsKey(url) },
              )
            } else {
              val pending = controller.pendingReaderPost
              if (pending != null) {
                val spec = pending.resolveReaderAmbientBackdropSpec(isDarkTheme = isDarkTheme)
                val url = spec.imageUrl?.trim()?.takeIf { it.isNotEmpty() }
                val canRenderImage = canBlur && url != null
                val isLoaded = canRenderImage && loadedImageUrls.containsKey(url)
                listOf(
                  AmbientLayerTarget(
                    imageUrl = url,
                    blurredAlpha = if (canRenderImage) spec.maxAlpha else 0f,
                    fallbackAlpha = if (spec.allowTonalFallback && !isLoaded) spec.maxAlpha else 0f,
                  )
                )
              } else {
                emptyList()
              }
            }
          } else {
            emptyList()
          }

        resolveAmbientCompositeState(
          homeWeight = hw,
          homeTargets = homeTargets,
          readerWeight = rw,
          readerTargets = readerTargets,
        )
      }
    }

  val hasVisibleBlurredContent =
    remember(computeCompositeState) {
      {
        val state = computeCompositeState()
        state.containerBlurredAlpha > 0.001f &&
          state.layers.any { it.alpha > 0.001f && loadedImageUrls.containsKey(it.imageUrl) }
      }
    }

  val effectiveBlurredAlphaProvider =
    remember(computeCompositeState, hasVisibleBlurredContent) {
      {
        if (hasVisibleBlurredContent()) {
          computeCompositeState().containerBlurredAlpha
        } else {
          0f
        }
      }
    }

  val fallbackAlphaProvider =
    remember(computeCompositeState) { { computeCompositeState().fallbackAlpha } }

  val colorScheme = AppTheme.colorScheme

  Box(modifier = modifier.fillMaxWidth().height(backdropHeight).clipToBounds()) {
    if (canBlur && blurEffect != null && candidateEntries.isNotEmpty()) {
      Box(
        modifier =
          Modifier.matchParentSize().drawWithCache {
            val scrimMask =
              smoothVerticalFade(
                color = Color.White,
                startY = size.height * 0.45f,
                endY = size.height.coerceAtLeast(1f),
                reversed = true,
              )
            var lastBackdrop = Color.Unspecified
            var cachedScrimFilter: ColorFilter? = null
            onDrawWithContent {
              val alphaValue = effectiveBlurredAlphaProvider().coerceIn(0f, 1f)
              if (alphaValue <= 0.001f) {
                return@onDrawWithContent
              }
              drawContent()
              val backdrop = colorScheme.backdrop
              if (alphaValue < 0.999f) {
                drawRect(color = backdrop, alpha = 1f - alphaValue)
              }
              val scrimFilter =
                if (backdrop == lastBackdrop) {
                  cachedScrimFilter
                } else {
                  lastBackdrop = backdrop
                  ColorFilter.tint(backdrop).also { cachedScrimFilter = it }
                }
              drawRect(brush = scrimMask, colorFilter = scrimFilter)
            }
          }
      ) {
        AmbientBlurredBackdrop(
          blurEffect = blurEffect,
          hasVisibleContent = hasVisibleBlurredContent,
          applyBottomScrim = false,
          modifier = Modifier.matchParentSize(),
        ) {
          for (imageUrl in candidateEntries) {
            key(imageUrl) {
              val imageAlphaProvider =
                remember(imageUrl, computeCompositeState) {
                  { computeCompositeState().imageAlphaForUrl(imageUrl) }
                }
              val onLoad = remember(imageUrl) { { loadedImageUrls[imageUrl] = Unit } }

              DisposableEffect(imageUrl) { onDispose { loadedImageUrls.remove(imageUrl) } }

              AppAmbientBackdropImage(
                imageUrl = imageUrl,
                imageAlphaProvider = imageAlphaProvider,
                colorFilter = colorFilter,
                onLoad = onLoad,
              )
            }
          }
        }
      }
    }

    if (allowAnyTonalFallback) {
      AmbientTonalFallbackBackdrop(
        alphaProvider = fallbackAlphaProvider,
        modifier = Modifier.matchParentSize(),
      )
    }
  }
}

private fun buildPagerTargets(
  entries: List<AmbientSourceEntry>,
  exactPage: Float,
  scrollVisibilityForPost: (String) -> Float,
  canBlur: Boolean,
  isImageLoaded: (String) -> Boolean,
): List<AmbientLayerTarget> {
  if (entries.isEmpty()) return emptyList()

  val minPage = entries.minOf { it.page }
  val maxPage = entries.maxOf { it.page }
  val clampedExact = exactPage.coerceIn(minPage.toFloat(), maxPage.toFloat())
  val leftPage = floor(clampedExact).toInt().coerceIn(minPage, maxPage)
  val rightPage = (leftPage + 1).coerceIn(minPage, maxPage)

  fun entryToTarget(page: Int, weight: Float): AmbientLayerTarget? {
    if (weight <= 0f) return null
    val entry = entries.firstOrNull { it.page == page } ?: return null
    val scrollVis = scrollVisibilityForPost(entry.postId).coerceIn(0f, 1f)
    val effectiveMax = (entry.spec.maxAlpha * scrollVis * weight).coerceIn(0f, 1f)
    val url = entry.spec.imageUrl?.trim()?.takeIf { it.isNotEmpty() }
    val canRenderImage = canBlur && url != null
    val isLoaded = canRenderImage && isImageLoaded(url)
    return AmbientLayerTarget(
      imageUrl = url,
      blurredAlpha = if (canRenderImage) effectiveMax else 0f,
      fallbackAlpha = if (entry.spec.allowTonalFallback && !isLoaded) effectiveMax else 0f,
    )
  }

  return if (leftPage == rightPage) {
    listOfNotNull(entryToTarget(leftPage, 1f))
  } else {
    val fraction = (clampedExact - leftPage).coerceIn(0f, 1f)
    listOfNotNull(entryToTarget(leftPage, 1f - fraction), entryToTarget(rightPage, fraction))
  }
}

@Composable
private fun BoxScope.AppAmbientBackdropImage(
  imageUrl: String,
  imageAlphaProvider: () -> Float,
  colorFilter: ColorFilter,
  onLoad: () -> Unit,
) {
  val context = LocalPlatformContext.current
  val model =
    remember(context, imageUrl) {
      val memoryCacheKey = "$imageUrl#${AmbientBlurImageSize.width}x${AmbientBlurImageSize.height}"
      ImageRequest.Builder(context)
        .data(imageUrl)
        .size(AmbientBlurImageSize)
        .diskCacheKey(imageUrl)
        .memoryCacheKey(memoryCacheKey)
        .disableAnimation()
        .crossfade(false)
        .build()
    }
  val onState =
    remember(onLoad) {
      { state: AsyncImagePainter.State ->
        if (state is AsyncImagePainter.State.Success) {
          onLoad()
        }
      }
    }

  CoilAsyncImage(
    model = model,
    modifier =
      Modifier.matchParentSize().graphicsLayer {
        compositingStrategy = CompositingStrategy.ModulateAlpha
        alpha = imageAlphaProvider()
      },
    contentDescription = null,
    contentScale = widthBiasedScale,
    colorFilter = colorFilter,
    onState = onState,
  )
}
