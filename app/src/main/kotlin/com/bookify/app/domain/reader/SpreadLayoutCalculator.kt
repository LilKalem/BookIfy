package com.bookify.app.domain.reader

import com.bookify.app.data.settings.PageLayoutPreference

data class PageDimensions(
  val pageIndex: Int,
  val width: Int,
  val height: Int,
) {
  val aspectRatio: Float
    get() =
      if (width > 0 && height > 0) {
        (width.toFloat() / height.toFloat()).coerceIn(0.35f, 2.8f)
      } else {
        DEFAULT_A4_ASPECT_RATIO
      }

  val isLandscape: Boolean
    get() = width > height && width > 0 && height > 0

  companion object {
    private const val DEFAULT_A4_ASPECT_RATIO = 0.707f
  }
}

sealed interface BookSpread {
  val pages: List<Int>

  data class Single(val pageIndex: Int) : BookSpread {
    override val pages: List<Int> = listOf(pageIndex)
  }

  data class Double(val leftPageIndex: Int, val rightPageIndex: Int) : BookSpread {
    override val pages: List<Int> = listOf(leftPageIndex, rightPageIndex)
  }
}

object SpreadLayoutCalculator {
  fun calculateSpreads(
    pages: List<PageDimensions>,
    viewportIsWide: Boolean,
    preference: PageLayoutPreference,
  ): List<BookSpread> {
    if (pages.isEmpty()) return emptyList()

    val useDouble =
      when (preference) {
        PageLayoutPreference.SINGLE -> false
        PageLayoutPreference.DOUBLE -> true
        PageLayoutPreference.AUTO -> viewportIsWide
      }

    if (!useDouble) {
      return pages.map { BookSpread.Single(it.pageIndex) }
    }

    val spreads = mutableListOf<BookSpread>()
    var idx = 0

    // Front cover stands alone on a physical book spread unless there is only 1 page.
    spreads.add(BookSpread.Single(pages[0].pageIndex))
    idx = 1

    while (idx < pages.size) {
      val current = pages[idx]
      if (current.isLandscape) {
        spreads.add(BookSpread.Single(current.pageIndex))
        idx += 1
        continue
      }

      val next = pages.getOrNull(idx + 1)
      if (next != null && !next.isLandscape) {
        spreads.add(BookSpread.Double(current.pageIndex, next.pageIndex))
        idx += 2
      } else {
        spreads.add(BookSpread.Single(current.pageIndex))
        idx += 1
      }
    }

    return spreads
  }

  fun findSpreadIndexForPage(spreads: List<BookSpread>, pageIndex: Int): Int {
    if (spreads.isEmpty()) return 0
    val found = spreads.indexOfFirst { spread -> pageIndex in spread.pages }
    return if (found >= 0) found else 0
  }
}
