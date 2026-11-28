package com.bookify.app.domain.annotation

import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

data class TextSelectionOutcome(
  val rects: List<NormalizedRect>,
  val selectedText: String,
)

object TextSelectionResolver {
  private const val MAX_SNAP_DISTANCE = 0.08f

  fun resolveSelection(
    words: List<NormalizedWordBox>,
    start: NormalizedPoint,
    end: NormalizedPoint,
  ): TextSelectionOutcome? {
    if (words.isEmpty()) return null

    val startIdx = findClosestWordIndex(words, start.clamped()) ?: return null
    val endIdx = findClosestWordIndex(words, end.clamped()) ?: return null

    val fromIdx = min(startIdx, endIdx)
    val toIdx = max(startIdx, endIdx)
    val slice = words.subList(fromIdx, toIdx + 1)
    if (slice.isEmpty()) return null

    val mergedRects = mergeLineRects(slice.map { it.rect.clamped() })
    val joinedText = slice.joinToString(" ") { it.text.trim() }.trim()
    if (mergedRects.isEmpty() || joinedText.isEmpty()) return null

    return TextSelectionOutcome(
      rects = mergedRects,
      selectedText = joinedText,
    )
  }

  private fun findClosestWordIndex(
    words: List<NormalizedWordBox>,
    point: NormalizedPoint,
  ): Int? {
    var bestIdx = -1
    var bestDistance = Float.MAX_VALUE

    for (i in words.indices) {
      val rect = words[i].rect
      val dx =
        when {
          point.x < rect.left -> rect.left - point.x
          point.x > rect.right -> point.x - rect.right
          else -> 0f
        }
      val dy =
        when {
          point.y < rect.top -> rect.top - point.y
          point.y > rect.bottom -> point.y - rect.bottom
          else -> 0f
        }
      val distance = hypot(dx, dy)
      if (distance < bestDistance) {
        bestDistance = distance
        bestIdx = i
      }
      if (distance == 0f) return i
    }

    return if (bestIdx >= 0 && bestDistance <= MAX_SNAP_DISTANCE) bestIdx else null
  }

  private fun mergeLineRects(rects: List<NormalizedRect>): List<NormalizedRect> {
    if (rects.isEmpty()) return emptyList()
    val merged = mutableListOf<NormalizedRect>()
    var current = rects.first()

    for (i in 1 until rects.size) {
      val next = rects[i]
      val currentCenterY = (current.top + current.bottom) * 0.5f
      val nextCenterY = (next.top + next.bottom) * 0.5f
      val lineHeight = max(current.bottom - current.top, next.bottom - next.top)
      val sameLine = abs(currentCenterY - nextCenterY) <= lineHeight * 0.65f
      val horizontalGap = next.left - current.right

      if (sameLine && horizontalGap <= 0.08f && next.right >= current.left - 0.02f) {
        current =
          NormalizedRect(
            left = min(current.left, next.left),
            top = min(current.top, next.top),
            right = max(current.right, next.right),
            bottom = max(current.bottom, next.bottom),
          )
      } else {
        merged.add(current)
        current = next
      }
    }
    merged.add(current)
    return merged
  }
}
