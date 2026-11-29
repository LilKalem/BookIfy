package com.bookify.app.ui.reader

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bookify.app.data.db.AnnotationRepository
import com.bookify.app.data.db.BookRepository
import com.bookify.app.data.pdf.PageTextResult
import com.bookify.app.data.pdf.PdfOpenError
import com.bookify.app.data.pdf.PdfPageEngine
import com.bookify.app.data.pdf.PdfPageSession
import com.bookify.app.data.pdf.PdfSessionOpenResult
import com.bookify.app.data.pdf.PdfTextExtractor
import com.bookify.app.data.settings.PageLayoutPreference
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.data.settings.SettingsRepository
import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlightGeometry
import com.bookify.app.domain.annotation.HighlighterColor
import com.bookify.app.domain.annotation.NormalizedPoint
import com.bookify.app.domain.annotation.NormalizedRect
import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.annotation.StickyNoteSize
import com.bookify.app.domain.reader.BookSpread
import com.bookify.app.domain.reader.PaperTextureStyle
import com.bookify.app.domain.reader.ReaderDisplayMath
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class ReaderViewModel(
  private val bookId: Long,
  private val bookRepository: BookRepository,
  private val annotationRepository: AnnotationRepository,
  private val settingsRepository: SettingsRepository,
  private val pdfPageEngine: PdfPageEngine,
  private val pdfTextExtractor: PdfTextExtractor,
  private val clock: () -> Long = { System.currentTimeMillis() },
) : ViewModel() {

  private val _uiState =
    MutableStateFlow(
      settingsRepository.settings.value.let { initial ->
        ReaderUiState(
          paperFilter = initial.defaultPaperFilter,
          readerBrightness = initial.readerBrightness,
          readerWarmth = initial.readerWarmth,
          paperTexture = initial.paperTexture,
          paperTextureIntensity = initial.paperTextureIntensity,
          pageLayoutPreference = initial.defaultPageLayout,
          flipSoundEnabled = initial.flipSoundEnabled,
        )
      },
    )
  val uiState: StateFlow<ReaderUiState> = _uiState.asStateFlow()

  private var session: PdfPageSession? = null
  private val renderJobs = mutableMapOf<Int, Job>()
  private val thumbnailJobs = mutableMapOf<Int, Job>()
  private val textJobs = mutableMapOf<Int, Job>()
  private var persistLastPageJob: Job? = null
  private var lastDeletedHighlight: HighlightAnnotation? = null

  init {
    openBook()
    observeAnnotations()
    observeSettings()
  }

  private fun observeSettings() {
    viewModelScope.launch {
      settingsRepository.settings.collect { settings ->
        _uiState.update {
          it.copy(
            flipSoundEnabled = settings.flipSoundEnabled,
            readerBrightness = settings.readerBrightness,
            readerWarmth = settings.readerWarmth,
            paperTexture = settings.paperTexture,
            paperTextureIntensity = settings.paperTextureIntensity,
          )
        }
      }
    }
  }

  fun toggleFlipSound() {
    val next = !_uiState.value.flipSoundEnabled
    settingsRepository.setFlipSoundEnabled(next)
    _uiState.update { it.copy(flipSoundEnabled = next) }
  }

  fun retryOpen() {
    closeSession()
    _uiState.update { it.copy(loadState = ReaderLoadState.Loading, pageBitmaps = emptyMap()) }
    openBook()
  }

  private fun openBook() {
    viewModelScope.launch {
      try {
        val book = bookRepository.getBookById(bookId)
        if (book == null) {
          _uiState.update {
            it.copy(loadState = ReaderLoadState.Error(PdfOpenError.FileNotFound, null))
          }
          return@launch
        }

        _uiState.update { it.copy(book = book, currentPageIndex = book.safeLastPageIndex) }

        when (val result = pdfPageEngine.openSession(book.uriString)) {
          is PdfSessionOpenResult.Failure -> {
            _uiState.update {
              it.copy(loadState = ReaderLoadState.Error(result.error, book.title))
            }
          }
          is PdfSessionOpenResult.Success -> {
            session = result.session
            val dimensions = result.session.loadPageDimensions()
            val safePage =
              if (dimensions.isEmpty()) 0 else book.safeLastPageIndex.coerceIn(0, dimensions.lastIndex)
            _uiState.update {
              it.copy(
                loadState = ReaderLoadState.Ready,
                pageDimensions = dimensions,
                currentPageIndex = safePage,
              )
            }
            bookRepository.updateLastPage(book.id, safePage, clock())
          }
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(
            loadState =
              ReaderLoadState.Error(
                PdfOpenError.IoFailure(e.message),
                it.book?.title,
              ),
          )
        }
      }
    }
  }

  private fun observeAnnotations() {
    viewModelScope.launch {
      annotationRepository.observeHighlights(bookId).collect { list ->
        _uiState.update { it.copy(highlightsByPage = list.groupBy { item -> item.pageIndex }) }
      }
    }
    viewModelScope.launch {
      annotationRepository.observeStickyNotes(bookId).collect { list ->
        _uiState.update { it.copy(stickyNotesByPage = list.groupBy { item -> item.pageIndex }) }
      }
    }
  }

  fun goToPage(pageIndex: Int) {
    val total = _uiState.value.pageDimensions.size
    if (total <= 0) return
    val clamped = pageIndex.coerceIn(0, total - 1)
    if (clamped == _uiState.value.currentPageIndex) return

    _uiState.update {
      it.copy(
        currentPageIndex = clamped,
        selectedHighlight = null,
      )
    }

    // Cancel stale render jobs far from the new reading position (preserve +-4 pages for 2-page curls)
    val iterator = renderJobs.iterator()
    while (iterator.hasNext()) {
      val (page, job) = iterator.next()
      if (abs(page - clamped) > 4) {
        job.cancel()
        iterator.remove()
      }
    }

    val currentBookId = _uiState.value.book?.id ?: return
    persistLastPageJob?.cancel()
    persistLastPageJob =
      viewModelScope.launch {
        try {
          bookRepository.updateLastPage(currentBookId, clamped, clock())
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
          // Non-fatal persistence miss should not interrupt active reading
        }
      }
  }

  fun goToSpread(spreads: List<BookSpread>, spreadIndex: Int) {
    if (spreads.isEmpty()) return
    val safeSpread = spreads[spreadIndex.coerceIn(0, spreads.lastIndex)]
    goToPage(safeSpread.pages.first())
  }

  fun toggleHud() {
    _uiState.update { it.copy(isHudVisible = !it.isHudVisible, selectedHighlight = null) }
  }

  fun toggleAnnotationsVisibility() {
    _uiState.update {
      val nextShow = !it.showAnnotations
      it.copy(
        showAnnotations = nextShow,
        activeTool = if (!nextShow) ReaderTool.READ else it.activeTool,
        selectedHighlight = null,
      )
    }
  }

  fun cyclePaperFilter() {
    val next =
      when (_uiState.value.paperFilter) {
        PaperFilterMode.WARM_PARCHMENT -> PaperFilterMode.NIGHT
        PaperFilterMode.NIGHT -> PaperFilterMode.ORIGINAL
        PaperFilterMode.ORIGINAL -> PaperFilterMode.WARM_PARCHMENT
      }
    setPaperFilter(next)
  }

  fun setPaperFilter(filter: PaperFilterMode) {
    _uiState.update { it.copy(paperFilter = filter) }
  }

  fun setReaderBrightness(brightness: Float?) {
    val sanitized = brightness?.coerceIn(0f, 1f)
    settingsRepository.setReaderBrightness(sanitized)
    _uiState.update { it.copy(readerBrightness = sanitized) }
  }

  fun setReaderWarmth(warmth: Float) {
    val clamped = ReaderDisplayMath.clampWarmth(warmth)
    settingsRepository.setReaderWarmth(clamped)
    _uiState.update { it.copy(readerWarmth = clamped) }
  }

  fun setPaperTexture(texture: PaperTextureStyle) {
    settingsRepository.setPaperTexture(texture)
    _uiState.update { it.copy(paperTexture = texture) }
  }

  fun setPaperTextureIntensity(intensity: Float) {
    val clamped = ReaderDisplayMath.clampTextureIntensity(intensity)
    settingsRepository.setPaperTextureIntensity(clamped)
    _uiState.update { it.copy(paperTextureIntensity = clamped) }
  }

  fun resetDisplaySettings() {
    settingsRepository.setReaderBrightness(null)
    settingsRepository.setReaderWarmth(0f)
    settingsRepository.setPaperTexture(PaperTextureStyle.FINE_GRAIN)
    settingsRepository.setPaperTextureIntensity(ReaderDisplayMath.DEFAULT_TEXTURE_INTENSITY)
    _uiState.update {
      it.copy(
        paperFilter = settingsRepository.settings.value.defaultPaperFilter,
        readerBrightness = null,
        readerWarmth = 0f,
        paperTexture = PaperTextureStyle.FINE_GRAIN,
        paperTextureIntensity = ReaderDisplayMath.DEFAULT_TEXTURE_INTENSITY,
      )
    }
  }

  fun togglePageLayout(viewportIsWide: Boolean) {
    val next =
      when (_uiState.value.pageLayoutPreference) {
        PageLayoutPreference.AUTO ->
          if (viewportIsWide) PageLayoutPreference.SINGLE else PageLayoutPreference.DOUBLE
        PageLayoutPreference.SINGLE -> PageLayoutPreference.DOUBLE
        PageLayoutPreference.DOUBLE -> PageLayoutPreference.SINGLE
      }
    _uiState.update { it.copy(pageLayoutPreference = next) }
  }

  fun selectTool(tool: ReaderTool) {
    _uiState.update {
      val nextTool = if (it.activeTool == tool && tool != ReaderTool.READ) ReaderTool.READ else tool
      it.copy(
        activeTool = nextTool,
        showAnnotations = if (nextTool != ReaderTool.READ) true else it.showAnnotations,
        selectedHighlight = null,
      )
    }
    if (_uiState.value.activeTool == ReaderTool.HIGHLIGHT) {
      requestPageText(_uiState.value.currentPageIndex)
    }
  }

  fun selectHighlightColor(color: HighlighterColor) {
    _uiState.update { it.copy(activeHighlightColor = color) }
  }

  fun selectHighlightInputMode(mode: HighlightInputMode) {
    _uiState.update { it.copy(highlightInputMode = mode) }
  }

  fun selectStickyColor(color: StickyNoteColor) {
    _uiState.update { it.copy(activeStickyColor = color) }
  }

  fun selectExistingHighlight(highlight: HighlightAnnotation?) {
    _uiState.update { it.copy(selectedHighlight = highlight) }
  }

  fun requestSpreadWindow(
    spreads: List<BookSpread>,
    spreadIndex: Int,
    targetWidthPx: Int,
    scaleBucket: Int,
  ) {
    val activeSpread = spreads.getOrNull(spreadIndex) ?: return
    val safeWidth = targetWidthPx.coerceAtLeast(240)
    activeSpread.pages.forEach { pageIdx ->
      requestPageBitmap(pageIdx, safeWidth, scaleBucket)
    }
    // Pre-render immediate previous and next spreads (up to 4 neighbor pages) so double-page curls
    // always reveal crisp pre-rendered pages with zero mid-curl loading flashes.
    val neighborPages =
      buildList {
        spreads.getOrNull(spreadIndex + 1)?.pages?.let { addAll(it) }
        spreads.getOrNull(spreadIndex - 1)?.pages?.let { addAll(it) }
      }
    neighborPages.forEach { neighborIdx ->
      if (neighborIdx !in activeSpread.pages) {
        preRenderNeighbor(neighborIdx, safeWidth)
      }
    }
  }

  fun requestPageBitmap(pageIndex: Int, targetWidthPx: Int, scaleBucket: Int) {
    val activeSession = session ?: return
    if (pageIndex !in 0 until activeSession.pageCount) return

    renderJobs[pageIndex]?.cancel()
    renderJobs[pageIndex] =
      viewModelScope.launch {
        try {
          val bitmap = activeSession.renderPage(pageIndex, targetWidthPx, scaleBucket)
          _uiState.update { state ->
            val updated = state.pageBitmaps.toMutableMap()
            updated[pageIndex] = bitmap
            // Keep memory bounded while retaining +-5 pages (full 6-page AnyFlip double-spread window)
            val keysToDrop = updated.keys.filter { abs(it - state.currentPageIndex) > 5 }
            keysToDrop.forEach { updated.remove(it) }
            state.copy(pageBitmaps = updated.toMap())
          }
          // Pre-render immediate neighbors quietly at 1x resolution
          if (scaleBucket == 1 && abs(pageIndex - _uiState.value.currentPageIndex) <= 1) {
            preRenderNeighbor(pageIndex + 1, targetWidthPx)
            preRenderNeighbor(pageIndex - 1, targetWidthPx)
          }
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
          // Keep existing cached frame if re-render fails
        }
      }
  }

  private fun preRenderNeighbor(pageIndex: Int, targetWidthPx: Int) {
    val activeSession = session ?: return
    if (pageIndex !in 0 until activeSession.pageCount) return
    if (_uiState.value.pageBitmaps.containsKey(pageIndex) || renderJobs[pageIndex]?.isActive == true) {
      return
    }
    renderJobs[pageIndex] =
      viewModelScope.launch {
        try {
          val bitmap = activeSession.renderPage(pageIndex, targetWidthPx, 1)
          _uiState.update { state ->
            if (abs(pageIndex - state.currentPageIndex) <= 5) {
              state.copy(pageBitmaps = state.pageBitmaps + (pageIndex to bitmap))
            } else {
              state
            }
          }
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
        }
      }
  }

  fun requestThumbnail(pageIndex: Int) {
    val activeSession = session ?: return
    if (pageIndex !in 0 until activeSession.pageCount) return
    if (_uiState.value.thumbnailBitmaps.containsKey(pageIndex) || thumbnailJobs[pageIndex]?.isActive == true) {
      return
    }
    thumbnailJobs[pageIndex] =
      viewModelScope.launch {
        try {
          val thumb: Bitmap = activeSession.renderThumbnail(pageIndex)
          _uiState.update { state ->
            val updated = LinkedHashMap<Int, Bitmap>(state.thumbnailBitmaps)
            updated.remove(pageIndex)
            updated[pageIndex] = thumb
            while (updated.size > MAX_UI_THUMBNAILS) {
              val oldestKey = updated.keys.firstOrNull() ?: break
              updated.remove(oldestKey)
            }
            state.copy(thumbnailBitmaps = updated.toMap())
          }
        } catch (e: CancellationException) {
          throw e
        } catch (_: Exception) {
        }
      }
  }

  fun requestPageText(pageIndex: Int) {
    val uri = _uiState.value.book?.uriString ?: return
    val existing = _uiState.value.pageTextStates[pageIndex]
    if (existing is PageTextResult.Extracted || existing is PageTextResult.ScannedOrEmpty) return
    if (textJobs[pageIndex]?.isActive == true) return

    textJobs[pageIndex] =
      viewModelScope.launch {
        try {
          val result = pdfTextExtractor.extractWords(uri, pageIndex)
          _uiState.update { state ->
            val nextMode =
              if (
                result is PageTextResult.ScannedOrEmpty &&
                state.activeTool == ReaderTool.HIGHLIGHT &&
                state.currentPageIndex == pageIndex
              ) {
                HighlightInputMode.MANUAL_STROKE
              } else {
                state.highlightInputMode
              }
            val nextFeedback =
              if (
                result is PageTextResult.ScannedOrEmpty &&
                state.activeTool == ReaderTool.HIGHLIGHT &&
                state.currentPageIndex == pageIndex
              ) {
                ReaderFeedback.ScannedPageHint
              } else {
                state.feedback
              }
            state.copy(
              pageTextStates = state.pageTextStates + (pageIndex to result),
              highlightInputMode = nextMode,
              feedback = nextFeedback,
            )
          }
        } catch (e: CancellationException) {
          throw e
        } catch (e: Exception) {
          _uiState.update {
            it.copy(
              pageTextStates =
                it.pageTextStates + (pageIndex to PageTextResult.Failure(e.message ?: "Error")),
            )
          }
        }
      }
  }

  fun addTextHighlight(
    pageIndex: Int,
    rects: List<NormalizedRect>,
    selectedText: String?,
  ) {
    if (rects.isEmpty()) return
    val book = _uiState.value.book ?: return
    val color = _uiState.value.activeHighlightColor
    viewModelScope.launch {
      try {
        annotationRepository.addHighlight(
          HighlightAnnotation(
            id = 0L,
            bookId = book.id,
            pageIndex = pageIndex,
            color = color,
            geometry = HighlightGeometry.TextRects(rects),
            selectedText = selectedText,
            createdAtMs = clock(),
          ),
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(feedback = ReaderFeedback.ErrorMessage(e.message ?: "Gagal menyimpan stabilo"))
        }
      }
    }
  }

  fun addFreehandHighlight(
    pageIndex: Int,
    points: List<NormalizedPoint>,
  ) {
    if (points.size < 2) return
    val book = _uiState.value.book ?: return
    val color = _uiState.value.activeHighlightColor
    viewModelScope.launch {
      try {
        annotationRepository.addHighlight(
          HighlightAnnotation(
            id = 0L,
            bookId = book.id,
            pageIndex = pageIndex,
            color = color,
            geometry = HighlightGeometry.FreehandStroke(points),
            selectedText = null,
            createdAtMs = clock(),
          ),
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(feedback = ReaderFeedback.ErrorMessage(e.message ?: "Gagal menyimpan coretan"))
        }
      }
    }
  }

  fun changeHighlightColor(highlightId: Long, color: HighlighterColor) {
    viewModelScope.launch {
      try {
        annotationRepository.updateHighlightColor(highlightId, color)
        _uiState.update { it.copy(selectedHighlight = null) }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(feedback = ReaderFeedback.ErrorMessage(e.message ?: "Gagal mengubah warna"))
        }
      }
    }
  }

  fun deleteHighlight(highlight: HighlightAnnotation) {
    viewModelScope.launch {
      try {
        lastDeletedHighlight = highlight
        annotationRepository.deleteHighlight(highlight.id)
        _uiState.update {
          it.copy(
            selectedHighlight = null,
            feedback = ReaderFeedback.HighlightDeletedUndoAvailable,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(feedback = ReaderFeedback.ErrorMessage(e.message ?: "Gagal menghapus stabilo"))
        }
      }
    }
  }

  fun undoDeleteHighlight() {
    val target = lastDeletedHighlight ?: return
    lastDeletedHighlight = null
    viewModelScope.launch {
      try {
        annotationRepository.addHighlight(target.copy(id = 0L))
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(feedback = ReaderFeedback.ErrorMessage(e.message ?: "Gagal mengembalikan stabilo"))
        }
      }
    }
  }

  fun addStickyNote(
    pageIndex: Int,
    title: String,
    body: String,
    normX: Float,
    normY: Float,
    color: StickyNoteColor,
    size: StickyNoteSize,
  ) {
    val cleanTitle = title.trim()
    if (cleanTitle.isEmpty()) return
    val book = _uiState.value.book ?: return
    val now = clock()
    viewModelScope.launch {
      try {
        annotationRepository.addStickyNote(
          StickyNoteAnnotation(
            id = 0L,
            bookId = book.id,
            pageIndex = pageIndex,
            title = cleanTitle,
            body = body.trim(),
            normX = normX.coerceIn(0f, 1f),
            normY = normY.coerceIn(0f, 1f),
            color = color,
            size = size,
            createdAtMs = now,
            updatedAtMs = now,
          ),
        )
        _uiState.update {
          it.copy(
            activeStickyColor = color,
            activeStickySize = size,
            activeTool = ReaderTool.READ,
          )
        }
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(feedback = ReaderFeedback.ErrorMessage(e.message ?: "Gagal menyimpan catatan"))
        }
      }
    }
  }

  fun updateStickyNote(
    note: StickyNoteAnnotation,
    newTitle: String,
    newBody: String,
    newColor: StickyNoteColor,
    newSize: StickyNoteSize,
  ) {
    val cleanTitle = newTitle.trim()
    if (cleanTitle.isEmpty()) return
    viewModelScope.launch {
      try {
        annotationRepository.updateStickyNote(
          note.copy(
            title = cleanTitle,
            body = newBody.trim(),
            color = newColor,
            size = newSize,
            updatedAtMs = clock(),
          ),
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(feedback = ReaderFeedback.ErrorMessage(e.message ?: "Gagal memperbarui catatan"))
        }
      }
    }
  }

  fun moveStickyNote(noteId: Long, normX: Float, normY: Float) {
    viewModelScope.launch {
      try {
        annotationRepository.updateStickyNotePosition(
          noteId = noteId,
          normX = normX.coerceIn(0f, 1f),
          normY = normY.coerceIn(0f, 1f),
          updatedAtMs = clock(),
        )
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(feedback = ReaderFeedback.ErrorMessage(e.message ?: "Gagal memindahkan catatan"))
        }
      }
    }
  }

  fun deleteStickyNote(noteId: Long) {
    viewModelScope.launch {
      try {
        annotationRepository.deleteStickyNote(noteId)
      } catch (e: CancellationException) {
        throw e
      } catch (e: Exception) {
        _uiState.update {
          it.copy(feedback = ReaderFeedback.ErrorMessage(e.message ?: "Gagal menghapus catatan"))
        }
      }
    }
  }

  fun consumeFeedback() {
    _uiState.update { it.copy(feedback = null) }
  }

  private fun closeSession() {
    renderJobs.values.forEach { it.cancel() }
    renderJobs.clear()
    thumbnailJobs.values.forEach { it.cancel() }
    thumbnailJobs.clear()
    textJobs.values.forEach { it.cancel() }
    textJobs.clear()
    session?.close()
    session = null
  }

  override fun onCleared() {
    closeSession()
    super.onCleared()
  }

  private companion object {
    const val MAX_UI_THUMBNAILS = 48
  }
}
