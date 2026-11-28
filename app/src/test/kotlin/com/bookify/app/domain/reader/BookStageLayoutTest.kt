package com.bookify.app.domain.reader

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BookStageLayoutTest {
  @Test
  fun computeStageMetrics_alwaysPreservesProportionalBreathingRoomInsideSafeInsets() {
    val viewW = 1080f
    val viewH = 2400f
    val safeTop = 96f
    val safeBottom = 120f

    val cases =
      listOf(
        Triple(0.707f, false, "Portrait A4 Single"),
        Triple(1.414f, false, "Landscape Slide Single"),
        Triple(0.707f, true, "Double Spread on Portrait"),
        Triple(0.55f, false, "Very Tall Narrow Page"),
      )

    for ((aspect, isDouble, label) in cases) {
      val metrics =
        BookStageLayout.computeStageMetrics(
          viewportWidthPx = viewW,
          viewportHeightPx = viewH,
          safeInsetLeftPx = 0f,
          safeInsetTopPx = safeTop,
          safeInsetRightPx = 0f,
          safeInsetBottomPx = safeBottom,
          pageAspectRatio = aspect,
          isDoubleSpread = isDouble,
          totalPages = 120,
          currentPageIndex = 40,
          maxStackWidthPx = 24f,
        )

      val safeW = viewW
      val safeH = viewH - safeTop - safeBottom
      val minMarginX = safeW * 0.018f
      val minMarginY = safeH * 0.055f

      assertTrue("$label left margin too small (${metrics.bookLeftPx})", metrics.bookLeftPx >= minMarginX)
      assertTrue(
        "$label right margin too small",
        viewW - (metrics.bookLeftPx + metrics.bookWidthPx) >= minMarginX,
      )
      assertTrue("$label top margin too small", metrics.bookTopPx >= safeTop + minMarginY)
      assertTrue(
        "$label bottom margin too small",
        (viewH - safeBottom) - (metrics.bookTopPx + metrics.bookHeightPx) >= minMarginY,
      )

      if (label == "Portrait A4 Single") {
        assertTrue(
          "$label width should occupy >= 90% of safe width (${metrics.bookWidthPx / safeW})",
          metrics.bookWidthPx >= safeW * 0.90f,
        )
      }

      val actualAspect = metrics.pageWidthPx / metrics.pageHeightPx
      assertEquals("$label page aspect must be preserved", aspect, actualAspect, 0.01f)
    }
  }

  @Test
  fun computePageStackWidths_tracksReadingProgressFromStartToEnd() {
    val (startL, startR) = BookStageLayout.computePageStackWidths(100, 0, true, 20f)
    val (midL, midR) = BookStageLayout.computePageStackWidths(100, 50, true, 20f)
    val (endL, endR) = BookStageLayout.computePageStackWidths(100, 99, true, 20f)

    assertEquals(0f, startL, 0.01f)
    assertTrue(startR > 15f)
    assertTrue(midL > 8f && midR > 8f)
    assertTrue(endL > 15f)
    assertEquals(0f, endR, 0.01f)

    val (oneL, oneR) = BookStageLayout.computePageStackWidths(1, 0, false, 20f)
    assertEquals(0f, oneL, 0.01f)
    assertEquals(0f, oneR, 0.01f)
  }

  @Test
  fun applyPinchAndPan_anchorsZoomAroundCentroidAndResetsAt1x() {
    val vw = 1000f
    val vh = 2000f
    val cw = 820f
    val ch = 1160f

    // Pinch centered toward top-right corner of viewport
    val zoomed =
      BookStageLayout.applyPinchAndPan(
        current = ZoomPanState(zoom = 1f, panX = 0f, panY = 0f),
        zoomFactor = 2.0f,
        panDeltaX = 0f,
        panDeltaY = 0f,
        centroidX = 750f,
        centroidY = 600f,
        viewportWidthPx = vw,
        viewportHeightPx = vh,
        contentWidthPx = cw,
        contentHeightPx = ch,
      )

    assertEquals(2.0f, zoomed.zoom, 0.001f)
    assertTrue("Zooming on right side should shift pan left (negative)", zoomed.panX < 0f)
    assertTrue("Zooming on upper half should shift pan down (positive)", zoomed.panY > 0f)

    // Zoom back out to 1x resets pan cleanly to zero
    val reset =
      BookStageLayout.applyPinchAndPan(
        current = zoomed,
        zoomFactor = 0.4f,
        panDeltaX = 0f,
        panDeltaY = 0f,
        centroidX = 500f,
        centroidY = 1000f,
        viewportWidthPx = vw,
        viewportHeightPx = vh,
        contentWidthPx = cw,
        contentHeightPx = ch,
      )
    assertEquals(1f, reset.zoom, 0.001f)
    assertEquals(0f, reset.panX, 0.001f)
    assertEquals(0f, reset.panY, 0.001f)
  }

  @Test
  fun scaleBucketForZoom_mapsDiscreteResolutionTiers() {
    assertEquals(1, BookStageLayout.scaleBucketForZoom(1.0f))
    assertEquals(1, BookStageLayout.scaleBucketForZoom(1.49f))
    assertEquals(2, BookStageLayout.scaleBucketForZoom(1.5f))
    assertEquals(2, BookStageLayout.scaleBucketForZoom(2.59f))
    assertEquals(3, BookStageLayout.scaleBucketForZoom(2.6f))
    assertEquals(3, BookStageLayout.scaleBucketForZoom(4.0f))
  }
}
