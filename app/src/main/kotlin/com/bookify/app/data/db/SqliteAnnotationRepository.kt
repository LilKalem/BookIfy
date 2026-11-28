package com.bookify.app.data.db

import android.content.ContentValues
import android.database.Cursor
import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlightGeometryCodec
import com.bookify.app.domain.annotation.HighlighterColor
import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.annotation.StickyNoteSize
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class SqliteAnnotationRepository(
  private val dbHelper: BookIfyDatabaseHelper,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AnnotationRepository {

  private val highlightFlows = ConcurrentHashMap<Long, MutableStateFlow<List<HighlightAnnotation>>>()
  private val stickyFlows = ConcurrentHashMap<Long, MutableStateFlow<List<StickyNoteAnnotation>>>()

  override fun observeHighlights(bookId: Long): Flow<List<HighlightAnnotation>> =
    highlightFlows.getOrPut(bookId) {
      MutableStateFlow(queryHighlightsSync(bookId))
    }.asStateFlow()

  override fun observeStickyNotes(bookId: Long): Flow<List<StickyNoteAnnotation>> =
    stickyFlows.getOrPut(bookId) {
      MutableStateFlow(queryStickyNotesSync(bookId))
    }.asStateFlow()

  override suspend fun addHighlight(highlight: HighlightAnnotation): Long =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val encoded = HighlightGeometryCodec.encode(highlight.geometry)
      val values =
        ContentValues().apply {
          put("book_id", highlight.bookId)
          put("page_index", highlight.pageIndex)
          put("kind", highlight.kindKey)
          put("color_key", highlight.color.key)
          put("geometry_json", encoded)
          put("selected_text", highlight.selectedText)
          put("created_at_ms", highlight.createdAtMs)
        }
      val rowId = db.insertOrThrow("highlights", null, values)
      refreshHighlights(highlight.bookId)
      rowId
    }

  override suspend fun updateHighlightColor(highlightId: Long, color: HighlighterColor) =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val bookId = findBookIdForRow("highlights", highlightId)
      val values = ContentValues().apply { put("color_key", color.key) }
      db.update("highlights", values, "id = ?", arrayOf(highlightId.toString()))
      if (bookId != null) refreshHighlights(bookId)
    }

  override suspend fun deleteHighlight(highlightId: Long) =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val bookId = findBookIdForRow("highlights", highlightId)
      db.delete("highlights", "id = ?", arrayOf(highlightId.toString()))
      if (bookId != null) refreshHighlights(bookId)
    }

  override suspend fun addStickyNote(note: StickyNoteAnnotation): Long =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val values =
        ContentValues().apply {
          put("book_id", note.bookId)
          put("page_index", note.pageIndex)
          put("title", note.title.trim())
          put("body", note.body)
          put("norm_x", note.normX.coerceIn(0f, 1f))
          put("norm_y", note.normY.coerceIn(0f, 1f))
          put("color_key", note.color.key)
          put("size_key", note.size.key)
          put("created_at_ms", note.createdAtMs)
          put("updated_at_ms", note.updatedAtMs)
        }
      val rowId = db.insertOrThrow("sticky_notes", null, values)
      refreshStickyNotes(note.bookId)
      rowId
    }

  override suspend fun updateStickyNote(note: StickyNoteAnnotation) =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val values =
        ContentValues().apply {
          put("title", note.title.trim())
          put("body", note.body)
          put("norm_x", note.normX.coerceIn(0f, 1f))
          put("norm_y", note.normY.coerceIn(0f, 1f))
          put("color_key", note.color.key)
          put("size_key", note.size.key)
          put("updated_at_ms", note.updatedAtMs)
        }
      db.update("sticky_notes", values, "id = ?", arrayOf(note.id.toString()))
      refreshStickyNotes(note.bookId)
    }

  override suspend fun updateStickyNotePosition(
    noteId: Long,
    normX: Float,
    normY: Float,
    updatedAtMs: Long,
  ) =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val bookId = findBookIdForRow("sticky_notes", noteId)
      val values =
        ContentValues().apply {
          put("norm_x", normX.coerceIn(0f, 1f))
          put("norm_y", normY.coerceIn(0f, 1f))
          put("updated_at_ms", updatedAtMs)
        }
      db.update("sticky_notes", values, "id = ?", arrayOf(noteId.toString()))
      if (bookId != null) refreshStickyNotes(bookId)
    }

  override suspend fun deleteStickyNote(noteId: Long) =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val bookId = findBookIdForRow("sticky_notes", noteId)
      db.delete("sticky_notes", "id = ?", arrayOf(noteId.toString()))
      if (bookId != null) refreshStickyNotes(bookId)
    }

  private fun findBookIdForRow(table: String, rowId: Long): Long? =
    dbHelper.readableDatabase
      .rawQuery("SELECT book_id FROM $table WHERE id = ? LIMIT 1", arrayOf(rowId.toString()))
      .use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }

  private fun refreshHighlights(bookId: Long) {
    highlightFlows[bookId]?.value = queryHighlightsSync(bookId)
  }

  private fun refreshStickyNotes(bookId: Long) {
    stickyFlows[bookId]?.value = queryStickyNotesSync(bookId)
  }

  private fun queryHighlightsSync(bookId: Long): List<HighlightAnnotation> {
    val db = dbHelper.readableDatabase
    val list = mutableListOf<HighlightAnnotation>()
    db.rawQuery(
      "SELECT * FROM highlights WHERE book_id = ? ORDER BY page_index ASC, created_at_ms ASC",
      arrayOf(bookId.toString()),
    ).use { cursor ->
      while (cursor.moveToNext()) {
        list.add(cursor.toHighlight())
      }
    }
    return list.toList()
  }

  private fun queryStickyNotesSync(bookId: Long): List<StickyNoteAnnotation> {
    val db = dbHelper.readableDatabase
    val list = mutableListOf<StickyNoteAnnotation>()
    db.rawQuery(
      "SELECT * FROM sticky_notes WHERE book_id = ? ORDER BY page_index ASC, created_at_ms ASC",
      arrayOf(bookId.toString()),
    ).use { cursor ->
      while (cursor.moveToNext()) {
        list.add(cursor.toStickyNote())
      }
    }
    return list.toList()
  }

  private fun Cursor.toHighlight(): HighlightAnnotation {
    val rawGeometry = getString(getColumnIndexOrThrow("geometry_json"))
    val geometry = HighlightGeometryCodec.decode(rawGeometry)
    return HighlightAnnotation(
      id = getLong(getColumnIndexOrThrow("id")),
      bookId = getLong(getColumnIndexOrThrow("book_id")),
      pageIndex = getInt(getColumnIndexOrThrow("page_index")),
      color = HighlighterColor.fromKey(getString(getColumnIndexOrThrow("color_key"))),
      geometry = geometry,
      selectedText = getString(getColumnIndexOrThrow("selected_text")),
      createdAtMs = getLong(getColumnIndexOrThrow("created_at_ms")),
    )
  }

  private fun Cursor.toStickyNote(): StickyNoteAnnotation =
    StickyNoteAnnotation(
      id = getLong(getColumnIndexOrThrow("id")),
      bookId = getLong(getColumnIndexOrThrow("book_id")),
      pageIndex = getInt(getColumnIndexOrThrow("page_index")),
      title = getString(getColumnIndexOrThrow("title")),
      body = getString(getColumnIndexOrThrow("body")),
      normX = getFloat(getColumnIndexOrThrow("norm_x")).coerceIn(0f, 1f),
      normY = getFloat(getColumnIndexOrThrow("norm_y")).coerceIn(0f, 1f),
      color = StickyNoteColor.fromKey(getString(getColumnIndexOrThrow("color_key"))),
      size = StickyNoteSize.fromKey(getString(getColumnIndexOrThrow("size_key"))),
      createdAtMs = getLong(getColumnIndexOrThrow("created_at_ms")),
      updatedAtMs = getLong(getColumnIndexOrThrow("updated_at_ms")),
    )
}
