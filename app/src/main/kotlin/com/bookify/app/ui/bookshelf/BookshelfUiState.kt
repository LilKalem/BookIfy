package com.bookify.app.ui.bookshelf

import com.bookify.app.data.db.BookRecord
import com.bookify.app.data.db.ReadingStatus
import com.bookify.app.data.pdf.PdfOpenError

enum class BookshelfSortOrder {
  LAST_READ,
  RECENTLY_ADDED,
  TITLE_ASC,
  PROGRESS_DESC,
}

sealed interface BookshelfMessage {
  data object DuplicateOpened : BookshelfMessage

  data object RelinkSuccess : BookshelfMessage

  data object DeleteSuccess : BookshelfMessage

  data class PdfError(val error: PdfOpenError) : BookshelfMessage

  data class GenericError(val detail: String) : BookshelfMessage
}

sealed interface BookshelfUiState {
  data object Loading : BookshelfUiState

  data object Empty : BookshelfUiState

  data class Content(
    val recentBook: BookRecord?,
    val books: List<BookRecord>,
    val allBooksCount: Int,
    val searchQuery: String,
    val missingBookIds: Set<Long>,
    val isImporting: Boolean,
    val selectedStatusFilter: ReadingStatus? = null,
    val sortOrder: BookshelfSortOrder = BookshelfSortOrder.LAST_READ,
    val statusCounts: Map<ReadingStatus, Int> = emptyMap(),
  ) : BookshelfUiState

  data class Error(val message: String) : BookshelfUiState
}
