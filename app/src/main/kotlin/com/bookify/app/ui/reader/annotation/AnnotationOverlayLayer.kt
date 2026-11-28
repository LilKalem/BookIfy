package com.bookify.app.ui.reader.annotation

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.bookify.app.data.pdf.PageTextResult
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlightGeometry
import com.bookify.app.domain.annotation.HighlighterColor
import com.bookify.app.domain.annotation.NormalizedPoint
import com.bookify.app.domain.annotation.NormalizedRect
import com.bookify.app.domain.annotation.TextSelectionResolver
import com.bookify.app.ui.reader.HighlightInputMode
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Lightweight live highlight-creation overlay mounted strictly while [Highlight] tool is active.
 * Committed highlights and arrow sticky flags are rendered uniformly in [FlipBookCanvas]'s Canvas.
 */
@Composable
fun AnnotationOverlayLayer(
  pageIndex: Int,
  highlightInputMode: HighlightInputMode,
  activeHighlightColor: HighlighterColor,
  paperFilter: PaperFilterMode,
  pageTextResult: PageTextResult?,
  onCreateTextHighlight: (pageIndex: Int, rects: List<NormalizedRect>, text: String?) -> Unit,
  onCreateFreehandHighlight: (pageIndex: Int, points: List<NormalizedPoint>) -> Unit,
  modifier: Modifier = Modifier,
) {
  BoxWithConstraints(modifier = modifier.fillMaxSize()) {
    val pageWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val pageHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
    val density = LocalDensity.current

    var draftRects by remember(pageIndex) { mutableStateOf<List<NormalizedRect>>(emptyList()) }
    var draftSelectedText by remember(pageIndex) { mutableStateOf<String?>(null) }
    val draftFreehand = remember(pageIndex) { mutableStateListOf<NormalizedPoint>() }

    val isNight = paperFilter == PaperFilterMode.NIGHT
    val previewColor =
      remember(activeHighlightColor, isNight) {
        val base = Color(activeHighlightColor.swatchArgb)
        if (isNight) {
          base.copy(alpha = 0.36f)
        } else {
          // Pre-blended white MULTIPLY tint matching BookPageCanvasRenderer
          val k = 0.46f
          Color(
            red = 1f + (base.red - 1f) * k,
            green = 1f + (base.green - 1f) * k,
            blue = 1f + (base.blue - 1f) * k,
            alpha = 1f,
          )
        }
      }
    val previewBlendMode = if (isNight) BlendMode.SrcOver else BlendMode.Multiply

    Box(
      modifier =
        Modifier.fillMaxSize()
          .pointerInput(
            pageIndex,
            highlightInputMode,
            activeHighlightColor,
            pageTextResult,
            pageWidthPx,
            pageHeightPx,
          ) {
            var dragStartNorm: NormalizedPoint? = null
            detectDragGestures(
              onDragStart = { offset ->
                val startNorm =
                  NormalizedPoint(offset.x / pageWidthPx, offset.y / pageHeightPx).clamped()
                dragStartNorm = startNorm
                draftRects = emptyList()
                draftSelectedText = null
                draftFreehand.clear()
                if (
                  highlightInputMode == HighlightInputMode.MANUAL_STROKE ||
                  pageTextResult !is PageTextResult.Extracted
                ) {
                  draftFreehand.add(startNorm)
                }
              },
              onDrag = { change, _ ->
                change.consume()
                val curNorm =
                  NormalizedPoint(
                    change.position.x / pageWidthPx,
                    change.position.y / pageHeightPx,
                  ).clamped()

                val words = (pageTextResult as? PageTextResult.Extracted)?.words
                if (
                  highlightInputMode == HighlightInputMode.AUTO_TEXT &&
                  !words.isNullOrEmpty() &&
                  dragStartNorm != null
                ) {
                  val resolved =
                    TextSelectionResolver.resolveSelection(
                      words = words,
                      start = dragStartNorm!!,
                      end = curNorm,
                    )
                  if (resolved != null) {
                    draftRects = resolved.rects
                    draftSelectedText = resolved.selectedText
                    draftFreehand.clear()
                  }
                } else {
                  val last = draftFreehand.lastOrNull()
                  if (last == null || hypot(curNorm.x - last.x, curNorm.y - last.y) >= 0.006f) {
                    draftFreehand.add(curNorm)
                  }
                }
              },
              onDragEnd = {
                if (draftRects.isNotEmpty()) {
                  onCreateTextHighlight(pageIndex, draftRects, draftSelectedText)
                } else if (draftFreehand.size >= 2) {
                  onCreateFreehandHighlight(pageIndex, draftFreehand.toList())
                }
                dragStartNorm = null
                draftRects = emptyList()
                draftSelectedText = null
                draftFreehand.clear()
              },
              onDragCancel = {
                dragStartNorm = null
                draftRects = emptyList()
                draftSelectedText = null
                draftFreehand.clear()
              },
            )
          },
    ) {
      Canvas(modifier = Modifier.fillMaxSize()) {
        val corner = with(density) { 2.dp.toPx() }
        draftRects.forEach { rect ->
          drawRoundRect(
            color = previewColor,
            topLeft = Offset(rect.left * size.width, rect.top * size.height),
            size =
              Size(
                width = ((rect.right - rect.left) * size.width).coerceAtLeast(2f),
                height = ((rect.bottom - rect.top) * size.height).coerceAtLeast(2f),
              ),
            cornerRadius = CornerRadius(corner, corner),
            blendMode = previewBlendMode,
          )
        }
        if (draftFreehand.size >= 2) {
          val path = Path().apply {
            moveTo(draftFreehand.first().x * size.width, draftFreehand.first().y * size.height)
            for (i in 1 until draftFreehand.size) {
              lineTo(draftFreehand[i].x * size.width, draftFreehand[i].y * size.height)
            }
          }
          drawPath(
            path = path,
            color = previewColor,
            style =
              Stroke(
                width = (0.024f * size.width).coerceAtLeast(6f),
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
              ),
            blendMode = previewBlendMode,
          )
        }
      }
    }
  }
}

internal fun findHitHighlight(
  highlights: List<HighlightAnnotation>,
  nx: Float,
  ny: Float,
): HighlightAnnotation? =
  highlights.lastOrNull { annotation ->
    when (val geo = annotation.geometry) {
      is HighlightGeometry.TextRects ->
        geo.rects.any { rect ->
          nx in (rect.left - 0.015f)..(rect.right + 0.015f) &&
            ny in (rect.top - 0.015f)..(rect.bottom + 0.015f)
        }
      is HighlightGeometry.FreehandStroke ->
        geo.points.any { pt ->
          abs(pt.x - nx) <= 0.035f && abs(pt.y - ny) <= 0.035f
        }
    }
  }
