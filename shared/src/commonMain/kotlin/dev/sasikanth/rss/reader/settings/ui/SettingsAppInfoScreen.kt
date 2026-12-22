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

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import dev.sasikanth.rss.reader.about.Person
import dev.sasikanth.rss.reader.about.Social
import dev.sasikanth.rss.reader.app.AppInfo
import dev.sasikanth.rss.reader.app.AppPlatform
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.SubHeader
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.platform.LocalLinkHandler
import dev.sasikanth.rss.reader.resources.icons.GitHub
import dev.sasikanth.rss.reader.resources.icons.Threads
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.Twitter
import dev.sasikanth.rss.reader.resources.icons.Website
import dev.sasikanth.rss.reader.settings.SettingsState
import dev.sasikanth.rss.reader.settings.SettingsViewModel
import dev.sasikanth.rss.reader.settings.ui.items.ReportIssueSettingItem
import dev.sasikanth.rss.reader.settings.ui.items.SettingItem
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.utils.Constants
import dev.sasikanth.rss.reader.utils.restrictContentWidth
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.aboutRoleDesigner
import twine.shared.generated.resources.aboutRoleDeveloper
import twine.shared.generated.resources.aboutSocialGitHub
import twine.shared.generated.resources.aboutSocialThreads
import twine.shared.generated.resources.aboutSocialTwitter
import twine.shared.generated.resources.aboutSocialWebsite
import twine.shared.generated.resources.changelogTitle
import twine.shared.generated.resources.settingsAboutTitle
import twine.shared.generated.resources.settingsHeaderAuthors
import twine.shared.generated.resources.settingsVersion

@Composable
internal fun SettingsAppInfoScreen(
  viewModel: SettingsViewModel,
  goBack: () -> Unit,
  openChangelog: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()

  SettingsAppInfoContent(
    state = state,
    goBack = goBack,
    openChangelog = openChangelog,
    modifier = modifier,
    showNavigationIcon = showNavigationIcon,
  )
}

@Composable
private fun SettingsAppInfoContent(
  state: SettingsState,
  goBack: () -> Unit,
  openChangelog: () -> Unit,
  modifier: Modifier = Modifier,
  showNavigationIcon: Boolean = true,
) {
  val coroutineScope = rememberCoroutineScope()
  val layoutDirection = LocalLayoutDirection.current
  val linkHandler = LocalLinkHandler.current

  val aboutRoleDeveloper = stringResource(Res.string.aboutRoleDeveloper)
  val aboutRoleDesigner = stringResource(Res.string.aboutRoleDesigner)
  val aboutSocialThreads = stringResource(Res.string.aboutSocialThreads)
  val aboutSocialTwitter = stringResource(Res.string.aboutSocialTwitter)
  val aboutSocialGitHub = stringResource(Res.string.aboutSocialGitHub)
  val aboutSocialWebsite = stringResource(Res.string.aboutSocialWebsite)

  val persons: List<Person> =
    remember(
      aboutRoleDeveloper,
      aboutRoleDesigner,
      aboutSocialThreads,
      aboutSocialTwitter,
      aboutSocialGitHub,
      aboutSocialWebsite,
    ) {
      listOf(
        Person(
          name = Constants.ABOUT_SASI_NAME,
          role = aboutRoleDeveloper,
          profilePicture = Constants.ABOUT_SASI_PIC,
          socials =
            listOf(
              Social(
                service = aboutSocialThreads,
                link = Constants.ABOUT_SASI_THREADS,
                icon = TwineIcons.Threads,
              ),
              Social(
                service = aboutSocialTwitter,
                link = Constants.ABOUT_SASI_TWITTER,
                icon = TwineIcons.Twitter,
              ),
              Social(
                service = aboutSocialGitHub,
                link = Constants.ABOUT_SASI_GITHUB,
                icon = TwineIcons.GitHub,
              ),
              Social(
                service = aboutSocialWebsite,
                link = Constants.ABOUT_SASI_WEBSITE,
                icon = TwineIcons.Website,
              ),
            ),
        ),
        Person(
          name = Constants.ABOUT_ED_NAME,
          role = aboutRoleDesigner,
          profilePicture = Constants.ABOUT_ED_PIC,
          socials =
            listOf(
              Social(
                service = aboutSocialThreads,
                link = Constants.ABOUT_ED_THREADS,
                icon = TwineIcons.Threads,
              ),
              Social(
                service = aboutSocialTwitter,
                link = Constants.ABOUT_ED_TWITTER,
                icon = TwineIcons.Twitter,
              ),
            ),
        ),
      )
    }

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.settingsAboutTitle),
        onBackClick = goBack,
        showNavigationIcon = showNavigationIcon,
      )
    },
    content = { padding ->
      val listState = rememberLazyListState()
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
          item {
            SettingItem(
              title = stringResource(Res.string.changelogTitle),
              subtitle =
                stringResource(
                  Res.string.settingsVersion,
                  state.appInfo.versionName,
                  state.appInfo.versionCode,
                ),
              onClick = openChangelog,
            )
          }

          item {
            ReportIssueSettingItem(
              onClick = {
                coroutineScope.launch { linkHandler.openLink(Constants.REPORT_ISSUE_LINK) }
              }
            )
          }

          item { SubHeader(text = stringResource(Res.string.settingsHeaderAuthors)) }

          itemsIndexed(items = persons, key = { _, person -> person.name }) { index, person ->
            AuthorItem(person = person, showDivider = index < persons.lastIndex)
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
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  )
}

@Composable
private fun AuthorItem(person: Person, showDivider: Boolean, modifier: Modifier = Modifier) {
  val coroutineScope = rememberCoroutineScope()
  val linkHandler = LocalLinkHandler.current

  Column(modifier = modifier.fillMaxWidth()) {
    Column(
      modifier =
        Modifier.fillMaxWidth().padding(start = 8.dp, top = 16.dp, end = 8.dp, bottom = 16.dp)
    ) {
      Row(
        modifier = Modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(modifier = Modifier.weight(1f)) {
          Text(
            person.role,
            style = MaterialTheme.typography.bodyMedium,
            color = AppTheme.colorScheme.onSurfaceVariant,
          )
          Spacer(Modifier.height(4.dp))
          Text(
            person.name,
            style = MaterialTheme.typography.titleLarge,
            color = AppTheme.colorScheme.onSurface,
          )
        }
        Spacer(Modifier.width(16.dp))
        AsyncImage(
          model = person.profilePicture,
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = Modifier.requiredSize(56.dp).clip(CircleShape),
        )
      }

      Spacer(Modifier.height(16.dp))

      FlowRow {
        person.socials.fastForEach { social ->
          SocialButton(
            social = social,
            onClick = { coroutineScope.launch { linkHandler.openLink(social.link) } },
          )
        }
      }
    }

    if (showDivider) {
      HorizontalDivider(
        modifier = Modifier.padding(horizontal = 24.dp),
        color = AppTheme.colorScheme.outlineVariant,
      )
    }
  }
}

@Composable
private fun SocialButton(social: Social, modifier: Modifier = Modifier, onClick: () -> Unit) {
  Column(
    modifier =
      modifier
        .clip(MaterialTheme.shapes.large)
        .clickable(onClick = onClick)
        .padding(horizontal = 16.dp, vertical = 12.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
  ) {
    Icon(imageVector = social.icon, contentDescription = null, tint = AppTheme.colorScheme.primary)
    Spacer(Modifier.height(4.dp))
    Text(
      social.service,
      style = MaterialTheme.typography.labelMedium,
      color = AppTheme.colorScheme.primary,
    )
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun SettingsAppInfoPreview() {
  AppTheme {
    Surface(color = AppTheme.colorScheme.backdrop) {
      SettingsAppInfoContent(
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
        goBack = {},
        openChangelog = {},
      )
    }
  }
}
