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
package dev.sasikanth.rss.reader.settings.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.app.AppIcon
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.FontScaleSlider
import dev.sasikanth.rss.reader.components.LocalPreviewSystemDynamicColorScheme
import dev.sasikanth.rss.reader.components.SelectablePillChip
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.TypefacePickerRow
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.APP_FONT_SCALE_MAX
import dev.sasikanth.rss.reader.data.repository.APP_FONT_SCALE_MIN
import dev.sasikanth.rss.reader.data.repository.AppThemeMode
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.data.repository.isPremium
import dev.sasikanth.rss.reader.home.ui.CompactPostListItem
import dev.sasikanth.rss.reader.home.ui.ExpandedPostListItem
import dev.sasikanth.rss.reader.home.ui.PostListItem
import dev.sasikanth.rss.reader.home.ui.SimplePostListItem
import dev.sasikanth.rss.reader.home.ui.isFeaturedSectionSupported
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.items.AppIconPickerContent
import dev.sasikanth.rss.reader.settings.ui.items.AppIconPickerSheet
import dev.sasikanth.rss.reader.settings.ui.items.AppIconSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.NavigationDrawerConfigSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.NavigationDrawerConfigSheet
import dev.sasikanth.rss.reader.settings.ui.items.ThemeVariantSettingItem
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalAppFont
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.TwineDynamicColors
import dev.sasikanth.rss.reader.ui.aquaColorScheme
import dev.sasikanth.rss.reader.ui.availableThemeVariants
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.forestColorScheme
import dev.sasikanth.rss.reader.ui.toFontFamily
import dev.sasikanth.rss.reader.ui.typography
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.LocalWindowSizeClass
import dev.sasikanth.rss.reader.utils.rememberSelectionListState
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import dev.sasikanth.rss.reader.utils.scrollOnMouseWheel
import kotlin.math.roundToInt
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.homeViewMode
import twine.shared.generated.resources.homeViewModeCompact
import twine.shared.generated.resources.homeViewModeDefault
import twine.shared.generated.resources.homeViewModeExpanded
import twine.shared.generated.resources.homeViewModeSimple
import twine.shared.generated.resources.settingsAmoledSubtitle
import twine.shared.generated.resources.settingsAmoledTitle
import twine.shared.generated.resources.settingsAppearanceAndLayout
import twine.shared.generated.resources.settingsHeaderHomeAndNavigation
import twine.shared.generated.resources.settingsHeaderTheme
import twine.shared.generated.resources.settingsHeaderTypography
import twine.shared.generated.resources.settingsShowFeaturedSectionSubtitle
import twine.shared.generated.resources.settingsShowFeaturedSectionTitle
import twine.shared.generated.resources.settingsShowPinnedSourcesSubtitle
import twine.shared.generated.resources.settingsShowPinnedSourcesTitle
import twine.shared.generated.resources.settingsShowUnreadBadgeSubtitle
import twine.shared.generated.resources.settingsShowUnreadBadgeTitle
import twine.shared.generated.resources.settingsShowUnreadCountSubtitle
import twine.shared.generated.resources.settingsShowUnreadCountTitle
import twine.shared.generated.resources.settingsThemeAuto
import twine.shared.generated.resources.settingsThemeDark
import twine.shared.generated.resources.settingsThemeLight
import twine.shared.generated.resources.themeVariantAmber
import twine.shared.generated.resources.themeVariantAqua
import twine.shared.generated.resources.themeVariantCoral
import twine.shared.generated.resources.themeVariantDynamic
import twine.shared.generated.resources.themeVariantDynamicBlockedImagesDescription
import twine.shared.generated.resources.themeVariantDynamicDescription
import twine.shared.generated.resources.themeVariantDynamicReaderViewOffDescription
import twine.shared.generated.resources.themeVariantForest
import twine.shared.generated.resources.themeVariantLavender
import twine.shared.generated.resources.themeVariantParchment
import twine.shared.generated.resources.themeVariantRaspberry
import twine.shared.generated.resources.themeVariantSepia
import twine.shared.generated.resources.themeVariantSkyline
import twine.shared.generated.resources.themeVariantSlate
import twine.shared.generated.resources.themeVariantSolarized
import twine.shared.generated.resources.themeVariantSystemDynamic
import twine.shared.generated.resources.themeVariantSystemDynamicDescription

@Composable
internal fun SettingsAppearanceScreen(
  viewModel: SettingsViewModel,
  goBack: () -> Unit,
  openPaywall: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()

  LaunchedEffect(state.openPaywall) {
    if (state.openPaywall) {
      openPaywall()
      viewModel.dispatch(SettingsEvent.MarkOpenPaywallAsDone)
    }
  }

  LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
    viewModel.dispatch(SettingsEvent.LoadSubscriptionStatus)
  }

  SettingsAppearanceContent(
    state = state,
    dispatch = viewModel::dispatch,
    goBack = goBack,
    openPaywall = openPaywall,
    modifier = modifier,
    showNavigationIcon = showNavigationIcon,
  )
}

@Composable
private fun SettingsAppearanceContent(
  state: SettingsState,
  dispatch: (SettingsEvent) -> Unit,
  goBack: () -> Unit,
  openPaywall: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
  listState: LazyListState = rememberLazyListState(),
  availableVariants: List<ThemeVariant> = remember { availableThemeVariants() },
) {
  val layoutDirection = LocalLayoutDirection.current
  val rootSizeClass = LocalRootWindowSizeClass.current
  val isFeaturedSectionSupported =
    isFeaturedSectionSupported(platform = platform, rootWindowSizeClass = rootSizeClass)
  val hasInlineNavigation =
    rootSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_LARGE_LOWER_BOUND)
  val previewAppFontScaleState =
    remember(state.appFontScaleFactor) { mutableFloatStateOf(state.appFontScaleFactor) }
  var showAppIconPicker by remember { mutableStateOf(false) }
  var showNavigationDrawerConfig by remember { mutableStateOf(false) }

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.settingsAppearanceAndLayout),
        onBackClick = goBack,
        showNavigationIcon = showNavigationIcon,
      )
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
    content = { padding ->
      if (showAppIconPicker) {
        AppIconPickerSheet(
          selectedAppIcon = state.appIcon,
          isSubscribed = state.isSubscribed,
          onAppIconChanged = {
            if (it.isPremium && !state.isSubscribed) {
              showAppIconPicker = false
              openPaywall()
            } else {
              dispatch(SettingsEvent.OnAppIconChanged(it))
            }
          },
          onDismiss = { showAppIconPicker = false },
        )
      }

      if (showNavigationDrawerConfig) {
        NavigationDrawerConfigSheet(
          config = state.navigationDrawerConfig,
          onOrderChanged = { dispatch(SettingsEvent.UpdateNavigationDrawerOrder(it)) },
          onItemVisibilityChanged = { item, visible ->
            dispatch(SettingsEvent.ToggleNavigationDrawerItemVisibility(item, visible))
          },
          onReset = { dispatch(SettingsEvent.ResetNavigationDrawerConfig) },
          onDismiss = { showNavigationDrawerConfig = false },
        )
      }

      val scrollbarHoverState = rememberScrollbarHoverState()
      Box(modifier = Modifier.fillMaxSize().trackScrollbarHover(scrollbarHoverState)) {
        LazyColumn(
          state = listState,
          modifier =
            Modifier.restrictContentWidth()
              .padding(top = padding.calculateTopPadding())
              .edgeToEdgeBottomFade(scrollableState = listState),
          contentPadding =
            PaddingValues(
              start = padding.calculateStartPadding(layoutDirection),
              top = 8.dp,
              end = padding.calculateEndPadding(layoutDirection),
              bottom = padding.calculateBottomPadding() + 80.dp,
            ),
        ) {
          item(key = "header-theme", contentType = "sub-header") {
            SubHeader(text = stringResource(Res.string.settingsHeaderTheme))
          }

          item(key = "theme-mode", contentType = "theme-mode") {
            ThemeModeSelection(
              selectedThemeVariant = state.themeVariant,
              appThemeMode = state.appThemeMode,
              blockImages = state.blockImages,
              isDynamicPausedByReaderView = !isFeaturedSectionSupported && !state.showReaderView,
              onAppThemeModeChanged = { dispatch(SettingsEvent.OnAppThemeModeChanged(it)) },
            )
          }

          item(key = "theme-variant", contentType = "theme-variant") {
            ThemeVariantSettingItem(
              selectedThemeVariant = state.themeVariant,
              isSubscribed = state.isSubscribed,
              useDarkTheme = AppTheme.isDark,
              availableVariants = availableVariants,
              onThemeVariantChanged = {
                if (it.isPremium && !state.isSubscribed) {
                  openPaywall()
                } else {
                  dispatch(SettingsEvent.OnThemeVariantChanged(it))
                }
              },
            )
          }

          item(key = "amoled", contentType = "amoled-switch") {
            AnimatedVisibility(
              visible =
                AppTheme.isDark &&
                  !state.themeVariant.isDarkModeOnly &&
                  !state.themeVariant.isLightModeOnly,
              enter =
                fadeIn(animationSpec = FloatingEnterEffectSpec) +
                  expandVertically(animationSpec = floatingSpatialSpring()),
              exit =
                fadeOut(animationSpec = FloatingExitEffectSpec) +
                  shrinkVertically(animationSpec = floatingSpatialSpring()),
            ) {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsAmoledTitle),
                subtitle = stringResource(Res.string.settingsAmoledSubtitle),
                checked = state.useAmoled,
                onValueChanged = { newValue -> dispatch(SettingsEvent.ToggleAmoled(newValue)) },
              )
            }
          }

          if (state.canChangeAppIcon) {
            item(key = "app-icon", contentType = "app-icon") {
              AppIconSettingItem(
                selectedAppIcon = state.appIcon,
                onClick = { showAppIconPicker = true },
              )
            }
          }

          item(key = "header-typography", contentType = "sub-header") {
            SubHeader(text = stringResource(Res.string.settingsHeaderTypography))
          }

          item(key = "typeface-picker", contentType = "typeface-picker") {
            TypefacePickerRow(
              selectedFont = state.appFont,
              isSubscribed = state.isSubscribed,
              contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
              onFontSelected = { font ->
                if (font != null) {
                  if (font.isPremium && !state.isSubscribed) {
                    openPaywall()
                  } else {
                    dispatch(SettingsEvent.OnAppFontChanged(font))
                  }
                }
              },
            )
          }

          item(key = "font-scale-slider", contentType = "font-scale-slider") {
            FontScaleSlider(
              value = previewAppFontScaleState.floatValue,
              valueRange = APP_FONT_SCALE_MIN..APP_FONT_SCALE_MAX,
              steps = 4,
              horizontalPadding = 24.dp,
              onValueChange = {
                previewAppFontScaleState.floatValue = (it * 10f).roundToInt() / 10f
              },
              onValueChangeFinished = {
                dispatch(SettingsEvent.OnAppFontScaleChanged(previewAppFontScaleState.floatValue))
              },
            )
          }

          item(key = "header-layout", contentType = "sub-header") {
            SubHeader(text = stringResource(Res.string.homeViewMode))
          }

          item(key = "layout-selection", contentType = "layout-selection") {
            LayoutSelection(
              homeViewMode = state.homeViewMode,
              previewFontScale = previewAppFontScaleState.floatValue,
              onLayoutChanged = { dispatch(SettingsEvent.ChangeHomeViewMode(it)) },
            )
          }

          item(key = "header-home-and-navigation", contentType = "sub-header") {
            SubHeader(text = stringResource(Res.string.settingsHeaderHomeAndNavigation))
          }

          item(key = "navigation-drawer-config", contentType = "navigation-drawer-config") {
            NavigationDrawerConfigSettingItem(
              config = state.navigationDrawerConfig,
              onClick = { showNavigationDrawerConfig = true },
            )
          }

          if (isFeaturedSectionSupported) {
            item(key = "featured-section-switch", contentType = "switch") {
              AnimatedVisibility(
                visible = state.homeViewMode != HomeViewMode.Expanded,
                enter =
                  fadeIn(animationSpec = FloatingEnterEffectSpec) +
                    expandVertically(animationSpec = floatingSpatialSpring()),
                exit =
                  fadeOut(animationSpec = FloatingExitEffectSpec) +
                    shrinkVertically(animationSpec = floatingSpatialSpring()),
              ) {
                SettingsSwitchItem(
                  title = stringResource(Res.string.settingsShowFeaturedSectionTitle),
                  subtitle = stringResource(Res.string.settingsShowFeaturedSectionSubtitle),
                  checked = state.showFeaturedSection,
                  onValueChanged = { dispatch(SettingsEvent.ToggleShowFeaturedSection(it)) },
                )
              }
            }
          }

          if (platform !is Platform.Desktop && !hasInlineNavigation) {
            item(key = "pinned-sources-switch", contentType = "switch") {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsShowPinnedSourcesTitle),
                subtitle = stringResource(Res.string.settingsShowPinnedSourcesSubtitle),
                checked = state.showPinnedSources,
                onValueChanged = { dispatch(SettingsEvent.ToggleShowPinnedSources(it)) },
              )
            }
          }

          item(key = "unread-count-switch", contentType = "switch") {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsShowUnreadCountTitle),
              subtitle = stringResource(Res.string.settingsShowUnreadCountSubtitle),
              checked = state.showUnreadPostsCount,
              onValueChanged = { dispatch(SettingsEvent.ToggleShowUnreadPostsCount(it)) },
            )
          }

          if (state.canShowUnreadBadge) {
            item(key = "unread-badge-switch", contentType = "switch") {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsShowUnreadBadgeTitle),
                subtitle = stringResource(Res.string.settingsShowUnreadBadgeSubtitle),
                checked = state.showUnreadBadge,
                onValueChanged = { dispatch(SettingsEvent.ToggleShowUnreadBadge(it)) },
              )
            }
          }
        }

        VerticalScrollbar(
          listState = listState,
          hoverState = scrollbarHoverState,
          modifier =
            Modifier.align(Alignment.CenterEnd)
              .fillMaxHeight()
              .padding(
                top = padding.calculateTopPadding() + 4.dp,
                bottom = padding.calculateBottomPadding() + 8.dp,
                end = 4.dp,
              ),
        )
      }
    },
  )
}

@Composable
private fun ThemeModeSelection(
  selectedThemeVariant: ThemeVariant,
  appThemeMode: AppThemeMode,
  blockImages: Boolean,
  onAppThemeModeChanged: (AppThemeMode) -> Unit,
  modifier: Modifier = Modifier,
  isDynamicPausedByReaderView: Boolean = false,
) {
  val description =
    selectedThemeVariant.description(
      blockImages = blockImages,
      isDynamicPausedByReaderView = isDynamicPausedByReaderView,
    )
  var displayedDescription by remember { mutableStateOf(description) }
  if (description != null) {
    displayedDescription = description
  }
  val descriptionAlpha by
    animateFloatAsState(
      targetValue = if (description != null) 1f else 0f,
      animationSpec = if (description != null) FloatingEnterEffectSpec else FloatingExitEffectSpec,
    )

  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Column(modifier = Modifier.weight(1f).padding(top = 4.dp)) {
      Text(
        text = selectedThemeVariant.displayName(),
        style = MaterialTheme.typography.headlineMedium,
        color = AppTheme.colorScheme.onSurface,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      Text(
        modifier =
          Modifier.padding(top = 4.dp)
            .graphicsLayer { alpha = descriptionAlpha }
            .then(if (description == null) Modifier.clearAndSetSemantics {} else Modifier),
        text = displayedDescription.orEmpty(),
        style = MaterialTheme.typography.bodyMedium,
        color = AppTheme.colorScheme.onSurfaceVariant,
        minLines = 1,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
    }

    ThemeModeSelector(appThemeMode = appThemeMode, onAppThemeModeChanged = onAppThemeModeChanged)
  }
}

@Composable
private fun ThemeModeSelector(
  appThemeMode: AppThemeMode,
  onAppThemeModeChanged: (AppThemeMode) -> Unit,
) {
  var showDropdown by remember { mutableStateOf(false) }

  Box {
    TranslucentButton(
      text = appThemeMode.displayName(),
      trailingIcon = TwineIcons.ArrowDown,
      onClick = { showDropdown = true },
    )

    DropdownMenu(
      expanded = showDropdown,
      onDismissRequest = { showDropdown = false },
      modifier = Modifier.widthIn(min = 96.dp),
    ) {
      AppThemeMode.entries.forEach { mode ->
        DropdownMenuItem(
          text = mode.displayName(),
          selected = mode == appThemeMode,
          onClick = {
            onAppThemeModeChanged(mode)
            showDropdown = false
          },
        )
      }
    }
  }
}

@Composable
private fun LayoutSelection(
  homeViewMode: HomeViewMode,
  previewFontScale: Float,
  onLayoutChanged: (HomeViewMode) -> Unit,
) {
  Column(modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
    LayoutPickerRow(homeViewMode = homeViewMode, onLayoutChanged = onLayoutChanged)

    Spacer(Modifier.requiredHeight(12.dp))

    Box(modifier = Modifier.padding(horizontal = 24.dp)) {
      LayoutPreview(homeViewMode = homeViewMode, previewFontScale = previewFontScale)
    }
  }
}

@Composable
private fun LayoutPickerRow(
  homeViewMode: HomeViewMode,
  onLayoutChanged: (HomeViewMode) -> Unit,
  modifier: Modifier = Modifier,
  contentPadding: PaddingValues = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
) {
  val selectedIndex = HomeViewMode.entries.indexOf(homeViewMode).coerceAtLeast(0)
  val layoutListState = rememberSelectionListState(selectedIndex)

  LazyRow(
    state = layoutListState,
    modifier = modifier.fillMaxWidth().scrollOnMouseWheel(layoutListState),
    contentPadding = contentPadding,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    items(items = HomeViewMode.entries, key = { it.name }, contentType = { "home-view-mode" }) {
      mode ->
      SelectablePillChip(
        selected = mode == homeViewMode,
        label = mode.displayName(),
        onClick = { onLayoutChanged(mode) },
      )
    }
  }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LayoutPreview(homeViewMode: HomeViewMode, previewFontScale: Float) {
  val timeZone = TimeZone.currentSystemDefault()
  val mockPost =
    remember(timeZone) {
      ResolvedPost(
        id = "1",
        sourceId = "1",
        title = "Phones are going to get weird next week",
        description =
          "Expect rotating camera rings, robot arms, and magnetic modules at MWC 2026...",
        link = "https://www.theverge.com/tech/885287/mwc-2026-what-to-expect-phones-mobile-weird",
        imageUrl =
          "https://platform.theverge.com/wp-content/uploads/sites/2/2026/02/honor-robot-phone.jpg?quality=90&strip=all&crop=0%2C0.011361054305837%2C100%2C99.977277891388&w=1440",
        audioUrl = null,
        date = LocalDate(2026, 2, 27).atStartOfDayIn(timeZone),
        createdAt = LocalDate(2026, 2, 27).atStartOfDayIn(timeZone),
        commentsLink = null,
        flags = emptySet(),
        feedName = "The Verge",
        feedIcon = "https://theverge.com/icon.png",
        feedHomepageLink =
          "https://platform.theverge.com/wp-content/uploads/sites/2/2025/01/verge-rss-large_80b47e.png?w=150&h=150&crop=1",
        alwaysFetchFullArticle = false,
        showFeedFavIcon = true,
        feedContentReadingTime = 2,
      )
    }

  Box(
    modifier =
      Modifier.fillMaxWidth()
        .border(
          width = 1.dp,
          color = AppTheme.colorScheme.outlineVariant,
          shape = MaterialTheme.shapes.largeIncreased,
        )
        .padding(vertical = 8.dp)
  ) {
    val previewFontFamily = LocalAppFont.current.toFontFamily()
    val previewTypography =
      remember(previewFontFamily, previewFontScale) {
        typography(
          fontFamily = previewFontFamily,
          fontScalingFactor = previewFontScale,
          lineHeightScalingFactor = previewFontScale,
        )
      }
    MaterialTheme(
      colorScheme = MaterialTheme.colorScheme,
      shapes = MaterialTheme.shapes,
      typography = previewTypography,
    ) {
      BoxWithConstraints {
        val previewSizeClass =
          remember(maxWidth, maxHeight) {
            WindowSizeClass(widthDp = maxWidth.value, heightDp = maxHeight.value)
          }
        CompositionLocalProvider(LocalWindowSizeClass provides previewSizeClass) {
          AnimatedContent(
            targetState = homeViewMode,
            transitionSpec = {
              fadeIn(animationSpec = FloatingEnterEffectSpec) togetherWith
                fadeOut(animationSpec = FloatingExitEffectSpec)
            },
            label = "AppearanceHomeViewModePreview",
          ) {
            when (it) {
              HomeViewMode.Expanded -> {
                ExpandedPostListItem(
                  item = mockPost,
                  onClick = {},
                  onPostBookmarkClick = {},
                  onPostCommentsClick = {},
                  onPostSourceClick = {},
                  updatePostReadStatus = {},
                  applyHorizontalSystemBarInsets = false,
                )
              }
              HomeViewMode.Default -> {
                PostListItem(
                  item = mockPost,
                  onClick = {},
                  onPostBookmarkClick = {},
                  onPostCommentsClick = {},
                  onPostSourceClick = {},
                  updatePostReadStatus = {},
                )
              }
              HomeViewMode.Simple -> {
                SimplePostListItem(
                  item = mockPost,
                  onClick = {},
                  onPostBookmarkClick = {},
                  onPostCommentsClick = {},
                  onPostSourceClick = {},
                  updatePostReadStatus = {},
                )
              }
              HomeViewMode.Compact -> {
                CompactPostListItem(
                  item = mockPost,
                  onClick = {},
                  onPostBookmarkClick = {},
                  onPostCommentsClick = {},
                  updatePostReadStatus = {},
                )
              }
            }
          }
        }
      }
    }

    Box(
      modifier =
        Modifier.matchParentSize()
          .clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClick = {
              // no-op
            },
          )
    )
  }
}

@Composable
private fun HomeViewMode.displayName(): String {
  return when (this) {
    HomeViewMode.Expanded -> stringResource(Res.string.homeViewModeExpanded)
    HomeViewMode.Default -> stringResource(Res.string.homeViewModeDefault)
    HomeViewMode.Simple -> stringResource(Res.string.homeViewModeSimple)
    HomeViewMode.Compact -> stringResource(Res.string.homeViewModeCompact)
  }
}

@Composable
private fun ThemeVariant.displayName(): String {
  return when (this) {
    ThemeVariant.Dynamic -> stringResource(Res.string.themeVariantDynamic)
    ThemeVariant.SystemDynamic -> stringResource(Res.string.themeVariantSystemDynamic)
    ThemeVariant.Solarized -> stringResource(Res.string.themeVariantSolarized)
    ThemeVariant.Forest -> stringResource(Res.string.themeVariantForest)
    ThemeVariant.Amber -> stringResource(Res.string.themeVariantAmber)
    ThemeVariant.Coral -> stringResource(Res.string.themeVariantCoral)
    ThemeVariant.Raspberry -> stringResource(Res.string.themeVariantRaspberry)
    ThemeVariant.Aqua -> stringResource(Res.string.themeVariantAqua)
    ThemeVariant.Skyline -> stringResource(Res.string.themeVariantSkyline)
    ThemeVariant.Parchment -> stringResource(Res.string.themeVariantParchment)
    ThemeVariant.Sepia -> stringResource(Res.string.themeVariantSepia)
    ThemeVariant.Slate -> stringResource(Res.string.themeVariantSlate)
    ThemeVariant.Lavender -> stringResource(Res.string.themeVariantLavender)
  }
}

@Composable
private fun ThemeVariant.description(
  blockImages: Boolean,
  isDynamicPausedByReaderView: Boolean = false,
): String? {
  return when (this) {
    ThemeVariant.Dynamic -> {
      when {
        blockImages -> stringResource(Res.string.themeVariantDynamicBlockedImagesDescription)
        isDynamicPausedByReaderView ->
          stringResource(Res.string.themeVariantDynamicReaderViewOffDescription)
        else -> stringResource(Res.string.themeVariantDynamicDescription)
      }
    }
    ThemeVariant.SystemDynamic -> stringResource(Res.string.themeVariantSystemDynamicDescription)
    else -> null
  }
}

@Composable
private fun AppThemeMode.displayName(): String {
  return when (this) {
    AppThemeMode.Auto -> stringResource(Res.string.settingsThemeAuto)
    AppThemeMode.Light -> stringResource(Res.string.settingsThemeLight)
    AppThemeMode.Dark -> stringResource(Res.string.settingsThemeDark)
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun SettingsAppearancePreview() {
  AppTheme {
    Surface(color = AppTheme.colorScheme.backdrop) {
      SettingsAppearanceContent(
        state =
          SettingsState.default(
            appInfo =
              AppInfo(
                versionCode = 120,
                versionName = "3.15.0",
                isDebugBuild = false,
                isFoss = false,
                isGoogleDriveSupported = true,
                cachePath = { "" },
                platform = AppPlatform.Android,
              )
          ),
        dispatch = {},
        goBack = {},
        openPaywall = {},
      )
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun ExpandedLayoutSettingsLightPreview() {
  ExpandedLayoutSettingsPreviewContent(useDarkTheme = false)
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun ExpandedLayoutSettingsDarkPreview() {
  ExpandedLayoutSettingsPreviewContent(useDarkTheme = true)
}

@Composable
private fun ExpandedLayoutSettingsPreviewContent(useDarkTheme: Boolean) {
  AppTheme(useDarkTheme = useDarkTheme) {
    SettingsAppearanceContent(
      state =
        SettingsState.default(
            appInfo =
              AppInfo(
                versionCode = 1,
                versionName = "1.0.0",
                isDebugBuild = true,
                isFoss = false,
                isGoogleDriveSupported = true,
                cachePath = { "" },
                platform = AppPlatform.Android,
              )
          )
          .copy(homeViewMode = HomeViewMode.Expanded, showFeaturedSection = true),
      dispatch = {},
      goBack = {},
      openPaywall = {},
      listState = rememberLazyListState(initialFirstVisibleItemIndex = 8),
    )
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
internal fun AquaThemeLightPreview() {
  AquaThemePreviewContent(useDarkTheme = false)
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
internal fun AquaThemeDarkPreview() {
  AquaThemePreviewContent(useDarkTheme = true)
}

@Composable
private fun AquaThemePreviewContent(useDarkTheme: Boolean) {
  AppTheme(
    useDarkTheme = useDarkTheme,
    overriddenColorScheme = aquaColorScheme(isDark = useDarkTheme),
  ) {
    val timeZone = TimeZone.currentSystemDefault()
    val samplePost =
      ResolvedPost(
        id = "1",
        sourceId = "1",
        title = "Designing fluid interfaces with Aqua",
        description =
          "Exploring blue-green tones that balance clarity, contrast, and calm across light and dark reading surfaces.",
        link = "https://example.com/aqua-interfaces",
        imageUrl = null,
        audioUrl = null,
        date = LocalDate(2026, 12, 4).atStartOfDayIn(timeZone),
        createdAt = LocalDate(2026, 12, 4).atStartOfDayIn(timeZone),
        commentsLink = null,
        flags = emptySet(),
        feedName = "Design Weekly",
        feedIcon = "",
        feedHomepageLink = "",
        alwaysFetchFullArticle = false,
        showFeedFavIcon = false,
        feedContentReadingTime = 3,
      )
    Scaffold(
      topBar = {
        SimpleTopAppBar(
          title = stringResource(Res.string.settingsAppearanceAndLayout),
          onBackClick = {},
        )
      },
      containerColor = AppTheme.colorScheme.backdrop,
      contentColor = Color.Unspecified,
    ) { padding ->
      Column(
        modifier =
          Modifier.fillMaxSize()
            .background(AppTheme.colorScheme.backdrop)
            .padding(top = padding.calculateTopPadding())
      ) {
        SubHeader(text = stringResource(Res.string.settingsHeaderTheme))

        ThemeModeSelection(
          selectedThemeVariant = ThemeVariant.Aqua,
          appThemeMode = if (useDarkTheme) AppThemeMode.Dark else AppThemeMode.Light,
          blockImages = false,
          onAppThemeModeChanged = {},
        )

        ThemeVariantSettingItem(
          selectedThemeVariant = ThemeVariant.Aqua,
          isSubscribed = true,
          useDarkTheme = useDarkTheme,
          onThemeVariantChanged = {},
        )

        AppIconSettingItem(selectedAppIcon = AppIcon.Aqua, onClick = {})

        SubHeader(text = stringResource(Res.string.homeViewMode))

        LayoutPickerRow(
          homeViewMode = HomeViewMode.Default,
          onLayoutChanged = {},
          contentPadding = PaddingValues(horizontal = 24.dp, vertical = 4.dp),
        )

        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 4.dp)) {
          Spacer(Modifier.requiredHeight(4.dp))

          Box(
            modifier =
              Modifier.fillMaxWidth()
                .border(
                  width = 1.dp,
                  color = AppTheme.colorScheme.outlineVariant,
                  shape = MaterialTheme.shapes.largeIncreased,
                )
                .padding(vertical = 2.dp)
          ) {
            PostListItem(
              item = samplePost,
              onClick = {},
              onPostBookmarkClick = {},
              onPostCommentsClick = {},
              onPostSourceClick = {},
              updatePostReadStatus = {},
            )
          }
        }

        SettingsSwitchItem(
          title = stringResource(Res.string.settingsShowFeaturedSectionTitle),
          subtitle = stringResource(Res.string.settingsShowFeaturedSectionSubtitle),
          checked = true,
          onValueChanged = {},
        )
      }
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun AppIconPickerSheetLightPreview() {
  AppIconPickerSheetPreviewContent(
    useDarkTheme = false,
    selectedAppIcon = AppIcon.Default,
    isSubscribed = false,
  )
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun AppIconPickerSheetDarkPreview() {
  AppIconPickerSheetPreviewContent(
    useDarkTheme = true,
    selectedAppIcon = AppIcon.WovenEmerald,
    isSubscribed = true,
    initialGridIndex = 9,
  )
}

@Composable
private fun AppIconPickerSheetPreviewContent(
  useDarkTheme: Boolean,
  selectedAppIcon: AppIcon,
  isSubscribed: Boolean,
  initialGridIndex: Int = 0,
) {
  AppTheme(useDarkTheme = useDarkTheme) {
    val previewState =
      SettingsState.default(
          appInfo =
            AppInfo(
              versionCode = 1,
              versionName = "1.0.0",
              isDebugBuild = true,
              isFoss = false,
              isGoogleDriveSupported = true,
              cachePath = { "" },
              platform = AppPlatform.Android,
            )
        )
        .copy(appIcon = selectedAppIcon)

    Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
      SettingsAppearanceContent(state = previewState, dispatch = {}, goBack = {}, openPaywall = {})

      Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f)))

      Surface(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 56.dp),
        shape = SmoothRoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = AppTheme.colorScheme.surfaceContainerLow,
        contentColor = AppTheme.colorScheme.onSurface,
      ) {
        Column(
          modifier = Modifier.fillMaxWidth().navigationBarsPadding(),
          horizontalAlignment = Alignment.CenterHorizontally,
        ) {
          BottomSheetDefaults.DragHandle()

          AppIconPickerContent(
            selectedAppIcon = selectedAppIcon,
            isSubscribed = isSubscribed,
            onAppIconChanged = {},
            gridState = rememberLazyGridState(initialFirstVisibleItemIndex = initialGridIndex),
          )
        }
      }
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun SettingsAppearanceAppIconRowLightPreview() {
  AppTheme(useDarkTheme = false) {
    SettingsAppearanceContent(
      modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop),
      state =
        SettingsState.default(
            appInfo =
              AppInfo(
                versionCode = 1,
                versionName = "1.0.0",
                isDebugBuild = true,
                isFoss = false,
                isGoogleDriveSupported = true,
                cachePath = { "" },
                platform = AppPlatform.Android,
              )
          )
          .copy(appIcon = AppIcon.Aqua),
      dispatch = {},
      goBack = {},
      openPaywall = {},
    )
  }
}

private val previewSystemDynamicLightColorScheme by lazy {
  AppColorScheme(
    TwineDynamicColors.calculateColorScheme(
      seedColor = Color(0xFF4C7EEB),
      useDarkTheme = false,
      scheme = TwineDynamicColors.Scheme.TonalSpot,
    )
  )
}

private val previewSystemDynamicDarkColorScheme by lazy {
  AppColorScheme(
    TwineDynamicColors.calculateColorScheme(
      seedColor = Color(0xFF4C7EEB),
      useDarkTheme = true,
      scheme = TwineDynamicColors.Scheme.TonalSpot,
    )
  )
}

private fun previewSystemDynamicColorScheme(isDark: Boolean): AppColorScheme =
  if (isDark) previewSystemDynamicDarkColorScheme else previewSystemDynamicLightColorScheme

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
internal fun ThemePickerContentLightPreview() {
  CompositionLocalProvider(
    LocalPreviewSystemDynamicColorScheme provides ::previewSystemDynamicColorScheme
  ) {
    AppTheme(useDarkTheme = false) {
      SettingsAppearanceContent(
        modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop),
        state =
          SettingsState.default(
              appInfo =
                AppInfo(
                  versionCode = 1,
                  versionName = "1.0.0",
                  isDebugBuild = true,
                  isFoss = false,
                  isGoogleDriveSupported = true,
                  cachePath = { "" },
                  platform = AppPlatform.Android,
                )
            )
            .copy(themeVariant = ThemeVariant.Dynamic, appThemeMode = AppThemeMode.Auto),
        dispatch = {},
        goBack = {},
        openPaywall = {},
        availableVariants = ThemeVariant.entries,
      )
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
internal fun ThemePickerSystemDarkPreview() {
  CompositionLocalProvider(
    LocalPreviewSystemDynamicColorScheme provides ::previewSystemDynamicColorScheme
  ) {
    AppTheme(
      useDarkTheme = true,
      overriddenColorScheme = previewSystemDynamicColorScheme(isDark = true),
    ) {
      SettingsAppearanceContent(
        modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop),
        state =
          SettingsState.default(
              appInfo =
                AppInfo(
                  versionCode = 1,
                  versionName = "1.0.0",
                  isDebugBuild = true,
                  isFoss = false,
                  isGoogleDriveSupported = true,
                  cachePath = { "" },
                  platform = AppPlatform.Android,
                )
            )
            .copy(themeVariant = ThemeVariant.SystemDynamic, appThemeMode = AppThemeMode.Dark),
        dispatch = {},
        goBack = {},
        openPaywall = {},
        availableVariants = ThemeVariant.entries,
      )
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
internal fun ThemePickerPresetLightPreview() {
  CompositionLocalProvider(
    LocalPreviewSystemDynamicColorScheme provides ::previewSystemDynamicColorScheme
  ) {
    AppTheme(useDarkTheme = false, overriddenColorScheme = forestColorScheme(isDark = false)) {
      SettingsAppearanceContent(
        modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop),
        state =
          SettingsState.default(
              appInfo =
                AppInfo(
                  versionCode = 1,
                  versionName = "1.0.0",
                  isDebugBuild = true,
                  isFoss = false,
                  isGoogleDriveSupported = true,
                  cachePath = { "" },
                  platform = AppPlatform.Android,
                )
            )
            .copy(themeVariant = ThemeVariant.Forest, appThemeMode = AppThemeMode.Light),
        dispatch = {},
        goBack = {},
        openPaywall = {},
        availableVariants = ThemeVariant.entries,
      )
    }
  }
}
