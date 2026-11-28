package com.bookify.app.domain.annotation

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

object HighlightGeometryCodec {
  private val json = Json {
    ignoreUnknownKeys = false
    classDiscriminator = "type"
  }

  fun normalize(geometry: HighlightGeometry): HighlightGeometry =
    when (geometry) {
      is HighlightGeometry.TextRects ->
        HighlightGeometry.TextRects(
          rects =
            geometry.rects
              .map { it.clamped() }
              .filter { it.right > it.left && it.bottom > it.top },
        )
      is HighlightGeometry.FreehandStroke ->
        HighlightGeometry.FreehandStroke(
          points = geometry.points.map { it.clamped() },
          strokeWidthFraction = geometry.strokeWidthFraction.coerceIn(0.005f, 0.08f),
        )
    }

  fun encode(geometry: HighlightGeometry): String {
    val sanitized = normalize(geometry)
    return json.encodeToString<HighlightGeometry>(sanitized)
  }

  fun decode(raw: String): HighlightGeometry {
    require(raw.isNotBlank()) { "Highlight geometry JSON must not be blank" }
    val decoded = json.decodeFromString<HighlightGeometry>(raw)
    return normalize(decoded)
  }
}
