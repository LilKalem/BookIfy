package com.bookify.app.ui.bookshelf

import com.bookify.app.data.db.BookRecord
import com.bookify.app.data.db.BookRepository
import com.bookify.app.data.db.ReadingStatus
import com.bookify.app.data.pdf.InspectedPdf
import com.bookify.app.data.pdf.PdfDocumentInspector
import com.bookify.app.data.pdf.PdfInspectResult
import com.bookify.app.data.pdf.PdfOpenError
import com.bookify.app.testutil.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class BookshelfViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  @Test
  fun emptyRepo_emitsEmptyState() = runTest {
    val repo = FakeBookRepository()
    val inspector = FakePdfInspector()
    val vm = BookshelfViewModel(repo, inspector)
    val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

    assertEquals(BookshelfUiState.Empty, vm.uiState.value)
    collector.cancel()
  }

  @Test
  fun addValidPdf_insertsBookAndEmitsOpenEvent() = runTest {
    val repo = FakeBookRepository()
    val inspector =
      FakePdfInspector(
        inspectResults =
          mapOf(
            "content://book/1" to
              PdfInspectResult.Success(
                InspectedPdf("content://book/1", "Clean Architecture", 320, 4096L, null),
              ),
          ),
      )
    val vm = BookshelfViewModel(repo, inspector, clock = { 1000L })
    val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

    vm.onPdfSelected("content://book/1")

    val content = vm.uiState.value as BookshelfUiState.Content
    assertEquals(1, content.books.size)
    assertEquals("Clean Architecture", content.books.first().title)
    assertEquals(ReadingStatus.TO_READ, content.books.first().readingStatus)
    assertEquals(content.books.first().id, vm.openBookIdEvent.value)
    collector.cancel()
  }

  @Test
  fun addDuplicatePdf_opensExistingBookWithoutDuplicating() = runTest {
    val repo = FakeBookRepository()
    val existingId =
      repo.insertBook(
        BookRecord(0L, "Buku Satu", "content://dup", 50, 10, ReadingStatus.READING, null, 100L, 1L, 1L),
      )
    val vm = BookshelfViewModel(repo, FakePdfInspector())
    val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

    vm.onPdfSelected("content://dup")

    val content = vm.uiState.value as BookshelfUiState.Content
    assertEquals(1, content.books.size)
    assertEquals(BookshelfMessage.DuplicateOpened, vm.pendingMessage.value)
    assertEquals(existingId, vm.openBookIdEvent.value)
    collector.cancel()
  }

  @Test
  fun addPasswordProtectedPdf_surfacesExplicitError() = runTest {
    val repo = FakeBookRepository()
    val inspector =
      FakePdfInspector(
        inspectResults =
          mapOf("content://locked" to PdfInspectResult.Failure(PdfOpenError.PasswordProtected)),
      )
    val vm = BookshelfViewModel(repo, inspector)
    val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

    vm.onPdfSelected("content://locked")

    assertEquals(BookshelfUiState.Empty, vm.uiState.value)
    assertEquals(BookshelfMessage.PdfError(PdfOpenError.PasswordProtected), vm.pendingMessage.value)
    collector.cancel()
  }

  @Test
  fun missingUri_flagsBook_andRelinkRestoresIt() = runTest {
    val repo = FakeBookRepository()
    val bookId =
      repo.insertBook(
        BookRecord(0L, "Buku Hilang", "content://old", 80, 22, ReadingStatus.READING, null, 100L, 1L, 1L),
      )
    val inspector =
      FakePdfInspector(
        accessibleUris = mutableSetOf("content://new"),
        inspectResults =
          mapOf(
            "content://new" to
              PdfInspectResult.Success(InspectedPdf("content://new", "Buku Hilang", 80, 100L, null)),
          ),
      )
    val vm = BookshelfViewModel(repo, inspector)
    val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

    val beforeRelink = vm.uiState.value as BookshelfUiState.Content
    assertTrue(bookId in beforeRelink.missingBookIds)

    vm.onRelinkPdfSelected(bookId, "content://new")

    val afterRelink = vm.uiState.value as BookshelfUiState.Content
    assertTrue(bookId !in afterRelink.missingBookIds)
    assertEquals(BookshelfMessage.RelinkSuccess, vm.pendingMessage.value)
    assertEquals(22, afterRelink.books.first().lastPageIndex)
    collector.cancel()
  }

  @Test
  fun searchAndDelete_filtersAndRemovesBookCleanly() = runTest {
    val repo = FakeBookRepository()
    val id1 =
      repo.insertBook(
        BookRecord(0L, "Kotlin Flow", "content://1", 40, 0, ReadingStatus.TO_READ, null, 10L, 1L, 1L),
      )
    repo.insertBook(
      BookRecord(0L, "Android Compose", "content://2", 60, 0, ReadingStatus.TO_READ, null, 10L, 2L, 2L),
    )
    val vm = BookshelfViewModel(repo, FakePdfInspector(accessibleUris = mutableSetOf("content://1", "content://2")))
    val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

    vm.onSearchQueryChanged("flow")
    val filtered = vm.uiState.value as BookshelfUiState.Content
    assertEquals(1, filtered.books.size)
    assertEquals("Kotlin Flow", filtered.books.first().title)

    vm.onSearchQueryChanged("")
    vm.onDeleteBookConfirmed(id1)
    val afterDelete = vm.uiState.value as BookshelfUiState.Content
    assertEquals(1, afterDelete.books.size)
    assertEquals(BookshelfMessage.DeleteSuccess, vm.pendingMessage.value)
    collector.cancel()
  }

  @Test
  fun pageTurnUpdate_doesNotReprobeFileAvailability() = runTest {
    val repo = FakeBookRepository()
    val bookId =
      repo.insertBook(
        BookRecord(0L, "Buku Satu", "content://1", 40, 0, ReadingStatus.READING, null, 10L, 1L, 1L),
      )
    val inspector = FakePdfInspector(accessibleUris = mutableSetOf("content://1"))
    val vm = BookshelfViewModel(repo, inspector)
    val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

    assertEquals(1, inspector.accessibilityCheckCount)

    // Updating lastPageIndex/lastOpenedAtMs while reading must not trigger redundant disk probes
    repo.updateLastPage(bookId, pageIndex = 12, openedAtMs = 999L)
    assertEquals(1, inspector.accessibilityCheckCount)

    // Explicit retry cleanly restarts availability check without duplicate collectors
    vm.refreshAvailability()
    assertEquals(2, inspector.accessibilityCheckCount)
    collector.cancel()
  }

  @Test
  fun relinkToDuplicateUri_surfacesFriendlyErrorWithoutUpdatingBook() = runTest {
    val repo = FakeBookRepository()
    val idA =
      repo.insertBook(
        BookRecord(0L, "Buku A", "content://missing", 40, 5, ReadingStatus.READING, null, 10L, 1L, 1L),
      )
    repo.insertBook(
      BookRecord(0L, "Buku B", "content://existing", 60, 0, ReadingStatus.READING, null, 10L, 2L, 2L),
    )
    val vm = BookshelfViewModel(repo, FakePdfInspector(accessibleUris = mutableSetOf("content://existing")))
    val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

    vm.onRelinkPdfSelected(idA, "content://existing")

    assertEquals("content://missing", repo.getBookById(idA)?.uriString)
    assertTrue(vm.pendingMessage.value is BookshelfMessage.GenericError)
    collector.cancel()
  }

  @Test
  fun statusFilterSortAndManualOverride_orderAndFilterBooksCorrectly() = runTest {
    val repo = FakeBookRepository()
    val id1 =
      repo.insertBook(
        BookRecord(0L, "Zeta Manual", "content://1", 10, 0, ReadingStatus.TO_READ, null, 10L, 100L, 100L),
      )
    val id2 =
      repo.insertBook(
        BookRecord(0L, "Alpha Reading", "content://2", 10, 4, ReadingStatus.READING, null, 10L, 200L, 300L),
      )
    val id3 =
      repo.insertBook(
        BookRecord(0L, "Beta Done", "content://3", 10, 9, ReadingStatus.FINISHED, null, 10L, 300L, 200L),
      )
    val vm = BookshelfViewModel(repo, FakePdfInspector(accessibleUris = mutableSetOf("content://1", "content://2", "content://3")))
    val collector = launch(UnconfinedTestDispatcher(testScheduler)) { vm.uiState.collect() }

    val initial = vm.uiState.value as BookshelfUiState.Content
    assertEquals(listOf(id2, id3, id1), initial.books.map { it.id })
    assertEquals(1, initial.statusCounts[ReadingStatus.TO_READ])
    assertEquals(1, initial.statusCounts[ReadingStatus.READING])
    assertEquals(1, initial.statusCounts[ReadingStatus.FINISHED])

    // Sort by Title A-Z
    vm.onSortOrderSelected(BookshelfSortOrder.TITLE_ASC)
    assertEquals(listOf(id2, id3, id1), (vm.uiState.value as BookshelfUiState.Content).books.map { it.id })

    // Sort by Progress Desc (Beta 100% -> Alpha 50% -> Zeta 10%)
    vm.onSortOrderSelected(BookshelfSortOrder.PROGRESS_DESC)
    assertEquals(listOf(id3, id2, id1), (vm.uiState.value as BookshelfUiState.Content).books.map { it.id })

    // Sort by Recently Added (300 -> 200 -> 100)
    vm.onSortOrderSelected(BookshelfSortOrder.RECENTLY_ADDED)
    assertEquals(listOf(id3, id2, id1), (vm.uiState.value as BookshelfUiState.Content).books.map { it.id })

    // Filter by TO_READ then manually promote id1 -> FINISHED
    vm.onStatusFilterSelected(ReadingStatus.TO_READ)
    assertEquals(listOf(id1), (vm.uiState.value as BookshelfUiState.Content).books.map { it.id })

    vm.onUpdateReadingStatus(id1, ReadingStatus.FINISHED)
    assertTrue((vm.uiState.value as BookshelfUiState.Content).books.isEmpty())

    vm.onStatusFilterSelected(ReadingStatus.FINISHED)
    assertEquals(setOf(id1, id3), (vm.uiState.value as BookshelfUiState.Content).books.map { it.id }.toSet())
    collector.cancel()
  }
}

private class FakeBookRepository : BookRepository {
  private val books = MutableStateFlow<List<BookRecord>>(emptyList())
  private var nextId = 1L

  override fun observeBooks(): Flow<List<BookRecord>> = books

  override suspend fun getBookById(id: Long): BookRecord? = books.value.firstOrNull { it.id == id }

  override suspend fun findBookByUri(uriString: String): BookRecord? =
    books.value.firstOrNull { it.uriString == uriString }

  override suspend fun insertBook(book: BookRecord): Long {
    val assignedId = nextId++
    books.value = (books.value + book.copy(id = assignedId)).sortedByDescending { it.lastOpenedAtMs }
    return assignedId
  }

  override suspend fun updateLastPage(bookId: Long, pageIndex: Int, openedAtMs: Long) {
    books.value =
      books.value.map {
        if (it.id == bookId) {
          val nextStatus =
            when {
              it.pageCount > 1 && pageIndex >= it.pageCount - 1 -> ReadingStatus.FINISHED
              pageIndex > 0 -> ReadingStatus.READING
              else -> it.readingStatus
            }
          it.copy(lastPageIndex = pageIndex, lastOpenedAtMs = openedAtMs, readingStatus = nextStatus)
        } else {
          it
        }
      }
  }

  override suspend fun updateReadingStatus(bookId: Long, status: ReadingStatus) {
    books.value = books.value.map { if (it.id == bookId) it.copy(readingStatus = status) else it }
  }

  override suspend fun relinkBookUri(
    bookId: Long,
    newUriString: String,
    newPageCount: Int,
    newCoverPath: String?,
    fileSizeBytes: Long,
  ) {
    books.value =
      books.value.map {
        if (it.id == bookId) {
          it.copy(
            uriString = newUriString,
            pageCount = newPageCount,
            coverPath = newCoverPath,
            fileSizeBytes = fileSizeBytes,
          )
        } else {
          it
        }
      }
  }

  override suspend fun deleteBook(bookId: Long) {
    books.value = books.value.filterNot { it.id == bookId }
  }
}

private class FakePdfInspector(
  private val inspectResults: Map<String, PdfInspectResult> = emptyMap(),
  private val accessibleUris: MutableSet<String> = mutableSetOf(),
) : PdfDocumentInspector {
  var accessibilityCheckCount: Int = 0
    private set

  override suspend fun inspectAndCacheCover(uriString: String): PdfInspectResult =
    inspectResults[uriString] ?: PdfInspectResult.Failure(PdfOpenError.InvalidFormat)

  override suspend fun isUriAccessible(uriString: String): Boolean {
    accessibilityCheckCount++
    return uriString in accessibleUris
  }
}
