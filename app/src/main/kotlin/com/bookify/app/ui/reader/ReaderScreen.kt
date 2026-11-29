package com.bookify.app.ui.reader

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.bookify.app.R
import com.bookify.app.data.db.BookRecord
import com.bookify.app.data.db.ReadingStatus
import com.bookify.app.data.settings.AppThemeMode
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlightGeometry
import com.bookify.app.domain.annotation.HighlighterColor
import com.bookify.app.domain.annotation.NormalizedPoint
import com.bookify.app.domain.annotation.NormalizedRect
import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.annotation.StickyNoteSize
import com.bookify.app.domain.reader.BookSpread
import com.bookify.app.domain.reader.PageDimensions
import com.bookify.app.domain.reader.PaperTextureStyle
import com.bookify.app.domain.reader.ReaderDisplayMath
import com.bookify.app.domain.reader.SpreadLayoutCalculator
import com.bookify.app.ui.common.toUserMessage
import com.bookify.app.ui.reader.annotation.StickyNoteDialogSheet
import com.bookify.app.ui.reader.annotation.StickyNoteEditorTarget
import com.bookify.app.ui.theme.BookIfyTheme
import kotlinx.coroutines.launch

@Composable
fun ReaderScreen(
  state: ReaderUiState,
  isDarkTheme: Boolean,
  onBackClick: () -> Unit,
  onRetryOpen: () -> Unit,
  onGoToPage: (Int) -> Unit,
  onToggleHud: () -> Unit,
  onToggleAnnotations: () -> Unit,
  onToggleFlipSound: () -> Unit,
  onTogglePageLayout: (viewportIsWide: Boolean) -> Unit,
  onSelectTool: (ReaderTool) -> Unit,
  onSelectHighlightColor: (HighlighterColor) -> Unit,
  onSelectHighlightInputMode: (HighlightInputMode) -> Unit,
  onRequestSpreadWindow: (List<BookSpread>, Int, Int, Int) -> Unit,
  onRequestThumbnail: (Int) -> Unit,
  onRequestPageText: (Int) -> Unit,
  onCreateTextHighlight: (Int, List<NormalizedRect>, String?) -> Unit,
  onCreateFreehandHighlight: (Int, List<NormalizedPoint>) -> Unit,
  onSelectExistingHighlight: (HighlightAnnotation?) -> Unit,
  onChangeHighlightColor: (Long, HighlighterColor) -> Unit,
  onDeleteHighlight: (HighlightAnnotation) -> Unit,
  onUndoDeleteHighlight: () -> Unit,
  onAddStickyNote: (Int, String, String, Float, Float, StickyNoteColor, StickyNoteSize) -> Unit,
  onUpdateStickyNote: (StickyNoteAnnotation, String, String, StickyNoteColor, StickyNoteSize) -> Unit,
  onMoveStickyNote: (Long, Float, Float) -> Unit,
  onDeleteStickyNote: (Long) -> Unit,
  onConsumeFeedback: () -> Unit,
  modifier: Modifier = Modifier,
  onSelectStickyColor: (StickyNoteColor) -> Unit = {},
  onSelectPaperFilter: (PaperFilterMode) -> Unit = {},
  onBrightnessChange: (Float?) -> Unit = {},
  onWarmthChange: (Float) -> Unit = {},
  onSelectPaperTexture: (PaperTextureStyle) -> Unit = {},
  onTextureIntensityChange: (Float) -> Unit = {},
  onResetDisplaySettings: () -> Unit = {},
) {
  val context = LocalContext.current
  val hostActivity = remember(context) { context.findActivity() }
  val snackbarHostState = remember { SnackbarHostState() }
  val scope = rememberCoroutineScope()
  var showThumbnails by remember { mutableStateOf(false) }
  var showDisplaySheet by remember { mutableStateOf(false) }
  var stickyEditorTarget by remember { mutableStateOf<StickyNoteEditorTarget?>(null) }
  val zoomState = remember { BookZoomState() }
  val flagDragController = remember { StickyFlagDragController() }

  val brightnessOutput =
    remember(state.readerBrightness) {
      ReaderDisplayMath.resolveBrightness(state.readerBrightness)
    }

  LaunchedEffect(hostActivity, brightnessOutput.windowBrightness) {
    val window = hostActivity?.window ?: return@LaunchedEffect
    val lp = window.attributes
    if (lp.screenBrightness != brightnessOutput.windowBrightness) {
      lp.screenBrightness = brightnessOutput.windowBrightness
      window.attributes = lp
    }
  }

  DisposableEffect(hostActivity) {
    onDispose {
      val window = hostActivity?.window ?: return@onDispose
      val lp = window.attributes
      if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
        lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = lp
      }
    }
  }

  val deletedMsg = stringResource(R.string.reader_highlight_deleted)
  val undoLabel = stringResource(R.string.action_undo)
  val scannedMsg = stringResource(R.string.reader_highlight_scanned_hint)

  LaunchedEffect(state.feedback) {
    when (val fb = state.feedback) {
      ReaderFeedback.HighlightDeletedUndoAvailable -> {
        val result =
          snackbarHostState.showSnackbar(
            message = deletedMsg,
            actionLabel = undoLabel,
            duration = SnackbarDuration.Short,
          )
        if (result == SnackbarResult.ActionPerformed) {
          onUndoDeleteHighlight()
        }
        onConsumeFeedback()
      }
      ReaderFeedback.ScannedPageHint -> {
        snackbarHostState.showSnackbar(message = scannedMsg, duration = SnackbarDuration.Short)
        onConsumeFeedback()
      }
      is ReaderFeedback.ErrorMessage -> {
        snackbarHostState.showSnackbar(message = fb.detail, duration = SnackbarDuration.Short)
        onConsumeFeedback()
      }
      null -> Unit
    }
  }

  Box(
    modifier = modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
  ) {
    when (val load = state.loadState) {
      ReaderLoadState.Loading -> {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
          ) {
            CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
            Text(
              text = stringResource(R.string.reader_loading),
              style = MaterialTheme.typography.bodyMedium,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
          }
        }
      }
      is ReaderLoadState.Error -> {
        ReaderErrorView(
          title = load.bookTitle,
          message = load.error.toUserMessage(),
          onRetryClick = onRetryOpen,
          onBackClick = onBackClick,
        )
      }
      ReaderLoadState.Ready -> {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
          val viewportIsWide = maxWidth >= 600.dp || maxWidth > maxHeight
          val spreads =
            remember(state.pageDimensions, viewportIsWide, state.pageLayoutPreference) {
              SpreadLayoutCalculator.calculateSpreads(
                pages = state.pageDimensions,
                viewportIsWide = viewportIsWide,
                preference = state.pageLayoutPreference,
              )
            }
          val currentSpreadIndex =
            remember(spreads, state.currentPageIndex) {
              SpreadLayoutCalculator.findSpreadIndexForPage(spreads, state.currentPageIndex)
            }

          FlipBookCanvas(
            state = state,
            spreads = spreads,
            currentSpreadIndex = currentSpreadIndex,
            zoomState = zoomState,
            flagDragController = flagDragController,
            onSpreadIndexChanged = { nextSpreadIdx ->
              val spread = spreads.getOrNull(nextSpreadIdx)
              if (spread != null) {
                zoomState.resetImmediate()
                onGoToPage(spread.pages.first())
              }
            },
            onRequestSpreadWindow = { spreadIdx, widthPx, scaleBucket ->
              onRequestSpreadWindow(spreads, spreadIdx, widthPx, scaleBucket)
            },
            onRequestPageText = onRequestPageText,
            onToggleHud = onToggleHud,
            onCreateTextHighlight = onCreateTextHighlight,
            onCreateFreehandHighlight = onCreateFreehandHighlight,
            onHighlightTapped = onSelectExistingHighlight,
            onCreateStickyNoteAt = { pageIdx, nx, ny, color ->
              stickyEditorTarget =
                StickyNoteEditorTarget.Create(
                  pageIndex = pageIdx,
                  normX = nx,
                  normY = ny,
                  defaultColor = color,
                  defaultSize = state.activeStickySize,
                )
            },
            onOpenStickyNote = { note -> stickyEditorTarget = StickyNoteEditorTarget.Edit(note) },
            onMoveStickyNote = onMoveStickyNote,
            isDarkTheme = isDarkTheme,
          )

          if (brightnessOutput.extraDimAlpha > 0.005f) {
            Box(
              modifier =
                Modifier.fillMaxSize()
                  .background(Color(0xFF0A0907).copy(alpha = brightnessOutput.extraDimAlpha)),
            )
          }

          ReaderHudOverlay(
            state = state,
            isDarkTheme = isDarkTheme,
            viewportIsWide = viewportIsWide,
            spreads = spreads,
            currentSpreadIndex = currentSpreadIndex,
            zoomState = zoomState,
            flagDragController = flagDragController,
            onBackClick = onBackClick,
            onToggleAnnotations = onToggleAnnotations,
            onToggleFlipSound = onToggleFlipSound,
            onOpenDisplaySettings = { showDisplaySheet = true },
            onTogglePageLayout = { onTogglePageLayout(viewportIsWide) },
            onSelectTool = onSelectTool,
            onSelectHighlightColor = onSelectHighlightColor,
            onSelectHighlightInputMode = onSelectHighlightInputMode,
            onSelectStickyColor = onSelectStickyColor,
            onDropNewStickyFlag = { target, droppedColor ->
              stickyEditorTarget =
                StickyNoteEditorTarget.Create(
                  pageIndex = target.pageIndex,
                  normX = target.normX,
                  normY = target.normY,
                  defaultColor = droppedColor,
                  defaultSize = state.activeStickySize,
                )
            },
            onSpreadSelected = { spreadIdx ->
              val spread = spreads.getOrNull(spreadIdx)
              if (spread != null) {
                zoomState.resetImmediate()
                onGoToPage(spread.pages.first())
              }
            },
            onJumpToPage = { pageIdx ->
              zoomState.resetImmediate()
              onGoToPage(pageIdx)
            },
            onOpenThumbnails = { showThumbnails = true },
            onZoomIn = {
              scope.launch { zoomState.animateTo((zoomState.zoom + 0.5f).coerceAtMost(4f)) }
            },
            onZoomOut = {
              scope.launch { zoomState.animateTo((zoomState.zoom - 0.5f).coerceAtLeast(1f)) }
            },
            onZoomReset = {
              scope.launch { zoomState.animateTo(1f) }
            },
            onChangeSelectedHighlightColor = onChangeHighlightColor,
            onDeleteSelectedHighlight = onDeleteHighlight,
            onDismissSelectedHighlight = { onSelectExistingHighlight(null) },
          )

          if (showThumbnails) {
            PageThumbnailSheet(
              pageDimensions = state.pageDimensions,
              currentPageIndex = state.currentPageIndex,
              thumbnailBitmaps = state.thumbnailBitmaps,
              onRequestThumbnail = onRequestThumbnail,
              onSelectPage = { pageIdx ->
                zoomState.resetImmediate()
                onGoToPage(pageIdx)
              },
              onDismiss = { showThumbnails = false },
            )
          }
        }
      }
    }

    SnackbarHost(
      hostState = snackbarHostState,
      modifier =
        Modifier.align(Alignment.BottomCenter)
          .navigationBarsPadding()
          .padding(bottom = 12.dp),
    )

    StickyNoteDialogSheet(
      target = stickyEditorTarget,
      onDismiss = { stickyEditorTarget = null },
      onSaveNew = onAddStickyNote,
      onSaveEdit = onUpdateStickyNote,
      onDelete = onDeleteStickyNote,
    )

    ReaderDisplaySheet(
      visible = showDisplaySheet,
      paperFilter = state.paperFilter,
      readerBrightness = state.readerBrightness,
      readerWarmth = state.readerWarmth,
      paperTexture = state.paperTexture,
      paperTextureIntensity = state.paperTextureIntensity,
      onSelectPaperFilter = onSelectPaperFilter,
      onBrightnessChange = onBrightnessChange,
      onWarmthChange = onWarmthChange,
      onSelectPaperTexture = onSelectPaperTexture,
      onTextureIntensityChange = onTextureIntensityChange,
      onReset = onResetDisplaySettings,
      onDismiss = { showDisplaySheet = false },
    )
  }
}

private tailrec fun Context.findActivity(): Activity? =
  when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
  }

@Composable
private fun ReaderErrorView(
  title: String?,
  message: String,
  onRetryClick: () -> Unit,
  onBackClick: () -> Unit,
) {
  Column(
    modifier = Modifier.fillMaxSize().padding(32.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center,
  ) {
    Icon(
      painter = painterResource(R.drawable.ic_warning),
      contentDescription = null,
      tint = MaterialTheme.colorScheme.error,
      modifier = Modifier.size(44.dp),
    )
    Spacer(modifier = Modifier.height(14.dp))
    if (!title.isNullOrBlank()) {
      Text(
        text = title,
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
      )
      Spacer(modifier = Modifier.height(8.dp))
    }
    Text(
      text = message,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurfaceVariant,
      textAlign = TextAlign.Center,
    )
    Spacer(modifier = Modifier.height(22.dp))
    Button(onClick = onRetryClick) {
      Text(stringResource(R.string.action_retry))
    }
    Spacer(modifier = Modifier.height(8.dp))
    OutlinedButton(onClick = onBackClick) {
      Text(stringResource(R.string.action_back))
    }
  }
}

@Preview(showBackground = true)
@Composable
private fun ReaderScreenWarmParchmentPreview() {
  val sampleState =
    ReaderUiState(
      loadState = ReaderLoadState.Ready,
      book =
        BookRecord(
          id = 1L,
          title = "Filosofi Desain Buku Digital",
          uriString = "content://preview",
          pageCount = 120,
          lastPageIndex = 41,
          readingStatus = ReadingStatus.READING,
          coverPath = null,
          fileSizeBytes = 1_200_000L,
          addedAtMs = 0L,
          lastOpenedAtMs = 0L,
        ),
      pageDimensions = List(120) { PageDimensions(it, 600, 850) },
      currentPageIndex = 41,
      paperFilter = PaperFilterMode.WARM_PARCHMENT,
      activeTool = ReaderTool.HIGHLIGHT,
      highlightsByPage =
        mapOf(
          41 to
            listOf(
              HighlightAnnotation(
                id = 1L,
                bookId = 1L,
                pageIndex = 41,
                color = HighlighterColor.SOLAR_YELLOW,
                geometry =
                  HighlightGeometry.TextRects(
                    listOf(NormalizedRect(0.14f, 0.28f, 0.84f, 0.32f)),
                  ),
                selectedText = "Tampilan hangat menjaga fokus membaca",
                createdAtMs = 0L,
              ),
            ),
        ),
      stickyNotesByPage =
        mapOf(
          41 to
            listOf(
              StickyNoteAnnotation(
                id = 1L,
                bookId = 1L,
                pageIndex = 41,
                title = "Catatan Bab 3",
                body = "Bandingkan kontras warna kertas krem dengan putih polos.",
                normX = 1f,
                normY = 0.56f,
                color = StickyNoteColor.LEMON_YELLOW,
                size = StickyNoteSize.COMPACT,
                createdAtMs = 0L,
                updatedAtMs = 0L,
              ),
            ),
        ),
    )

  BookIfyTheme(themeMode = AppThemeMode.DARK) {
    Surface(color = MaterialTheme.colorScheme.background) {
      ReaderScreen(
        state = sampleState,
        isDarkTheme = true,
        onBackClick = {},
        onRetryOpen = {},
        onGoToPage = {},
        onToggleHud = {},
        onToggleAnnotations = {},
        onToggleFlipSound = {},
        onTogglePageLayout = {},
        onSelectTool = {},
        onSelectHighlightColor = {},
        onSelectHighlightInputMode = {},
        onRequestSpreadWindow = { _, _, _, _ -> },
        onRequestThumbnail = {},
        onRequestPageText = {},
        onCreateTextHighlight = { _, _, _ -> },
        onCreateFreehandHighlight = { _, _ -> },
        onSelectExistingHighlight = {},
        onChangeHighlightColor = { _, _ -> },
        onDeleteHighlight = {},
        onUndoDeleteHighlight = {},
        onAddStickyNote = { _, _, _, _, _, _, _ -> },
        onUpdateStickyNote = { _, _, _, _, _ -> },
        onMoveStickyNote = { _, _, _ -> },
        onDeleteStickyNote = {},
        onConsumeFeedback = {},
      )
    }
  }
}
