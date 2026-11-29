package com.bookify.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import com.bookify.app.ui.bookshelf.BookshelfMessage
import com.bookify.app.ui.bookshelf.BookshelfScreen
import com.bookify.app.ui.bookshelf.BookshelfViewModel
import com.bookify.app.ui.common.toUserMessage
import com.bookify.app.ui.reader.ReaderScreen
import com.bookify.app.ui.reader.ReaderViewModel
import com.bookify.app.ui.settings.SettingsScreen
import com.bookify.app.ui.settings.SettingsViewModel
import com.bookify.app.ui.theme.isDarkThemeResolved

@Composable
fun MainNavigation(container: AppContainer) {
  val backStack = rememberNavBackStack(BookshelfKey)
  val currentKey = backStack.lastOrNull()
  val isReaderActive = currentKey is ReaderKey
  val settings by container.settingsRepository.settings.collectAsStateWithLifecycle()
  val isDarkTheme = isDarkThemeResolved(settings.themeMode)

  val bookshelfViewModel: BookshelfViewModel = viewModel {
    BookshelfViewModel(
      bookRepository = container.bookRepository,
      pdfInspector = container.pdfInspector,
    )
  }
  val bookshelfUiState by bookshelfViewModel.uiState.collectAsStateWithLifecycle()
  val pendingMessage by bookshelfViewModel.pendingMessage.collectAsStateWithLifecycle()
  val openBookIdEvent by bookshelfViewModel.openBookIdEvent.collectAsStateWithLifecycle()

  val snackbarHostState = remember { SnackbarHostState() }
  var pendingRelinkBookId by remember { mutableStateOf<Long?>(null) }

  val addPdfLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      if (uri != null) {
        bookshelfViewModel.onPdfSelected(uri.toString())
      }
    }

  val relinkPdfLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
      val targetId = pendingRelinkBookId
      pendingRelinkBookId = null
      if (uri != null && targetId != null) {
        bookshelfViewModel.onRelinkPdfSelected(targetId, uri.toString())
      }
    }

  LaunchedEffect(openBookIdEvent) {
    val bookId = openBookIdEvent ?: return@LaunchedEffect
    bookshelfViewModel.consumeOpenBookEvent()
    if (backStack.lastOrNull() != ReaderKey(bookId)) {
      backStack.add(ReaderKey(bookId))
    }
  }

  val resolvedFeedbackText: String? =
    when (val msg = pendingMessage) {
      BookshelfMessage.DuplicateOpened -> stringResource(R.string.bookshelf_duplicate_opened)
      BookshelfMessage.RelinkSuccess -> stringResource(R.string.bookshelf_relink_success)
      BookshelfMessage.DeleteSuccess -> stringResource(R.string.bookshelf_delete_success)
      is BookshelfMessage.PdfError -> msg.error.toUserMessage()
      is BookshelfMessage.GenericError -> msg.detail
      null -> null
    }

  LaunchedEffect(pendingMessage, resolvedFeedbackText) {
    val text = resolvedFeedbackText ?: return@LaunchedEffect
    snackbarHostState.showSnackbar(text)
    bookshelfViewModel.consumeMessage()
  }

  BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val useRail = maxWidth >= 600.dp && !isReaderActive
    val useBottomBar = !useRail && !isReaderActive

    Scaffold(
      snackbarHost = {
        if (!isReaderActive) {
          SnackbarHost(hostState = snackbarHostState)
        }
      },
      bottomBar = {
        if (useBottomBar) {
          NavigationBar(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            tonalElevation = 0.dp,
          ) {
            NavigationBarItem(
              selected = currentKey == BookshelfKey,
              onClick = {
                if (currentKey != BookshelfKey) {
                  backStack.clear()
                  backStack.add(BookshelfKey)
                }
              },
              icon = {
                Icon(
                  painter = painterResource(R.drawable.ic_bookshelf),
                  contentDescription = stringResource(R.string.nav_bookshelf),
                )
              },
              label = { Text(stringResource(R.string.nav_bookshelf)) },
              colors =
                NavigationBarItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
            NavigationBarItem(
              selected = currentKey == SettingsKey,
              onClick = {
                if (currentKey != SettingsKey) {
                  backStack.clear()
                  backStack.add(BookshelfKey)
                  backStack.add(SettingsKey)
                }
              },
              icon = {
                Icon(
                  painter = painterResource(R.drawable.ic_settings),
                  contentDescription = stringResource(R.string.nav_settings),
                )
              },
              label = { Text(stringResource(R.string.nav_settings)) },
              colors =
                NavigationBarItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  selectedTextColor = MaterialTheme.colorScheme.primary,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                  unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                  unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
          }
        }
      },
    ) { innerPadding ->
      Row(
        modifier =
          Modifier.fillMaxSize()
            .then(if (isReaderActive) Modifier else Modifier.padding(innerPadding)),
      ) {
        if (useRail) {
          NavigationRail(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
          ) {
            NavigationRailItem(
              selected = currentKey == BookshelfKey,
              onClick = {
                if (currentKey != BookshelfKey) {
                  backStack.clear()
                  backStack.add(BookshelfKey)
                }
              },
              icon = {
                Icon(
                  painter = painterResource(R.drawable.ic_bookshelf),
                  contentDescription = stringResource(R.string.nav_bookshelf),
                )
              },
              label = { Text(stringResource(R.string.nav_bookshelf)) },
              colors =
                NavigationRailItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
            NavigationRailItem(
              selected = currentKey == SettingsKey,
              onClick = {
                if (currentKey != SettingsKey) {
                  backStack.clear()
                  backStack.add(BookshelfKey)
                  backStack.add(SettingsKey)
                }
              },
              icon = {
                Icon(
                  painter = painterResource(R.drawable.ic_settings),
                  contentDescription = stringResource(R.string.nav_settings),
                )
              },
              label = { Text(stringResource(R.string.nav_settings)) },
              colors =
                NavigationRailItemDefaults.colors(
                  selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                  indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                ),
            )
          }
        }

        NavDisplay(
          backStack = backStack,
          onBack = { backStack.removeLastOrNull() },
          entryDecorators =
            listOf(
              rememberSaveableStateHolderNavEntryDecorator(),
              rememberViewModelStoreNavEntryDecorator(),
            ),
          modifier = Modifier.weight(1f).fillMaxSize(),
          entryProvider =
            entryProvider {
              entry<BookshelfKey> {
                BookshelfScreen(
                  uiState = bookshelfUiState,
                  onAddPdfClick = { addPdfLauncher.launch(arrayOf("application/pdf")) },
                  onSearchQueryChanged = bookshelfViewModel::onSearchQueryChanged,
                  onOpenBookClick = { bookId -> backStack.add(ReaderKey(bookId)) },
                  onRelinkBookClick = { bookId ->
                    pendingRelinkBookId = bookId
                    relinkPdfLauncher.launch(arrayOf("application/pdf"))
                  },
                  onDeleteBookConfirmed = bookshelfViewModel::onDeleteBookConfirmed,
                  onRetryClick = bookshelfViewModel::refreshAvailability,
                  onStatusFilterSelected = bookshelfViewModel::onStatusFilterSelected,
                  onSortOrderSelected = bookshelfViewModel::onSortOrderSelected,
                  onUpdateReadingStatus = bookshelfViewModel::onUpdateReadingStatus,
                )
              }

              entry<SettingsKey> {
                val settingsVm: SettingsViewModel = viewModel {
                  SettingsViewModel(container.settingsRepository)
                }
                val currentSettings by settingsVm.settings.collectAsStateWithLifecycle()
                SettingsScreen(
                  settings = currentSettings,
                  onThemeSelected = settingsVm::onThemeModeSelected,
                  onPaperFilterSelected = settingsVm::onDefaultPaperFilterSelected,
                  onPageLayoutSelected = settingsVm::onDefaultPageLayoutSelected,
                  onFlipSoundToggled = settingsVm::onFlipSoundToggled,
                  onPaperTextureSelected = settingsVm::onPaperTextureSelected,
                )
              }

              entry<ReaderKey> { key ->
                val readerVm: ReaderViewModel = viewModel(key = "reader_${key.bookId}") {
                  ReaderViewModel(
                    bookId = key.bookId,
                    bookRepository = container.bookRepository,
                    annotationRepository = container.annotationRepository,
                    settingsRepository = container.settingsRepository,
                    pdfPageEngine = container.pdfPageEngine,
                    pdfTextExtractor = container.pdfTextExtractor,
                  )
                }
                val readerState by readerVm.uiState.collectAsStateWithLifecycle()
                ReaderScreen(
                  state = readerState,
                  isDarkTheme = isDarkTheme,
                  onBackClick = { backStack.removeLastOrNull() },
                  onRetryOpen = readerVm::retryOpen,
                  onGoToPage = readerVm::goToPage,
                  onToggleHud = readerVm::toggleHud,
                  onToggleAnnotations = readerVm::toggleAnnotationsVisibility,
                  onToggleFlipSound = readerVm::toggleFlipSound,
                  onTogglePageLayout = readerVm::togglePageLayout,
                  onSelectTool = readerVm::selectTool,
                  onSelectHighlightColor = readerVm::selectHighlightColor,
                  onSelectHighlightInputMode = readerVm::selectHighlightInputMode,
                  onSelectStickyColor = readerVm::selectStickyColor,
                  onRequestSpreadWindow = readerVm::requestSpreadWindow,
                  onRequestThumbnail = readerVm::requestThumbnail,
                  onRequestPageText = readerVm::requestPageText,
                  onCreateTextHighlight = readerVm::addTextHighlight,
                  onCreateFreehandHighlight = readerVm::addFreehandHighlight,
                  onSelectExistingHighlight = readerVm::selectExistingHighlight,
                  onChangeHighlightColor = readerVm::changeHighlightColor,
                  onDeleteHighlight = readerVm::deleteHighlight,
                  onUndoDeleteHighlight = readerVm::undoDeleteHighlight,
                  onAddStickyNote = readerVm::addStickyNote,
                  onUpdateStickyNote = readerVm::updateStickyNote,
                  onMoveStickyNote = readerVm::moveStickyNote,
                  onDeleteStickyNote = readerVm::deleteStickyNote,
                  onConsumeFeedback = readerVm::consumeFeedback,
                  onSelectPaperFilter = readerVm::setPaperFilter,
                  onBrightnessChange = readerVm::setReaderBrightness,
                  onWarmthChange = readerVm::setReaderWarmth,
                  onSelectPaperTexture = readerVm::setPaperTexture,
                  onTextureIntensityChange = readerVm::setPaperTextureIntensity,
                  onResetDisplaySettings = readerVm::resetDisplaySettings,
                )
              }
            },
        )
      }
    }
  }
}
