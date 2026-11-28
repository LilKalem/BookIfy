package com.bookify.app.domain.reader

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.bookify.app.data.settings.PaperFilterMode

object PaperColorFilter {
  fun matrixValues(mode: PaperFilterMode): FloatArray? =
    when (mode) {
      PaperFilterMode.ORIGINAL -> null
      PaperFilterMode.WARM_PARCHMENT ->
        // Shifts stark #FFFFFF paper toward unbleached parchment #F4EFE6 while keeping ink crisp
        floatArrayOf(
          0.957f, 0f, 0f, 0f, 0f,
          0f, 0.937f, 0f, 0f, 0f,
          0f, 0f, 0.902f, 0f, 0f,
          0f, 0f, 0f, 1f, 0f,
        )
      PaperFilterMode.NIGHT ->
        // Warm dark inversion: #FFFFFF -> #161511 dark parchment, #000000 -> #E6E0D4 warm cream ink
        floatArrayOf(
          -0.816f, 0f, 0f, 0f, 230f,
          0f, -0.812f, 0f, 0f, 224f,
          0f, 0f, -0.800f, 0f, 212f,
          0f, 0f, 0f, 1f, 0f,
        )
    }

  fun composeFilter(mode: PaperFilterMode): ColorFilter? =
    matrixValues(mode)?.let { values -> ColorFilter.colorMatrix(ColorMatrix(values)) }
}
