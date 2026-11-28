package com.bookify.app.ui.reader

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.reader.SnappedFlagTarget

/**
 * Coordinates live drag-to-add gestures from the sticky-flag tray in [ReaderHudOverlay] into
 * edge-snapping preview and drop resolution inside [FlipBookCanvas].
 */
@Stable
class StickyFlagDragController {
  var isDragging by mutableStateOf(false)
    private set

  var activeColor by mutableStateOf(StickyNoteColor.LEMON_YELLOW)
    private set

  var rootPosition by mutableStateOf(Offset.Zero)
    private set

  var resolveDropTarget: ((Offset) -> SnappedFlagTarget?)? = null

  fun startDrag(color: StickyNoteColor, rootPos: Offset) {
    activeColor = color
    rootPosition = rootPos
    isDragging = true
  }

  fun updateDrag(rootPos: Offset) {
    rootPosition = rootPos
  }

  fun endDrag(): SnappedFlagTarget? {
    val target = if (isDragging) resolveDropTarget?.invoke(rootPosition) else null
    isDragging = false
    return target
  }

  fun cancelDrag() {
    isDragging = false
  }
}
