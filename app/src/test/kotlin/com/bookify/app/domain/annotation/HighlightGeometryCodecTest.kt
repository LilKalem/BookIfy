package com.bookify.app.domain.annotation

import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class HighlightGeometryCodecTest {
  @Test
  fun textRects_roundTrip_clampsOutOfBoundsCoordinates() {
    val input =
      HighlightGeometry.TextRects(
        rects =
          listOf(
            NormalizedRect(left = -0.2f, top = 0.1f, right = 1.4f, bottom = 0.5f),
            NormalizedRect(left = 0.5f, top = 0.5f, right = 0.4f, bottom = 0.4f), // zero-area filtered out
          ),
      )

    val encoded = HighlightGeometryCodec.encode(input)
    val decoded = HighlightGeometryCodec.decode(encoded) as HighlightGeometry.TextRects

    assertEquals(1, decoded.rects.size)
    assertEquals(NormalizedRect(0f, 0.1f, 1f, 0.5f), decoded.rects.first())
  }

  @Test
  fun freehandStroke_roundTrip_preservesAndClampsPoints() {
    val input =
      HighlightGeometry.FreehandStroke(
        points = listOf(NormalizedPoint(-1f, 0.2f), NormalizedPoint(0.8f, 1.5f)),
        strokeWidthFraction = 0.025f,
      )

    val encoded = HighlightGeometryCodec.encode(input)
    val decoded = HighlightGeometryCodec.decode(encoded) as HighlightGeometry.FreehandStroke

    assertEquals(listOf(NormalizedPoint(0f, 0.2f), NormalizedPoint(0.8f, 1f)), decoded.points)
    assertEquals(0.025f, decoded.strokeWidthFraction, 0.0001f)
  }

  @Test
  fun decode_corruptOrBlankJson_throwsExplicitlyInsteadOfSwallowing() {
    assertThrows(IllegalArgumentException::class.java) {
      HighlightGeometryCodec.decode("   ")
    }
    assertThrows(SerializationException::class.java) {
      HighlightGeometryCodec.decode("{not valid json")
    }
  }
}
