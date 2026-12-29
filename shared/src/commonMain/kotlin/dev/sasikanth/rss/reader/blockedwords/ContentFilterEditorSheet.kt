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

package dev.sasikanth.rss.reader.blockedwords

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import androidx.paging.LoadState
import androidx.paging.PagingData
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.benasher44.uuid.Uuid
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.IconButtonSize
import dev.sasikanth.rss.reader.components.InverseButton
import dev.sasikanth.rss.reader.components.ModalSheet
import dev.sasikanth.rss.reader.components.Switch
import dev.sasikanth.rss.reader.components.TextField
import dev.sasikanth.rss.reader.components.TranslucentButton
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.BlockedWord
import dev.sasikanth.rss.reader.core.model.local.BlockedWordTarget
import dev.sasikanth.rss.reader.core.model.local.Feed
import dev.sasikanth.rss.reader.core.model.local.FeedGroup
import dev.sasikanth.rss.reader.core.model.local.Source
import dev.sasikanth.rss.reader.data.utils.decodeBlockedWordTargets
import dev.sasikanth.rss.reader.data.utils.decodeScopeIds
import dev.sasikanth.rss.reader.data.utils.encodeBlockedWordTargets
import dev.sasikanth.rss.reader.data.utils.encodeScopeIds
import dev.sasikanth.rss.reader.feeds.ui.FeedGroupIconGrid
import dev.sasikanth.rss.reader.resources.icons.ArrowDown
import dev.sasikanth.rss.reader.resources.icons.Check
import dev.sasikanth.rss.reader.resources.icons.Close
import dev.sasikanth.rss.reader.resources.icons.Home
import dev.sasikanth.rss.reader.resources.icons.HomeFilled
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.LocalTranslucentStyles
import dev.sasikanth.rss.reader.ui.SmoothRoundedCornerShape
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.ui.floatingQuickSpring
import dev.sasikanth.rss.reader.ui.horizontalStepTransform
import dev.sasikanth.rss.reader.utils.KeyboardState
import dev.sasikanth.rss.reader.utils.keyboardVisibilityAsState
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.appBarAllFeeds
import twine.shared.generated.resources.blockedWordsHint
import twine.shared.generated.resources.buttonAdd
import twine.shared.generated.resources.buttonCancel
import twine.shared.generated.resources.buttonConfirm
import twine.shared.generated.resources.contentFilterAddTitle
import twine.shared.generated.resources.contentFilterClearSources
import twine.shared.generated.resources.contentFilterEditTitle
import twine.shared.generated.resources.contentFilterMatchIn
import twine.shared.generated.resources.contentFilterSave
import twine.shared.generated.resources.contentFilterSources
import twine.shared.generated.resources.contentFilterSourcesSelectedMore
import twine.shared.generated.resources.contentFilterTargetAuthor
import twine.shared.generated.resources.contentFilterTargetBody
import twine.shared.generated.resources.contentFilterTargetTitle
import twine.shared.generated.resources.contentFilterWholeWord
import twine.shared.generated.resources.feedGroupFeeds
import twine.shared.generated.resources.feedsSearchHint
import twine.shared.generated.resources.searchNoResults

@Composable
internal fun ContentFilterEditorSheet(
  requestKey: Long,
  initialFilter: BlockedWord?,
  initialWord: String,
  initialFeedIds: Set<String>,
  initialGroupIds: Set<String>,
  initialIsGlobal: Boolean,
  sources: Flow<PagingData<Source>>,
  onSearchQueryChange: (String) -> Unit,
  sourceNames: ImmutableMap<String, String>,
  onSave:
    (
      id: Uuid?,
      word: String,
      targets: Set<BlockedWordTarget>,
      matchWholeWord: Boolean,
      isGlobal: Boolean,
      feedIds: Set<String>,
      groupIds: Set<String>,
    ) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val isEditing = initialFilter != null
  val sourceItems = sources.collectAsLazyPagingItems()
  val sourcePickerListState = rememberLazyListState()
  val editorFocusManager = LocalFocusManager.current
  val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl

  var word by
    rememberSaveable(requestKey, initialFilter?.id) {
      mutableStateOf(initialFilter?.content ?: initialWord)
    }
  var targets by
    rememberSaveable(requestKey, initialFilter?.id, stateSaver = TargetsSaver) {
      mutableStateOf(initialFilter?.targets ?: BlockedWordTarget.DEFAULT)
    }
  var matchWholeWord by
    rememberSaveable(requestKey, initialFilter?.id) {
      mutableStateOf(initialFilter?.matchWholeWord ?: false)
    }
  var selectedFeedIds by
    rememberSaveable(requestKey, initialFilter?.id, stateSaver = StringSetSaver) {
      mutableStateOf(initialFilter?.feedIds ?: initialFeedIds)
    }
  var selectedGroupIds by
    rememberSaveable(requestKey, initialFilter?.id, stateSaver = StringSetSaver) {
      mutableStateOf(initialFilter?.groupIds ?: initialGroupIds)
    }
  var isGlobal by
    rememberSaveable(requestKey, initialFilter?.id) {
      val resolvedGlobal = initialFilter?.isGlobal ?: initialIsGlobal
      mutableStateOf(resolvedGlobal || (selectedFeedIds.isEmpty() && selectedGroupIds.isEmpty()))
    }
  var pickedSourceNames by
    remember(requestKey, initialFilter?.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
  var stepName by
    rememberSaveable(requestKey, initialFilter?.id) {
      mutableStateOf(ContentFilterSheetStep.Editor.name)
    }
  val step =
    ContentFilterSheetStep.entries.firstOrNull { it.name == stepName }
      ?: ContentFilterSheetStep.Editor
  val setStep: (ContentFilterSheetStep) -> Unit = { stepName = it.name }

  val mergedSourceNames =
    remember(sourceNames, pickedSourceNames) { sourceNames + pickedSourceNames }
  val scopeSummary =
    if (isGlobal) {
      stringResource(Res.string.appBarAllFeeds)
    } else {
      formatScopeSummary(
        feedIds = selectedFeedIds,
        groupIds = selectedGroupIds,
        sourceNames = mergedSourceNames,
      ) ?: stringResource(Res.string.appBarAllFeeds)
    }

  val submit = {
    val trimmed = word.trim()
    if (trimmed.isNotEmpty()) {
      onSave(
        initialFilter?.id,
        trimmed,
        targets,
        matchWholeWord,
        isGlobal,
        if (isGlobal) emptySet() else selectedFeedIds,
        if (isGlobal) emptySet() else selectedGroupIds,
      )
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
    NavigationBackHandler(
      state = rememberNavigationEventState(NavigationEventInfo.None),
      isBackEnabled = step != ContentFilterSheetStep.Editor,
    ) {
      editorFocusManager.clearFocus()
      setStep(ContentFilterSheetStep.Editor)
    }

    AnimatedContent(
      targetState = step,
      transitionSpec = {
        horizontalStepTransform(
          forward = targetState == ContentFilterSheetStep.Sources,
          isRtl = isRtl,
        )
      },
      label = "ContentFilterSheetStep",
    ) { currentStep ->
      when (currentStep) {
        ContentFilterSheetStep.Editor -> {
          val editorScrollState = rememberScrollState()
          val scrollbarHoverState = rememberScrollbarHoverState()
          Box(modifier = Modifier.fillMaxWidth().trackScrollbarHover(scrollbarHoverState)) {
            Column(
              modifier =
                Modifier.fillMaxWidth()
                  .verticalScroll(editorScrollState)
                  .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 24.dp)
            ) {
              Text(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 4.dp),
                text =
                  stringResource(
                    if (isEditing) Res.string.contentFilterEditTitle
                    else Res.string.contentFilterAddTitle
                  ),
                style = MaterialTheme.typography.titleLarge,
                color = colorScheme.onSurface,
              )

              Spacer(Modifier.height(12.dp))

              TextField(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                value = word,
                onValueChange = { word = it },
                hint = stringResource(Res.string.blockedWordsHint),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { submit() }),
              )

              Spacer(Modifier.height(12.dp))

              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .requiredHeightIn(min = 56.dp)
                    .clickable {
                      editorFocusManager.clearFocus()
                      setStep(ContentFilterSheetStep.Sources)
                    }
                    .padding(
                      start = 24.dp,
                      end = if (!isGlobal) 16.dp else 24.dp,
                      top = 12.dp,
                      bottom = 12.dp,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                Text(
                  text = stringResource(Res.string.contentFilterSources),
                  style = MaterialTheme.typography.titleMedium,
                  color = colorScheme.onSurface,
                )

                Row(
                  modifier = Modifier.weight(1f),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                ) {
                  Text(
                    text = scopeSummary,
                    style =
                      if (!isGlobal) MaterialTheme.typography.labelLarge
                      else MaterialTheme.typography.bodyMedium,
                    color = if (!isGlobal) colorScheme.primary else colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f, fill = false),
                  )

                  if (!isGlobal) {
                    IconButton(
                      icon = TwineIcons.Close,
                      contentDescription = stringResource(Res.string.contentFilterClearSources),
                      size = IconButtonSize.Small,
                      tint = colorScheme.onSurfaceVariant,
                      onClick = {
                        isGlobal = true
                        selectedFeedIds = emptySet()
                        selectedGroupIds = emptySet()
                      },
                    )
                  } else {
                    Icon(
                      imageVector = TwineIcons.ArrowDown,
                      contentDescription = null,
                      tint = colorScheme.onSurfaceVariant,
                      modifier = Modifier.requiredSize(18.dp),
                    )
                  }
                }
              }

              HorizontalDivider(
                modifier = Modifier.padding(horizontal = 24.dp),
                color = colorScheme.outlineVariant,
              )

              Spacer(Modifier.height(16.dp))

              Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                Text(
                  text = stringResource(Res.string.contentFilterMatchIn),
                  style = MaterialTheme.typography.titleSmall,
                  color = colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(12.dp))

                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                  TargetToggleTile(
                    label = stringResource(Res.string.contentFilterTargetTitle),
                    selected = BlockedWordTarget.Title in targets,
                    onClick = { targets = toggleTarget(targets, BlockedWordTarget.Title) },
                    modifier = Modifier.weight(1f),
                  )
                  TargetToggleTile(
                    label = stringResource(Res.string.contentFilterTargetBody),
                    selected = BlockedWordTarget.Body in targets,
                    onClick = { targets = toggleTarget(targets, BlockedWordTarget.Body) },
                    modifier = Modifier.weight(1f),
                  )
                  TargetToggleTile(
                    label = stringResource(Res.string.contentFilterTargetAuthor),
                    selected = BlockedWordTarget.Author in targets,
                    onClick = { targets = toggleTarget(targets, BlockedWordTarget.Author) },
                    modifier = Modifier.weight(1f),
                  )
                }
              }

              Spacer(Modifier.height(16.dp))

              HorizontalDivider(
                modifier = Modifier.padding(horizontal = 24.dp),
                color = colorScheme.outlineVariant,
              )

              Row(
                modifier =
                  Modifier.fillMaxWidth()
                    .requiredHeightIn(min = 56.dp)
                    .toggleable(
                      value = matchWholeWord,
                      role = Role.Switch,
                      onValueChange = { matchWholeWord = it },
                    )
                    .padding(horizontal = 24.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
              ) {
                Text(
                  text = stringResource(Res.string.contentFilterWholeWord),
                  style = MaterialTheme.typography.titleMedium,
                  color = colorScheme.onSurface,
                  maxLines = 1,
                  overflow = TextOverflow.Ellipsis,
                  modifier = Modifier.weight(1f),
                )
                Switch(checked = matchWholeWord, onCheckedChange = { matchWholeWord = it })
              }

              Spacer(Modifier.height(16.dp))

              Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
              ) {
                TranslucentButton(
                  text = stringResource(Res.string.buttonCancel),
                  modifier = Modifier.weight(1f),
                  onClick = onDismiss,
                )

                Spacer(Modifier.requiredWidth(16.dp))

                InverseButton(
                  text =
                    stringResource(
                      if (isEditing) Res.string.contentFilterSave else Res.string.buttonAdd
                    ),
                  enabled = word.isNotBlank(),
                  modifier = Modifier.weight(1f),
                  onClick = submit,
                )
              }
            }

            VerticalScrollbar(
              scrollState = editorScrollState,
              hoverState = scrollbarHoverState,
              modifier =
                Modifier.align(Alignment.CenterEnd)
                  .fillMaxHeight()
                  .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
            )
          }
        }
        ContentFilterSheetStep.Sources -> {
          ContentFilterSourcesStep(
            onSearchQueryChange = onSearchQueryChange,
            sourceItems = sourceItems,
            listState = sourcePickerListState,
            initialIsGlobal = isGlobal,
            initialFeedIds = selectedFeedIds,
            initialGroupIds = selectedGroupIds,
            onConfirm = { newIsGlobal, newFeedIds, newGroupIds, newNames ->
              isGlobal = newIsGlobal
              selectedFeedIds = newFeedIds
              selectedGroupIds = newGroupIds
              if (newNames.isNotEmpty()) {
                pickedSourceNames = pickedSourceNames + newNames
              }
              editorFocusManager.clearFocus()
              setStep(ContentFilterSheetStep.Editor)
            },
            onCancel = {
              editorFocusManager.clearFocus()
              setStep(ContentFilterSheetStep.Editor)
            },
          )
        }
      }
    }
  }
}

@Composable
internal fun formatScopeSummary(
  feedIds: Set<String>,
  groupIds: Set<String>,
  sourceNames: Map<String, String>,
): String? {
  val allIds = (groupIds + feedIds).toList()
  if (allIds.isEmpty()) return null

  val resolvedNames = allIds.mapNotNull { sourceNames[it] }
  val unresolvedCount = allIds.size - resolvedNames.size
  return when {
    resolvedNames.isEmpty() ->
      pluralStringResource(Res.plurals.feedGroupFeeds, allIds.size, allIds.size)
    resolvedNames.size <= 2 && unresolvedCount == 0 -> resolvedNames.joinToString(", ")
    resolvedNames.size >= 2 ->
      stringResource(
        Res.string.contentFilterSourcesSelectedMore,
        resolvedNames.take(2).joinToString(", "),
        allIds.size - 2,
      )
    else ->
      stringResource(
        Res.string.contentFilterSourcesSelectedMore,
        resolvedNames.first(),
        unresolvedCount,
      )
  }
}

@Composable
private fun ContentFilterSourcesStep(
  onSearchQueryChange: (String) -> Unit,
  sourceItems: LazyPagingItems<Source>,
  listState: LazyListState,
  initialIsGlobal: Boolean,
  initialFeedIds: Set<String>,
  initialGroupIds: Set<String>,
  onConfirm:
    (
      isGlobal: Boolean, feedIds: Set<String>, groupIds: Set<String>, names: Map<String, String>,
    ) -> Unit,
  onCancel: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val keyboardState by keyboardVisibilityAsState()
  val focusManager = LocalFocusManager.current

  LaunchedEffect(keyboardState) {
    if (keyboardState == KeyboardState.Closed) {
      focusManager.clearFocus()
    }
  }

  var draftIsGlobal by rememberSaveable { mutableStateOf(initialIsGlobal) }
  var draftFeedIds by
    rememberSaveable(stateSaver = StringSetSaver) { mutableStateOf(initialFeedIds) }
  var draftGroupIds by
    rememberSaveable(stateSaver = StringSetSaver) { mutableStateOf(initialGroupIds) }
  var draftNames by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
  var searchQuery by rememberSaveable { mutableStateOf("") }
  val trimmedQuery = searchQuery.trim()
  val isSearching = trimmedQuery.isNotEmpty()
  val activeListState = listState

  val currentOnSearchQueryChanged by rememberUpdatedState(onSearchQueryChange)

  LaunchedEffect(trimmedQuery) { currentOnSearchQueryChanged(trimmedQuery) }
  DisposableEffect(Unit) { onDispose { currentOnSearchQueryChanged("") } }

  Column(modifier = Modifier.fillMaxWidth()) {
    Text(
      modifier =
        Modifier.padding(horizontal = 24.dp)
          .padding(top = if (platform is Platform.Desktop) 0.dp else 4.dp, bottom = 16.dp),
      text = stringResource(Res.string.contentFilterSources),
      color = colorScheme.onSurface,
      style = MaterialTheme.typography.titleLarge,
    )

    TextField(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 16.dp),
      value = searchQuery,
      onValueChange = { searchQuery = it },
      hint = stringResource(Res.string.feedsSearchHint),
      shape = RoundedCornerShape(50),
      keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
      trailingIcon =
        if (searchQuery.isNotEmpty()) {
          {
            IconButton(
              icon = TwineIcons.Close,
              contentDescription = null,
              onClick = { searchQuery = "" },
            )
          }
        } else {
          null
        },
    )

    HorizontalDivider(color = colorScheme.outlineVariant)

    if (
      isSearching &&
        sourceItems.itemCount == 0 &&
        sourceItems.loadState.refresh is LoadState.NotLoading
    ) {
      Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        contentAlignment = Alignment.Center,
      ) {
        Text(
          text = stringResource(Res.string.searchNoResults),
          style = MaterialTheme.typography.bodyMedium,
          color = colorScheme.onSurfaceVariant,
        )
      }
    } else {
      val scrollbarHoverState = rememberScrollbarHoverState()
      Box(
        modifier =
          Modifier.fillMaxWidth().weight(1f, fill = false).trackScrollbarHover(scrollbarHoverState)
      ) {
        LazyColumn(
          modifier =
            Modifier.fillMaxWidth()
              .edgeToEdgeBottomFade(
                scrollableState = activeListState,
                includeNavigationBarInset = false,
                fadeColor = colorScheme.surfaceContainerLow,
              ),
          state = activeListState,
          contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp),
        ) {
          if (!isSearching) {
            item(key = "all_feeds", contentType = "AllFeedsItem") {
              SourceOptionRow(
                selected = draftIsGlobal,
                role = Role.Checkbox,
                onClick = {
                  draftIsGlobal = true
                  draftFeedIds = emptySet()
                  draftGroupIds = emptySet()
                },
                leadingContent = {
                  Box(
                    modifier = Modifier.requiredSize(36.dp),
                    contentAlignment = Alignment.Center,
                  ) {
                    Icon(
                      modifier = Modifier.requiredSize(20.dp),
                      imageVector = if (draftIsGlobal) TwineIcons.HomeFilled else TwineIcons.Home,
                      contentDescription = null,
                      tint = colorScheme.onSurfaceVariant,
                    )
                  }
                },
                title = stringResource(Res.string.appBarAllFeeds),
                subtitle = null,
              )
            }
          }

          items(
            count = sourceItems.itemCount,
            key = sourceItems.itemKey { it.id },
            contentType = { sourceItems.peek(it)?.sourceType },
          ) { index ->
            val source = sourceItems[index]
            if (source != null) {
              val isSelected =
                !draftIsGlobal &&
                  when (source) {
                    is Feed -> source.id in draftFeedIds
                    is FeedGroup -> source.id in draftGroupIds
                    else -> false
                  }
              val sourceName =
                when (source) {
                  is Feed -> source.name
                  is FeedGroup -> source.name
                  else -> ""
                }
              val groupSubtitle =
                if (source is FeedGroup && source.feedIds.isNotEmpty()) {
                  pluralStringResource(
                    Res.plurals.feedGroupFeeds,
                    source.feedIds.size,
                    source.feedIds.size,
                  )
                } else {
                  null
                }
              val translucentStyle = LocalTranslucentStyles.current
              val rowBg by
                animateColorAsState(
                  targetValue =
                    if (isSelected) translucentStyle.default.background else Color.Transparent,
                  animationSpec = floatingQuickSpring(),
                )

              SourceOptionRow(
                selected = isSelected,
                role = Role.Checkbox,
                onClick = {
                  when (source) {
                    is Feed -> {
                      val updatedFeeds =
                        if (source.id in draftFeedIds && !draftIsGlobal) {
                          draftFeedIds - source.id
                        } else {
                          draftNames = draftNames + (source.id to source.name)
                          draftFeedIds + source.id
                        }
                      draftFeedIds = updatedFeeds
                      draftIsGlobal = updatedFeeds.isEmpty() && draftGroupIds.isEmpty()
                    }
                    is FeedGroup -> {
                      val updatedGroups =
                        if (source.id in draftGroupIds && !draftIsGlobal) {
                          draftGroupIds - source.id
                        } else {
                          draftNames = draftNames + (source.id to source.name)
                          draftGroupIds + source.id
                        }
                      draftGroupIds = updatedGroups
                      draftIsGlobal = draftFeedIds.isEmpty() && updatedGroups.isEmpty()
                    }
                  }
                },
                leadingContent = {
                  when (source) {
                    is Feed -> {
                      FeedIcon(
                        icon = source.icon,
                        homepageLink = source.homepageLink,
                        showFeedFavIcon = source.showFeedFavIcon,
                        contentDescription = null,
                        modifier = Modifier.requiredSize(36.dp),
                        contentScale = ContentScale.Crop,
                      )
                    }
                    is FeedGroup -> {
                      FeedGroupIconGrid(
                        feedHomepageLinks = source.feedHomepageLinks,
                        feedIconLinks = source.feedIconLinks,
                        feedShowFavIconSettings = source.feedShowFavIconSettings,
                        iconSize = 16.dp,
                        modifier = Modifier.requiredSize(36.dp),
                        cutoutColor = { rowBg.compositeOver(colorScheme.surfaceContainerLow) },
                      )
                    }
                  }
                },
                title = sourceName,
                subtitle = groupSubtitle,
              )
            }
          }
        }

        VerticalScrollbar(
          listState = activeListState,
          hoverState = scrollbarHoverState,
          modifier =
            Modifier.align(Alignment.CenterEnd)
              .fillMaxHeight()
              .padding(top = 4.dp, bottom = 4.dp, end = 4.dp),
        )
      }
    }

    HorizontalDivider(color = colorScheme.outlineVariant)

    Row(
      modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      TranslucentButton(
        text = stringResource(Res.string.buttonCancel),
        modifier = Modifier.weight(1f),
        onClick = onCancel,
      )

      Spacer(Modifier.requiredWidth(16.dp))

      InverseButton(
        text = stringResource(Res.string.buttonConfirm),
        modifier = Modifier.weight(1f),
        onClick = { onConfirm(draftIsGlobal, draftFeedIds, draftGroupIds, draftNames) },
      )
    }
  }
}

@Composable
private fun SourceOptionRow(
  selected: Boolean,
  role: Role,
  onClick: () -> Unit,
  leadingContent: @Composable () -> Unit,
  title: String,
  subtitle: String?,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue = if (selected) translucentStyle.default.background else Color.Transparent,
      animationSpec = floatingQuickSpring(),
    )

  Row(
    modifier =
      modifier
        .fillMaxWidth()
        .padding(horizontal = 12.dp, vertical = 2.dp)
        .clip(MaterialTheme.shapes.large)
        .drawBehind { drawRect(backgroundColor) }
        .toggleable(value = selected, role = role, onValueChange = { onClick() })
        .padding(horizontal = 12.dp, vertical = 10.dp),
    verticalAlignment = Alignment.CenterVertically,
    horizontalArrangement = Arrangement.spacedBy(16.dp),
  ) {
    leadingContent()

    Column(modifier = Modifier.weight(1f)) {
      Text(
        text = title,
        style = MaterialTheme.typography.titleSmall,
        color = colorScheme.onSurface,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
      )

      if (subtitle != null) {
        Text(
          text = subtitle,
          style = MaterialTheme.typography.bodySmall,
          color = colorScheme.onSurfaceVariant,
          maxLines = 1,
          overflow = TextOverflow.Ellipsis,
        )
      }
    }

    if (selected) {
      Icon(
        imageVector = TwineIcons.Check,
        contentDescription = null,
        tint = colorScheme.primary,
        modifier = Modifier.requiredSize(20.dp),
      )
    }
  }
}

@Composable
private fun TargetToggleTile(
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val colorScheme = AppTheme.colorScheme
  val translucentStyle = LocalTranslucentStyles.current
  val backgroundColor by
    animateColorAsState(
      targetValue =
        if (selected) colorScheme.inverseSurface else translucentStyle.default.background,
      animationSpec = floatingQuickSpring(),
    )
  val textColor by
    animateColorAsState(
      targetValue = if (selected) colorScheme.inverseOnSurface else colorScheme.onSurface,
      animationSpec = floatingQuickSpring(),
    )

  Box(
    modifier =
      modifier
        .requiredHeightIn(min = 44.dp)
        .clip(FilterTileShape)
        .drawBehind { drawRect(backgroundColor) }
        .toggleable(value = selected, role = Role.Checkbox, onValueChange = { onClick() })
        .padding(horizontal = 14.dp, vertical = 10.dp),
    contentAlignment = Alignment.Center,
  ) {
    Text(
      text = label,
      style = MaterialTheme.typography.labelLarge,
      color = textColor,
      maxLines = 1,
      overflow = TextOverflow.Ellipsis,
    )
  }
}

private enum class ContentFilterSheetStep {
  Editor,
  Sources,
}

private fun toggleTarget(
  current: Set<BlockedWordTarget>,
  target: BlockedWordTarget,
): Set<BlockedWordTarget> {
  return if (target in current) {
    if (current.size > 1) current - target else current
  } else {
    current + target
  }
}

private val FilterTileShape = SmoothRoundedCornerShape(16.dp)
private val TargetsSaver =
  listSaver<Set<BlockedWordTarget>, String>(
    save = { listOf(encodeBlockedWordTargets(it)) },
    restore = { decodeBlockedWordTargets(it.firstOrNull()) },
  )
private val StringSetSaver =
  listSaver<Set<String>, String>(
    save = { listOf(encodeScopeIds(it)) },
    restore = { decodeScopeIds(it.firstOrNull()) },
  )
