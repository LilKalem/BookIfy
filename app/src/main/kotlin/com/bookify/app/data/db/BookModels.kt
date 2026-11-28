package com.bookify.app.data.db

enum class ReadingStatus(val key: String) {
  TO_READ("TO_READ"),
  READING("READING"),
  FINISHED("FINISHED");

  companion object {
    fun fromKey(raw: String?): ReadingStatus =
      entries.firstOrNull { it.key == raw } ?: TO_READ
  }
}

data class BookRecord(
  val id: Long,
  val title: String,
  val uriString: String,
  val pageCount: Int,
  val lastPageIndex: Int,
  val readingStatus: ReadingStatus,
  val coverPath: String?,
  val fileSizeBytes: Long,
  val addedAtMs: Long,
  val lastOpenedAtMs: Long,
) {
  val safeLastPageIndex: Int
    get() = if (pageCount <= 0) 0 else lastPageIndex.coerceIn(0, pageCount - 1)

  val progressFraction: Float
    get() =
      if (pageCount <= 0) {
        0f
      } else {
        ((safeLastPageIndex + 1).toFloat() / pageCount.toFloat()).coerceIn(0f, 1f)
      }
}
