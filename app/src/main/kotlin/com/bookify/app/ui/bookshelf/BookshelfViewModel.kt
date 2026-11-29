package com.bookify.app.ui.bookshelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bookify.app.data.db.BookRecord
import com.bookify.app.data.db.BookRepository
import com.bookify.app.data.db.ReadingStatus
import com.bookify.app.data.pdf.PdfDocumentInspector
import com.bookify.app.data.pdf.PdfInspectResult
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BookshelfViewModel(
  private val bookRepository: BookRepository,
  private val pdfInspector: PdfDocumentInspector,
  private val clock: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

  private val searchQuery = MutableStateFlow("")
  private val missingBookIds = MutableStateFlow<Set<Long>>(emptySet())
  private val isImporting = MutableStateFlow(false)
  private val selectedStatusFilter = MutableStateFlow<ReadingStatus?>(null)
  private val sortOrder = MutableStateFlow(BookshelfSortOrder.LAST_READ)

  private val _pendingMessage = MutableStateFlow<BookshelfMessage?>(null)
  val pendingMessage: StateFlow<BookshelfMessage?> = _pendingMessage.asStateFlow()

  private val _openBookIdEvent = MutableStateFlow<Long?>(null)
  val openBookIdEvent: StateFlow<Long?> = _openBookIdEvent.asStateFlow()

  private var availabilityJob: Job? = null

  private val shelfFiltersFlow =
    combine(searchQuery, selectedStatusFilter, sortOrder) { query, status, sort ->
      Triple(query, status, sort)
    }

  val uiState: StateFlow<BookshelfUiState> =
    combine(
      bookRepository.observeBooks(),
      shelfFiltersFlow,
      missingBookIds,
      isImporting,
    ) { allBooks, (query, statusFilter, activeSort), missingIds, importing ->
      if (allBooks.isEmpty() && !importing) {
        BookshelfUiState.Empty
      } else {
        val statusCounts =
          ReadingStatus.entries.associateWith { status ->
            allBooks.count { it.readingStatus == status }
          }
        val trimmed = query.trim()
        val filtered =
          allBooks.filter { book ->
            val matchesStatus = statusFilter == null || book.readingStatus == statusFilter
            val matchesQuery = trimmed.isEmpty() || book.title.contains(trimmed, ignoreCase = true)
            matchesStatus && matchesQuery
          }
        val sorted =
          when (activeSort) {
            BookshelfSortOrder.LAST_READ ->
              filtered.sortedWith(
                compareByDescending<BookRecord> { it.lastOpenedAtMs }.thenByDescending { it.addedAtMs },
              )
            BookshelfSortOrder.RECENTLY_ADDED ->
              filtered.sortedByDescending { it.addedAtMs }
            BookshelfSortOrder.TITLE_ASC ->
              filtered.sortedBy { it.title.lowercase() }
            BookshelfSortOrder.PROGRESS_DESC ->
              filtered.sortedWith(
                compareByDescending<BookRecord> { it.progressFraction }.thenByDescending { it.lastOpenedAtMs },
              )
          }
        val availableBooks = allBooks.filter { it.id !in missingIds }
        val recent =
          availableBooks
            .filter { it.readingStatus == ReadingStatus.READING }
            .maxByOrNull { it.lastOpenedAtMs }
            ?: availableBooks.maxByOrNull { it.lastOpenedAtMs }
        BookshelfUiState.Content(
          recentBook = recent,
          books = sorted,
          allBooksCount = allBooks.size,
          searchQuery = query,
          missingBookIds = missingIds,
          isImporting = importing,
          selectedStatusFilter = statusFilter,
          sortOrder = activeSort,
          statusCounts = statusCounts,
        )
      }
    }
      .catch { error ->
        emit(BookshelfUiState.Error(error.message ?: "Gagal memuat rak buku"))
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = BookshelfUiState.Loading,
      )

  init {
    refreshAvailability()
  }

  fun onSearchQueryChanged(query: String) {
    searchQuery.value = query
  }

  fun onStatusFilterSelected(status: ReadingStatus?) {
    selectedStatusFilter.value = status
  }

  fun onSortOrderSelected(order: BookshelfSortOrder) {
    sortOrder.value = order
  }

  fun onUpdateReadingStatus(bookId: Long, status: ReadingStatus) {
    viewModelScope.launch {
      try {
        bookRepository.updateReadingStatus(bookId, status)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _pendingMessage.value =
          BookshelfMessage.GenericError(e.message ?: "Gagal memperbarui status buku")
      }
    }
  }

  fun refreshAvailability() {
    availabilityJob?.cancel()
    availabilityJob =
      viewModelScope.launch {
        try {
          bookRepository.observeBooks()
            .map { books -> books.map { it.id to it.uriString } }
            .distinctUntilChanged()
            .collect { entries ->
              val missing =
                entries
                  .filterNot { (_, uriString) -> pdfInspector.isUriAccessible(uriString) }
                  .map { (id, _) -> id }
                  .toSet()
              missingBookIds.value = missing
            }
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
          // Availability check failure should not crash the shelf; missing checks stay conservative.
        }
      }
  }

  fun onPdfSelected(uriString: String) {
    viewModelScope.launch {
      isImporting.value = true
      try {
        val existing = bookRepository.findBookByUri(uriString)
        if (existing != null) {
          missingBookIds.value = missingBookIds.value - existing.id
          _pendingMessage.value = BookshelfMessage.DuplicateOpened
          _openBookIdEvent.value = existing.id
          return@launch
        }

        when (val inspected = pdfInspector.inspectAndCacheCover(uriString)) {
          is PdfInspectResult.Failure -> {
            _pendingMessage.value = BookshelfMessage.PdfError(inspected.error)
          }
          is PdfInspectResult.Success -> {
            val now = clock()
            val newId =
              bookRepository.insertBook(
                BookRecord(
                  id = 0L,
                  title = inspected.pdf.title,
                  uriString = inspected.pdf.uriString,
                  pageCount = inspected.pdf.pageCount,
                  lastPageIndex = 0,
                  readingStatus = ReadingStatus.TO_READ,
                  coverPath = inspected.pdf.coverPath,
                  fileSizeBytes = inspected.pdf.fileSizeBytes,
                  addedAtMs = now,
                  lastOpenedAtMs = now,
                ),
              )
            _openBookIdEvent.value = newId
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _pendingMessage.value =
          BookshelfMessage.GenericError(e.message ?: "Gagal menambahkan file PDF")
      } finally {
        isImporting.value = false
      }
    }
  }

  fun onRelinkPdfSelected(bookId: Long, newUriString: String) {
    viewModelScope.launch {
      isImporting.value = true
      try {
        val conflict = bookRepository.findBookByUri(newUriString)
        if (conflict != null && conflict.id != bookId) {
          _pendingMessage.value = BookshelfMessage.GenericError("File PDF ini sudah ada di rak buku Anda.")
          return@launch
        }

        when (val inspected = pdfInspector.inspectAndCacheCover(newUriString)) {
          is PdfInspectResult.Failure -> {
            _pendingMessage.value = BookshelfMessage.PdfError(inspected.error)
          }
          is PdfInspectResult.Success -> {
            bookRepository.relinkBookUri(
              bookId = bookId,
              newUriString = inspected.pdf.uriString,
              newPageCount = inspected.pdf.pageCount,
              newCoverPath = inspected.pdf.coverPath,
              fileSizeBytes = inspected.pdf.fileSizeBytes,
            )
            missingBookIds.value = missingBookIds.value - bookId
            _pendingMessage.value = BookshelfMessage.RelinkSuccess
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _pendingMessage.value =
          BookshelfMessage.GenericError(e.message ?: "Gagal menautkan ulang file")
      } finally {
        isImporting.value = false
      }
    }
  }

  fun onDeleteBookConfirmed(bookId: Long) {
    viewModelScope.launch {
      try {
        bookRepository.deleteBook(bookId)
        missingBookIds.value = missingBookIds.value - bookId
        _pendingMessage.value = BookshelfMessage.DeleteSuccess
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _pendingMessage.value =
          BookshelfMessage.GenericError(e.message ?: "Gagal menghapus buku")
      }
    }
  }

  fun consumeMessage() {
    _pendingMessage.value = null
  }

  fun consumeOpenBookEvent() {
    _openBookIdEvent.value = null
  }
}
