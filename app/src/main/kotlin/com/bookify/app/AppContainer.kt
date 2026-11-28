package com.bookify.app

import android.content.Context
import com.bookify.app.data.db.AnnotationRepository
import com.bookify.app.data.db.BookIfyDatabaseHelper
import com.bookify.app.data.db.BookRepository
import com.bookify.app.data.db.SqliteAnnotationRepository
import com.bookify.app.data.db.SqliteBookRepository
import com.bookify.app.data.pdf.AndroidPdfDocumentInspector
import com.bookify.app.data.pdf.AndroidPdfPageEngine
import com.bookify.app.data.pdf.PdfBoxTextExtractor
import com.bookify.app.data.pdf.PdfDocumentInspector
import com.bookify.app.data.pdf.PdfPageEngine
import com.bookify.app.data.pdf.PdfTextExtractor
import com.bookify.app.data.settings.SettingsRepository
import com.bookify.app.data.settings.SharedPreferencesSettingsRepository

class AppContainer(context: Context) {
  private val appContext = context.applicationContext

  val settingsRepository: SettingsRepository by lazy {
    SharedPreferencesSettingsRepository(appContext)
  }

  private val databaseHelper: BookIfyDatabaseHelper by lazy {
    BookIfyDatabaseHelper(appContext)
  }

  val bookRepository: BookRepository by lazy {
    SqliteBookRepository(databaseHelper)
  }

  val annotationRepository: AnnotationRepository by lazy {
    SqliteAnnotationRepository(databaseHelper)
  }

  val pdfInspector: PdfDocumentInspector by lazy {
    AndroidPdfDocumentInspector(appContext)
  }

  val pdfPageEngine: PdfPageEngine by lazy {
    AndroidPdfPageEngine(appContext)
  }

  val pdfTextExtractor: PdfTextExtractor by lazy {
    PdfBoxTextExtractor(appContext)
  }
}
