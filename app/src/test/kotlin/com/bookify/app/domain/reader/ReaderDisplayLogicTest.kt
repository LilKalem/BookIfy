package com.bookify.app.domain.reader

import com.bookify.app.data.settings.PaperFilterMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderDisplayLogicTest {
  @Test
  fun resolveBrightness_mapsSystemHardwareAndExtraDimRangesSafely() {
    val system = ReaderDisplayMath.resolveBrightness(null)
    assertEquals(ReaderDisplayMath.BRIGHTNESS_SYSTEM, system.windowBrightness, 0.001f)
    assertEquals(0f, system.extraDimAlpha, 0.001f)

    val max = ReaderDisplayMath.resolveBrightness(1.4f)
    assertEquals(1f, max.windowBrightness, 0.001f)
    assertEquals(0f, max.extraDimAlpha, 0.001f)

    val threshold = ReaderDisplayMath.resolveBrightness(ReaderDisplayMath.EXTRA_DIM_THRESHOLD)
    assertEquals(0.02f, threshold.windowBrightness, 0.001f)
    assertEquals(0f, threshold.extraDimAlpha, 0.001f)

    val minDim = ReaderDisplayMath.resolveBrightness(-0.5f)
    assertEquals(0.02f, minDim.windowBrightness, 0.001f)
    assertEquals(ReaderDisplayMath.MAX_EXTRA_DIM_ALPHA, minDim.extraDimAlpha, 0.001f)

    val midDim = ReaderDisplayMath.resolveBrightness(0.10f)
    assertEquals(0.02f, midDim.windowBrightness, 0.001f)
    assertTrue(midDim.extraDimAlpha > 0.25f && midDim.extraDimAlpha < ReaderDisplayMath.MAX_EXTRA_DIM_ALPHA)
  }

  @Test
  fun paperColorFilter_warmthReducesBlueMoreThanGreenAndPreservesNightInversion() {
    assertNull(PaperColorFilter.matrixValues(PaperFilterMode.ORIGINAL, warmth = 0f))

    val originalWarm = PaperColorFilter.matrixValues(PaperFilterMode.ORIGINAL, warmth = 0.8f)
    assertNotNull(originalWarm)
    assertEquals(20, originalWarm!!.size)
    assertTrue("Original warmth must attenuate B more than G", originalWarm[12] < originalWarm[6])
    assertEquals(1f, originalWarm[0], 0.001f)

    val nightWarm = PaperColorFilter.matrixValues(PaperFilterMode.NIGHT, warmth = 1f)
    assertNotNull(nightWarm)
    assertTrue(nightWarm!![0] < 0f && nightWarm[6] < 0f && nightWarm[12] < 0f)
    assertTrue("Night warmth offset should keep R > G > B", nightWarm[4] > nightWarm[9] && nightWarm[9] > nightWarm[14])

    val baseWhite = 0xFFFFFFFF.toInt()
    val tinted = PaperColorFilter.applyWarmthToRgb(baseWhite, PaperFilterMode.WARM_PARCHMENT, 1f)
    val r = (tinted ushr 16) and 0xFF
    val g = (tinted ushr 8) and 0xFF
    val b = tinted and 0xFF
    assertEquals(255, r)
    assertTrue(g in 225..240)
    assertTrue(b in 185..205)
    assertEquals(0xFF, (tinted ushr 24) and 0xFF)
  }
}
