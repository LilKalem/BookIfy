package com.bookify.app.data.db

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class BookIfyDatabaseHelper(context: Context) :
  SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

  override fun onConfigure(db: SQLiteDatabase) {
    super.onConfigure(db)
    db.setForeignKeyConstraintsEnabled(true)
  }

  override fun onCreate(db: SQLiteDatabase) {
    db.execSQL(
      """
      CREATE TABLE books (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        title TEXT NOT NULL,
        uri TEXT NOT NULL UNIQUE,
        page_count INTEGER NOT NULL,
        last_page_index INTEGER NOT NULL DEFAULT 0,
        reading_status TEXT NOT NULL DEFAULT 'TO_READ',
        cover_path TEXT,
        file_size_bytes INTEGER NOT NULL DEFAULT 0,
        added_at_ms INTEGER NOT NULL,
        last_opened_at_ms INTEGER NOT NULL
      )
      """.trimIndent(),
    )

    db.execSQL(
      """
      CREATE TABLE highlights (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        book_id INTEGER NOT NULL REFERENCES books(id) ON DELETE CASCADE,
        page_index INTEGER NOT NULL,
        kind TEXT NOT NULL,
        color_key TEXT NOT NULL,
        geometry_json TEXT NOT NULL,
        selected_text TEXT,
        created_at_ms INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    db.execSQL("CREATE INDEX idx_highlights_book_page ON highlights(book_id, page_index)")

    db.execSQL(
      """
      CREATE TABLE sticky_notes (
        id INTEGER PRIMARY KEY AUTOINCREMENT,
        book_id INTEGER NOT NULL REFERENCES books(id) ON DELETE CASCADE,
        page_index INTEGER NOT NULL,
        title TEXT NOT NULL,
        body TEXT NOT NULL,
        norm_x REAL NOT NULL,
        norm_y REAL NOT NULL,
        color_key TEXT NOT NULL,
        size_key TEXT NOT NULL,
        created_at_ms INTEGER NOT NULL,
        updated_at_ms INTEGER NOT NULL
      )
      """.trimIndent(),
    )
    db.execSQL("CREATE INDEX idx_sticky_notes_book_page ON sticky_notes(book_id, page_index)")
  }

  override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
    // Future schema migrations go here.
  }

  companion object {
    private const val DB_NAME = "bookify.db"
    private const val DB_VERSION = 1
  }
}
