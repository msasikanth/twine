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

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowSizeClass
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.FontScaleSlider
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.TypefacePickerRow
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.APP_FONT_SCALE_MAX
import dev.sasikanth.rss.reader.data.repository.APP_FONT_SCALE_MIN
import dev.sasikanth.rss.reader.data.repository.AppThemeMode
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.home.ui.isFeaturedSectionSupported
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.settings.SettingsEvent
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.items.AppIconPickerSheet
import dev.sasikanth.rss.reader.settings.ui.items.AppIconSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.NavigationDrawerConfigSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.NavigationDrawerConfigSheet
import dev.sasikanth.rss.reader.settings.ui.items.ThemeVariantSettingItem
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.FloatingEnterEffectSpec
import dev.sasikanth.rss.reader.ui.FloatingExitEffectSpec
import dev.sasikanth.rss.reader.ui.LocalEInkMode
import dev.sasikanth.rss.reader.ui.availableThemeVariants
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingSpatialSpring
import dev.sasikanth.rss.reader.ui.typography
import dev.sasikanth.rss.reader.utils.LocalRootWindowSizeClass
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import kotlin.math.roundToInt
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
import twine.shared.generated.resources.settingsEInkHalftoneImagesSubtitle
import twine.shared.generated.resources.settingsEInkHalftoneImagesTitle
import twine.shared.generated.resources.settingsEInkModeSubtitle
import twine.shared.generated.resources.settingsEInkModeTitle
import twine.shared.generated.resources.settingsEInkTapToPageSubtitle
import twine.shared.generated.resources.settingsEInkTapToPageTitle
import twine.shared.generated.resources.settingsEInkThemeLabel
import twine.shared.generated.resources.settingsEInkVolumeKeyPagingSubtitle
import twine.shared.generated.resources.settingsEInkVolumeKeyPagingTitle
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
  val currentOpenPaywall by rememberUpdatedState(openPaywall)

  LaunchedEffect(state.openPaywall) {
    if (state.openPaywall) {
      currentOpenPaywall()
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
internal fun SettingsAppearanceContent(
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
          onAppIconChange = {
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
          onOrderChange = { dispatch(SettingsEvent.UpdateNavigationDrawerOrder(it)) },
          onItemVisibilityChange = { item, visible ->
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
              isEInkMode = state.eInkModeEnabled,
              isDynamicPausedByReaderView = !isFeaturedSectionSupported && !state.showReaderView,
              onAppThemeModeChange = { dispatch(SettingsEvent.OnAppThemeModeChanged(it)) },
            )
          }

          item(key = "e-ink-mode", contentType = "switch") {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsEInkModeTitle),
              subtitle = stringResource(Res.string.settingsEInkModeSubtitle),
              checked = state.eInkModeEnabled,
              onValueChange = { dispatch(SettingsEvent.ToggleEInkMode(it)) },
            )
          }

          if (state.eInkModeEnabled) {
            item(key = "e-ink-halftone-images", contentType = "switch") {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsEInkHalftoneImagesTitle),
                subtitle = stringResource(Res.string.settingsEInkHalftoneImagesSubtitle),
                checked = state.eInkHalftoneImagesEnabled,
                onValueChange = { dispatch(SettingsEvent.ToggleEInkHalftoneImages(it)) },
              )
            }

            item(key = "e-ink-tap-to-page", contentType = "switch") {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsEInkTapToPageTitle),
                subtitle = stringResource(Res.string.settingsEInkTapToPageSubtitle),
                checked = state.eInkTapToPageEnabled,
                onValueChange = { dispatch(SettingsEvent.ToggleEInkTapToPage(it)) },
              )
            }

            if (platform is Platform.Android) {
              item(key = "e-ink-volume-key-paging", contentType = "switch") {
                SettingsSwitchItem(
                  title = stringResource(Res.string.settingsEInkVolumeKeyPagingTitle),
                  subtitle = stringResource(Res.string.settingsEInkVolumeKeyPagingSubtitle),
                  checked = state.eInkVolumeKeyPagingEnabled,
                  onValueChange = { dispatch(SettingsEvent.ToggleEInkVolumeKeyPaging(it)) },
                )
              }
            }
          }

          if (!state.eInkModeEnabled) {
            item(key = "theme-variant", contentType = "theme-variant") {
              ThemeVariantSettingItem(
                selectedThemeVariant = state.themeVariant,
                isSubscribed = state.isSubscribed,
                useDarkTheme = AppTheme.isDark,
                availableVariants = availableVariants,
                onThemeVariantChange = {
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
                  onValueChange = { newValue -> dispatch(SettingsEvent.ToggleAmoled(newValue)) },
                )
              }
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
              contentPadding = PaddingValues(horizontal = 24.dp, vertical = 8.dp),
              onFontSelect = { font ->
                if (font != null) {
                  dispatch(SettingsEvent.OnAppFontChanged(font))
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
              onLayoutChange = { dispatch(SettingsEvent.ChangeHomeViewMode(it)) },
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

          if (isFeaturedSectionSupported && !state.eInkModeEnabled) {
            item(key = "featured-section-switch", contentType = "switch") {
              AnimatedVisibility(
                visible = state.homeViewMode != HomeViewMode.Expanded,
                enter =
                  if (LocalEInkMode.current.enabled) EnterTransition.None
                  else
                    fadeIn(animationSpec = FloatingEnterEffectSpec) +
                      expandVertically(animationSpec = floatingSpatialSpring()),
                exit =
                  if (LocalEInkMode.current.enabled) ExitTransition.None
                  else
                    fadeOut(animationSpec = FloatingExitEffectSpec) +
                      shrinkVertically(animationSpec = floatingSpatialSpring()),
              ) {
                SettingsSwitchItem(
                  title = stringResource(Res.string.settingsShowFeaturedSectionTitle),
                  subtitle = stringResource(Res.string.settingsShowFeaturedSectionSubtitle),
                  checked = state.showFeaturedSection,
                  onValueChange = { dispatch(SettingsEvent.ToggleShowFeaturedSection(it)) },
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
                onValueChange = { dispatch(SettingsEvent.ToggleShowPinnedSources(it)) },
              )
            }
          }

          item(key = "unread-count-switch", contentType = "switch") {
            SettingsSwitchItem(
              title = stringResource(Res.string.settingsShowUnreadCountTitle),
              subtitle = stringResource(Res.string.settingsShowUnreadCountSubtitle),
              checked = state.showUnreadPostsCount,
              onValueChange = { dispatch(SettingsEvent.ToggleShowUnreadPostsCount(it)) },
            )
          }

          if (state.canShowUnreadBadge) {
            item(key = "unread-badge-switch", contentType = "switch") {
              SettingsSwitchItem(
                title = stringResource(Res.string.settingsShowUnreadBadgeTitle),
                subtitle = stringResource(Res.string.settingsShowUnreadBadgeSubtitle),
                checked = state.showUnreadBadge,
                onValueChange = { dispatch(SettingsEvent.ToggleShowUnreadBadge(it)) },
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
internal fun ThemeModeSelection(
  selectedThemeVariant: ThemeVariant,
  appThemeMode: AppThemeMode,
  blockImages: Boolean,
  onAppThemeModeChange: (AppThemeMode) -> Unit,
  modifier: Modifier = Modifier,
  isEInkMode: Boolean = false,
  isDynamicPausedByReaderView: Boolean = false,
) {
  val description =
    if (isEInkMode) {
      null
    } else {
      selectedThemeVariant.description(
        blockImages = blockImages,
        isDynamicPausedByReaderView = isDynamicPausedByReaderView,
      )
    }
  var displayedDescription by remember { mutableStateOf(description) }
  if (description != null) {
    displayedDescription = description
  }
  val descriptionAlpha by
    animateFloatAsState(
      targetValue = if (description != null) 1f else 0f,
      animationSpec =
        when {
          isEInkMode -> snap()
          description != null -> FloatingEnterEffectSpec
          else -> FloatingExitEffectSpec
        },
    )

  Row(
    modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp),
    verticalAlignment = Alignment.Top,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    Column(modifier = Modifier.weight(1f).padding(top = 4.dp)) {
      Text(
        text =
          if (isEInkMode) {
            stringResource(Res.string.settingsEInkThemeLabel)
          } else {
            selectedThemeVariant.displayName()
          },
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

    ThemeModeSelector(appThemeMode = appThemeMode, onAppThemeModeChange = onAppThemeModeChange)
  }
}

@Composable
internal fun HomeViewMode.displayName(): String {
  return when (this) {
    HomeViewMode.Expanded -> stringResource(Res.string.homeViewModeExpanded)
    HomeViewMode.Default -> stringResource(Res.string.homeViewModeDefault)
    HomeViewMode.Simple -> stringResource(Res.string.homeViewModeSimple)
    HomeViewMode.Compact -> stringResource(Res.string.homeViewModeCompact)
  }
}

@Composable
internal fun ThemeVariant.displayName(): String {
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
internal fun ThemeVariant.description(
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
internal fun AppThemeMode.displayName(): String {
  return when (this) {
    AppThemeMode.Auto -> stringResource(Res.string.settingsThemeAuto)
    AppThemeMode.Light -> stringResource(Res.string.settingsThemeLight)
    AppThemeMode.Dark -> stringResource(Res.string.settingsThemeDark)
  }
}

@Composable
private fun ThemeModeSelector(
  appThemeMode: AppThemeMode,
  onAppThemeModeChange: (AppThemeMode) -> Unit,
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
            onAppThemeModeChange(mode)
            showDropdown = false
          },
        )
      }
    }
  }
}
