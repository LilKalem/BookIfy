package com.bookify.app.domain.annotation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TextSelectionResolverTest {
  private val sampleWords =
    listOf(
      NormalizedWordBox("Buku", NormalizedRect(0.10f, 0.10f, 0.20f, 0.13f)),
      NormalizedWordBox("adalah", NormalizedRect(0.22f, 0.10f, 0.34f, 0.13f)),
      NormalizedWordBox("jendela", NormalizedRect(0.36f, 0.10f, 0.50f, 0.13f)),
      NormalizedWordBox("dunia", NormalizedRect(0.10f, 0.16f, 0.22f, 0.19f)),
      NormalizedWordBox("kita", NormalizedRect(0.24f, 0.16f, 0.32f, 0.19f)),
    )

  @Test
  fun singleLineDrag_mergesIntoOneRect() {
    val outcome =
      TextSelectionResolver.resolveSelection(
        words = sampleWords,
        start = NormalizedPoint(0.12f, 0.11f),
        end = NormalizedPoint(0.45f, 0.12f),
      )

    assertNotNull(outcome)
    assertEquals("Buku adalah jendela", outcome!!.selectedText)
    assertEquals(1, outcome.rects.size)
    assertEquals(0.10f, outcome.rects.first().left, 0.001f)
    assertEquals(0.50f, outcome.rects.first().right, 0.001f)
  }

  @Test
  fun reverseMultiLineDrag_selectsReadingOrderAndSplitsLines() {
    val outcome =
      TextSelectionResolver.resolveSelection(
        words = sampleWords,
        start = NormalizedPoint(0.20f, 0.17f),
        end = NormalizedPoint(0.25f, 0.11f),
      )

    assertNotNull(outcome)
    assertEquals("adalah jendela dunia", outcome!!.selectedText)
    assertEquals(2, outcome.rects.size)
  }

  @Test
  fun emptyWordList_returnsNullForManualFallback() {
    val outcome =
      TextSelectionResolver.resolveSelection(
        words = emptyList(),
        start = NormalizedPoint(0.2f, 0.2f),
        end = NormalizedPoint(0.5f, 0.2f),
      )
    assertNull(outcome)
  }
}
