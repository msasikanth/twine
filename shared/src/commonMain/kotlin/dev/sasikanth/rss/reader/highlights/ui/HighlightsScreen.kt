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
package dev.sasikanth.rss.reader.highlights.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.sasikanth.rss.reader.app.LocalSnackbarHostState
import dev.sasikanth.rss.reader.app.PaneContentAvailability
import dev.sasikanth.rss.reader.components.AnnotationsExportSheet
import dev.sasikanth.rss.reader.components.CircularIconButton
import dev.sasikanth.rss.reader.components.DesktopScrollbarContentEndPadding
import dev.sasikanth.rss.reader.components.DropdownMenu
import dev.sasikanth.rss.reader.components.DropdownMenuDivider
import dev.sasikanth.rss.reader.components.DropdownMenuItem
import dev.sasikanth.rss.reader.components.IconButton
import dev.sasikanth.rss.reader.components.SimpleTopAppBar
import dev.sasikanth.rss.reader.components.VerticalScrollbar
import dev.sasikanth.rss.reader.components.image.FeedIcon
import dev.sasikanth.rss.reader.components.rememberScrollbarHoverState
import dev.sasikanth.rss.reader.components.trackScrollbarHover
import dev.sasikanth.rss.reader.core.model.local.AnnotatedPost
import dev.sasikanth.rss.reader.core.model.local.MarkdownExportFormat
import dev.sasikanth.rss.reader.core.model.local.PostHighlight
import dev.sasikanth.rss.reader.core.model.local.ResolvedPost
import dev.sasikanth.rss.reader.highlights.HighlightsEffect
import dev.sasikanth.rss.reader.highlights.HighlightsEvent
import dev.sasikanth.rss.reader.highlights.HighlightsState
import dev.sasikanth.rss.reader.highlights.HighlightsViewModel
import dev.sasikanth.rss.reader.reader.highlights.fillColor
import dev.sasikanth.rss.reader.reader.ui.ReaderHighlightEditorSheet
import dev.sasikanth.rss.reader.resources.icons.ArrowBack
import dev.sasikanth.rss.reader.resources.icons.Copy
import dev.sasikanth.rss.reader.resources.icons.DeleteOutline
import dev.sasikanth.rss.reader.resources.icons.Download
import dev.sasikanth.rss.reader.resources.icons.Edit
import dev.sasikanth.rss.reader.resources.icons.Menu
import dev.sasikanth.rss.reader.resources.icons.MenuOpen
import dev.sasikanth.rss.reader.resources.icons.MoreHorizFilled
import dev.sasikanth.rss.reader.resources.icons.Notes
import dev.sasikanth.rss.reader.resources.icons.Platform
import dev.sasikanth.rss.reader.resources.icons.Share
import dev.sasikanth.rss.reader.resources.icons.TwineIcons
import dev.sasikanth.rss.reader.resources.icons.platform
import dev.sasikanth.rss.reader.share.LocalShareHandler
import dev.sasikanth.rss.reader.share.ShareResult
import dev.sasikanth.rss.reader.ui.AppTheme
import dev.sasikanth.rss.reader.ui.edgeToEdgeBottomFade
import dev.sasikanth.rss.reader.utils.LocalBlockImage
import dev.sasikanth.rss.reader.utils.formatRelativeTime
import dev.sasikanth.rss.reader.utils.onPointerContextMenu
import dev.sasikanth.rss.reader.utils.toClipEntry
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import twine.shared.generated.resources.Res
import twine.shared.generated.resources.buttonGoBack
import twine.shared.generated.resources.edit
import twine.shared.generated.resources.highlightCopied
import twine.shared.generated.resources.highlightCopyQuote
import twine.shared.generated.resources.highlightDelete
import twine.shared.generated.resources.highlightDeleted
import twine.shared.generated.resources.highlightsDeleteForArticle
import twine.shared.generated.resources.highlightsDeletedForArticle
import twine.shared.generated.resources.highlightsExport
import twine.shared.generated.resources.highlightsExportCopied
import twine.shared.generated.resources.highlightsExportCopyMarkdown
import twine.shared.generated.resources.highlightsExportFailed
import twine.shared.generated.resources.highlightsExportSaveFile
import twine.shared.generated.resources.highlightsExportSuccess
import twine.shared.generated.resources.highlightsPlaceholder
import twine.shared.generated.resources.highlightsTitle
import twine.shared.generated.resources.moreMenuOptions
import twine.shared.generated.resources.share
import twine.shared.generated.resources.undo

@Composable
internal fun HighlightsScreen(
  highlightsViewModel: HighlightsViewModel,
  goBack: () -> Unit,
  openHighlightPost: (postIndex: Int, post: ResolvedPost, highlightId: String?) -> Unit,
  modifier: Modifier = Modifier,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  onHighlightsAvailabilityChanged: (PaneContentAvailability) -> Unit = {},
  onAutoSelectFirstPost: (Int, ResolvedPost) -> Unit = { _, _ -> },
  canAutoSelectFirstPost: Boolean = false,
) {
  val state by highlightsViewModel.state.collectAsStateWithLifecycle()
  val activeReaderPostId by highlightsViewModel.activeReaderPostId.collectAsStateWithLifecycle()
  val snackbarHostState = LocalSnackbarHostState.current
  val exportSuccessLabel = stringResource(Res.string.highlightsExportSuccess)
  val exportFailedLabel = stringResource(Res.string.highlightsExportFailed)
  val highlightDeletedLabel = stringResource(Res.string.highlightDeleted)
  val highlightsDeletedForArticleLabel = stringResource(Res.string.highlightsDeletedForArticle)
  val undoLabel = stringResource(Res.string.undo)

  LaunchedEffect(highlightsViewModel, snackbarHostState) {
    var undoSnackbarJob: Job? = null
    highlightsViewModel.effects.collect { effect ->
      when (effect) {
        HighlightsEffect.ExportSucceeded -> snackbarHostState.showSnackbar(exportSuccessLabel)
        HighlightsEffect.ExportFailed -> snackbarHostState.showSnackbar(exportFailedLabel)
        is HighlightsEffect.ShowDeleteHighlightUndo -> {
          val activeSnackbar = snackbarHostState.currentSnackbarData
          if (activeSnackbar != null) {
            activeSnackbar.dismiss()
          } else {
            undoSnackbarJob?.cancel()
          }
          undoSnackbarJob = launch {
            val result =
              snackbarHostState.showSnackbar(
                message = highlightDeletedLabel,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
              )
            if (result == SnackbarResult.ActionPerformed) {
              highlightsViewModel.dispatch(HighlightsEvent.UndoDeleteHighlight(effect.highlight))
            }
          }
        }
        is HighlightsEffect.ShowDeletePostAnnotationsUndo -> {
          val activeSnackbar = snackbarHostState.currentSnackbarData
          if (activeSnackbar != null) {
            activeSnackbar.dismiss()
          } else {
            undoSnackbarJob?.cancel()
          }
          undoSnackbarJob = launch {
            val result =
              snackbarHostState.showSnackbar(
                message = highlightsDeletedForArticleLabel,
                actionLabel = undoLabel,
                duration = SnackbarDuration.Short,
              )
            if (result == SnackbarResult.ActionPerformed) {
              highlightsViewModel.dispatch(
                HighlightsEvent.UndoDeletePostAnnotations(effect.highlights, effect.postNote)
              )
            }
          }
        }
      }
    }
  }

  HighlightsContent(
    state = state,
    dispatch = highlightsViewModel::dispatch,
    formatPostMarkdown = highlightsViewModel::formatPostMarkdown,
    goBack = goBack,
    openHighlightPost = openHighlightPost,
    modifier = modifier,
    activeReaderPostId = activeReaderPostId,
    useMenuIcon = useMenuIcon,
    isDrawerOpen = isDrawerOpen,
    onHighlightsAvailabilityChanged = onHighlightsAvailabilityChanged,
    onAutoSelectFirstPost = onAutoSelectFirstPost,
    canAutoSelectFirstPost = canAutoSelectFirstPost,
  )
}

@Composable
private fun HighlightsContent(
  state: HighlightsState,
  dispatch: (HighlightsEvent) -> Unit,
  formatPostMarkdown: suspend (String, MarkdownExportFormat) -> String?,
  goBack: () -> Unit,
  openHighlightPost: (postIndex: Int, post: ResolvedPost, highlightId: String?) -> Unit,
  modifier: Modifier = Modifier,
  activeReaderPostId: String? = null,
  useMenuIcon: Boolean = false,
  isDrawerOpen: Boolean = false,
  onHighlightsAvailabilityChanged: (PaneContentAvailability) -> Unit = {},
  onAutoSelectFirstPost: (Int, ResolvedPost) -> Unit = { _, _ -> },
  canAutoSelectFirstPost: Boolean = false,
) {
  val listState = rememberLazyListState()
  val coroutineScope = rememberCoroutineScope()
  val clipboard = LocalClipboard.current
  val shareHandler = LocalShareHandler.current
  val snackbarHostState = LocalSnackbarHostState.current
  val exportCopiedLabel = stringResource(Res.string.highlightsExportCopied)
  val highlightCopiedLabel = stringResource(Res.string.highlightCopied)
  val colorScheme = AppTheme.colorScheme
  val isDarkTheme = AppTheme.isDark
  val blockImages = LocalBlockImage.current
  val currentOnHighlightsAvailabilityChanged by
    rememberUpdatedState(onHighlightsAvailabilityChanged)
  val currentOnAutoSelectFirstPost by rememberUpdatedState(onAutoSelectFirstPost)
  var showExportSheet by remember { mutableStateOf(false) }
  var editingHighlight by remember { mutableStateOf<PostHighlight?>(null) }

  val availability =
    when {
      state.annotatedPosts.isNotEmpty() -> PaneContentAvailability.HasPosts
      state.hasLoaded -> PaneContentAvailability.Empty
      else -> PaneContentAvailability.Loading
    }
  LaunchedEffect(availability) { currentOnHighlightsAvailabilityChanged(availability) }

  LaunchedEffect(canAutoSelectFirstPost, state.annotatedPosts) {
    if (!canAutoSelectFirstPost) return@LaunchedEffect
    val firstPost = state.annotatedPosts.firstOrNull()?.post ?: return@LaunchedEffect
    currentOnAutoSelectFirstPost(0, firstPost)
  }

  if (showExportSheet) {
    AnnotationsExportSheet(
      selectedFormat = state.exportFormat,
      onFormatChange = { dispatch(HighlightsEvent.UpdateExportFormat(it)) },
      onExport = { format, asZip ->
        dispatch(HighlightsEvent.ExportAllHighlights(format = format, asZip = asZip))
      },
      onDismiss = { showExportSheet = false },
    )
  }

  val currentEditingHighlight = editingHighlight
  if (currentEditingHighlight != null) {
    ReaderHighlightEditorSheet(
      highlight = currentEditingHighlight,
      isDarkTheme = isDarkTheme,
      autoFocusNote = false,
      onColorChange = { newColor ->
        dispatch(HighlightsEvent.UpdateHighlightColor(currentEditingHighlight.id, newColor))
        editingHighlight = currentEditingHighlight.copy(color = newColor)
      },
      onSaveNote = { newNote ->
        dispatch(
          HighlightsEvent.UpdateHighlightNote(
            id = currentEditingHighlight.id,
            postId = currentEditingHighlight.postId,
            note = newNote,
          )
        )
      },
      onCopyQuote = { quote ->
        coroutineScope.launch {
          clipboard.setClipEntry(quote.toClipEntry())
          snackbarHostState.showSnackbar(highlightCopiedLabel)
        }
      },
      onDelete = {
        dispatch(HighlightsEvent.DeleteHighlight(currentEditingHighlight))
        editingHighlight = null
      },
      onDismiss = { editingHighlight = null },
    )
  }

  Scaffold(
    modifier = modifier,
    topBar = {
      SimpleTopAppBar(
        title = stringResource(Res.string.highlightsTitle),
        onBackClick = goBack,
        navigationIcon =
          when {
            !useMenuIcon -> TwineIcons.ArrowBack
            isDrawerOpen -> TwineIcons.MenuOpen
            else -> TwineIcons.Menu
          },
        navigationIconLabel =
          stringResource(if (useMenuIcon) Res.string.moreMenuOptions else Res.string.buttonGoBack),
        actions = {
          if (state.annotatedPosts.isNotEmpty()) {
            CircularIconButton(
              modifier = Modifier.padding(end = 12.dp),
              icon = TwineIcons.Share,
              label = stringResource(Res.string.highlightsExport),
              onClick = { showExportSheet = true },
            )
          }
        },
      )
    },
    content = { padding ->
      if (state.annotatedPosts.isNotEmpty()) {
        val scrollbarHoverState = rememberScrollbarHoverState()
        Box(
          modifier =
            Modifier.fillMaxSize()
              .padding(top = padding.calculateTopPadding())
              .trackScrollbarHover(scrollbarHoverState)
        ) {
          LazyColumn(
            modifier = Modifier.fillMaxSize().edgeToEdgeBottomFade(scrollableState = listState),
            contentPadding =
              PaddingValues(
                end = DesktopScrollbarContentEndPadding,
                bottom = padding.calculateBottomPadding() + 80.dp,
              ),
            state = listState,
          ) {
            itemsIndexed(
              items = state.annotatedPosts,
              key = { _, item -> item.post.id },
              contentType = { _, _ -> "AnnotatedPostItem" },
            ) { index, annotatedPost ->
              AnnotatedPostItem(
                annotatedPost = annotatedPost,
                isDarkTheme = isDarkTheme,
                blockImages = blockImages,
                onOpenPost = { openHighlightPost(index, annotatedPost.post, null) },
                onOpenHighlight = { highlightId ->
                  openHighlightPost(index, annotatedPost.post, highlightId)
                },
                onEditHighlight = { highlight -> editingHighlight = highlight },
                onCopyHighlightQuote = { quote ->
                  coroutineScope.launch {
                    clipboard.setClipEntry(quote.toClipEntry())
                    snackbarHostState.showSnackbar(highlightCopiedLabel)
                  }
                },
                onDeleteHighlight = { highlight ->
                  dispatch(HighlightsEvent.DeleteHighlight(highlight))
                },
                onDeletePostAnnotations = {
                  dispatch(HighlightsEvent.DeletePostAnnotations(annotatedPost))
                },
                onCopyMarkdown = {
                  coroutineScope.launch {
                    val md = formatPostMarkdown(annotatedPost.post.id, state.exportFormat)
                    if (md != null) {
                      clipboard.setClipEntry(md.toClipEntry())
                      snackbarHostState.showSnackbar(exportCopiedLabel)
                    }
                  }
                },
                onSaveMarkdown = {
                  dispatch(
                    HighlightsEvent.ExportPostHighlights(
                      postId = annotatedPost.post.id,
                      format = state.exportFormat,
                    )
                  )
                },
                onShareMarkdown = {
                  coroutineScope.launch {
                    val md = formatPostMarkdown(annotatedPost.post.id, state.exportFormat)
                    if (md != null && shareHandler.share(md) == ShareResult.CopiedToClipboard) {
                      snackbarHostState.showSnackbar(exportCopiedLabel)
                    }
                  }
                },
              )
              if (index < state.annotatedPosts.lastIndex) {
                HorizontalDivider(
                  modifier = Modifier.padding(horizontal = 24.dp),
                  color = colorScheme.outlineVariant,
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
                .padding(top = 4.dp, bottom = padding.calculateBottomPadding() + 8.dp, end = 3.dp),
          )
        }
      } else {
        Box(
          modifier =
            Modifier.fillMaxSize()
              .padding(
                top = padding.calculateTopPadding(),
                bottom = padding.calculateBottomPadding(),
              ),
          contentAlignment = Alignment.Center,
        ) {
          Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(
              imageVector = TwineIcons.Notes,
              contentDescription = null,
              modifier = Modifier.size(80.dp),
              tint = colorScheme.onSurface,
            )

            Spacer(Modifier.requiredHeight(16.dp))

            Text(
              text = stringResource(Res.string.highlightsPlaceholder),
              style = MaterialTheme.typography.labelLarge,
              color = colorScheme.onSurfaceVariant,
            )
          }
        }
      }
    },
    containerColor = Color.Transparent,
    contentColor = Color.Unspecified,
  )
}

@Composable
private fun AnnotatedPostItem(
  annotatedPost: AnnotatedPost,
  isDarkTheme: Boolean,
  blockImages: Boolean,
  onOpenPost: () -> Unit,
  onOpenHighlight: (String) -> Unit,
  onEditHighlight: (PostHighlight) -> Unit,
  onCopyHighlightQuote: (String) -> Unit,
  onDeleteHighlight: (PostHighlight) -> Unit,
  onDeletePostAnnotations: () -> Unit,
  onCopyMarkdown: () -> Unit,
  onSaveMarkdown: () -> Unit,
  onShareMarkdown: () -> Unit,
) {
  val colorScheme = AppTheme.colorScheme
  val density = LocalDensity.current
  val post = annotatedPost.post
  var showMenu by remember { mutableStateOf(false) }

  Column(modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
    Row(
      modifier =
        Modifier.fillMaxWidth()
          .clickable(onClick = onOpenPost)
          .padding(start = 24.dp, end = 12.dp, top = 4.dp, bottom = 8.dp),
      verticalAlignment = Alignment.Top,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          if (!blockImages) {
            FeedIcon(
              icon = post.feedIcon,
              homepageLink = post.feedHomepageLink,
              showFeedFavIcon = post.showFeedFavIcon,
              contentDescription = null,
              modifier = Modifier.size(16.dp),
            )
          }
          Text(
            text = post.feedName,
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
          )
          Text(
            text = "·",
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
          )
          Text(
            text = post.date.formatRelativeTime(),
            style = MaterialTheme.typography.labelMedium,
            color = colorScheme.onSurfaceVariant,
            maxLines = 1,
          )
        }

        Text(
          text = post.title.ifBlank { post.description },
          style = MaterialTheme.typography.titleMedium,
          color = colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
      }

      Box {
        IconButton(
          icon = TwineIcons.MoreHorizFilled,
          contentDescription = stringResource(Res.string.moreMenuOptions),
          onClick = { showMenu = true },
        )

        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
          DropdownMenuItem(
            text = stringResource(Res.string.highlightsExportCopyMarkdown),
            leadingIcon = TwineIcons.Copy,
            onClick = {
              showMenu = false
              onCopyMarkdown()
            },
          )
          DropdownMenuItem(
            text = stringResource(Res.string.highlightsExportSaveFile),
            leadingIcon = TwineIcons.Download,
            onClick = {
              showMenu = false
              onSaveMarkdown()
            },
          )
          if (platform !is Platform.Desktop) {
            DropdownMenuItem(
              text = stringResource(Res.string.share),
              leadingIcon = TwineIcons.Share,
              onClick = {
                showMenu = false
                onShareMarkdown()
              },
            )
          }
          DropdownMenuDivider()
          DropdownMenuItem(
            text = stringResource(Res.string.highlightsDeleteForArticle),
            leadingIcon = TwineIcons.DeleteOutline,
            onClick = {
              showMenu = false
              onDeletePostAnnotations()
            },
          )
        }
      }
    }

    val postNote = annotatedPost.postNote?.note?.trim()
    if (!postNote.isNullOrEmpty()) {
      Text(
        text = postNote,
        style = MaterialTheme.typography.bodyMedium,
        color = colorScheme.onSurfaceVariant,
        maxLines = 3,
        overflow = TextOverflow.Ellipsis,
        modifier =
          Modifier.fillMaxWidth()
            .clickable(onClick = onOpenPost)
            .padding(horizontal = 24.dp, vertical = 6.dp),
      )
    }

    annotatedPost.highlights.forEach { highlight ->
      var showHighlightMenu by remember(highlight.id) { mutableStateOf(false) }
      var contextMenuOffset by remember(highlight.id) { mutableStateOf<Offset?>(null) }

      Box(modifier = Modifier.fillMaxWidth()) {
        Column(
          modifier =
            Modifier.fillMaxWidth()
              .combinedClickable(
                onClick = { onOpenHighlight(highlight.id) },
                onLongClick = {
                  contextMenuOffset = null
                  showHighlightMenu = true
                },
              )
              .onPointerContextMenu { offset ->
                contextMenuOffset = offset
                showHighlightMenu = true
              }
              .padding(horizontal = 24.dp, vertical = 8.dp),
          verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
          val tintedQuote =
            remember(highlight.exactText, highlight.color, isDarkTheme) {
              buildAnnotatedString {
                withStyle(SpanStyle(background = highlight.color.fillColor(isDarkTheme))) {
                  append(highlight.exactText)
                }
              }
            }
          Text(
            text = tintedQuote,
            style = MaterialTheme.typography.bodyMedium,
            color = colorScheme.onSurface,
            maxLines = 4,
            overflow = TextOverflow.Ellipsis,
          )
          val note = highlight.note?.trim()
          if (!note.isNullOrEmpty()) {
            Text(
              text = note,
              style = MaterialTheme.typography.bodySmall,
              color = colorScheme.onSurfaceVariant,
              maxLines = 3,
              overflow = TextOverflow.Ellipsis,
            )
          }
        }

        val menuOffset =
          contextMenuOffset?.let { offset ->
            with(density) { DpOffset(offset.x.toDp(), offset.y.toDp()) }
          } ?: DpOffset(x = 24.dp, y = 0.dp)

        DropdownMenu(
          expanded = showHighlightMenu,
          onDismissRequest = { showHighlightMenu = false },
          offset = menuOffset,
        ) {
          DropdownMenuItem(
            text = stringResource(Res.string.edit),
            leadingIcon = TwineIcons.Edit,
            onClick = {
              showHighlightMenu = false
              onEditHighlight(highlight)
            },
          )
          DropdownMenuItem(
            text = stringResource(Res.string.highlightCopyQuote),
            leadingIcon = TwineIcons.Copy,
            onClick = {
              showHighlightMenu = false
              onCopyHighlightQuote(highlight.exactText)
            },
          )
          DropdownMenuDivider()
          DropdownMenuItem(
            text = stringResource(Res.string.highlightDelete),
            leadingIcon = TwineIcons.DeleteOutline,
            onClick = {
              showHighlightMenu = false
              onDeleteHighlight(highlight)
            },
          )
        }
      }
    }

    Spacer(Modifier.height(4.dp))
  }
}

@Preview(locale = "en")
@Composable
private fun HighlightsPreview() {
  AppTheme {
    HighlightsContent(
      state = HighlightsState.DEFAULT,
      dispatch = {},
      formatPostMarkdown = { _, _ -> null },
      goBack = {},
      openHighlightPost = { _, _, _ -> },
    )
  }
}
