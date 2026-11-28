package com.bookify.app.domain.reader

import kotlin.math.max
import kotlin.math.min

data class BookStageMetrics(
  val pageWidthPx: Float,
  val pageHeightPx: Float,
  val bookWidthPx: Float,
  val bookHeightPx: Float,
  val bookLeftPx: Float,
  val bookTopPx: Float,
  val leftStackPx: Float,
  val rightStackPx: Float,
)

data class ZoomPanState(
  val zoom: Float = 1f,
  val panX: Float = 0f,
  val panY: Float = 0f,
)

/**
 * Pure Kotlin layout calculator adapted from AnyFlip's `getSpace`/`getFitWH` and `ThicknessManager`
 * so the PDF book keeps slim ~2% horizontal margins (setara ~115% zoom) and balanced vertical
 * breathing room inside the safe viewport without clipping or colliding with the HUD.
 */
object BookStageLayout {
  const val DEFAULT_HORIZONTAL_MARGIN_FRACTION = 0.02f
  const val DEFAULT_VERTICAL_MARGIN_FRACTION = 0.06f

  fun computeStageMetrics(
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    safeInsetLeftPx: Float,
    safeInsetTopPx: Float,
    safeInsetRightPx: Float,
    safeInsetBottomPx: Float,
    pageAspectRatio: Float,
    isDoubleSpread: Boolean,
    totalPages: Int,
    currentPageIndex: Int,
    maxStackWidthPx: Float,
    horizontalMarginFraction: Float = DEFAULT_HORIZONTAL_MARGIN_FRACTION,
    verticalMarginFraction: Float = DEFAULT_VERTICAL_MARGIN_FRACTION,
  ): BookStageMetrics {
    val safeW = (viewportWidthPx - safeInsetLeftPx - safeInsetRightPx).coerceAtLeast(1f)
    val safeH = (viewportHeightPx - safeInsetTopPx - safeInsetBottomPx).coerceAtLeast(1f)
    val hMarginFrac = horizontalMarginFraction.coerceIn(0.01f, 0.22f)
    val vMarginFrac = verticalMarginFraction.coerceIn(0.03f, 0.22f)

    val marginX = safeW * hMarginFrac
    val marginY = safeH * vMarginFrac

    val (leftStackPx, rightStackPx) =
      computePageStackWidths(
        totalPages = totalPages,
        currentPageIndex = currentPageIndex,
        isDoubleSpread = isDoubleSpread,
        maxStackWidthPx = maxStackWidthPx,
      )

    val stackReserveX = leftStackPx + rightStackPx
    val availW = (safeW - 2f * marginX - stackReserveX).coerceAtLeast(48f)
    val availH = (safeH - 2f * marginY).coerceAtLeast(48f)

    val safeAspect = pageAspectRatio.coerceIn(0.35f, 2.8f)
    val bookAspect = if (isDoubleSpread) safeAspect * 2f else safeAspect

    val bookW: Float
    val bookH: Float
    if (availW / availH >= bookAspect) {
      bookH = availH
      bookW = bookH * bookAspect
    } else {
      bookW = availW
      bookH = bookW / bookAspect
    }

    val pageW = if (isDoubleSpread) bookW * 0.5f else bookW
    val pageH = bookH

    val centerAreaLeft = safeInsetLeftPx + marginX + leftStackPx
    val centerAreaWidth = (safeW - 2f * marginX - stackReserveX).coerceAtLeast(bookW)
    val bookLeft = centerAreaLeft + (centerAreaWidth - bookW) * 0.5f
    val bookTop = safeInsetTopPx + marginY + (availH - bookH) * 0.5f

    return BookStageMetrics(
      pageWidthPx = pageW,
      pageHeightPx = pageH,
      bookWidthPx = bookW,
      bookHeightPx = bookH,
      bookLeftPx = bookLeft,
      bookTopPx = bookTop,
      leftStackPx = leftStackPx,
      rightStackPx = rightStackPx,
    )
  }

  /**
   * Computes left & right page-stack thickness in pixels following AnyFlip's `oneSideTotalThicknessWidth`
   * curve (`easeOutQuad` over `min(totalPages, 100)`).
   */
  fun computePageStackWidths(
    totalPages: Int,
    currentPageIndex: Int,
    isDoubleSpread: Boolean,
    maxStackWidthPx: Float,
  ): Pair<Float, Float> {
    if (totalPages <= 1 || maxStackWidthPx <= 0f) return 0f to 0f
    val clampedIndex = currentPageIndex.coerceIn(0, totalPages - 1)
    val normCount = (min(totalPages, 100) / 100f)
    // Ease-out quad scaling matching AnyFlip's ThicknessManager
    val effectiveMax = maxStackWidthPx * (-normCount * (normCount - 2f))

    val pagesAfter = (totalPages - 1 - clampedIndex).coerceAtLeast(0)
    val pagesBefore = clampedIndex.coerceAtLeast(0)
    val denom = (totalPages - 1).coerceAtLeast(1).toFloat()

    val rightStack = (effectiveMax * (pagesAfter / denom)).coerceIn(0f, effectiveMax)
    val leftStack =
      if (isDoubleSpread) {
        (effectiveMax * (pagesBefore / denom)).coerceIn(0f, effectiveMax)
      } else {
        // In single-page mode, show subtle spine thickness on left when pages have been turned
        (effectiveMax * 0.45f * (pagesBefore / denom)).coerceIn(0f, effectiveMax * 0.45f)
      }
    return leftStack to rightStack
  }

  /**
   * Computes centroid-anchored pinch zoom & pan clamping so zooming always focuses smoothly on the
   * midpoint between the user's two fingers with zero drift.
   */
  fun applyPinchAndPan(
    current: ZoomPanState,
    zoomFactor: Float,
    panDeltaX: Float,
    panDeltaY: Float,
    centroidX: Float,
    centroidY: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    contentWidthPx: Float,
    contentHeightPx: Float,
    minZoom: Float = 1f,
    maxZoom: Float = 4f,
  ): ZoomPanState {
    val safeOldZoom = current.zoom.coerceIn(minZoom, maxZoom)
    val nextZoom = (safeOldZoom * zoomFactor).coerceIn(minZoom, maxZoom)
    if (nextZoom <= minZoom + 0.01f) {
      return ZoomPanState(zoom = minZoom, panX = 0f, panY = 0f)
    }

    val relCentroidX = centroidX - viewportWidthPx * 0.5f
    val relCentroidY = centroidY - viewportHeightPx * 0.5f
    val ratio = nextZoom / safeOldZoom

    val rawPanX = (current.panX - relCentroidX) * ratio + relCentroidX + panDeltaX
    val rawPanY = (current.panY - relCentroidY) * ratio + relCentroidY + panDeltaY

    return clampPan(
      zoom = nextZoom,
      panX = rawPanX,
      panY = rawPanY,
      viewportWidthPx = viewportWidthPx,
      viewportHeightPx = viewportHeightPx,
      contentWidthPx = contentWidthPx,
      contentHeightPx = contentHeightPx,
    )
  }

  fun clampPan(
    zoom: Float,
    panX: Float,
    panY: Float,
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    contentWidthPx: Float,
    contentHeightPx: Float,
  ): ZoomPanState {
    if (zoom <= 1.01f) return ZoomPanState(zoom = 1f, panX = 0f, panY = 0f)
    val scaledW = contentWidthPx * zoom
    val scaledH = contentHeightPx * zoom
    // Allow panning until zoomed book edge reaches viewport edge (plus small comfortable slack)
    val maxPanX = max(0f, (scaledW - viewportWidthPx * 0.86f) * 0.5f)
    val maxPanY = max(0f, (scaledH - viewportHeightPx * 0.86f) * 0.5f)
    return ZoomPanState(
      zoom = zoom,
      panX = panX.coerceIn(-maxPanX, maxPanX),
      panY = panY.coerceIn(-maxPanY, maxPanY),
    )
  }

  fun scaleBucketForZoom(zoom: Float): Int =
    when {
      zoom >= 2.6f -> 3
      zoom >= 1.5f -> 2
      else -> 1
    }
}
