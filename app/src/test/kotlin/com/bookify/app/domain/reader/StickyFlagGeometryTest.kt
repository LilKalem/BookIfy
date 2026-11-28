package com.bookify.app.domain.reader

import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.annotation.StickyNoteSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StickyFlagGeometryTest {
  @Test
  fun computeFlagBounds_scalesProportionallyAcrossSingleAndDoublePages() {
    val density = 3f
    val singleBounds =
      StickyFlagGeometry.computeFlagBounds(
        pageLeft = 100f,
        pageTop = 120f,
        pageWidthPx = 930f,
        pageHeightPx = 1320f,
        normX = 1f,
        normY = 0.45f,
        size = StickyNoteSize.COMPACT,
        density = density,
        isLeftPageInDouble = false,
        isRightPageInDouble = false,
      )
    val doubleBounds =
      StickyFlagGeometry.computeFlagBounds(
        pageLeft = 600f,
        pageTop = 260f,
        pageWidthPx = 465f,
        pageHeightPx = 660f,
        normX = 1f,
        normY = 0.45f,
        size = StickyNoteSize.COMPACT,
        density = density,
        isLeftPageInDouble = false,
        isRightPageInDouble = true,
      )

    assertTrue(singleBounds.width / 930f <= 0.36f)
    assertTrue(doubleBounds.width / 465f <= 0.36f)
    assertTrue(doubleBounds.width < singleBounds.width)
    assertTrue(doubleBounds.height >= 18f * density)
    assertTrue(singleBounds.textRight > singleBounds.textLeft)
    assertTrue(doubleBounds.textRight > doubleBounds.textLeft)
  }

  @Test
  fun resolveEdge_forcesOuterEdgesInDoubleModeAndFollowsNormXInSingleMode() {
    assertEquals(
      FlagEdge.LEFT,
      StickyFlagGeometry.resolveEdge(normX = 0.9f, isLeftPageInDouble = true, isRightPageInDouble = false),
    )
    assertEquals(
      FlagEdge.RIGHT,
      StickyFlagGeometry.resolveEdge(normX = 0.1f, isLeftPageInDouble = false, isRightPageInDouble = true),
    )
    assertEquals(
      FlagEdge.LEFT,
      StickyFlagGeometry.resolveEdge(normX = 0.25f, isLeftPageInDouble = false, isRightPageInDouble = false),
    )
    assertEquals(
      FlagEdge.RIGHT,
      StickyFlagGeometry.resolveEdge(normX = 0.75f, isLeftPageInDouble = false, isRightPageInDouble = false),
    )
  }

  @Test
  fun computeFlagBounds_protrudesConsistentlyRegardlessOfAvailableMargin() {
    val density = 2f
    val narrowMarginPx = 20f
    val wideMarginPx = 120f

    val leftNarrow =
      StickyFlagGeometry.computeFlagBounds(
        pageLeft = 20f,
        pageTop = 100f,
        pageWidthPx = 460f,
        pageHeightPx = 700f,
        normX = 0f,
        normY = 0.5f,
        size = StickyNoteSize.MEDIUM,
        density = density,
        isLeftPageInDouble = true,
        isRightPageInDouble = false,
        availableMarginPx = narrowMarginPx,
      )
    val leftWide =
      StickyFlagGeometry.computeFlagBounds(
        pageLeft = 20f,
        pageTop = 100f,
        pageWidthPx = 460f,
        pageHeightPx = 700f,
        normX = 0f,
        normY = 0.5f,
        size = StickyNoteSize.MEDIUM,
        density = density,
        isLeftPageInDouble = true,
        isRightPageInDouble = false,
        availableMarginPx = wideMarginPx,
      )
    val rightBounds =
      StickyFlagGeometry.computeFlagBounds(
        pageLeft = 530f,
        pageTop = 100f,
        pageWidthPx = 460f,
        pageHeightPx = 700f,
        normX = 1f,
        normY = 0.5f,
        size = StickyNoteSize.MEDIUM,
        density = density,
        isLeftPageInDouble = false,
        isRightPageInDouble = true,
        availableMarginPx = narrowMarginPx,
      )

    val expectedLeftProtrude = leftNarrow.width * StickyFlagGeometry.DEFAULT_PROTRUSION_FRACTION
    assertEquals(20f - expectedLeftProtrude, leftNarrow.left, 0.05f)
    assertEquals(leftNarrow, leftWide)
    assertEquals(20f, leftNarrow.pageEdgeX, 0.01f)

    val pageRight = 530f + 460f
    val expectedRightProtrude = rightBounds.width * StickyFlagGeometry.DEFAULT_PROTRUSION_FRACTION
    assertEquals(pageRight + expectedRightProtrude, rightBounds.left + rightBounds.width, 0.05f)
    assertEquals(pageRight, rightBounds.pageEdgeX, 0.01f)
  }

  @Test
  fun hitTestFlag_detectsBodyAndProtrudingTipAndRejectsFarPoints() {
    val density = 2f
    val note =
      StickyNoteAnnotation(
        id = 1L,
        bookId = 1L,
        pageIndex = 3,
        title = "Definisi",
        body = "Penting",
        normX = 1f,
        normY = 0.40f,
        color = StickyNoteColor.SKY_BLUE,
        size = StickyNoteSize.COMPACT,
        createdAtMs = 0L,
        updatedAtMs = 0L,
      )
    val bounds =
      StickyFlagGeometry.computeFlagBounds(
        pageLeft = 100f,
        pageTop = 100f,
        pageWidthPx = 600f,
        pageHeightPx = 900f,
        normX = note.normX,
        normY = note.normY,
        size = note.size,
        density = density,
        isLeftPageInDouble = false,
        isRightPageInDouble = false,
        availableMarginPx = 90f,
      )

    // Tap near the protruding right arrow tip
    val hitTip =
      StickyFlagGeometry.hitTestFlag(
        stageX = bounds.left + bounds.width - 2f,
        stageY = bounds.top + bounds.height * 0.5f,
        notes = listOf(note),
        pageLeft = 100f,
        pageTop = 100f,
        pageWidthPx = 600f,
        pageHeightPx = 900f,
        density = density,
        isLeftPageInDouble = false,
        isRightPageInDouble = false,
        availableMarginPx = 90f,
      )
    assertEquals(note, hitTip)

    // Tap far away
    val miss =
      StickyFlagGeometry.hitTestFlag(
        stageX = 150f,
        stageY = 120f,
        notes = listOf(note),
        pageLeft = 100f,
        pageTop = 100f,
        pageWidthPx = 600f,
        pageHeightPx = 900f,
        density = density,
        isLeftPageInDouble = false,
        isRightPageInDouble = false,
        availableMarginPx = 90f,
      )
    assertNull(miss)
  }

  @Test
  fun snapStagePointToEdge_snapsToNearestEdgeAndRejectsDropBelowBook() {
    val leftDrop =
      StickyFlagGeometry.snapStagePointToEdge(
        stageX = 240f,
        stageY = 300f,
        bookTop = 100f,
        pageWidthPx = 450f,
        pageHeightPx = 700f,
        isDoubleSpread = true,
        leftPageIndex = 2,
        leftPageLeft = 60f,
        rightPageIndex = 3,
        rightPageLeft = 510f,
        singlePageIndex = null,
        singlePageLeft = 0f,
        rejectMarginBottomPx = 30f,
      )
    assertNotNull(leftDrop)
    assertEquals(2, leftDrop!!.pageIndex)
    assertEquals(0f, leftDrop.normX, 0.001f)
    assertEquals(FlagEdge.LEFT, leftDrop.edge)

    val rightDrop =
      StickyFlagGeometry.snapStagePointToEdge(
        stageX = 950f,
        stageY = 95f,
        bookTop = 100f,
        pageWidthPx = 450f,
        pageHeightPx = 700f,
        isDoubleSpread = true,
        leftPageIndex = 2,
        leftPageLeft = 60f,
        rightPageIndex = 3,
        rightPageLeft = 510f,
        singlePageIndex = null,
        singlePageLeft = 0f,
        rejectMarginBottomPx = 30f,
      )
    assertNotNull(rightDrop)
    assertEquals(3, rightDrop!!.pageIndex)
    assertEquals(1f, rightDrop.normX, 0.001f)
    assertEquals(StickyFlagGeometry.MIN_NORM_Y, rightDrop.normY, 0.001f)
    assertEquals(FlagEdge.RIGHT, rightDrop.edge)

    val rejectedDrop =
      StickyFlagGeometry.snapStagePointToEdge(
        stageX = 400f,
        stageY = 860f,
        bookTop = 100f,
        pageWidthPx = 450f,
        pageHeightPx = 700f,
        isDoubleSpread = false,
        leftPageIndex = null,
        leftPageLeft = 0f,
        rightPageIndex = null,
        rightPageLeft = 0f,
        singlePageIndex = 1,
        singlePageLeft = 80f,
        rejectMarginBottomPx = 30f,
      )
    assertNull(rejectedDrop)
  }

  @Test
  fun stickyNoteColor_fromKey_preservesLegacyAndNewKeys() {
    assertEquals(StickyNoteColor.SKY_BLUE, StickyNoteColor.fromKey("sky_blue"))
    assertEquals(StickyNoteColor.MINT_GREEN, StickyNoteColor.fromKey("mint_green"))
    assertEquals(StickyNoteColor.LEMON_YELLOW, StickyNoteColor.fromKey("lemon_yellow"))
    assertEquals(StickyNoteColor.ROSE_PINK, StickyNoteColor.fromKey("rose_pink"))
    assertEquals(StickyNoteColor.TANGERINE_ORANGE, StickyNoteColor.fromKey("tangerine_orange"))

    // Legacy database compatibility
    assertEquals(StickyNoteColor.LEMON_YELLOW, StickyNoteColor.fromKey("amber_parchment"))
    assertEquals(StickyNoteColor.MINT_GREEN, StickyNoteColor.fromKey("sage_leaf"))
    assertEquals(StickyNoteColor.ROSE_PINK, StickyNoteColor.fromKey("terracotta_blush"))
    assertEquals(StickyNoteColor.SKY_BLUE, StickyNoteColor.fromKey("ivory_cream"))
    assertEquals(StickyNoteColor.LEMON_YELLOW, StickyNoteColor.fromKey(null))
    assertEquals(StickyNoteColor.LEMON_YELLOW, StickyNoteColor.fromKey("unknown_key"))
  }
}
