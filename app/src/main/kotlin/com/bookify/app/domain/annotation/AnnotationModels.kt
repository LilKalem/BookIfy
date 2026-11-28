package com.bookify.app.domain.annotation

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

enum class HighlighterColor(
  val key: String,
  val label: String,
  val argb: Long,
  val swatchArgb: Long,
) {
  SOLAR_YELLOW("solar_yellow", "Kuning Surya", 0x73FFE66D, 0xFFFFE66D),
  MINT_WASH("mint_wash", "Hijau Mint", 0x73A8E6CF, 0xFFA8E6CF),
  CORAL_ROSE("coral_rose", "Mawar Koral", 0x73FFAAA5, 0xFFFFAAA5),
  SOFT_LAVENDER("soft_lavender", "Lavender Lembut", 0x73DAC3E6, 0xFFDAC3E6);

  companion object {
    fun fromKey(key: String?): HighlighterColor =
      entries.firstOrNull { it.key == key } ?: SOLAR_YELLOW
  }
}

enum class StickyNoteColor(
  val key: String,
  val label: String,
  val surfaceArgb: Long,
  val headerArgb: Long,
  val inkArgb: Long,
) {
  SKY_BLUE("sky_blue", "Biru Langit", 0xFF38B6FF, 0xFF1A96E0, 0xFF062436),
  MINT_GREEN("mint_green", "Hijau Mint", 0xFF5CE67A, 0xFF38C456, 0xFF082E12),
  LEMON_YELLOW("lemon_yellow", "Kuning Lemon", 0xFFF2F04E, 0xFFD4D128, 0xFF2B2A04),
  ROSE_PINK("rose_pink", "Merah Muda", 0xFFFF5AA8, 0xFFDF3B8A, 0xFF38051D),
  TANGERINE_ORANGE("tangerine_orange", "Oranye", 0xFFFF9340, 0xFFE07322, 0xFF361700);

  companion object {
    fun fromKey(key: String?): StickyNoteColor =
      entries.firstOrNull { it.key == key }
        ?: when (key) {
          "amber_parchment" -> LEMON_YELLOW
          "sage_leaf" -> MINT_GREEN
          "terracotta_blush" -> ROSE_PINK
          "ivory_cream" -> SKY_BLUE
          else -> LEMON_YELLOW
        }
  }
}

enum class StickyNoteSize(
  val key: String,
  val widthDp: Int,
  val widthFraction: Float,
  val heightFraction: Float,
) {
  COMPACT("compact", 64, widthFraction = 0.25f, heightFraction = 0.064f),
  MEDIUM("medium", 84, widthFraction = 0.32f, heightFraction = 0.078f);

  companion object {
    fun fromKey(key: String?): StickyNoteSize =
      entries.firstOrNull { it.key == key } ?: COMPACT
  }
}

@Serializable
data class NormalizedRect(
  val left: Float,
  val top: Float,
  val right: Float,
  val bottom: Float,
) {
  fun clamped(): NormalizedRect {
    val l = left.coerceIn(0f, 1f)
    val t = top.coerceIn(0f, 1f)
    val r = right.coerceIn(l, 1f)
    val b = bottom.coerceIn(t, 1f)
    return NormalizedRect(l, t, r, b)
  }
}

@Serializable
data class NormalizedPoint(
  val x: Float,
  val y: Float,
) {
  fun clamped(): NormalizedPoint = NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
}

@Serializable
sealed interface HighlightGeometry {
  @Serializable
  @SerialName("text_rects")
  data class TextRects(val rects: List<NormalizedRect>) : HighlightGeometry

  @Serializable
  @SerialName("freehand")
  data class FreehandStroke(
    val points: List<NormalizedPoint>,
    val strokeWidthFraction: Float = 0.024f,
  ) : HighlightGeometry
}

data class HighlightAnnotation(
  val id: Long,
  val bookId: Long,
  val pageIndex: Int,
  val color: HighlighterColor,
  val geometry: HighlightGeometry,
  val selectedText: String?,
  val createdAtMs: Long,
) {
  val kindKey: String
    get() =
      when (geometry) {
        is HighlightGeometry.TextRects -> KIND_TEXT_RECTS
        is HighlightGeometry.FreehandStroke -> KIND_FREEHAND
      }

  companion object {
    const val KIND_TEXT_RECTS = "text_rects"
    const val KIND_FREEHAND = "freehand"
  }
}

data class StickyNoteAnnotation(
  val id: Long,
  val bookId: Long,
  val pageIndex: Int,
  val title: String,
  val body: String,
  val normX: Float,
  val normY: Float,
  val color: StickyNoteColor,
  val size: StickyNoteSize,
  val createdAtMs: Long,
  val updatedAtMs: Long,
)

data class NormalizedWordBox(
  val text: String,
  val rect: NormalizedRect,
)
