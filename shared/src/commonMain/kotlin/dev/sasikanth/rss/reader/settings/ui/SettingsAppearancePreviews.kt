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

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.app.AppIcon
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.components.LocalPreviewSystemDynamicColorScheme
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.core.model.local.ThemeVariant
import dev.sasikanth.rss.reader.data.repository.AppThemeMode
import dev.sasikanth.rss.reader.data.repository.HomeViewMode
import dev.sasikanth.rss.reader.home.ui.PostItemActions
import dev.sasikanth.rss.reader.home.ui.PostListItem
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.ui.items.AppIconPickerContent
import dev.sasikanth.rss.reader.settings.ui.items.AppIconSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.ThemeVariantSettingItem
import dev.sasikanth.rss.reader.ui.AppColorScheme
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.TwineDynamicColors
import dev.sasikanth.rss.reader.ui.aquaColorScheme
import dev.sasikanth.rss.reader.ui.forestColorScheme
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.homeViewMode
import twine.shared.generated.resources.settingsAppearanceAndLayout
import twine.shared.generated.resources.settingsHeaderTheme
import twine.shared.generated.resources.settingsShowFeaturedSectionSubtitle
import twine.shared.generated.resources.settingsShowFeaturedSectionTitle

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
          onAppThemeModeChange = {},
        )

        ThemeVariantSettingItem(
          selectedThemeVariant = ThemeVariant.Aqua,
          isSubscribed = true,
          useDarkTheme = useDarkTheme,
          onThemeVariantChange = {},
        )

        AppIconSettingItem(selectedAppIcon = AppIcon.Aqua, onClick = {})

        SubHeader(text = stringResource(Res.string.homeViewMode))

        LayoutPickerRow(
          homeViewMode = HomeViewMode.Default,
          onLayoutChange = {},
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
            PostListItem(item = samplePost, actions = PostItemActions())
          }
        }

        SettingsSwitchItem(
          title = stringResource(Res.string.settingsShowFeaturedSectionTitle),
          subtitle = stringResource(Res.string.settingsShowFeaturedSectionSubtitle),
          checked = true,
          onValueChange = {},
        )
      }
    }
  }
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
            onAppIconChange = {},
            gridState = rememberLazyGridState(initialFirstVisibleItemIndex = initialGridIndex),
          )
        }
      }
    }
  }
}

private fun previewSystemDynamicColorScheme(isDark: Boolean): AppColorScheme =
  if (isDark) previewSystemDynamicDarkColorScheme else previewSystemDynamicLightColorScheme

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
