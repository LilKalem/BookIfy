package com.bookify.app.domain.reader

import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteSize
import kotlin.math.max

enum class FlagEdge {
  LEFT,
  RIGHT,
}

data class StickyFlagBounds(
  val left: Float,
  val top: Float,
  val width: Float,
  val height: Float,
  val tipWidth: Float,
  val edge: FlagEdge,
  val textLeft: Float,
  val textRight: Float,
  val pageEdgeX: Float,
)

data class SnappedFlagTarget(
  val pageIndex: Int,
  val normX: Float,
  val normY: Float,
  val edge: FlagEdge,
)

/**
 * Pure Kotlin layout, hit-testing, and edge-snapping geometry for arrow-shaped stationery page
 * flags. Flags are sized proportionally to [pageWidthPx] and [pageHeightPx] so they stay compact
 * and legible across both 1-page portrait and 2-page spread layouts.
 */
object StickyFlagGeometry {
  const val MIN_NORM_Y = 0.06f
  const val MAX_NORM_Y = 0.90f

  fun resolveEdge(
    normX: Float,
    isLeftPageInDouble: Boolean,
    isRightPageInDouble: Boolean,
  ): FlagEdge =
    when {
      isLeftPageInDouble -> FlagEdge.LEFT
      isRightPageInDouble -> FlagEdge.RIGHT
      normX <= 0.5f -> FlagEdge.LEFT
      else -> FlagEdge.RIGHT
    }

  fun computeFlagBounds(
    pageLeft: Float,
    pageTop: Float,
    pageWidthPx: Float,
    pageHeightPx: Float,
    normX: Float,
    normY: Float,
    size: StickyNoteSize,
    density: Float,
    isLeftPageInDouble: Boolean,
    isRightPageInDouble: Boolean,
    availableMarginPx: Float = Float.POSITIVE_INFINITY,
    clipInsidePage: Boolean = false,
  ): StickyFlagBounds {
    val maxWidthPx = if (size == StickyNoteSize.COMPACT) 82f * density else 104f * density
    val flagW =
      (pageWidthPx * size.widthFraction)
        .coerceIn(44f * density, maxWidthPx)
        .coerceAtMost(pageWidthPx * 0.42f)
    val flagH =
      (pageHeightPx * size.heightFraction)
        .coerceIn(19f * density, 30f * density)
    val tipW = (flagH * 0.50f).coerceAtMost(flagW * 0.28f)

    val maxProtrusion = (availableMarginPx - 4f * density).coerceAtLeast(flagW * 0.28f)
    val protrudePx =
      if (clipInsidePage) {
        0f
      } else {
        (flagW * 0.56f).coerceAtMost(maxProtrusion)
      }

    val edge = resolveEdge(normX, isLeftPageInDouble, isRightPageInDouble)
    val pageEdgeX: Float
    val left: Float
    val textLeft: Float
    val textRight: Float
    val pad = 4.5f * density

    if (edge == FlagEdge.LEFT) {
      pageEdgeX = pageLeft
      left = pageLeft - protrudePx
      textLeft = left + tipW + pad * 0.7f
      textRight = max(textLeft + 4f, left + flagW - pad)
    } else {
      pageEdgeX = pageLeft + pageWidthPx
      left = pageEdgeX - (flagW - protrudePx)
      textLeft = left + pad
      textRight = max(textLeft + 4f, left + flagW - tipW - pad * 0.7f)
    }

    val clampedNormY = normY.coerceIn(MIN_NORM_Y, MAX_NORM_Y)
    val minTop = pageTop + 4f * density
    val maxTop = max(minTop, pageTop + pageHeightPx - flagH - 4f * density)
    val top = (pageTop + clampedNormY * pageHeightPx - flagH * 0.5f).coerceIn(minTop, maxTop)

    return StickyFlagBounds(
      left = left,
      top = top,
      width = flagW,
      height = flagH,
      tipWidth = tipW,
      edge = edge,
      textLeft = textLeft,
      textRight = textRight,
      pageEdgeX = pageEdgeX,
    )
  }

  fun hitTestFlag(
    stageX: Float,
    stageY: Float,
    notes: List<StickyNoteAnnotation>,
    pageLeft: Float,
    pageTop: Float,
    pageWidthPx: Float,
    pageHeightPx: Float,
    density: Float,
    isLeftPageInDouble: Boolean,
    isRightPageInDouble: Boolean,
    availableMarginPx: Float,
    touchSlopPx: Float = 8f * density,
  ): StickyNoteAnnotation? =
    notes.lastOrNull { note ->
      val bounds =
        computeFlagBounds(
          pageLeft = pageLeft,
          pageTop = pageTop,
          pageWidthPx = pageWidthPx,
          pageHeightPx = pageHeightPx,
          normX = note.normX,
          normY = note.normY,
          size = note.size,
          density = density,
          isLeftPageInDouble = isLeftPageInDouble,
          isRightPageInDouble = isRightPageInDouble,
          availableMarginPx = availableMarginPx,
          clipInsidePage = false,
        )
      stageX in (bounds.left - touchSlopPx)..(bounds.left + bounds.width + touchSlopPx) &&
        stageY in (bounds.top - touchSlopPx)..(bounds.top + bounds.height + touchSlopPx)
    }

  fun snapStagePointToEdge(
    stageX: Float,
    stageY: Float,
    bookTop: Float,
    pageWidthPx: Float,
    pageHeightPx: Float,
    isDoubleSpread: Boolean,
    leftPageIndex: Int?,
    leftPageLeft: Float,
    rightPageIndex: Int?,
    rightPageLeft: Float,
    singlePageIndex: Int?,
    singlePageLeft: Float,
    rejectMarginBottomPx: Float,
  ): SnappedFlagTarget? {
    if (stageY > bookTop + pageHeightPx + rejectMarginBottomPx || stageY < bookTop - 64f) {
      return null
    }
    val normY = ((stageY - bookTop) / pageHeightPx.coerceAtLeast(1f)).coerceIn(MIN_NORM_Y, MAX_NORM_Y)

    return if (isDoubleSpread) {
      when {
        leftPageIndex != null && rightPageIndex != null -> {
          if (stageX < leftPageLeft + pageWidthPx) {
            SnappedFlagTarget(leftPageIndex, 0f, normY, FlagEdge.LEFT)
          } else {
            SnappedFlagTarget(rightPageIndex, 1f, normY, FlagEdge.RIGHT)
          }
        }
        leftPageIndex != null -> SnappedFlagTarget(leftPageIndex, 0f, normY, FlagEdge.LEFT)
        rightPageIndex != null -> SnappedFlagTarget(rightPageIndex, 1f, normY, FlagEdge.RIGHT)
        else -> null
      }
    } else {
      val pageIdx = singlePageIndex ?: return null
      if (stageX < singlePageLeft + pageWidthPx * 0.5f) {
        SnappedFlagTarget(pageIdx, 0f, normY, FlagEdge.LEFT)
      } else {
        SnappedFlagTarget(pageIdx, 1f, normY, FlagEdge.RIGHT)
      }
    }
  }
}
