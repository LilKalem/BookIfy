package com.bookify.app.domain.reader

enum class PaperTextureStyle {
  NONE,
  FINE_GRAIN,
  COTTON_LAID,
  VINTAGE_LINEN,
}

data class BrightnessOutput(
  val windowBrightness: Float,
  val extraDimAlpha: Float,
)

object ReaderDisplayMath {
  const val BRIGHTNESS_SYSTEM = -1f
  const val EXTRA_DIM_THRESHOLD = 0.20f
  const val MAX_EXTRA_DIM_ALPHA = 0.62f
  const val DEFAULT_TEXTURE_INTENSITY = 0.35f

  fun resolveBrightness(readerBrightness: Float?): BrightnessOutput {
    if (readerBrightness == null) {
      return BrightnessOutput(windowBrightness = BRIGHTNESS_SYSTEM, extraDimAlpha = 0f)
    }
    val clamped = readerBrightness.coerceIn(0f, 1f)
    return if (clamped >= EXTRA_DIM_THRESHOLD) {
      val hw = 0.02f + ((clamped - EXTRA_DIM_THRESHOLD) / (1f - EXTRA_DIM_THRESHOLD)) * 0.98f
      BrightnessOutput(windowBrightness = hw.coerceIn(0.02f, 1f), extraDimAlpha = 0f)
    } else {
      val dim = ((EXTRA_DIM_THRESHOLD - clamped) / EXTRA_DIM_THRESHOLD) * MAX_EXTRA_DIM_ALPHA
      BrightnessOutput(windowBrightness = 0.02f, extraDimAlpha = dim.coerceIn(0f, MAX_EXTRA_DIM_ALPHA))
    }
  }

  fun clampWarmth(warmth: Float): Float = warmth.coerceIn(0f, 1f)

  fun clampTextureIntensity(intensity: Float): Float = intensity.coerceIn(0f, 1f)
}
