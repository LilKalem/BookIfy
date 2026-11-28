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

  private val _pendingMessage = MutableStateFlow<BookshelfMessage?>(null)
  val pendingMessage: StateFlow<BookshelfMessage?> = _pendingMessage.asStateFlow()

  private val _openBookIdEvent = MutableStateFlow<Long?>(null)
  val openBookIdEvent: StateFlow<Long?> = _openBookIdEvent.asStateFlow()

  private var availabilityJob: Job? = null

  val uiState: StateFlow<BookshelfUiState> =
    combine(
      bookRepository.observeBooks(),
      searchQuery,
      missingBookIds,
      isImporting,
    ) { allBooks, query, missingIds, importing ->
      if (allBooks.isEmpty() && !importing) {
        BookshelfUiState.Empty
      } else {
        val trimmed = query.trim()
        val filtered =
          if (trimmed.isEmpty()) {
            allBooks
          } else {
            allBooks.filter { it.title.contains(trimmed, ignoreCase = true) }
          }
        val recent =
          allBooks
            .filter { it.id !in missingIds }
            .maxByOrNull { it.lastOpenedAtMs }
        BookshelfUiState.Content(
          recentBook = recent,
          books = filtered,
          allBooksCount = allBooks.size,
          searchQuery = query,
          missingBookIds = missingIds,
          isImporting = importing,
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
                  readingStatus = ReadingStatus.READING,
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
