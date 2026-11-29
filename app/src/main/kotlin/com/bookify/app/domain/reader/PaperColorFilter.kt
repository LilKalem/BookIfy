package com.bookify.app.domain.reader

import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import com.bookify.app.data.settings.PaperFilterMode
import kotlin.math.roundToInt

object PaperColorFilter {
  fun matrixValues(
    mode: PaperFilterMode,
    warmth: Float = 0f,
  ): FloatArray? {
    val w = warmth.coerceIn(0f, 1f)
    return when (mode) {
      PaperFilterMode.ORIGINAL -> {
        if (w <= 0.001f) {
          null
        } else {
          val wG = 1f - 0.085f * w
          val wB = 1f - 0.23f * w
          floatArrayOf(
            1f, 0f, 0f, 0f, 0f,
            0f, wG, 0f, 0f, 0f,
            0f, 0f, wB, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
          )
        }
      }
      PaperFilterMode.WARM_PARCHMENT -> {
        val wG = 1f - 0.085f * w
        val wB = 1f - 0.23f * w
        // Shifts stark #FFFFFF paper toward unbleached parchment #F4EFE6 plus optional sepia warmth
        floatArrayOf(
          0.957f, 0f, 0f, 0f, 0f,
          0f, 0.937f * wG, 0f, 0f, 0f,
          0f, 0f, 0.902f * wB, 0f, 0f,
          0f, 0f, 0f, 1f, 0f,
        )
      }
      PaperFilterMode.NIGHT -> {
        val wG = 1f - 0.075f * w
        val wB = 1f - 0.20f * w
        // Warm dark inversion: #FFFFFF -> #161511 dark parchment, #000000 -> #E6E0D4 warm cream ink
        floatArrayOf(
          -0.816f, 0f, 0f, 0f, 230f,
          0f, -0.812f * wG, 0f, 0f, 224f * wG,
          0f, 0f, -0.800f * wB, 0f, 212f * wB,
          0f, 0f, 0f, 1f, 0f,
        )
      }
    }
  }

  fun composeFilter(
    mode: PaperFilterMode,
    warmth: Float = 0f,
  ): ColorFilter? =
    matrixValues(mode, warmth)?.let { values -> ColorFilter.colorMatrix(ColorMatrix(values)) }

  /**
   * Pure JVM-safe RGB warmth tinting for paper base, back-face, and page-edge stack colors.
   */
  fun applyWarmthToRgb(
    argb: Int,
    mode: PaperFilterMode,
    warmth: Float,
  ): Int {
    val w = warmth.coerceIn(0f, 1f)
    if (w <= 0.001f) return argb
    val a = (argb ushr 24) and 0xFF
    val r = (argb ushr 16) and 0xFF
    val g = (argb ushr 8) and 0xFF
    val b = argb and 0xFF

    val wG = if (mode == PaperFilterMode.NIGHT) 1f - 0.075f * w else 1f - 0.085f * w
    val wB = if (mode == PaperFilterMode.NIGHT) 1f - 0.20f * w else 1f - 0.23f * w

    val outG = (g * wG).roundToInt().coerceIn(0, 255)
    val outB = (b * wB).roundToInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (outG shl 8) or outB
  }
}
