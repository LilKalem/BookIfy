package com.bookify.app.ui.reader

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color as NativeColor
import android.graphics.Shader
import com.bookify.app.domain.reader.PaperTextureStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Generates and caches seamless, tileable 128x128 procedural paper texture shaders (`NONE`,
 * `FINE_GRAIN`, `COTTON_LAID`, `VINTAGE_LINEN`). Purely periodic math guarantees zero tile seams,
 * and `BitmapShader` draws at 60/120Hz inside Canvas while locking to page geometry during zoom
 * and 3D page curls.
 */
internal class PaperTextureShaderFactory {
  private data class CacheKey(
    val style: PaperTextureStyle,
    val isNight: Boolean,
  )

  private val bitmapCache = HashMap<CacheKey, Bitmap>()
  private val shaderCache = HashMap<CacheKey, BitmapShader>()

  fun shaderFor(style: PaperTextureStyle, isNight: Boolean): BitmapShader? {
    if (style == PaperTextureStyle.NONE) return null
    val key = CacheKey(style, isNight)
    shaderCache[key]?.let { return it }

    val bmp = generateSeamlessTile(style, isNight)
    val shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    bitmapCache[key] = bmp
    shaderCache[key] = shader
    return shader
  }

  fun release() {
    shaderCache.clear()
    bitmapCache.values.forEach { bmp ->
      if (!bmp.isRecycled) bmp.recycle()
    }
    bitmapCache.clear()
  }

  private fun generateSeamlessTile(style: PaperTextureStyle, isNight: Boolean): Bitmap {
    val pixels = IntArray(TILE_SIZE * TILE_SIZE)
    val twoPi = 2.0 * PI

    // Warm umber fibers for light/parchment pages; soft oat fibers for night pages
    val darkR = if (isNight) 216 else 92
    val darkG = if (isNight) 203 else 72
    val darkB = if (isNight) 184 else 50
    val lightR = if (isNight) 240 else 255
    val lightG = if (isNight) 232 else 250
    val lightB = if (isNight) 218 else 240

    for (y in 0 until TILE_SIZE) {
      val ny = y.toDouble() / TILE_SIZE.toDouble()
      for (x in 0 until TILE_SIZE) {
        val nx = x.toDouble() / TILE_SIZE.toDouble()
        val hash = tileNoise(x, y)

        var darkAlpha = 0f
        var lightAlpha = 0f

        when (style) {
          PaperTextureStyle.NONE -> Unit
          PaperTextureStyle.FINE_GRAIN -> {
            val cloud =
              0.5 +
                0.28 * sin(twoPi * (nx * 3.0 + ny * 2.0)) +
                0.22 * cos(twoPi * (nx * 5.0 - ny * 4.0))
            val grain = (hash - 0.5f) * 2f
            val valSum = grain * 0.65f + (cloud.toFloat() - 0.5f) * 0.55f
            if (valSum > 0f) {
              darkAlpha = (valSum * 62f).coerceIn(0f, 68f)
            } else {
              lightAlpha = (-valSum * 34f).coerceIn(0f, 36f)
            }
          }
          PaperTextureStyle.COTTON_LAID -> {
            // Classic horizontal laid paper ribs (period 4px) + vertical chain lines (period 32px)
            val laid = 0.5 * (1.0 - cos(twoPi * y / 4.0))
            val chain =
              if (x % 32 == 0) 0.42 else if (x % 32 == 1 || x % 32 == 31) 0.16 else 0.0
            val fiber = (hash - 0.5f) * 0.45f
            val ridge = laid.toFloat() * 0.52f + chain.toFloat() + fiber
            if (ridge > 0.28f) {
              darkAlpha = ((ridge - 0.28f) * 95f).coerceIn(0f, 76f)
            } else if (ridge < 0.12f) {
              lightAlpha = ((0.12f - ridge) * 58f).coerceIn(0f, 34f)
            }
          }
          PaperTextureStyle.VINTAGE_LINEN -> {
            // Cross-hatched woven linen threads + aged deckle flecks
            val warp = 0.5 * (1.0 - cos(twoPi * x / 6.0))
            val weft = 0.5 * (1.0 - cos(twoPi * y / 6.0))
            val weave = ((warp + weft) * 0.5).toFloat()
            val fleck = if (hash > 0.965f) 0.55f else if (hash < 0.03f) -0.35f else (hash - 0.5f) * 0.35f
            val combined = (weave - 0.48f) * 0.75f + fleck
            if (combined > 0f) {
              darkAlpha = (combined * 96f).coerceIn(0f, 84f)
            } else {
              lightAlpha = (-combined * 48f).coerceIn(0f, 38f)
            }
          }
        }

        val scaleFactor = if (isNight) 0.55f else 1f
        val finalDark = (darkAlpha * scaleFactor).roundToInt().coerceIn(0, 110)
        val finalLight = (lightAlpha * scaleFactor).roundToInt().coerceIn(0, 60)

        pixels[y * TILE_SIZE + x] =
          when {
            finalDark > finalLight -> NativeColor.argb(finalDark, darkR, darkG, darkB)
            finalLight > 0 -> NativeColor.argb(finalLight, lightR, lightG, lightB)
            else -> NativeColor.TRANSPARENT
          }
      }
    }

    return Bitmap.createBitmap(pixels, TILE_SIZE, TILE_SIZE, Bitmap.Config.ARGB_8888)
  }

  private fun tileNoise(x: Int, y: Int): Float {
    var h = (x * 374761393) xor (y * 668265263) xor 0x5bd1e995
    h = (h xor (h ushr 13)) * 1274126177
    h = h xor (h ushr 16)
    return ((h and 0x7FFFFFFF).toFloat() / 0x7FFFFFFF.toFloat())
  }

  private companion object {
    const val TILE_SIZE = 128
  }
}
