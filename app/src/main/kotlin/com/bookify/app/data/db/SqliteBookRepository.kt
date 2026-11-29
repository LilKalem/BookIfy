package com.bookify.app.data.db

import android.content.ContentValues
import android.database.Cursor
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext

class SqliteBookRepository(
  private val dbHelper: BookIfyDatabaseHelper,
  private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : BookRepository {

  private val booksFlow = MutableStateFlow(queryAllBooksSync())

  override fun observeBooks(): Flow<List<BookRecord>> = booksFlow.asStateFlow()

  override suspend fun getBookById(id: Long): BookRecord? =
    withContext(ioDispatcher) {
      val db = dbHelper.readableDatabase
      db.rawQuery("SELECT * FROM books WHERE id = ? LIMIT 1", arrayOf(id.toString())).use { cursor ->
        if (cursor.moveToFirst()) cursor.toBookRecord() else null
      }
    }

  override suspend fun findBookByUri(uriString: String): BookRecord? =
    withContext(ioDispatcher) {
      val db = dbHelper.readableDatabase
      db.rawQuery("SELECT * FROM books WHERE uri = ? LIMIT 1", arrayOf(uriString)).use { cursor ->
        if (cursor.moveToFirst()) cursor.toBookRecord() else null
      }
    }

  override suspend fun insertBook(book: BookRecord): Long =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val values =
        ContentValues().apply {
          put("title", book.title)
          put("uri", book.uriString)
          put("page_count", book.pageCount)
          put("last_page_index", book.lastPageIndex)
          put("reading_status", book.readingStatus.key)
          put("cover_path", book.coverPath)
          put("file_size_bytes", book.fileSizeBytes)
          put("added_at_ms", book.addedAtMs)
          put("last_opened_at_ms", book.lastOpenedAtMs)
        }
      val rowId = db.insertOrThrow("books", null, values)
      refreshFlowSync()
      rowId
    }

  override suspend fun updateLastPage(bookId: Long, pageIndex: Int, openedAtMs: Long) =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val rowInfo =
        db.rawQuery(
          "SELECT page_count, reading_status FROM books WHERE id = ? LIMIT 1",
          arrayOf(bookId.toString()),
        ).use {
          if (it.moveToFirst()) it.getInt(0) to it.getString(1) else 0 to null
        }
      val pageCount = rowInfo.first
      val existingStatus = ReadingStatus.fromKey(rowInfo.second)
      val clampedPage = if (pageCount > 0) pageIndex.coerceIn(0, pageCount - 1) else 0
      val nextStatus =
        when {
          pageCount > 1 && clampedPage >= pageCount - 1 -> ReadingStatus.FINISHED
          clampedPage > 0 -> ReadingStatus.READING
          else -> existingStatus
        }
      val values =
        ContentValues().apply {
          put("last_page_index", clampedPage)
          put("last_opened_at_ms", openedAtMs)
          put("reading_status", nextStatus.key)
        }
      db.update("books", values, "id = ?", arrayOf(bookId.toString()))
      refreshFlowSync()
    }

  override suspend fun updateReadingStatus(bookId: Long, status: ReadingStatus) =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val values = ContentValues().apply { put("reading_status", status.key) }
      db.update("books", values, "id = ?", arrayOf(bookId.toString()))
      refreshFlowSync()
    }

  override suspend fun relinkBookUri(
    bookId: Long,
    newUriString: String,
    newPageCount: Int,
    newCoverPath: String?,
    fileSizeBytes: Long,
  ) =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val oldBook =
        db.rawQuery("SELECT cover_path, last_page_index FROM books WHERE id = ? LIMIT 1", arrayOf(bookId.toString())).use {
          if (it.moveToFirst()) {
            it.getString(0) to it.getInt(1)
          } else {
            null
          }
        }
      val clampedLastPage =
        if (oldBook != null && newPageCount > 0) {
          oldBook.second.coerceIn(0, newPageCount - 1)
        } else {
          0
        }
      val values =
        ContentValues().apply {
          put("uri", newUriString)
          put("page_count", newPageCount)
          put("last_page_index", clampedLastPage)
          put("cover_path", newCoverPath)
          put("file_size_bytes", fileSizeBytes)
        }
      db.update("books", values, "id = ?", arrayOf(bookId.toString()))
      val oldCoverPath = oldBook?.first
      if (!oldCoverPath.isNullOrBlank() && oldCoverPath != newCoverPath) {
        runCatching { File(oldCoverPath).delete() }
      }
      refreshFlowSync()
    }

  override suspend fun deleteBook(bookId: Long) =
    withContext(ioDispatcher) {
      val db = dbHelper.writableDatabase
      val coverPath =
        db.rawQuery("SELECT cover_path FROM books WHERE id = ? LIMIT 1", arrayOf(bookId.toString())).use {
          if (it.moveToFirst()) it.getString(0) else null
        }
      db.delete("books", "id = ?", arrayOf(bookId.toString()))
      if (!coverPath.isNullOrBlank()) {
        runCatching { File(coverPath).delete() }
      }
      refreshFlowSync()
    }

  private fun refreshFlowSync() {
    booksFlow.value = queryAllBooksSync()
  }

  private fun queryAllBooksSync(): List<BookRecord> {
    val db = dbHelper.readableDatabase
    val list = mutableListOf<BookRecord>()
    db.rawQuery("SELECT * FROM books ORDER BY last_opened_at_ms DESC, added_at_ms DESC", null).use { cursor ->
      while (cursor.moveToNext()) {
        list.add(cursor.toBookRecord())
      }
    }
    return list.toList()
  }

  private fun Cursor.toBookRecord(): BookRecord =
    BookRecord(
      id = getLong(getColumnIndexOrThrow("id")),
      title = getString(getColumnIndexOrThrow("title")),
      uriString = getString(getColumnIndexOrThrow("uri")),
      pageCount = getInt(getColumnIndexOrThrow("page_count")),
      lastPageIndex = getInt(getColumnIndexOrThrow("last_page_index")),
      readingStatus = ReadingStatus.fromKey(getString(getColumnIndexOrThrow("reading_status"))),
      coverPath = getString(getColumnIndexOrThrow("cover_path")),
      fileSizeBytes = getLong(getColumnIndexOrThrow("file_size_bytes")),
      addedAtMs = getLong(getColumnIndexOrThrow("added_at_ms")),
      lastOpenedAtMs = getLong(getColumnIndexOrThrow("last_opened_at_ms")),
    )
}
