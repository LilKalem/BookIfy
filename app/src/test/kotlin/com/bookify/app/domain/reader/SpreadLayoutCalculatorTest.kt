package com.bookify.app.domain.reader

import com.bookify.app.data.settings.PageLayoutPreference
import org.junit.Assert.assertEquals
import org.junit.Test

class SpreadLayoutCalculatorTest {
  @Test
  fun emptyPages_returnsEmptySpreads() {
    val spreads = SpreadLayoutCalculator.calculateSpreads(emptyList(), viewportIsWide = true, preference = PageLayoutPreference.AUTO)
    assertEquals(emptyList<BookSpread>(), spreads)
  }

  @Test
  fun singleMode_emitsOneSpreadPerPage() {
    val pages = listOf(PageDimensions(0, 600, 850), PageDimensions(1, 600, 850), PageDimensions(2, 1200, 800))
    val spreads = SpreadLayoutCalculator.calculateSpreads(pages, viewportIsWide = true, preference = PageLayoutPreference.SINGLE)
    assertEquals(
      listOf(BookSpread.Single(0), BookSpread.Single(1), BookSpread.Single(2)),
      spreads,
    )
  }

  @Test
  fun doubleMode_keepsCoverSolo_andMixedLandscapeSolo() {
    val pages =
      listOf(
        PageDimensions(0, 600, 850), // cover
        PageDimensions(1, 600, 850),
        PageDimensions(2, 600, 850),
        PageDimensions(3, 1200, 700), // landscape slide stands alone
        PageDimensions(4, 600, 850),
        PageDimensions(5, 600, 850),
      )

    val spreads = SpreadLayoutCalculator.calculateSpreads(pages, viewportIsWide = true, preference = PageLayoutPreference.AUTO)

    assertEquals(
      listOf(
        BookSpread.Single(0),
        BookSpread.Double(1, 2),
        BookSpread.Single(3),
        BookSpread.Double(4, 5),
      ),
      spreads,
    )
  }

  @Test
  fun doubleMode_portraitBeforeLandscapeStandsAlone() {
    val pages =
      listOf(
        PageDimensions(0, 600, 850),
        PageDimensions(1, 600, 850),
        PageDimensions(2, 1200, 700),
      )

    val spreads = SpreadLayoutCalculator.calculateSpreads(pages, viewportIsWide = false, preference = PageLayoutPreference.DOUBLE)

    assertEquals(
      listOf(
        BookSpread.Single(0),
        BookSpread.Single(1),
        BookSpread.Single(2),
      ),
      spreads,
    )
  }

  @Test
  fun findSpreadIndexForPage_locatesCorrectSpreadAndClampsOutOfRange() {
    val spreads = listOf(BookSpread.Single(0), BookSpread.Double(1, 2), BookSpread.Single(3))
    assertEquals(0, SpreadLayoutCalculator.findSpreadIndexForPage(spreads, 0))
    assertEquals(1, SpreadLayoutCalculator.findSpreadIndexForPage(spreads, 2))
    assertEquals(2, SpreadLayoutCalculator.findSpreadIndexForPage(spreads, 3))
    assertEquals(0, SpreadLayoutCalculator.findSpreadIndexForPage(spreads, 99))
  }

  @Test
  fun pageDimensions_zeroOrNegative_usesSafeFallbackAspectRatio() {
    val broken = PageDimensions(0, 0, -10)
    assertEquals(0.707f, broken.aspectRatio, 0.001f)
    assertEquals(false, broken.isLandscape)
  }
}
