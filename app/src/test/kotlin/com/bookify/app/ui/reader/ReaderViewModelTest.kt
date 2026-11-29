package com.bookify.app.ui.reader

import android.graphics.Bitmap
import com.bookify.app.data.db.AnnotationRepository
import com.bookify.app.data.db.BookRecord
import com.bookify.app.data.db.BookRepository
import com.bookify.app.data.db.ReadingStatus
import com.bookify.app.data.pdf.PageTextResult
import com.bookify.app.data.pdf.PdfOpenError
import com.bookify.app.data.pdf.PdfPageEngine
import com.bookify.app.data.pdf.PdfPageSession
import com.bookify.app.data.pdf.PdfSessionOpenResult
import com.bookify.app.data.pdf.PdfTextExtractor
import com.bookify.app.data.settings.AppSettings
import com.bookify.app.data.settings.AppThemeMode
import com.bookify.app.data.settings.PageLayoutPreference
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.data.settings.SettingsRepository
import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlighterColor
import com.bookify.app.domain.annotation.NormalizedPoint
import com.bookify.app.domain.annotation.NormalizedRect
import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.annotation.StickyNoteSize
import com.bookify.app.domain.reader.BookSpread
import com.bookify.app.domain.reader.PageDimensions
import com.bookify.app.domain.reader.PaperTextureStyle
import com.bookify.app.domain.reader.ReaderDisplayMath
import com.bookify.app.testutil.MainDispatcherRule
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ReaderViewModelTest {
  @get:Rule val mainDispatcherRule = MainDispatcherRule()

  @Test
  fun openBook_restoresLastPageAndSavesNavigation() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Test Book", "content://test", 20, 7, ReadingStatus.READING, null, 100L, 1L, 1L))
    val vm = createViewModel(bookRepo = bookRepo)

    assertEquals(ReaderLoadState.Ready, vm.uiState.value.loadState)
    assertEquals(7, vm.uiState.value.currentPageIndex)

    vm.goToPage(12)
    assertEquals(12, vm.uiState.value.currentPageIndex)
    assertEquals(12, bookRepo.getBookById(1L)?.lastPageIndex)
  }

  @Test
  fun openMissingOrLockedPdf_surfacesErrorState() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Locked", "content://locked", 10, 0, ReadingStatus.TO_READ, null, 100L, 1L, 1L))
    val vm =
      createViewModel(
        bookRepo = bookRepo,
        engine = FakePdfPageEngine(PdfSessionOpenResult.Failure(PdfOpenError.PasswordProtected)),
      )

    val loadState = vm.uiState.value.loadState
    assertTrue(loadState is ReaderLoadState.Error)
    assertEquals(PdfOpenError.PasswordProtected, (loadState as ReaderLoadState.Error).error)
  }

  @Test
  fun highlightLifecycle_addRecolorDeleteUndoAndToggleVisibility() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Book", "content://ok", 5, 0, ReadingStatus.TO_READ, null, 100L, 1L, 1L))
    val vm = createViewModel(bookRepo = bookRepo)

    vm.selectHighlightColor(HighlighterColor.MINT_WASH)
    vm.addTextHighlight(0, listOf(NormalizedRect(0.1f, 0.2f, 0.5f, 0.25f)), "contoh")
    val created = vm.uiState.value.highlightsByPage[0].orEmpty().single()
    assertEquals(HighlighterColor.MINT_WASH, created.color)

    vm.changeHighlightColor(created.id, HighlighterColor.CORAL_ROSE)
    assertEquals(HighlighterColor.CORAL_ROSE, vm.uiState.value.highlightsByPage[0]!!.single().color)

    vm.deleteHighlight(vm.uiState.value.highlightsByPage[0]!!.single())
    assertTrue(vm.uiState.value.highlightsByPage[0].isNullOrEmpty())
    assertEquals(ReaderFeedback.HighlightDeletedUndoAvailable, vm.uiState.value.feedback)

    vm.undoDeleteHighlight()
    assertEquals(1, vm.uiState.value.highlightsByPage[0]!!.size)

    vm.toggleAnnotationsVisibility()
    assertFalse(vm.uiState.value.showAnnotations)
  }

  @Test
  fun stickyNoteLifecycle_addUpdateMoveDelete() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Book", "content://ok", 5, 0, ReadingStatus.TO_READ, null, 100L, 1L, 1L))
    val vm = createViewModel(bookRepo = bookRepo)

    vm.addStickyNote(
      pageIndex = 2,
      title = "Rumus Penting",
      body = "Ingat cek bagian ini",
      normX = 0.4f,
      normY = 0.5f,
      color = StickyNoteColor.MINT_GREEN,
      size = StickyNoteSize.MEDIUM,
    )
    val note = vm.uiState.value.stickyNotesByPage[2].orEmpty().single()
    assertEquals("Rumus Penting", note.title)

    vm.moveStickyNote(note.id, 0.7f, 0.8f)
    assertEquals(0.7f, vm.uiState.value.stickyNotesByPage[2]!!.single().normX, 0.001f)

    vm.updateStickyNote(
      note = vm.uiState.value.stickyNotesByPage[2]!!.single(),
      newTitle = "Rumus Revisi",
      newBody = "Sudah diperiksa",
      newColor = StickyNoteColor.SKY_BLUE,
      newSize = StickyNoteSize.COMPACT,
    )
    assertEquals("Rumus Revisi", vm.uiState.value.stickyNotesByPage[2]!!.single().title)

    vm.deleteStickyNote(note.id)
    assertTrue(vm.uiState.value.stickyNotesByPage[2].isNullOrEmpty())
  }

  @Test
  fun scannedPageTextExtraction_switchesHighlightToManualStrokeWithHint() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Scan", "content://scan", 5, 0, ReadingStatus.TO_READ, null, 100L, 1L, 1L))
    val vm =
      createViewModel(
        bookRepo = bookRepo,
        textExtractor = FakeTextExtractor(PageTextResult.ScannedOrEmpty),
      )

    vm.selectTool(ReaderTool.HIGHLIGHT)
    assertEquals(HighlightInputMode.MANUAL_STROKE, vm.uiState.value.highlightInputMode)
    assertEquals(ReaderFeedback.ScannedPageHint, vm.uiState.value.feedback)
  }

  @Test
  fun rapidPageNavigation_cancelsFarPendingRenderJobs() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Book", "content://ok", 20, 0, ReadingStatus.TO_READ, null, 100L, 1L, 1L))
    val session = SuspendingFakePdfPageSession(pageCount = 20)
    val vm =
      createViewModel(
        bookRepo = bookRepo,
        engine = FakePdfPageEngine(PdfSessionOpenResult.Success(session)),
      )

    vm.requestPageBitmap(pageIndex = 0, targetWidthPx = 400, scaleBucket = 1)
    assertEquals(1, session.activeRenderCount)

    vm.goToPage(10)
    assertEquals(0, session.activeRenderCount)
  }

  @Test
  fun requestSpreadWindow_prefetchesCurrentAndNeighborDoubleSpreadPages() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Book", "content://ok", 10, 3, ReadingStatus.READING, null, 100L, 1L, 1L))
    val session = SuspendingFakePdfPageSession(pageCount = 10)
    val vm =
      createViewModel(
        bookRepo = bookRepo,
        engine = FakePdfPageEngine(PdfSessionOpenResult.Success(session)),
      )
    val spreads =
      listOf(
        BookSpread.Single(0),
        BookSpread.Double(1, 2),
        BookSpread.Double(3, 4),
        BookSpread.Double(5, 6),
      )

    vm.requestSpreadWindow(spreads = spreads, spreadIndex = 2, targetWidthPx = 420, scaleBucket = 1)

    // Active [3,4] + next [5,6] + prev [1,2] = 6 pages queued for silky-smooth double curls
    assertEquals(setOf(1, 2, 3, 4, 5, 6), session.requestedPages)
  }

  @Test
  fun toggleFlipSound_persistsPreferenceThroughSettingsRepository() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Book", "content://ok", 5, 0, ReadingStatus.TO_READ, null, 100L, 1L, 1L))
    val settingsRepo = FakeReaderSettingsRepo()
    val vm = createViewModel(bookRepo = bookRepo, settingsRepo = settingsRepo)

    assertTrue(vm.uiState.value.flipSoundEnabled)
    vm.toggleFlipSound()
    assertFalse(vm.uiState.value.flipSoundEnabled)
    assertFalse(settingsRepo.settings.value.flipSoundEnabled)
  }

  @Test
  fun newReaderSession_usesLatestSettingsDefaultsWithoutOverwritingOnSessionToggle() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Book", "content://ok", 10, 0, ReadingStatus.TO_READ, null, 100L, 1L, 1L))
    val settingsRepo = FakeReaderSettingsRepo()
    settingsRepo.setDefaultPaperFilter(PaperFilterMode.NIGHT)
    settingsRepo.setDefaultPageLayout(PageLayoutPreference.DOUBLE)
    settingsRepo.setFlipSoundEnabled(false)

    val vm = createViewModel(bookRepo = bookRepo, settingsRepo = settingsRepo)
    assertEquals(PaperFilterMode.NIGHT, vm.uiState.value.paperFilter)
    assertEquals(PageLayoutPreference.DOUBLE, vm.uiState.value.pageLayoutPreference)
    assertFalse(vm.uiState.value.flipSoundEnabled)

    // Quick toggles in reader top bar change the active session without overwriting Settings defaults
    vm.cyclePaperFilter()
    vm.togglePageLayout(viewportIsWide = false)
    assertEquals(PaperFilterMode.ORIGINAL, vm.uiState.value.paperFilter)
    assertEquals(PageLayoutPreference.SINGLE, vm.uiState.value.pageLayoutPreference)
    assertEquals(PaperFilterMode.NIGHT, settingsRepo.settings.value.defaultPaperFilter)
    assertEquals(PageLayoutPreference.DOUBLE, settingsRepo.settings.value.defaultPageLayout)
  }

  @Test
  fun toggleHighlightOff_doesNotReTriggerTextExtraction() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Text", "content://text", 5, 0, ReadingStatus.TO_READ, null, 100L, 1L, 1L))
    val extractor = FakeTextExtractor(PageTextResult.Failure("transient"))
    val vm = createViewModel(bookRepo = bookRepo, textExtractor = extractor)

    vm.selectTool(ReaderTool.HIGHLIGHT)
    assertEquals(1, extractor.extractCalls)

    // Toggling Highlight OFF returns to READ without re-invoking PDFBox text extraction
    vm.selectTool(ReaderTool.HIGHLIGHT)
    assertEquals(ReaderTool.READ, vm.uiState.value.activeTool)
    assertEquals(1, extractor.extractCalls)
  }

  @Test
  fun displayControls_persistBrightnessWarmthAndCustomTextureAndResetCleanly() = runTest {
    val bookRepo = FakeReaderBookRepo(BookRecord(1L, "Book", "content://ok", 10, 0, ReadingStatus.TO_READ, null, 100L, 1L, 1L))
    val settingsRepo = FakeReaderSettingsRepo()
    val vm = createViewModel(bookRepo = bookRepo, settingsRepo = settingsRepo)

    vm.setReaderBrightness(0.12f)
    vm.setReaderWarmth(0.75f)
    vm.setPaperTexture(PaperTextureStyle.VINTAGE_LINEN)
    vm.setPaperTextureIntensity(0.80f)

    assertEquals(0.12f, vm.uiState.value.readerBrightness ?: -1f, 0.001f)
    assertEquals(0.75f, vm.uiState.value.readerWarmth, 0.001f)
    assertEquals(PaperTextureStyle.VINTAGE_LINEN, vm.uiState.value.paperTexture)
    assertEquals(0.80f, vm.uiState.value.paperTextureIntensity, 0.001f)

    assertEquals(0.12f, settingsRepo.settings.value.readerBrightness ?: -1f, 0.001f)
    assertEquals(0.75f, settingsRepo.settings.value.readerWarmth, 0.001f)
    assertEquals(PaperTextureStyle.VINTAGE_LINEN, settingsRepo.settings.value.paperTexture)
    assertEquals(0.80f, settingsRepo.settings.value.paperTextureIntensity, 0.001f)

    vm.resetDisplaySettings()
    assertEquals(null, vm.uiState.value.readerBrightness)
    assertEquals(0f, vm.uiState.value.readerWarmth, 0.001f)
    assertEquals(PaperTextureStyle.FINE_GRAIN, vm.uiState.value.paperTexture)
    assertEquals(ReaderDisplayMath.DEFAULT_TEXTURE_INTENSITY, vm.uiState.value.paperTextureIntensity, 0.001f)
  }

  private fun createViewModel(
    bookRepo: FakeReaderBookRepo,
    annotationRepo: FakeAnnotationRepo = FakeAnnotationRepo(),
    settingsRepo: FakeReaderSettingsRepo = FakeReaderSettingsRepo(),
    engine: FakePdfPageEngine =
      FakePdfPageEngine(PdfSessionOpenResult.Success(SuspendingFakePdfPageSession(20))),
    textExtractor: PdfTextExtractor = FakeTextExtractor(PageTextResult.Extracted(emptyList())),
  ): ReaderViewModel =
    ReaderViewModel(
      bookId = 1L,
      bookRepository = bookRepo,
      annotationRepository = annotationRepo,
      settingsRepository = settingsRepo,
      pdfPageEngine = engine,
      pdfTextExtractor = textExtractor,
      clock = { 5000L },
    )
}

private class FakeReaderSettingsRepo : SettingsRepository {
  private val state = MutableStateFlow(AppSettings())
  override val settings: StateFlow<AppSettings> = state.asStateFlow()

  override fun setThemeMode(mode: AppThemeMode) {
    state.update { it.copy(themeMode = mode) }
  }

  override fun setDefaultPaperFilter(filter: PaperFilterMode) {
    state.update { it.copy(defaultPaperFilter = filter) }
  }

  override fun setDefaultPageLayout(layout: PageLayoutPreference) {
    state.update { it.copy(defaultPageLayout = layout) }
  }

  override fun setFlipSoundEnabled(enabled: Boolean) {
    state.update { it.copy(flipSoundEnabled = enabled) }
  }

  override fun setReaderBrightness(brightness: Float?) {
    state.update { it.copy(readerBrightness = brightness) }
  }

  override fun setReaderWarmth(warmth: Float) {
    state.update { it.copy(readerWarmth = warmth) }
  }

  override fun setPaperTexture(texture: PaperTextureStyle) {
    state.update { it.copy(paperTexture = texture) }
  }

  override fun setPaperTextureIntensity(intensity: Float) {
    state.update { it.copy(paperTextureIntensity = intensity) }
  }
}

private class FakeReaderBookRepo(initial: BookRecord?) : BookRepository {
  private val list = MutableStateFlow(listOfNotNull(initial))

  override fun observeBooks(): Flow<List<BookRecord>> = list

  override suspend fun getBookById(id: Long): BookRecord? = list.value.firstOrNull { it.id == id }

  override suspend fun findBookByUri(uriString: String): BookRecord? =
    list.value.firstOrNull { it.uriString == uriString }

  override suspend fun insertBook(book: BookRecord): Long = 1L

  override suspend fun updateLastPage(bookId: Long, pageIndex: Int, openedAtMs: Long) {
    list.update { cur ->
      cur.map { if (it.id == bookId) it.copy(lastPageIndex = pageIndex, lastOpenedAtMs = openedAtMs) else it }
    }
  }

  override suspend fun updateReadingStatus(bookId: Long, status: ReadingStatus) {
    list.update { cur -> cur.map { if (it.id == bookId) it.copy(readingStatus = status) else it } }
  }

  override suspend fun relinkBookUri(
    bookId: Long,
    newUriString: String,
    newPageCount: Int,
    newCoverPath: String?,
    fileSizeBytes: Long,
  ) {}

  override suspend fun deleteBook(bookId: Long) {}
}

private class FakeAnnotationRepo : AnnotationRepository {
  private val highlights = MutableStateFlow<List<HighlightAnnotation>>(emptyList())
  private val notes = MutableStateFlow<List<StickyNoteAnnotation>>(emptyList())
  private var nextHId = 1L
  private var nextNId = 1L

  override fun observeHighlights(bookId: Long): Flow<List<HighlightAnnotation>> = highlights

  override fun observeStickyNotes(bookId: Long): Flow<List<StickyNoteAnnotation>> = notes

  override suspend fun addHighlight(highlight: HighlightAnnotation): Long {
    val id = nextHId++
    highlights.update { it + highlight.copy(id = id) }
    return id
  }

  override suspend fun updateHighlightColor(highlightId: Long, color: HighlighterColor) {
    highlights.update { cur -> cur.map { if (it.id == highlightId) it.copy(color = color) else it } }
  }

  override suspend fun deleteHighlight(highlightId: Long) {
    highlights.update { cur -> cur.filterNot { it.id == highlightId } }
  }

  override suspend fun addStickyNote(note: StickyNoteAnnotation): Long {
    val id = nextNId++
    notes.update { it + note.copy(id = id) }
    return id
  }

  override suspend fun updateStickyNote(note: StickyNoteAnnotation) {
    notes.update { cur -> cur.map { if (it.id == note.id) note else it } }
  }

  override suspend fun updateStickyNotePosition(
    noteId: Long,
    normX: Float,
    normY: Float,
    updatedAtMs: Long,
  ) {
    notes.update { cur ->
      cur.map { if (it.id == noteId) it.copy(normX = normX, normY = normY, updatedAtMs = updatedAtMs) else it }
    }
  }

  override suspend fun deleteStickyNote(noteId: Long) {
    notes.update { cur -> cur.filterNot { it.id == noteId } }
  }
}

private class FakePdfPageEngine(
  private val outcome: PdfSessionOpenResult,
) : PdfPageEngine {
  override suspend fun openSession(uriString: String): PdfSessionOpenResult = outcome
}

private class SuspendingFakePdfPageSession(override val pageCount: Int) : PdfPageSession {
  var activeRenderCount: Int = 0
    private set
  val requestedPages: MutableSet<Int> = mutableSetOf()

  override suspend fun loadPageDimensions(): List<PageDimensions> =
    List(pageCount) { PageDimensions(it, 600, 850) }

  override suspend fun renderPage(pageIndex: Int, targetWidthPx: Int, scaleBucket: Int): Bitmap {
    requestedPages.add(pageIndex)
    activeRenderCount++
    try {
      awaitCancellation()
    } finally {
      activeRenderCount--
    }
  }

  override suspend fun renderThumbnail(pageIndex: Int): Bitmap = awaitCancellation()

  override fun close() {}
}

private class FakeTextExtractor(
  private val result: PageTextResult,
) : PdfTextExtractor {
  var extractCalls: Int = 0
    private set

  override suspend fun extractWords(uriString: String, pageIndex: Int): PageTextResult {
    extractCalls++
    return result
  }
}
