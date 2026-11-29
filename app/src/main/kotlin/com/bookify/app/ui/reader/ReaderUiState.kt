package com.bookify.app.ui.reader

import android.graphics.Bitmap
import com.bookify.app.data.db.BookRecord
import com.bookify.app.data.pdf.PageTextResult
import com.bookify.app.data.pdf.PdfOpenError
import com.bookify.app.data.settings.PageLayoutPreference
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlighterColor
import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.annotation.StickyNoteSize
import com.bookify.app.domain.reader.PageDimensions
import com.bookify.app.domain.reader.PaperTextureStyle
import com.bookify.app.domain.reader.ReaderDisplayMath

enum class ReaderTool {
  READ,
  HIGHLIGHT,
  STICKY_NOTE,
}

enum class HighlightInputMode {
  AUTO_TEXT,
  MANUAL_STROKE,
}

sealed interface ReaderLoadState {
  data object Loading : ReaderLoadState

  data object Ready : ReaderLoadState

  data class Error(
    val error: PdfOpenError,
    val bookTitle: String?,
  ) : ReaderLoadState
}

sealed interface ReaderFeedback {
  data object HighlightDeletedUndoAvailable : ReaderFeedback

  data object ScannedPageHint : ReaderFeedback

  data class ErrorMessage(val detail: String) : ReaderFeedback
}

data class ReaderUiState(
  val loadState: ReaderLoadState = ReaderLoadState.Loading,
  val book: BookRecord? = null,
  val pageDimensions: List<PageDimensions> = emptyList(),
  val currentPageIndex: Int = 0,
  val paperFilter: PaperFilterMode = PaperFilterMode.WARM_PARCHMENT,
  val readerBrightness: Float? = null,
  val readerWarmth: Float = 0f,
  val paperTexture: PaperTextureStyle = PaperTextureStyle.FINE_GRAIN,
  val paperTextureIntensity: Float = ReaderDisplayMath.DEFAULT_TEXTURE_INTENSITY,
  val pageLayoutPreference: PageLayoutPreference = PageLayoutPreference.AUTO,
  val flipSoundEnabled: Boolean = true,
  val isHudVisible: Boolean = true,
  val showAnnotations: Boolean = true,
  val activeTool: ReaderTool = ReaderTool.READ,
  val activeHighlightColor: HighlighterColor = HighlighterColor.SOLAR_YELLOW,
  val highlightInputMode: HighlightInputMode = HighlightInputMode.AUTO_TEXT,
  val activeStickyColor: StickyNoteColor = StickyNoteColor.LEMON_YELLOW,
  val activeStickySize: StickyNoteSize = StickyNoteSize.COMPACT,
  val highlightsByPage: Map<Int, List<HighlightAnnotation>> = emptyMap(),
  val stickyNotesByPage: Map<Int, List<StickyNoteAnnotation>> = emptyMap(),
  val pageBitmaps: Map<Int, Bitmap> = emptyMap(),
  val thumbnailBitmaps: Map<Int, Bitmap> = emptyMap(),
  val pageTextStates: Map<Int, PageTextResult> = emptyMap(),
  val selectedHighlight: HighlightAnnotation? = null,
  val feedback: ReaderFeedback? = null,
)
