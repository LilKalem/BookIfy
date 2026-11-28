package com.bookify.app.ui.bookshelf

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.bookify.app.data.db.BookRecord
import com.bookify.app.data.db.ReadingStatus
import com.bookify.app.data.settings.AppThemeMode
import com.bookify.app.ui.theme.BookIfyTheme
import org.junit.Rule
import org.junit.Test

class BookshelfScreenTest {
  @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

  @Test
  fun emptyState_displaysAddFirstPdfButton() {
    composeTestRule.setContent {
      BookIfyTheme(themeMode = AppThemeMode.DARK) {
        BookshelfScreen(
          uiState = BookshelfUiState.Empty,
          onAddPdfClick = {},
          onSearchQueryChanged = {},
          onOpenBookClick = {},
          onRelinkBookClick = {},
          onDeleteBookConfirmed = {},
          onRetryClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Rak Bukumu Masih Kosong").assertExists()
    composeTestRule.onNodeWithText("Tambah PDF Pertama").assertExists()
  }

  @Test
  fun contentState_displaysBookTitleAndContinueCard() {
    val sample =
      BookRecord(
        id = 1L,
        title = "Pemrograman Kotlin Praktis",
        uriString = "content://1",
        pageCount = 120,
        lastPageIndex = 14,
        readingStatus = ReadingStatus.READING,
        coverPath = null,
        fileSizeBytes = 1024L,
        addedAtMs = 1L,
        lastOpenedAtMs = 2L,
      )

    composeTestRule.setContent {
      BookIfyTheme(themeMode = AppThemeMode.DARK) {
        BookshelfScreen(
          uiState =
            BookshelfUiState.Content(
              recentBook = sample,
              books = listOf(sample),
              allBooksCount = 1,
              searchQuery = "",
              missingBookIds = emptySet(),
              isImporting = false,
            ),
          onAddPdfClick = {},
          onSearchQueryChanged = {},
          onOpenBookClick = {},
          onRelinkBookClick = {},
          onDeleteBookConfirmed = {},
          onRetryClick = {},
        )
      }
    }

    composeTestRule.onNodeWithText("Lanjutkan Membaca").assertExists()
    composeTestRule.onAllNodesWithText("Hal 15 / 120").assertCountEquals(2)
  }
}
