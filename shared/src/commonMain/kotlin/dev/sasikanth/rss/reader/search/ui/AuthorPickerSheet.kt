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

package dev.sasikanth.rss.reader.search.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.sasikanth.rss.reader.components.IconButton as TwineIconButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.TextField
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.SearchAuthor
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.searchFilterAnyAuthor
import twine.shared.generated.resources.searchFilterAuthor
import twine.shared.generated.resources.searchFilterAuthorHint
import twine.shared.generated.resources.searchFilterNoAuthors
import twine.shared.generated.resources.statisticsArticlesCount

@Composable
internal fun AuthorPickerSheet(
  authors: ImmutableList<SearchAuthor>,
  selectedAuthor: String?,
  query: String,
  onQueryChange: (String) -> Unit,
  onAuthorSelect: (String?) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val selectedNormalized = selectedAuthor?.trim()?.lowercase()
  val keyboardState by keyboardVisibilityAsState()
  val focusManager = LocalFocusManager.current
  val listState = rememberLazyListState()

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

  ModalSheet(
    onDismissRequest = onDismiss,
    modifier = modifier,
    containerColor = colorScheme.surfaceContainerLow,
    contentColor = colorScheme.onSurface,
    contentWindowInsets = {
      WindowInsets.systemBars
        .only(WindowInsetsSides.Bottom)
        .union(WindowInsets.ime.only(WindowInsetsSides.Bottom))
    },
  ) {
    Column(modifier = Modifier.fillMaxWidth()) {
      Text(
        modifier =
          Modifier.padding(horizontal = 24.dp)
            .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 16.dp),
        text = stringResource(Res.string.searchFilterAuthor),
        style = MaterialTheme.typography.titleLarge,
        color = colorScheme.onSurface,
      )

      TextField(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp),
        value = query,
        onValueChange = onQueryChange,
        hint = stringResource(Res.string.searchFilterAuthorHint),
        shape = RoundedCornerShape(50),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        trailingIcon =
          if (query.isNotEmpty()) {
            {
              TwineIconButton(
                icon = TwineIcons.Close,
                contentDescription = null,
                onClick = { onQueryChange("") },
              )
            }
          } else {
            null
          },
      )

      HorizontalDivider(color = colorScheme.outlineVariant)

      if (authors.isEmpty()) {
        Box(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
          contentAlignment = Alignment.Center,
        ) {
          Text(
            text = stringResource(Res.string.searchFilterNoAuthors),
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurfaceVariant,
          )
        }
      } else {
        val scrollbarHoverState = rememberScrollbarHoverState()
        Box(
          modifier =
            Modifier.fillMaxWidth()
              .weight(1f, fill = false)
              .trackScrollbarHover(scrollbarHoverState)
        ) {
          LazyColumn(
            modifier =
              Modifier.fillMaxWidth()
                .edgeToEdgeBottomFade(
                  scrollableState = listState,
                  includeNavigationBarInset = false,
                  fadeColor = colorScheme.surfaceContainerLow,
                ),
            state = listState,
            contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
          ) {
            if (query.isBlank()) {
              item(key = "any_author", contentType = "AnyAuthorItem") {
                AuthorPickerRow(
                  name = stringResource(Res.string.searchFilterAnyAuthor),
                  postCount = 0L,
                  isSelected = selectedNormalized == null,
                  onClick = { onAuthorSelect(null) },
                )
              }
            }

            items(items = authors, key = { it.normalizedName }, contentType = { "AuthorItem" }) {
              author ->
              val isSelected = selectedNormalized == author.normalizedName
              AuthorPickerRow(
                name = author.name,
                postCount = author.postCount,
                isSelected = isSelected,
                onClick = { onAuthorSelect(if (isSelected) null else author.name) },
              )
            }
          }

          VerticalScrollbar(
            listState = listState,
            hoverState = scrollbarHoverState,
            modifier =
              Modifier.align(Alignment.CenterEnd)
                .fillMaxHeight()
                .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
          )
        }
      }
    }
  }
}

@Composable
private fun AuthorPickerRow(
  name: String,
  postCount: Long,
  isSelected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue = if (isSelected) translucentStyle.default.background else Color.Transparent,
      animationSpec = floatingQuickSpring(),
    )

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(MaterialTheme.shapes.large)
        .drawBehind { drawRect(backgroundColor) }
        .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
        .padding(horizontal = 12.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = name,
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )
      if (postCount > 0L) {
        Text(
          text =
            pluralStringResource(
              Res.plurals.statisticsArticlesCount,
              postCount.toInt(),
              postCount.toInt(),
            ),
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (isSelected) {
      Icon(
        imageVector = TwineIcons.Check,
        contentDescription = null,
        tint = colorScheme.primary,
        modifier = Modifier.requiredSize(20.dp),
      )
    }
  }
}
