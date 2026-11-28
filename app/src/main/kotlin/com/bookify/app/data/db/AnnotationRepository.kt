package com.bookify.app.data.db

import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlighterColor
import com.bookify.app.domain.annotation.StickyNoteAnnotation
import kotlinx.coroutines.flow.Flow

interface AnnotationRepository {
  fun observeHighlights(bookId: Long): Flow<List<HighlightAnnotation>>

  fun observeStickyNotes(bookId: Long): Flow<List<StickyNoteAnnotation>>

  suspend fun addHighlight(highlight: HighlightAnnotation): Long

  suspend fun updateHighlightColor(highlightId: Long, color: HighlighterColor)

  suspend fun deleteHighlight(highlightId: Long)

  suspend fun addStickyNote(note: StickyNoteAnnotation): Long

  suspend fun updateStickyNote(note: StickyNoteAnnotation)

  suspend fun updateStickyNotePosition(
    noteId: Long,
    normX: Float,
    normY: Float,
    updatedAtMs: Long,
  )

  suspend fun deleteStickyNote(noteId: Long)
}
