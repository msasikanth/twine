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

package dev.sasikanth.rss.reader.widget

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.ActionParameters
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import coil3.compose.setSingletonImageLoaderFactory
import dev.sasikanth.rss.reader.MainActivity
import dev.sasikanth.rss.reader.R
import dev.sasikanth.rss.reader.ReaderApplication
import dev.sasikanth.rss.reader.app.Screen
import dev.sasikanth.rss.reader.core.model.local.WidgetPost
import dev.sasikanth.rss.reader.reader.ReaderScreenArgs

class TwineUnreadMediumWidget : GlanceAppWidget() {

  override val sizeMode: SizeMode = SizeMode.Exact

  override val stateDefinition: GlanceStateDefinition<*> = PreferencesGlanceStateDefinition

  override suspend fun provideGlance(context: Context, id: GlanceId) {
    val applicationComponent = (context.applicationContext as ReaderApplication).appComponent
    val widgetDataRepository = applicationComponent.widgetDataRepository
    val imageLoader = applicationComponent.imageLoader
    val billingHandler = applicationComponent.billingHandler

    provideContent {
      val unreadPosts by
        remember { widgetDataRepository.unreadPosts(NUMBER_OF_UNREAD_POSTS_IN_WIDGET) }
          .collectAsState(initial = emptyList())

      var isSubscribed: Boolean? by remember { mutableStateOf(null) }
      LaunchedEffect(Unit) { isSubscribed = billingHandler.isSubscribed() }

      setSingletonImageLoaderFactory { imageLoader }

      GlanceTheme {
        val prefs = currentState<Preferences>()
        val currentIndex = prefs[CurrentIndexKey] ?: 0

        WidgetContent(
          unreadPosts = unreadPosts,
          currentIndex = currentIndex,
          isSubscribed = isSubscribed,
        )
      }
    }
  }

  override suspend fun providePreview(context: Context, widgetCategory: Int) {
    val previewData =
      loadWidgetPreviewData(
        context = context,
        maxPosts = NUMBER_OF_UNREAD_POSTS_IN_WIDGET,
        visiblePostCount = 1,
        postImageSizePx = 300,
      )

    provideContent {
      GlanceTheme {
        WidgetContent(
          unreadPosts = previewData.posts,
          currentIndex = 0,
          isSubscribed = true,
          preloadedImages = previewData.bitmaps,
        )
      }
    }
  }

  @Composable
  private fun WidgetContent(
    unreadPosts: List<WidgetPost>,
    currentIndex: Int,
    isSubscribed: Boolean?,
    preloadedImages: Map<String, Bitmap> = emptyMap(),
  ) {
    val context = LocalContext.current

    when (isSubscribed) {
      true,
      null -> {
        Box(
          modifier =
            GlanceModifier.fillMaxSize()
              .background(GlanceTheme.colors.widgetBackground)
              .appWidgetInnerCornerRadius(28.dp)
              .padding(4.dp)
        ) {
          if (unreadPosts.isEmpty()) {
            NoPostsMedium()
          } else {
            val safeIndex = if (currentIndex < unreadPosts.size) currentIndex else 0
            val post = unreadPosts[safeIndex]

            PostContent(
              post = post,
              index = safeIndex,
              count = unreadPosts.size,
              preloadedImages = preloadedImages,
              onClick = {
                val readerScreenArgs =
                  ReaderScreenArgs(
                    postIndex = safeIndex,
                    postId = post.id,
                    fromScreen = ReaderScreenArgs.FromScreen.UnreadWidget,
                  )
                val uri = Screen.Reader(readerScreenArgs).toRoute().toUri()

                val deepLinkIntent =
                  Intent(Intent.ACTION_VIEW, uri, context, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                  }
                context.startActivity(deepLinkIntent)
              },
            )
          }
        }
      }
      false -> {
        RequireTwinePremium()
      }
    }
  }

  @Composable
  private fun PostContent(
    post: WidgetPost,
    index: Int,
    count: Int,
    preloadedImages: Map<String, Bitmap> = emptyMap(),
    onClick: () -> Unit,
  ) {
    val context = LocalContext.current

    Column(modifier = GlanceModifier.fillMaxSize().clickable(onClick)) {
      // Header
      Row(
        modifier =
          GlanceModifier.fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(
          text = context.getString(R.string.widget_latest),
          style =
            TextStyle(
              color = GlanceTheme.colors.onSurface,
              fontSize = 16.sp,
              fontWeight = FontWeight.Medium,
            ),
        )
        if (count > 1) {
          Spacer(GlanceModifier.width(16.dp))
          PaginationDots(index = index, count = count)
        }
        Spacer(GlanceModifier.defaultWeight())
        NavigationButtons(index = index, count = count)
      }

      // Card Content
      Row(
        modifier = GlanceModifier.fillMaxWidth().defaultWeight().padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(
          modifier =
            GlanceModifier.defaultWeight()
              .fillMaxHeight()
              .padding(start = 16.dp, end = 16.dp, bottom = 12.dp)
        ) {
          Spacer(GlanceModifier.defaultWeight())
          Text(
            text = post.title ?: "",
            style =
              TextStyle(
                color = GlanceTheme.colors.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
              ),
            maxLines = 3,
            modifier = GlanceModifier.fillMaxWidth(),
          )
          Spacer(GlanceModifier.defaultWeight())
          PublisherInfo(post = post, preloadedImages = preloadedImages)
        }

        val hasImage = !post.image.isNullOrBlank()
        if (hasImage) {
          PostImage(
            url = post.image,
            preloadedImages = preloadedImages,
            modifier = GlanceModifier.size(128.dp).fillMaxHeight(),
          )
        }
      }
    }
  }

  @Composable
  private fun PostImage(
    url: String?,
    modifier: GlanceModifier = GlanceModifier,
    preloadedImages: Map<String, Bitmap> = emptyMap(),
  ) {
    val context = LocalContext.current
    var postImage by
      remember(url, preloadedImages) { mutableStateOf(url?.let(preloadedImages::get)) }
    if (postImage == null && !url.isNullOrBlank()) {
      LaunchedEffect(url) { postImage = context.loadWidgetBitmap(url = url, sizePx = 300) }
    }

    Box(modifier = GlanceModifier.then(modifier).appWidgetInnerCornerRadius(4.dp)) {
      if (postImage != null) {
        Image(
          provider = ImageProvider(postImage!!),
          contentDescription = null,
          contentScale = ContentScale.Crop,
          modifier = GlanceModifier.fillMaxSize(),
        )
      }
    }
  }

  @Composable
  private fun PublisherInfo(post: WidgetPost, preloadedImages: Map<String, Bitmap> = emptyMap()) {
    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
      // Feed Icon
      Box(modifier = GlanceModifier.size(16.dp)) {
        var feedIcon by
          remember(post.feedIcon, preloadedImages) {
            mutableStateOf(post.feedIcon?.let(preloadedImages::get))
          }
        if (feedIcon == null && !post.feedIcon.isNullOrBlank()) {
          LaunchedEffect(post.feedIcon) {
            feedIcon = context.loadWidgetBitmap(url = post.feedIcon, sizePx = 48)
          }
        }

        if (feedIcon != null) {
          Image(
            provider = ImageProvider(feedIcon!!),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize().cornerRadius(2.dp),
          )
        } else {
          Image(
            provider = ImageProvider(R.drawable.ic_newsstand),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
            modifier = GlanceModifier.fillMaxSize(),
          )
        }
      }
      Spacer(GlanceModifier.width(4.dp))
      Text(
        text = post.feedName ?: "",
        style =
          TextStyle(
            color = GlanceTheme.colors.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
          ),
        maxLines = 1,
      )

      val relativeTime = post.postedOn.formatWidgetRelativeTime(context)
      if (relativeTime.isNotBlank()) {
        Text(
          text = " \u2022 $relativeTime",
          style =
            TextStyle(
              color = GlanceTheme.colors.onSurfaceVariant,
              fontSize = 12.sp,
              fontWeight = FontWeight.Normal,
            ),
          maxLines = 1,
        )
      }

      if (post.readingTimeEstimate > 0) {
        Text(
          text =
            " \u2022 ${context.getString(R.string.unit_minutes, post.readingTimeEstimate)} read",
          style =
            TextStyle(
              color = GlanceTheme.colors.onSurfaceVariant,
              fontSize = 12.sp,
              fontWeight = FontWeight.Normal,
            ),
          maxLines = 1,
        )
      }
    }
  }

  @Composable
  private fun NavigationButtons(index: Int, count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
      if (index > 0) {
        Box(
          modifier =
            GlanceModifier.cornerRadius(99.dp)
              .size(32.dp)
              .clickable(actionRunCallback<MediumPreviousPostAction>()),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              GlanceModifier.size(32.dp).background(GlanceTheme.colors.surface).cornerRadius(99.dp),
            contentAlignment = Alignment.Center,
          ) {
            Image(
              provider = ImageProvider(R.drawable.ic_chevron_left),
              contentDescription = null,
              colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
              modifier = GlanceModifier.size(16.dp),
            )
          }
        }
      } else {
        Spacer(GlanceModifier.size(32.dp))
      }

      Spacer(GlanceModifier.width(8.dp))

      if (index < count - 1) {
        Box(
          modifier =
            GlanceModifier.cornerRadius(99.dp)
              .size(32.dp)
              .clickable(actionRunCallback<MediumNextPostAction>()),
          contentAlignment = Alignment.Center,
        ) {
          Box(
            modifier =
              GlanceModifier.size(32.dp).background(GlanceTheme.colors.surface).cornerRadius(99.dp),
            contentAlignment = Alignment.Center,
          ) {
            Image(
              provider = ImageProvider(R.drawable.ic_chevron_right),
              contentDescription = null,
              colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
              modifier = GlanceModifier.size(16.dp),
            )
          }
        }
      } else {
        Spacer(GlanceModifier.size(32.dp))
      }
    }
  }

  @Composable
  private fun PaginationDots(index: Int, count: Int) {
    if (count <= 1) return

    val context = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
      for (i in 0 until minOf(count, 5)) {
        val isSelected = i == (index % 5)
        val indicatorColor =
          if (isSelected) {
            GlanceTheme.colors.onSurface.getColor(context)
          } else {
            GlanceTheme.colors.onSurface.getColor(context).copy(alpha = 0.4f)
          }

        Box(modifier = GlanceModifier.size(6.dp).background(indicatorColor).cornerRadius(99.dp)) {}
        if (i < minOf(count, 5) - 1) {
          Spacer(GlanceModifier.width(4.dp))
        }
      }
    }
  }

  @Composable
  private fun NoPostsMedium() {
    Box(modifier = GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Image(
          provider = ImageProvider(R.drawable.ic_newsstand),
          contentDescription = null,
          colorFilter = ColorFilter.tint(GlanceTheme.colors.onSurface),
          modifier = GlanceModifier.size(48.dp),
        )
        Spacer(GlanceModifier.height(8.dp))
        Text(
          text = LocalContext.current.getString(R.string.widget_no_posts),
          style =
            TextStyle(
              color = GlanceTheme.colors.onSurface,
              fontSize = 14.sp,
              fontWeight = FontWeight.Medium,
            ),
        )
      }
    }
  }

  companion object {
    private const val NUMBER_OF_UNREAD_POSTS_IN_WIDGET = 5
    val CurrentIndexKey = intPreferencesKey("medium_current_index")
  }
}

class MediumNextPostAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    updateAppWidgetState(context, glanceId) { prefs ->
      val currentIndex = prefs[TwineUnreadMediumWidget.CurrentIndexKey] ?: 0
      prefs[TwineUnreadMediumWidget.CurrentIndexKey] = (currentIndex + 1) % 5
    }
    TwineUnreadMediumWidget().update(context, glanceId)
  }
}

class MediumPreviousPostAction : ActionCallback {
  override suspend fun onAction(
    context: Context,
    glanceId: GlanceId,
    parameters: ActionParameters,
  ) {
    updateAppWidgetState(context, glanceId) { prefs ->
      val currentIndex = prefs[TwineUnreadMediumWidget.CurrentIndexKey] ?: 0
      if (currentIndex > 0) {
        prefs[TwineUnreadMediumWidget.CurrentIndexKey] = currentIndex - 1
      }
    }
    TwineUnreadMediumWidget().update(context, glanceId)
  }
}
