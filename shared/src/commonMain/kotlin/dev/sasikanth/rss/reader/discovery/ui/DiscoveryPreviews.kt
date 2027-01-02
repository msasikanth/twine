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

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.core.model.DiscoveryFeed
import dev.sasikanth.rss.reader.core.model.DiscoveryGroup
import dev.sasikanth.rss.reader.discovery.DiscoveryFeedCadence
import dev.sasikanth.rss.reader.discovery.DiscoveryFeedPreviewState
import dev.sasikanth.rss.reader.discovery.DiscoveryPreviewPost
import dev.sasikanth.rss.reader.discovery.DiscoveryState
import dev.sasikanth.rss.reader.discovery.ResolvedDiscoveryCollection
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import kotlin.time.Clock
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableMap

private fun previewDiscoveryGroups() =
  persistentListOf(
    DiscoveryGroup(
      name = "Technology",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "The Verge",
            link = "https://www.theverge.com/rss/index.xml",
            description =
              "Covering the intersection of technology, science, art, and culture with reviews and features.",
            homepageLink = "https://www.theverge.com",
            icon = "",
            useFeedIcon = false,
          ),
          DiscoveryFeed(
            name = "Ars Technica",
            link = "https://arstechnica.com/feed/",
            description =
              "Serving the technologist since 1998. Deep dives into hardware, science, policy, and software.",
            homepageLink = "https://arstechnica.com",
            icon = "",
            useFeedIcon = false,
          ),
          DiscoveryFeed(
            name = "404 Media",
            link = "https://www.404media.co/rss/",
            description =
              "Independent journalism exploring how technology shapes our digital world.",
            homepageLink = "https://www.404media.co",
            icon = "",
            useFeedIcon = false,
          ),
        ),
    ),
    DiscoveryGroup(
      name = "Development",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "Kotlin Blog",
            link = "https://blog.jetbrains.com/kotlin/feed/",
            description =
              "Official updates on Kotlin Multiplatform, Compose, compiler releases, and ecosystem tools.",
            homepageLink = "https://blog.jetbrains.com/kotlin/",
            icon = "",
            useFeedIcon = false,
          ),
          DiscoveryFeed(
            name = "Android Developers",
            link = "https://android-developers.googleblog.com/atom.xml",
            description =
              "The latest Jetpack, Compose, performance, and platform announcements from Google.",
            homepageLink = "https://android-developers.googleblog.com/",
            icon = "",
            useFeedIcon = false,
          ),
        ),
    ),
    DiscoveryGroup(
      name = "Design",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "Smashing Magazine",
            link = "https://www.smashingmagazine.com/feed/",
            description =
              "Practical articles on interface design, typography, accessibility, and front-end craft.",
            homepageLink = "https://www.smashingmagazine.com/",
            icon = "",
            useFeedIcon = false,
          )
        ),
    ),
    DiscoveryGroup(
      name = "Podcasts",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "Waveform",
            link = "https://feeds.megaphone.fm/waveform",
            description = "A tech podcast for the gadget-obsessed hosted by MKBHD and co-hosts.",
            homepageLink = "https://www.voxmedia.com/",
            icon = "",
            useFeedIcon = false,
          )
        ),
    ),
    DiscoveryGroup(
      name = "News",
      feeds =
        listOf(
          DiscoveryFeed(
            name = "Reuters World",
            link = "https://www.reuters.com/world/rss",
            description = "Breaking international news and analysis from bureaus worldwide.",
            homepageLink = "https://www.reuters.com/",
            icon = "",
            useFeedIcon = false,
          )
        ),
    ),
  )

private fun previewDiscoveryState(addedCount: Int = 2): DiscoveryState {
  val groups = previewDiscoveryGroups()
  val collections =
    persistentListOf(
      ResolvedDiscoveryCollection(
        id = "tech-pulse",
        name = "Tech Pulse",
        description = "Daily coverage of gadgets, platforms, and tech culture",
        feeds = persistentListOf(groups[0].feeds[0], groups[0].feeds[1], groups[0].feeds[2]),
      ),
      ResolvedDiscoveryCollection(
        id = "software-craft",
        name = "Software Craft",
        description = "Engineering deep dives, security, and developer blogs",
        feeds = persistentListOf(groups[1].feeds[0], groups[1].feeds[1]),
      ),
    )
  val addedLinks =
    listOf(
        "https://www.theverge.com/rss/index.xml" to "id-verge",
        "https://blog.jetbrains.com/kotlin/feed" to "id-kotlin",
        "https://www.smashingmagazine.com/feed" to "id-smashing",
      )
      .take(addedCount)
      .toMap()
      .toImmutableMap()
  return DiscoveryState.DEFAULT.copy(
    groups = groups,
    collections = collections,
    addedFeedIdByLink = addedLinks,
    addedFeedCount = addedCount,
  )
}

private fun previewLoadedFeedState(): DiscoveryFeedPreviewState.Loaded {
  val now = Clock.System.now().toEpochMilliseconds()
  val hourMillis = 3_600_000L
  return DiscoveryFeedPreviewState.Loaded(
    posts =
      persistentListOf(
        DiscoveryPreviewPost(
          title = "Inside the next wave of local-first mobile reading tools",
          description =
            "Why fast offline sync, clean typography, and direct RSS feeds are winning back thoughtful readers.",
          link = "https://arstechnica.com/post-1",
          imageUrl = null,
          audioUrl = null,
          date = now - 2 * hourMillis,
          isDateParsedCorrectly = true,
        ),
        DiscoveryPreviewPost(
          title = "Hands-on with modern cross-platform shaders in Compose",
          description =
            "How AGSL and SkSL let apps share tactile halftone gradients across Android, iOS, and Desktop.",
          link = "https://arstechnica.com/post-2",
          imageUrl = null,
          audioUrl = null,
          date = now - 6 * hourMillis,
          isDateParsedCorrectly = true,
        ),
        DiscoveryPreviewPost(
          title = "Weekly Dispatch: Open standards on the independent web",
          description =
            "A 38-minute conversation on Atom, JSON Feed, and why portable subscriptions matter.",
          link = "https://arstechnica.com/post-3",
          imageUrl = null,
          audioUrl = "https://arstechnica.com/audio.mp3",
          date = now - 24 * hourMillis,
          isDateParsedCorrectly = true,
        ),
        DiscoveryPreviewPost(
          title = "Benchmarking battery impact of background feed syncing",
          description =
            "Comparing incremental conditional requests against full XML pulls across mobile radios.",
          link = "https://arstechnica.com/post-4",
          imageUrl = null,
          audioUrl = null,
          date = now - 48 * hourMillis,
          isDateParsedCorrectly = true,
        ),
      ),
    latestPostDate = now - 2 * hourMillis,
    cadence = DiscoveryFeedCadence.PostsPerDay(4),
    resolvedFeedName = "Ars Technica",
    resolvedDescription =
      "Serving the technologist since 1998. Deep dives into hardware, science, policy, and software.",
    resolvedHomepageLink = "https://arstechnica.com",
    resolvedFeedLink = "https://arstechnica.com/feed/",
    resolvedIcon = null,
  )
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun DiscoveryPreview() {
  AppTheme(useDarkTheme = false) {
    DiscoveryContent(
      state = previewDiscoveryState(addedCount = 3),
      snackbarHostState = remember { SnackbarHostState() },
      dispatch = {},
      goBack = {},
      showDoneButton = false,
      onDone = {},
      onImportOpml = {},
      openPaywall = {},
    )
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun DiscoveryOnboardingEmptyPreview() {
  AppTheme(useDarkTheme = true) {
    Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
      DiscoveryContent(
        state = previewDiscoveryState(addedCount = 0),
        snackbarHostState = remember { SnackbarHostState() },
        dispatch = {},
        goBack = {},
        showDoneButton = true,
        onDone = {},
        onImportOpml = {},
        openPaywall = {},
      )
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun DiscoveryOnboardingPreview() {
  AppTheme(useDarkTheme = true) {
    Box(modifier = Modifier.fillMaxSize().background(AppTheme.colorScheme.backdrop)) {
      DiscoveryContent(
        state = previewDiscoveryState(addedCount = 1),
        snackbarHostState = remember { SnackbarHostState() },
        dispatch = {},
        goBack = {},
        showDoneButton = true,
        onDone = {},
        onImportOpml = {},
        openPaywall = {},
      )
    }
  }
}

@Preview(locale = "en", device = "spec:width=412dp,height=915dp,dpi=420")
@Composable
private fun DiscoveryFeedPreviewSheetPreview() {
  AppTheme(useDarkTheme = true) {
    val state = previewDiscoveryState(addedCount = 3)
    val previewFeed = state.groups.first().feeds[1]
    val colorScheme = AppTheme.colorScheme

    Box(modifier = Modifier.fillMaxSize()) {
      DiscoveryContent(
        state = state,
        snackbarHostState = remember { SnackbarHostState() },
        dispatch = {},
        goBack = {},
        showDoneButton = false,
        onDone = {},
        onImportOpml = {},
        openPaywall = {},
      )

      Box(modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.55f)))

      Surface(
        modifier =
          Modifier.align(Alignment.BottomCenter)
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(top = 56.dp),
        shape = SmoothRoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = colorScheme.surfaceContainerLow,
        contentColor = colorScheme.onSurface,
      ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
          Box(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            contentAlignment = Alignment.Center,
          ) {
            Box(
              modifier =
                Modifier.size(width = 32.dp, height = 4.dp)
                  .clip(CircleShape)
                  .background(colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
            )
          }

          DiscoveryFeedPreviewSheetBody(
            feed = previewFeed,
            category = "Technology",
            previewState = previewLoadedFeedState(),
            isAdded = false,
            isRecentlyAdded = false,
            isLoading = false,
            allowRemoveState = true,
            onAddFeed = {},
            onRemoveFeed = {},
            onRetryPreview = {},
          )
        }
      }
    }
  }
}
