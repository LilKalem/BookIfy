package com.bookify.app.ui.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.bookify.app.domain.reader.BookStageLayout
import com.bookify.app.domain.reader.ZoomPanState
import kotlin.math.roundToInt

/**
 * GPU-layer zoom & pan state holder that keeps high-frequency pinch/pan mutations out of the
 * Compose composition phase. Reads inside `Modifier.graphicsLayer { ... }` update only the
 * RenderNode at 60-120Hz with zero recompositions or layout passes, while high-resolution PDF
 * re-rendering is deferred via [settledScaleBucket].
 */
@Stable
class BookZoomState {
  var zoom by mutableFloatStateOf(1f)
    private set

  var panX by mutableFloatStateOf(0f)
    private set

  var panY by mutableFloatStateOf(0f)
    private set

  /** True while two fingers are actively pinching or a zoom animation is in flight. */
  var isActivelyZooming by mutableStateOf(false)
    private set

  /** Debounced resolution bucket (1..3) updated only after pinch/zoom settles. */
  var settledScaleBucket by mutableIntStateOf(1)
    private set

  /** Only changes when crossing the 1x threshold, avoiding per-frame recompositions. */
  val isZoomed: Boolean by derivedStateOf { zoom > 1.02f }

  /** Read exclusively inside the small HUD zoom badge text leaf. */
  val zoomPercent: Int by derivedStateOf { (zoom * 100f).roundToInt() }

  internal var lastViewportWidthPx: Float = 1f
  internal var lastViewportHeightPx: Float = 1f
  internal var lastContentWidthPx: Float = 1f
  internal var lastContentHeightPx: Float = 1f

  fun updateBounds(
    viewportWidthPx: Float,
    viewportHeightPx: Float,
    contentWidthPx: Float,
    contentHeightPx: Float,
  ) {
    lastViewportWidthPx = viewportWidthPx.coerceAtLeast(1f)
    lastViewportHeightPx = viewportHeightPx.coerceAtLeast(1f)
    lastContentWidthPx = contentWidthPx.coerceAtLeast(1f)
    lastContentHeightPx = contentHeightPx.coerceAtLeast(1f)
    if (zoom > 1.01f) {
      val clamped =
        BookStageLayout.clampPan(
          zoom = zoom,
          panX = panX,
          panY = panY,
          viewportWidthPx = lastViewportWidthPx,
          viewportHeightPx = lastViewportHeightPx,
          contentWidthPx = lastContentWidthPx,
          contentHeightPx = lastContentHeightPx,
        )
      panX = clamped.panX
      panY = clamped.panY
    }
  }

  fun beginPinch() {
    isActivelyZooming = true
  }

  fun applyPinchDelta(
    zoomFactor: Float,
    panDeltaX: Float,
    panDeltaY: Float,
    centroidX: Float,
    centroidY: Float,
  ) {
    val next =
      BookStageLayout.applyPinchAndPan(
        current = ZoomPanState(zoom, panX, panY),
        zoomFactor = zoomFactor,
        panDeltaX = panDeltaX,
        panDeltaY = panDeltaY,
        centroidX = centroidX,
        centroidY = centroidY,
        viewportWidthPx = lastViewportWidthPx,
        viewportHeightPx = lastViewportHeightPx,
        contentWidthPx = lastContentWidthPx,
        contentHeightPx = lastContentHeightPx,
      )
    zoom = next.zoom
    panX = next.panX
    panY = next.panY
  }

  fun applyPanDelta(deltaX: Float, deltaY: Float) {
    if (zoom <= 1.01f) return
    val clamped =
      BookStageLayout.clampPan(
        zoom = zoom,
        panX = panX + deltaX,
        panY = panY + deltaY,
        viewportWidthPx = lastViewportWidthPx,
        viewportHeightPx = lastViewportHeightPx,
        contentWidthPx = lastContentWidthPx,
        contentHeightPx = lastContentHeightPx,
      )
    panX = clamped.panX
    panY = clamped.panY
  }

  fun endPinch() {
    if (zoom <= 1.03f) {
      zoom = 1f
      panX = 0f
      panY = 0f
    }
    isActivelyZooming = false
  }

  fun commitSettledBucket() {
    settledScaleBucket = BookStageLayout.scaleBucketForZoom(zoom)
  }

  fun resetImmediate() {
    zoom = 1f
    panX = 0f
    panY = 0f
    isActivelyZooming = false
    settledScaleBucket = 1
  }

  suspend fun animateTo(
    targetZoom: Float,
    focalX: Float = lastViewportWidthPx * 0.5f,
    focalY: Float = lastViewportHeightPx * 0.5f,
    reduceMotion: Boolean = false,
  ) {
    val clampedTarget = targetZoom.coerceIn(1f, 4f)
    val startZoom = zoom
    val startPanX = panX
    val startPanY = panY

    val targetState =
      if (clampedTarget <= 1.02f) {
        ZoomPanState(1f, 0f, 0f)
      } else {
        BookStageLayout.applyPinchAndPan(
          current = ZoomPanState(startZoom, startPanX, startPanY),
          zoomFactor = clampedTarget / startZoom.coerceAtLeast(1f),
          panDeltaX = 0f,
          panDeltaY = 0f,
          centroidX = focalX,
          centroidY = focalY,
          viewportWidthPx = lastViewportWidthPx,
          viewportHeightPx = lastViewportHeightPx,
          contentWidthPx = lastContentWidthPx,
          contentHeightPx = lastContentHeightPx,
        )
      }

    if (reduceMotion) {
      zoom = targetState.zoom
      panX = targetState.panX
      panY = targetState.panY
      isActivelyZooming = false
      commitSettledBucket()
      return
    }

    isActivelyZooming = true
    try {
      val anim = Animatable(0f)
      anim.animateTo(
        targetValue = 1f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
      ) {
        val t = value
        zoom = startZoom + (targetState.zoom - startZoom) * t
        panX = startPanX + (targetState.panX - startPanX) * t
        panY = startPanY + (targetState.panY - startPanY) * t
      }
      zoom = targetState.zoom
      panX = targetState.panX
      panY = targetState.panY
    } finally {
      isActivelyZooming = false
    }
  }
}
