package com.bookify.app.data.db

import kotlinx.coroutines.flow.Flow

interface BookRepository {
  fun observeBooks(): Flow<List<BookRecord>>

  suspend fun getBookById(id: Long): BookRecord?

  suspend fun findBookByUri(uriString: String): BookRecord?

  suspend fun insertBook(book: BookRecord): Long

  suspend fun updateLastPage(bookId: Long, pageIndex: Int, openedAtMs: Long)

  suspend fun updateReadingStatus(bookId: Long, status: ReadingStatus)

  suspend fun relinkBookUri(
    bookId: Long,
    newUriString: String,
    newPageCount: Int,
    newCoverPath: String?,
    fileSizeBytes: Long,
  )

  suspend fun deleteBook(bookId: Long)
}
