package com.bookify.app.domain.reader

import com.bookify.app.data.settings.PaperFilterMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaperColorFilterTest {
  @Test
  fun originalMode_returnsNullMatrix() {
    assertNull(PaperColorFilter.matrixValues(PaperFilterMode.ORIGINAL))
  }

  @Test
  fun warmParchmentAndNight_returnTwentyElementColorMatrices() {
    val warm = PaperColorFilter.matrixValues(PaperFilterMode.WARM_PARCHMENT)
    val night = PaperColorFilter.matrixValues(PaperFilterMode.NIGHT)

    assertNotNull(warm)
    assertNotNull(night)
    assertEquals(20, warm!!.size)
    assertEquals(20, night!!.size)
    // Night matrix must invert luminance (negative diagonal RGB scales + positive warm offset)
    assertTrue(night[0] < 0f && night[4] > 0f)
  }
}
