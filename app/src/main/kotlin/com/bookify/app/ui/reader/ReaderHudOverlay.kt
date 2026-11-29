package com.bookify.app.ui.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.bookify.app.R
import com.bookify.app.data.settings.PageLayoutPreference
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlighterColor
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.reader.BookSpread
import com.bookify.app.domain.reader.SnappedFlagTarget
import com.bookify.app.ui.theme.FrostedDockDark
import com.bookify.app.ui.theme.FrostedDockLight
import kotlin.math.roundToInt

@Composable
fun ReaderHudOverlay(
  state: ReaderUiState,
  isDarkTheme: Boolean,
  viewportIsWide: Boolean,
  spreads: List<BookSpread>,
  currentSpreadIndex: Int,
  zoomState: BookZoomState,
  flagDragController: StickyFlagDragController,
  onBackClick: () -> Unit,
  onToggleAnnotations: () -> Unit,
  onToggleFlipSound: () -> Unit,
  onOpenDisplaySettings: () -> Unit,
  onTogglePageLayout: () -> Unit,
  onSelectTool: (ReaderTool) -> Unit,
  onSelectHighlightColor: (HighlighterColor) -> Unit,
  onSelectHighlightInputMode: (HighlightInputMode) -> Unit,
  onSelectStickyColor: (StickyNoteColor) -> Unit,
  onDropNewStickyFlag: (SnappedFlagTarget, StickyNoteColor) -> Unit,
  onSpreadSelected: (Int) -> Unit,
  onJumpToPage: (Int) -> Unit,
  onOpenThumbnails: () -> Unit,
  onZoomIn: () -> Unit,
  onZoomOut: () -> Unit,
  onZoomReset: () -> Unit,
  onChangeSelectedHighlightColor: (Long, HighlighterColor) -> Unit,
  onDeleteSelectedHighlight: (HighlightAnnotation) -> Unit,
  onDismissSelectedHighlight: () -> Unit,
  modifier: Modifier = Modifier,
) {
  var showJumpDialog by remember { mutableStateOf(false) }
  val dockBackground = if (isDarkTheme) FrostedDockDark else FrostedDockLight
  val totalPages = state.pageDimensions.size.coerceAtLeast(1)

  Box(modifier = modifier.fillMaxSize()) {
    // Top Compact Bar
    AnimatedVisibility(
      visible = state.isHudVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.TopCenter),
    ) {
      Surface(
        modifier =
          Modifier.fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 10.dp, vertical = 8.dp),
        shape = RoundedCornerShape(10.dp),
        color = dockBackground,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 6.dp,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
          IconButton(onClick = onBackClick, modifier = Modifier.size(40.dp)) {
            Icon(
              painter = painterResource(R.drawable.ic_arrow_back),
              contentDescription = stringResource(R.string.action_back),
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(20.dp),
            )
          }

          Text(
            text = state.book?.title.orEmpty(),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
          )

          val filterLabel =
            when (state.paperFilter) {
              PaperFilterMode.WARM_PARCHMENT -> stringResource(R.string.settings_paper_warm)
              PaperFilterMode.NIGHT -> stringResource(R.string.settings_paper_night)
              PaperFilterMode.ORIGINAL -> stringResource(R.string.settings_paper_original)
            }
          Surface(
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onOpenDisplaySettings),
            shape = RoundedCornerShape(6.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          ) {
            Row(
              modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
              verticalAlignment = Alignment.CenterVertically,
              horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
              Icon(
                painter = painterResource(R.drawable.ic_palette),
                contentDescription = stringResource(R.string.reader_display_open_cd),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(14.dp),
              )
              Text(
                text = filterLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
              )
            }
          }

          val isDouble =
            when (state.pageLayoutPreference) {
              PageLayoutPreference.DOUBLE -> true
              PageLayoutPreference.SINGLE -> false
              PageLayoutPreference.AUTO -> viewportIsWide
            }
          IconButton(onClick = onTogglePageLayout, modifier = Modifier.size(38.dp)) {
            Icon(
              painter =
                painterResource(
                  if (isDouble) R.drawable.ic_view_single else R.drawable.ic_view_spread,
                ),
              contentDescription =
                stringResource(
                  if (isDouble) R.string.reader_toggle_layout_single else R.string.reader_toggle_layout_double,
                ),
              tint = MaterialTheme.colorScheme.onSurface,
              modifier = Modifier.size(19.dp),
            )
          }

          IconButton(onClick = onToggleFlipSound, modifier = Modifier.size(38.dp)) {
            Icon(
              painter =
                painterResource(
                  if (state.flipSoundEnabled) R.drawable.ic_volume_up else R.drawable.ic_volume_off,
                ),
              contentDescription =
                stringResource(
                  if (state.flipSoundEnabled) R.string.reader_sound_on else R.string.reader_sound_off,
                ),
              tint =
                if (state.flipSoundEnabled) {
                  MaterialTheme.colorScheme.onSurface
                } else {
                  MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f)
                },
              modifier = Modifier.size(19.dp),
            )
          }

          IconButton(onClick = onToggleAnnotations, modifier = Modifier.size(38.dp)) {
            Icon(
              painter =
                painterResource(
                  if (state.showAnnotations) R.drawable.ic_visibility else R.drawable.ic_visibility_off,
                ),
              contentDescription =
                stringResource(
                  if (state.showAnnotations) {
                    R.string.reader_toggle_annotations_hide
                  } else {
                    R.string.reader_toggle_annotations_show
                  },
                ),
              tint =
                if (state.showAnnotations) {
                  MaterialTheme.colorScheme.onSurface
                } else {
                  MaterialTheme.colorScheme.primary
                },
              modifier = Modifier.size(19.dp),
            )
          }
        }
      }
    }

    // Selected highlight quick action popover
    state.selectedHighlight?.let { selected ->
      Surface(
        modifier = Modifier.align(Alignment.Center).padding(horizontal = 20.dp),
        shape = RoundedCornerShape(10.dp),
        color = dockBackground,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shadowElevation = 8.dp,
      ) {
        Row(
          modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
          HighlighterColor.entries.forEach { colorOpt ->
            val isCurrent = colorOpt == selected.color
            Box(
              modifier =
                Modifier.size(36.dp)
                  .clip(CircleShape)
                  .clickable { onChangeSelectedHighlightColor(selected.id, colorOpt) }
                  .padding(4.dp)
                  .clip(CircleShape)
                  .background(Color(colorOpt.swatchArgb))
                  .border(
                    width = if (isCurrent) 2.dp else 1.dp,
                    color =
                      if (isCurrent) {
                        MaterialTheme.colorScheme.primary
                      } else {
                        MaterialTheme.colorScheme.outlineVariant
                      },
                    shape = CircleShape,
                  ),
            )
          }
          IconButton(
            onClick = { onDeleteSelectedHighlight(selected) },
            modifier = Modifier.size(40.dp),
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_delete),
              contentDescription = stringResource(R.string.action_delete),
              tint = MaterialTheme.colorScheme.error,
              modifier = Modifier.size(20.dp),
            )
          }
          IconButton(
            onClick = onDismissSelectedHighlight,
            modifier = Modifier.size(40.dp),
          ) {
            Icon(
              painter = painterResource(R.drawable.ic_close),
              contentDescription = stringResource(R.string.action_close),
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(20.dp),
            )
          }
        }
      }
    }

    // Bottom Floating Annotation Dock & Page Scrubber
    AnimatedVisibility(
      visible = state.isHudVisible,
      enter = fadeIn(),
      exit = fadeOut(),
      modifier = Modifier.align(Alignment.BottomCenter),
    ) {
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
      ) {
        // Contextual sub-toolbar: Highlighter (swatches + stacked horizontal buttons), Sticky Flag Tray, or Zoom pill
        if (state.activeTool == ReaderTool.HIGHLIGHT) {
          HighlighterSubToolbar(
            dockBackground = dockBackground,
            activeColor = state.activeHighlightColor,
            inputMode = state.highlightInputMode,
            onSelectColor = onSelectHighlightColor,
            onSelectMode = onSelectHighlightInputMode,
          )
        } else if (state.activeTool == ReaderTool.STICKY_NOTE) {
          StickyFlagPaletteTray(
            dockBackground = dockBackground,
            selectedColor = state.activeStickyColor,
            flagDragController = flagDragController,
            onSelectColor = onSelectStickyColor,
            onDropNewStickyFlag = onDropNewStickyFlag,
          )
        } else if (zoomState.isZoomed) {
          ZoomControlPill(
            dockBackground = dockBackground,
            zoomState = zoomState,
            onZoomOut = onZoomOut,
            onZoomIn = onZoomIn,
            onReset = onZoomReset,
          )
        }

        // Scrubber bar + Page indicator badge
        Surface(
          modifier = Modifier.fillMaxWidth(),
          shape = RoundedCornerShape(10.dp),
          color = dockBackground,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          shadowElevation = 6.dp,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            if (spreads.size > 1) {
              Slider(
                value = currentSpreadIndex.toFloat(),
                onValueChange = { onSpreadSelected(it.roundToInt()) },
                valueRange = 0f..spreads.lastIndex.toFloat(),
                modifier = Modifier.weight(1f),
                colors =
                  SliderDefaults.colors(
                    thumbColor = MaterialTheme.colorScheme.primary,
                    activeTrackColor = MaterialTheme.colorScheme.primary,
                    inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                  ),
              )
            } else {
              Spacer(modifier = Modifier.weight(1f))
            }

            Surface(
              modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable { showJumpDialog = true },
              shape = RoundedCornerShape(6.dp),
              color = MaterialTheme.colorScheme.primaryContainer,
            ) {
              Text(
                text =
                  stringResource(
                    R.string.reader_page_indicator,
                    state.currentPageIndex + 1,
                    totalPages,
                  ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
              )
            }
          }
        }

        // Compact Dock Bar
        Surface(
          shape = RoundedCornerShape(10.dp),
          color = dockBackground,
          border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
          shadowElevation = 6.dp,
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
          ) {
            DockToolButton(
              iconRes = R.drawable.ic_book_open,
              label = stringResource(R.string.reader_tool_read),
              selected = state.activeTool == ReaderTool.READ,
              onClick = { onSelectTool(ReaderTool.READ) },
            )
            DockToolButton(
              iconRes = R.drawable.ic_highlighter,
              label = stringResource(R.string.reader_tool_highlight),
              selected = state.activeTool == ReaderTool.HIGHLIGHT,
              onClick = { onSelectTool(ReaderTool.HIGHLIGHT) },
            )
            DockToolButton(
              iconRes = R.drawable.ic_sticky_note,
              label = stringResource(R.string.reader_tool_sticky),
              selected = state.activeTool == ReaderTool.STICKY_NOTE,
              onClick = { onSelectTool(ReaderTool.STICKY_NOTE) },
            )
            DockToolButton(
              iconRes = R.drawable.ic_grid_pages,
              label = stringResource(R.string.reader_tool_pages),
              selected = false,
              onClick = onOpenThumbnails,
            )
            if (!zoomState.isZoomed && state.activeTool == ReaderTool.READ) {
              IconButton(onClick = onZoomIn, modifier = Modifier.size(38.dp)) {
                Icon(
                  painter = painterResource(R.drawable.ic_zoom_in),
                  contentDescription = stringResource(R.string.reader_zoom_in),
                  tint = MaterialTheme.colorScheme.onSurface,
                  modifier = Modifier.size(19.dp),
                )
              }
            }
          }
        }
      }
    }
  }

  if (showJumpDialog) {
    JumpToPageDialog(
      currentPageOneBased = state.currentPageIndex + 1,
      totalPages = totalPages,
      onDismiss = { showJumpDialog = false },
      onConfirmPageZeroBased = { pageIdx ->
        showJumpDialog = false
        onJumpToPage(pageIdx)
      },
    )
  }
}

@Composable
private fun HighlighterSubToolbar(
  dockBackground: Color,
  activeColor: HighlighterColor,
  inputMode: HighlightInputMode,
  onSelectColor: (HighlighterColor) -> Unit,
  onSelectMode: (HighlightInputMode) -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = dockBackground,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shadowElevation = 6.dp,
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
      Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        HighlighterColor.entries.forEach { colorOption ->
          val selected = colorOption == activeColor
          Box(
            modifier =
              Modifier.size(36.dp)
                .clip(CircleShape)
                .clickable { onSelectColor(colorOption) }
                .padding(4.dp)
                .clip(CircleShape)
                .background(Color(colorOption.swatchArgb))
                .border(
                  width = if (selected) 2.dp else 1.dp,
                  color =
                    if (selected) {
                      MaterialTheme.colorScheme.primary
                    } else {
                      MaterialTheme.colorScheme.outlineVariant
                    },
                  shape = CircleShape,
                ),
          )
        }
      }

      Box(
        modifier =
          Modifier.width(1.dp)
            .height(40.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
      )

      Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HighlightModeToggleButton(
          iconRes = R.drawable.ic_text_select,
          label = stringResource(R.string.reader_highlight_auto),
          selected = inputMode == HighlightInputMode.AUTO_TEXT,
          onClick = { onSelectMode(HighlightInputMode.AUTO_TEXT) },
        )
        HighlightModeToggleButton(
          iconRes = R.drawable.ic_draw,
          label = stringResource(R.string.reader_highlight_manual),
          selected = inputMode == HighlightInputMode.MANUAL_STROKE,
          onClick = { onSelectMode(HighlightInputMode.MANUAL_STROKE) },
        )
      }
    }
  }
}

@Composable
private fun HighlightModeToggleButton(
  iconRes: Int,
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onClick),
    shape = RoundedCornerShape(6.dp),
    color =
      if (selected) {
        MaterialTheme.colorScheme.primaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceContainerHigh
      },
    border =
      BorderStroke(
        width = 1.dp,
        color =
          if (selected) {
            MaterialTheme.colorScheme.primary
          } else {
            MaterialTheme.colorScheme.outlineVariant
          },
      ),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        painter = painterResource(iconRes),
        contentDescription = null,
        tint =
          if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
          } else {
            MaterialTheme.colorScheme.onSurfaceVariant
          },
        modifier = Modifier.size(14.dp),
      )
      Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color =
          if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
          } else {
            MaterialTheme.colorScheme.onSurface
          },
        maxLines = 1,
        softWrap = false,
      )
    }
  }
}

@Composable
private fun StickyFlagPaletteTray(
  dockBackground: Color,
  selectedColor: StickyNoteColor,
  flagDragController: StickyFlagDragController,
  onSelectColor: (StickyNoteColor) -> Unit,
  onDropNewStickyFlag: (SnappedFlagTarget, StickyNoteColor) -> Unit,
) {
  val haptics = LocalHapticFeedback.current
  val activeRingColor = MaterialTheme.colorScheme.onSurface

  Surface(
    shape = RoundedCornerShape(10.dp),
    color = dockBackground,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    shadowElevation = 6.dp,
  ) {
    Column(
      modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        StickyNoteColor.entries.forEach { colorOption ->
          val isSelected = colorOption == selectedColor
          var itemRootOrigin by remember { mutableStateOf(Offset.Zero) }

          Box(
            modifier =
              Modifier.size(width = 46.dp, height = 28.dp)
                .onGloballyPositioned { coords -> itemRootOrigin = coords.positionInRoot() }
                .clip(RoundedCornerShape(5.dp))
                .clickable { onSelectColor(colorOption) }
                .pointerInput(colorOption) {
                  detectDragGestures(
                    onDragStart = { startOffset ->
                      haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                      onSelectColor(colorOption)
                      flagDragController.startDrag(colorOption, itemRootOrigin + startOffset)
                    },
                    onDrag = { change, _ ->
                      change.consume()
                      flagDragController.updateDrag(itemRootOrigin + change.position)
                    },
                    onDragEnd = {
                      val target = flagDragController.endDrag()
                      if (target != null) {
                        onDropNewStickyFlag(target, colorOption)
                      }
                    },
                    onDragCancel = { flagDragController.cancelDrag() },
                  )
                }
                .padding(2.dp),
          ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
              val tipW = size.height * 0.45f
              val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width - tipW, 0f)
                lineTo(size.width, size.height * 0.5f)
                lineTo(size.width - tipW, size.height)
                lineTo(0f, size.height)
                close()
              }
              drawPath(path = path, color = Color(colorOption.surfaceArgb))
              drawPath(
                path = path,
                color = if (isSelected) activeRingColor else Color(colorOption.headerArgb),
                style = Stroke(width = if (isSelected) 2.dp.toPx() else 0.9.dp.toPx()),
              )
            }
          }
        }
      }

      Text(
        text = stringResource(R.string.reader_sticky_tap_hint),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
      )
    }
  }
}

@Composable
private fun ZoomControlPill(
  dockBackground: Color,
  zoomState: BookZoomState,
  onZoomOut: () -> Unit,
  onZoomIn: () -> Unit,
  onReset: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(8.dp),
    color = dockBackground,
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
      IconButton(onClick = onZoomOut, modifier = Modifier.size(38.dp)) {
        Icon(
          painter = painterResource(R.drawable.ic_zoom_out),
          contentDescription = stringResource(R.string.reader_zoom_out),
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(18.dp),
        )
      }
      Text(
        text = "${zoomState.zoomPercent}%",
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.clickable(onClick = onReset).padding(horizontal = 6.dp),
      )
      IconButton(onClick = onZoomIn, modifier = Modifier.size(38.dp)) {
        Icon(
          painter = painterResource(R.drawable.ic_zoom_in),
          contentDescription = stringResource(R.string.reader_zoom_in),
          tint = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.size(18.dp),
        )
      }
    }
  }
}

@Composable
private fun DockToolButton(
  iconRes: Int,
  label: String,
  selected: Boolean,
  onClick: () -> Unit,
) {
  Surface(
    modifier = Modifier.clip(RoundedCornerShape(7.dp)).clickable(onClick = onClick),
    color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
    shape = RoundedCornerShape(7.dp),
  ) {
    Row(
      modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
      verticalAlignment = Alignment.CenterVertically,
      horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
      Icon(
        painter = painterResource(iconRes),
        contentDescription = label,
        tint =
          if (selected) {
            MaterialTheme.colorScheme.onPrimaryContainer
          } else {
            MaterialTheme.colorScheme.onSurface
          },
        modifier = Modifier.size(18.dp),
      )
      if (selected) {
        Text(
          text = label,
          style = MaterialTheme.typography.labelMedium,
          color = MaterialTheme.colorScheme.onPrimaryContainer,
        )
      }
    }
  }
}

@Composable
private fun JumpToPageDialog(
  currentPageOneBased: Int,
  totalPages: Int,
  onDismiss: () -> Unit,
  onConfirmPageZeroBased: (Int) -> Unit,
) {
  var input by remember { mutableStateOf(currentPageOneBased.toString()) }
  var isInvalid by remember { mutableStateOf(false) }

  AlertDialog(
    onDismissRequest = onDismiss,
    containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
    shape = RoundedCornerShape(10.dp),
    title = {
      Text(
        text = stringResource(R.string.reader_jump_title),
        style = MaterialTheme.typography.headlineSmall,
      )
    },
    text = {
      OutlinedTextField(
        value = input,
        onValueChange = {
          input = it.filter { ch -> ch.isDigit() }
          isInvalid = false
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium,
        isError = isInvalid,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        label = { Text(stringResource(R.string.reader_jump_hint, totalPages)) },
        supportingText =
          if (isInvalid) {
            { Text(stringResource(R.string.reader_jump_invalid, totalPages)) }
          } else {
            null
          },
      )
    },
    confirmButton = {
      TextButton(
        onClick = {
          val parsed = input.toIntOrNull()
          if (parsed == null || parsed !in 1..totalPages) {
            isInvalid = true
          } else {
            onConfirmPageZeroBased(parsed - 1)
          }
        },
      ) {
        Text(stringResource(R.string.reader_jump_go))
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) {
        Text(stringResource(R.string.action_cancel))
      }
    },
  )
}
