package com.bookify.app.ui.bookshelf

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bookify.app.R
import com.bookify.app.data.db.BookRecord
import com.bookify.app.data.db.ReadingStatus
import com.bookify.app.data.settings.AppThemeMode
import com.bookify.app.ui.theme.BookIfyTheme
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun BookshelfScreen(
  uiState: BookshelfUiState,
  onAddPdfClick: () -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onOpenBookClick: (Long) -> Unit,
  onRelinkBookClick: (Long) -> Unit,
  onDeleteBookConfirmed: (Long) -> Unit,
  onRetryClick: () -> Unit,
  modifier: Modifier = Modifier,
  onStatusFilterSelected: (ReadingStatus?) -> Unit = {},
  onSortOrderSelected: (BookshelfSortOrder) -> Unit = {},
  onUpdateReadingStatus: (Long, ReadingStatus) -> Unit = { _, _ -> },
) {
  var bookPendingDeletion by remember { mutableStateOf<BookRecord?>(null) }

  Box(modifier = modifier.fillMaxSize().statusBarsPadding()) {
    when (uiState) {
      BookshelfUiState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
        }
      }
      is BookshelfUiState.Error -> {
        BookshelfErrorState(
          message = uiState.message,
          onRetryClick = onRetryClick,
        )
      }
      BookshelfUiState.Empty -> {
        BookshelfEmptyState(onAddPdfClick = onAddPdfClick)
      }
      is BookshelfUiState.Content -> {
        BookshelfContent(
          state = uiState,
          onAddPdfClick = onAddPdfClick,
          onSearchQueryChanged = onSearchQueryChanged,
          onOpenBookClick = onOpenBookClick,
          onRelinkBookClick = onRelinkBookClick,
          onRequestDelete = { bookPendingDeletion = it },
          onStatusFilterSelected = onStatusFilterSelected,
          onSortOrderSelected = onSortOrderSelected,
          onUpdateReadingStatus = onUpdateReadingStatus,
        )
      }
    }

    if (uiState is BookshelfUiState.Content && uiState.isImporting) {
      Surface(
        modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 6.dp,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
          CircularProgressIndicator(
            modifier = Modifier.size(18.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.primary,
          )
          Text(
            text = stringResource(R.string.bookshelf_importing),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
          )
        }
      }
    }
  }

  bookPendingDeletion?.let { target ->
    AlertDialog(
      onDismissRequest = { bookPendingDeletion = null },
      containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
      title = {
        Text(
          text = stringResource(R.string.bookshelf_delete_title),
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
        )
      },
      text = {
        Text(
          text = stringResource(R.string.bookshelf_delete_message, target.title),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
      },
      confirmButton = {
        TextButton(
          onClick = {
            onDeleteBookConfirmed(target.id)
            bookPendingDeletion = null
          },
        ) {
          Text(
            text = stringResource(R.string.action_delete),
            color = MaterialTheme.colorScheme.error,
            style = MaterialTheme.typography.labelLarge,
          )
        }
      },
      dismissButton = {
        TextButton(onClick = { bookPendingDeletion = null }) {
          Text(
            text = stringResource(R.string.action_cancel),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.labelLarge,
          )
        }
      },
    )
  }
}

@Composable
private fun BookshelfContent(
  state: BookshelfUiState.Content,
  onAddPdfClick: () -> Unit,
  onSearchQueryChanged: (String) -> Unit,
  onOpenBookClick: (Long) -> Unit,
  onRelinkBookClick: (Long) -> Unit,
  onRequestDelete: (BookRecord) -> Unit,
  onStatusFilterSelected: (ReadingStatus?) -> Unit,
  onSortOrderSelected: (BookshelfSortOrder) -> Unit,
  onUpdateReadingStatus: (Long, ReadingStatus) -> Unit,
) {
  var showSortMenu by remember { mutableStateOf(false) }

  LazyVerticalGrid(
    columns = GridCells.Adaptive(minSize = 152.dp),
    modifier = Modifier.fillMaxSize(),
    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 24.dp),
    horizontalArrangement = Arrangement.spacedBy(12.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
  ) {
    item(span = { GridItemSpan(maxLineSpan) }) {
      Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.SpaceBetween,
        ) {
          Text(
            text = stringResource(R.string.bookshelf_title),
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
          )

          if (state.allBooksCount > 1) {
            Box {
              Surface(
                modifier = Modifier.clip(MaterialTheme.shapes.small).clickable { showSortMenu = true },
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
              ) {
                Row(
                  modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                  verticalAlignment = Alignment.CenterVertically,
                  horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                  Icon(
                    painter = painterResource(R.drawable.ic_sort),
                    contentDescription = stringResource(R.string.bookshelf_sort_cd),
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp),
                  )
                  Text(
                    text = sortOrderLabel(state.sortOrder),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                  )
                }
              }

              DropdownMenu(
                expanded = showSortMenu,
                onDismissRequest = { showSortMenu = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              ) {
                BookshelfSortOrder.entries.forEach { order ->
                  DropdownMenuItem(
                    text = {
                      Text(
                        text = sortOrderLabel(order),
                        style = MaterialTheme.typography.labelLarge,
                        color =
                          if (order == state.sortOrder) {
                            MaterialTheme.colorScheme.primary
                          } else {
                            MaterialTheme.colorScheme.onSurface
                          },
                      )
                    },
                    onClick = {
                      showSortMenu = false
                      onSortOrderSelected(order)
                    },
                  )
                }
              }
            }
          }
        }

        if (state.allBooksCount > 0) {
          OutlinedTextField(
            value = state.searchQuery,
            onValueChange = onSearchQueryChanged,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = MaterialTheme.shapes.medium,
            textStyle = MaterialTheme.typography.bodyMedium,
            placeholder = {
              Text(
                text = stringResource(R.string.bookshelf_search_hint),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            },
            leadingIcon = {
              Icon(
                painter = painterResource(R.drawable.ic_search),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
              )
            },
            trailingIcon = {
              if (state.searchQuery.isNotEmpty()) {
                IconButton(onClick = { onSearchQueryChanged("") }) {
                  Icon(
                    painter = painterResource(R.drawable.ic_close),
                    contentDescription = stringResource(R.string.action_close),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  )
                }
              }
            },
            colors =
              OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
              ),
          )
        }

        Button(
          onClick = onAddPdfClick,
          modifier = Modifier.fillMaxWidth().heightIn(min = 42.dp),
          shape = MaterialTheme.shapes.medium,
          colors =
            ButtonDefaults.buttonColors(
              containerColor = MaterialTheme.colorScheme.primaryContainer,
              contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ),
          contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
        ) {
          Icon(
            painter = painterResource(R.drawable.ic_add),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = stringResource(R.string.bookshelf_add_pdf),
            style = MaterialTheme.typography.labelLarge,
          )
        }

        if (state.allBooksCount > 0) {
          LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            item {
              val selected = state.selectedStatusFilter == null
              FilterChip(
                selected = selected,
                onClick = { onStatusFilterSelected(null) },
                modifier = Modifier.heightIn(min = 36.dp),
                shape = MaterialTheme.shapes.small,
                label = {
                  Text(
                    text = "${stringResource(R.string.bookshelf_filter_all)} (${state.allBooksCount})",
                    style = MaterialTheme.typography.labelMedium,
                  )
                },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
                border =
                  FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    selectedBorderColor = MaterialTheme.colorScheme.primary,
                  ),
              )
            }
            items(ReadingStatus.entries) { status ->
              val selected = state.selectedStatusFilter == status
              val count = state.statusCounts[status] ?: 0
              val label =
                if (count > 0) "${readingStatusLabel(status)} ($count)" else readingStatusLabel(status)
              FilterChip(
                selected = selected,
                onClick = { onStatusFilterSelected(if (selected) null else status) },
                modifier = Modifier.heightIn(min = 36.dp),
                shape = MaterialTheme.shapes.small,
                label = {
                  Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                  )
                },
                colors =
                  FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  ),
                border =
                  FilterChipDefaults.filterChipBorder(
                    enabled = true,
                    selected = selected,
                    borderColor = MaterialTheme.colorScheme.outlineVariant,
                    selectedBorderColor = MaterialTheme.colorScheme.primary,
                  ),
              )
            }
          }
        }
      }
    }

    if (state.searchQuery.isBlank() && state.selectedStatusFilter == null && state.recentBook != null) {
      item(span = { GridItemSpan(maxLineSpan) }) {
        ContinueReadingHeroCard(
          book = state.recentBook,
          onClick = { onOpenBookClick(state.recentBook.id) },
        )
      }
    }

    if (state.books.isEmpty() && state.searchQuery.isNotBlank()) {
      item(span = { GridItemSpan(maxLineSpan) }) {
        Text(
          text = stringResource(R.string.bookshelf_empty_search, state.searchQuery.trim()),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          textAlign = TextAlign.Center,
          modifier = Modifier.fillMaxWidth().padding(vertical = 40.dp),
        )
      }
    } else if (state.books.isEmpty() && state.selectedStatusFilter != null) {
      item(span = { GridItemSpan(maxLineSpan) }) {
        Column(
          modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
          horizontalAlignment = Alignment.CenterHorizontally,
          verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
          Text(
            text =
              stringResource(
                R.string.bookshelf_empty_filter,
                readingStatusLabel(state.selectedStatusFilter),
              ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
          )
          OutlinedButton(onClick = { onStatusFilterSelected(null) }) {
            Text(
              text = stringResource(R.string.bookshelf_filter_reset),
              style = MaterialTheme.typography.labelLarge,
            )
          }
        }
      }
    } else {
      items(items = state.books, key = { it.id }) { book ->
        val isMissing = book.id in state.missingBookIds
        BookShelfCard(
          book = book,
          isMissing = isMissing,
          onOpenClick = { onOpenBookClick(book.id) },
          onRelinkClick = { onRelinkBookClick(book.id) },
          onDeleteClick = { onRequestDelete(book) },
          onStatusSelected = { nextStatus -> onUpdateReadingStatus(book.id, nextStatus) },
        )
      }
    }
  }
}

@Composable
private fun ContinueReadingHeroCard(
  book: BookRecord,
  onClick: () -> Unit,
) {
  Surface(
    modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(onClick = onClick),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainer,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(12.dp),
      horizontalArrangement = Arrangement.spacedBy(12.dp),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      BookCoverThumb(
        coverPath = book.coverPath,
        title = book.title,
        modifier = Modifier.width(66.dp).aspectRatio(0.707f),
      )

      Column(
        modifier = Modifier.weight(1f),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        Text(
          text = stringResource(R.string.bookshelf_continue_reading),
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.primary,
        )
        Text(
          text = book.title,
          style = MaterialTheme.typography.headlineSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )
        LinearProgressIndicator(
          progress = { book.progressFraction },
          modifier = Modifier.fillMaxWidth().height(5.dp).clip(MaterialTheme.shapes.extraSmall),
          color = MaterialTheme.colorScheme.primary,
          trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        )
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(
            text =
              stringResource(
                R.string.bookshelf_page_progress,
                book.safeLastPageIndex + 1,
                book.pageCount.coerceAtLeast(1),
              ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
          Button(
            onClick = onClick,
            modifier = Modifier.heightIn(min = 36.dp),
            shape = MaterialTheme.shapes.small,
            colors =
              ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
              ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
          ) {
            Text(
              text = stringResource(R.string.bookshelf_continue_cta),
              style = MaterialTheme.typography.labelMedium,
            )
          }
        }
      }
    }
  }
}

@Composable
private fun BookShelfCard(
  book: BookRecord,
  isMissing: Boolean,
  onOpenClick: () -> Unit,
  onRelinkClick: () -> Unit,
  onDeleteClick: () -> Unit,
  onStatusSelected: (ReadingStatus) -> Unit,
) {
  var showStatusMenu by remember { mutableStateOf(false) }
  Surface(
    modifier =
      Modifier.fillMaxWidth()
        .clip(MaterialTheme.shapes.large)
        .clickable(onClick = if (isMissing) onRelinkClick else onOpenClick),
    shape = MaterialTheme.shapes.large,
    color = MaterialTheme.colorScheme.surfaceContainerLow,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Column {
      Box(modifier = Modifier.fillMaxWidth().aspectRatio(0.75f)) {
        BookCoverThumb(
          coverPath = book.coverPath,
          title = book.title,
          modifier = Modifier.fillMaxSize(),
        )

        IconButton(
          onClick = onDeleteClick,
          modifier =
            Modifier.align(Alignment.TopEnd)
              .padding(4.dp)
              .size(38.dp),
        ) {
          Surface(
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.84f),
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_delete),
              contentDescription = stringResource(R.string.bookshelf_delete_cd, book.title),
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.padding(5.dp).size(16.dp),
            )
          }
        }

        if (isMissing) {
          Surface(
            modifier = Modifier.align(Alignment.BottomStart).padding(8.dp),
            shape = MaterialTheme.shapes.small,
            color = MaterialTheme.colorScheme.errorContainer,
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_warning),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = stringResource(R.string.bookshelf_missing_file),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
              )
            }
          }
        }
      }

      Column(
        modifier = Modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
      ) {
        Text(
          text = book.title,
          style = MaterialTheme.typography.titleSmall,
          color = MaterialTheme.colorScheme.onSurface,
          maxLines = 2,
          overflow = TextOverflow.Ellipsis,
        )

        if (isMissing) {
          OutlinedButton(
            onClick = onRelinkClick,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_link),
              contentDescription = null,
              modifier = Modifier.size(16.dp),
              tint = MaterialTheme.colorScheme.secondary,
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = stringResource(R.string.bookshelf_relink_file),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.secondary,
            )
          }
        } else {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Text(
              text =
                stringResource(
                  R.string.bookshelf_page_progress,
                  book.safeLastPageIndex + 1,
                  book.pageCount.coerceAtLeast(1),
                ),
              style = MaterialTheme.typography.labelMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Box {
              val (bgColor, fgColor) =
                when (book.readingStatus) {
                  ReadingStatus.TO_READ ->
                    MaterialTheme.colorScheme.secondaryContainer to
                      MaterialTheme.colorScheme.onSecondaryContainer
                  ReadingStatus.READING ->
                    MaterialTheme.colorScheme.primaryContainer to
                      MaterialTheme.colorScheme.onPrimaryContainer
                  ReadingStatus.FINISHED ->
                    MaterialTheme.colorScheme.tertiaryContainer to
                      MaterialTheme.colorScheme.onTertiaryContainer
                }
              Surface(
                modifier =
                  Modifier.clip(MaterialTheme.shapes.extraSmall)
                    .clickable { showStatusMenu = true },
                shape = MaterialTheme.shapes.extraSmall,
                color = bgColor,
              ) {
                Text(
                  text = readingStatusLabel(book.readingStatus),
                  style = MaterialTheme.typography.labelSmall,
                  color = fgColor,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp),
                )
              }

              DropdownMenu(
                expanded = showStatusMenu,
                onDismissRequest = { showStatusMenu = false },
                containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
              ) {
                ReadingStatus.entries.forEach { option ->
                  DropdownMenuItem(
                    text = {
                      Text(
                        text = readingStatusLabel(option),
                        style = MaterialTheme.typography.labelLarge,
                        color =
                          if (option == book.readingStatus) {
                            MaterialTheme.colorScheme.primary
                          } else {
                            MaterialTheme.colorScheme.onSurface
                          },
                      )
                    },
                    onClick = {
                      showStatusMenu = false
                      onStatusSelected(option)
                    },
                  )
                }
              }
            }
          }
        }
      }
    }
  }
}

@Composable
private fun readingStatusLabel(status: ReadingStatus): String =
  when (status) {
    ReadingStatus.TO_READ -> stringResource(R.string.bookshelf_status_to_read)
    ReadingStatus.READING -> stringResource(R.string.bookshelf_status_reading)
    ReadingStatus.FINISHED -> stringResource(R.string.bookshelf_status_finished)
  }

@Composable
private fun sortOrderLabel(order: BookshelfSortOrder): String =
  when (order) {
    BookshelfSortOrder.LAST_READ -> stringResource(R.string.bookshelf_sort_last_read)
    BookshelfSortOrder.RECENTLY_ADDED -> stringResource(R.string.bookshelf_sort_recently_added)
    BookshelfSortOrder.TITLE_ASC -> stringResource(R.string.bookshelf_sort_title)
    BookshelfSortOrder.PROGRESS_DESC -> stringResource(R.string.bookshelf_sort_progress)
  }

@Composable
private fun BookCoverThumb(
  coverPath: String?,
  title: String,
  modifier: Modifier = Modifier,
) {
  val coverBitmap by
    produceState<ImageBitmap?>(initialValue = null, key1 = coverPath) {
      value =
        if (coverPath.isNullOrBlank()) {
          null
        } else {
          withContext(Dispatchers.IO) {
            runCatching {
              val file = File(coverPath)
              if (file.exists()) {
                BitmapFactory.decodeFile(file.absolutePath)?.asImageBitmap()
              } else {
                null
              }
            }.getOrNull()
          }
        }
    }

  Box(
    modifier =
      modifier
        .clip(MaterialTheme.shapes.small)
        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
  ) {
    if (coverBitmap != null) {
      Image(
        bitmap = coverBitmap!!,
        contentDescription = title,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize(),
      )
    } else {
      Box(
        modifier = Modifier.fillMaxSize().padding(10.dp),
        contentAlignment = Alignment.Center,
      ) {
        Icon(
          painter = painterResource(R.drawable.ic_book_open),
          contentDescription = title,
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(32.dp),
        )
      }
    }
    // Subtle left spine crease simulating physical book binding
    Box(
      modifier =
        Modifier.width(10.dp)
          .fillMaxHeight()
          .background(
            Brush.horizontalGradient(
              colors =
                listOf(
                  Color.Black.copy(alpha = 0.32f),
                  Color.Black.copy(alpha = 0.08f),
                  Color.Transparent,
                ),
            ),
          ),
    )
  }
}

@Composable
private fun BookshelfEmptyState(onAddPdfClick: () -> Unit) {
  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Surface(
      shape = MaterialTheme.shapes.extraLarge,
      color = MaterialTheme.colorScheme.surfaceContainer,
      border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_book_open),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(22.dp).size(42.dp),
      )
    }
    Spacer(modifier = Modifier.height(20.dp))
    Text(
      text = stringResource(R.string.bookshelf_empty_title),
      style = MaterialTheme.typography.headlineMedium,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(10.dp))
    Text(
      text = stringResource(R.string.bookshelf_empty_subtitle),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(24.dp))
    Button(
      onClick = onAddPdfClick,
      shape = MaterialTheme.shapes.medium,
      colors =
        ButtonDefaults.buttonColors(
          containerColor = MaterialTheme.colorScheme.primaryContainer,
          contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
      contentPadding = PaddingValues(horizontal = 24.dp, vertical = 14.dp),
    ) {
      Icon(
        painter = painterResource(R.drawable.ic_add),
        contentDescription = null,
        modifier = Modifier.size(20.dp),
      )
      Spacer(modifier = Modifier.width(8.dp))
      Text(
        text = stringResource(R.string.bookshelf_add_first_pdf),
        style = MaterialTheme.typography.labelLarge,
      )
    }
  }
}

@Composable
private fun BookshelfErrorState(
  message: String,
  onRetryClick: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_warning),
      contentDescription = null,
      tint = MaterialTheme.colorScheme.error,
      modifier = Modifier.size(40.dp),
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(16.dp))
    OutlinedButton(onClick = onRetryClick) {
      Text(text = stringResource(R.string.action_retry))
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun BookshelfEmptyPreview() {
  BookIfyTheme(themeMode = AppThemeMode.DARK) {
    Surface(color = MaterialTheme.colorScheme.background) {
      BookshelfScreen(
        uiState = BookshelfUiState.Empty,
        onAddPdfClick = {},
        onSearchQueryChanged = {},
        onOpenBookClick = {},
        onRelinkBookClick = {},
        onDeleteBookConfirmed = {},
        onRetryClick = {},
      )
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun BookshelfContentPreview() {
  val sampleBooks =
    listOf(
      BookRecord(
        id = 1L,
        title = "Desain Interaksi & Ergonomi Membaca",
        uriString = "content://sample/1",
        pageCount = 218,
        lastPageIndex = 41,
        readingStatus = ReadingStatus.READING,
        coverPath = null,
        fileSizeBytes = 2_400_000L,
        addedAtMs = 1L,
        lastOpenedAtMs = 10L,
      ),
      BookRecord(
        id = 2L,
        title = "Catatan Arsitektur Kotlin Modern",
        uriString = "content://sample/2",
        pageCount = 140,
        lastPageIndex = 12,
        readingStatus = ReadingStatus.READING,
        coverPath = null,
        fileSizeBytes = 1_500_000L,
        addedAtMs = 2L,
        lastOpenedAtMs = 5L,
      ),
    )
  BookIfyTheme(themeMode = AppThemeMode.DARK) {
    Surface(color = MaterialTheme.colorScheme.background) {
      BookshelfScreen(
        uiState =
          BookshelfUiState.Content(
            recentBook = sampleBooks.first(),
            books = sampleBooks,
            allBooksCount = 2,
            searchQuery = "",
            missingBookIds = setOf(2L),
            isImporting = false,
          ),
        onAddPdfClick = {},
        onSearchQueryChanged = {},
        onOpenBookClick = {},
        onRelinkBookClick = {},
        onDeleteBookConfirmed = {},
        onRetryClick = {},
      )
    }
  }
}
