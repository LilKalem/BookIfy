package com.bookify.app.domain.reader

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure Kotlin mathematical model of a realistic paper curl adapted from AnyFlip's `computePoint`
 * dual-circle spine constraint and perpendicular-bisector reflection geometry.
 *
 * Coordinate convention (spine-centered):
 * - Book spine sits at `x = 0`, top edge at `y = 0`, bottom edge at `y = pageHeight`.
 * - [CurlSide.RIGHT] leaf occupies `[0, pageWidth] x [0, pageHeight]` (used for right page in
 *   Double spread and for both forward/backward turns in Single-page mode).
 * - [CurlSide.LEFT] leaf occupies `[-pageWidth, 0] x [0, pageHeight]` (used for left page in
 *   Double spread).
 */
enum class CurlSide {
  RIGHT,
  LEFT,
}

data class Vec2(
  val x: Float,
  val y: Float,
)

data class CurlGeometry(
  val side: CurlSide,
  val isFlat: Boolean,
  val origin: Vec2,
  val constrainedTip: Vec2,
  val foldMidpoint: Vec2,
  val foldNormal: Vec2,
  val frontClipPolygon: List<Vec2>,
  val liftedCornerPolygon: List<Vec2>,
  val curledBackPolygon: List<Vec2>,
  /** 3x3 row-major affine reflection matrix mapping lifted points across the fold line. */
  val reflectionMatrix3x3: FloatArray,
  val frontShadowDistance: Float,
  val shadowRate: Float,
  val edgeFade: Float,
  /** Normalized turn progress in `0f..1f` (`0` = flat at origin, `1` = fully turned). */
  val progress: Float,
) {
  override fun equals(other: Any?): Boolean {
    if (this === other) return true
    if (other !is CurlGeometry) return false
    return side == other.side &&
      isFlat == other.isFlat &&
      origin == other.origin &&
      constrainedTip == other.constrainedTip &&
      foldMidpoint == other.foldMidpoint &&
      foldNormal == other.foldNormal &&
      frontClipPolygon == other.frontClipPolygon &&
      liftedCornerPolygon == other.liftedCornerPolygon &&
      curledBackPolygon == other.curledBackPolygon &&
      reflectionMatrix3x3.contentEquals(other.reflectionMatrix3x3) &&
      frontShadowDistance == other.frontShadowDistance &&
      shadowRate == other.shadowRate &&
      edgeFade == other.edgeFade &&
      progress == other.progress
  }

  override fun hashCode(): Int {
    var result = side.hashCode()
    result = 31 * result + isFlat.hashCode()
    result = 31 * result + origin.hashCode()
    result = 31 * result + constrainedTip.hashCode()
    result = 31 * result + reflectionMatrix3x3.contentHashCode()
    result = 31 * result + progress.hashCode()
    return result
  }
}

object PageCurlPhysics {
  private const val EPSILON = 1e-4f
  private const val FLAT_DISTANCE_EPSILON = 1.5f

  /** AnyFlip's exponential chase factor per 60Hz frame (`0.22` in `FlipBookIntervalManager`). */
  const val BASE_CHASE_FACTOR_60HZ = 0.22f

  /**
   * Computes frame-rate independent chase interpolation factor matching AnyFlip's `0.22` at 60Hz.
   */
  fun dampedChaseFactor(deltaMs: Float): Float {
    val safeDt = deltaMs.coerceIn(1f, 100f)
    return (1f - (1f - BASE_CHASE_FACTOR_60HZ).toDouble().pow((safeDt / 16.667f).toDouble())).toFloat()
      .coerceIn(0.05f, 0.95f)
  }

  /**
   * Enforces AnyFlip's dual-circle spine constraints centered on `(0, 0)` and `(0, pageHeight)` so
   * the turning paper sheet never stretches or detaches from the book binding.
   */
  fun constrainTipToSpine(
    pageWidth: Float,
    pageHeight: Float,
    origin: Vec2,
    rawTip: Vec2,
  ): Vec2 {
    if (pageWidth <= EPSILON || pageHeight <= EPSILON) return origin
    var fx = rawTip.x.coerceIn(-pageWidth, pageWidth)
    var fy = rawTip.y

    // Bottom spine pin constraint centered at (0, pageHeight)
    val rBottom = hypot(origin.x, origin.y - pageHeight)
    val dBottom = hypot(fx, fy - pageHeight)
    if (dBottom > rBottom && dBottom > EPSILON) {
      val scale = rBottom / dBottom
      fx *= scale
      fy = pageHeight + (fy - pageHeight) * scale
    }

    // Top spine pin constraint centered at (0, 0)
    val rTop = hypot(origin.x, origin.y)
    val dTop = hypot(fx, fy)
    if (dTop > rTop && dTop > EPSILON) {
      val scale = rTop / dTop
      fx *= scale
      fy *= scale
    }

    // Re-check bottom pin once after top projection for corner intersections
    val dBottom2 = hypot(fx, fy - pageHeight)
    if (dBottom2 > rBottom && dBottom2 > EPSILON) {
      val scale = rBottom / dBottom2
      fx *= scale
      fy = pageHeight + (fy - pageHeight) * scale
    }

    return Vec2(fx.coerceIn(-pageWidth, pageWidth), fy)
  }

  /**
   * Computes exact clipping polygons, 3x3 reflection matrix, and AnyFlip-calibrated shadow metrics
   * for a page leaf curled from [origin] toward [rawTip].
   */
  fun computeCurl(
    pageWidth: Float,
    pageHeight: Float,
    side: CurlSide,
    origin: Vec2,
    rawTip: Vec2,
  ): CurlGeometry {
    require(pageWidth > 0f && pageHeight > 0f) { "Page dimensions must be positive" }

    val pageRect = pageRectangle(pageWidth, pageHeight, side)
    val clampedOrigin =
      Vec2(
        x = if (side == CurlSide.RIGHT) pageWidth else -pageWidth,
        y = origin.y.coerceIn(0f, pageHeight),
      )
    val tip = constrainTipToSpine(pageWidth, pageHeight, clampedOrigin, rawTip)
    val dx = clampedOrigin.x - tip.x
    val dy = clampedOrigin.y - tip.y
    val dist = hypot(dx, dy)

    val progress = ((clampedOrigin.x - tip.x) / (2f * clampedOrigin.x)).coerceIn(0f, 1f)

    if (dist < FLAT_DISTANCE_EPSILON) {
      return CurlGeometry(
        side = side,
        isFlat = true,
        origin = clampedOrigin,
        constrainedTip = clampedOrigin,
        foldMidpoint = clampedOrigin,
        foldNormal = Vec2(if (side == CurlSide.RIGHT) 1f else -1f, 0f),
        frontClipPolygon = pageRect,
        liftedCornerPolygon = emptyList(),
        curledBackPolygon = emptyList(),
        reflectionMatrix3x3 = identityMatrix3x3(),
        frontShadowDistance = 0f,
        shadowRate = 0f,
        edgeFade = 0f,
        progress = 0f,
      )
    }

    val nx = dx / dist
    val ny = dy / dist
    val midX = (clampedOrigin.x + tip.x) * 0.5f
    val midY = (clampedOrigin.y + tip.y) * 0.5f
    val mid = Vec2(midX, midY)
    val normal = Vec2(nx, ny)

    // Partition page rectangle along perpendicular bisector:
    // signedDist(X) = (X - mid) · n  (> 0 on origin/lifted side, <= 0 on stationary front side)
    val frontPoly = clipPolygonHalfPlane(pageRect, mid, normal, keepNegativeSide = true)
    val liftedPoly = clipPolygonHalfPlane(pageRect, mid, normal, keepNegativeSide = false)
    val curledBackPoly =
      liftedPoly.map { v ->
        val sd = (v.x - midX) * nx + (v.y - midY) * ny
        Vec2(v.x - 2f * sd * nx, v.y - 2f * sd * ny)
      }

    // 3x3 affine reflection matrix across line (X - mid) · n = 0
    val dotMidN = nx * midX + ny * midY
    val reflectionMatrix =
      floatArrayOf(
        1f - 2f * nx * nx,
        -2f * nx * ny,
        2f * nx * dotMidN,
        -2f * nx * ny,
        1f - 2f * ny * ny,
        2f * ny * dotMidN,
        0f,
        0f,
        1f,
      )

    var maxSignedDist = 0f
    for (v in liftedPoly) {
      val sd = (v.x - midX) * nx + (v.y - midY) * ny
      if (sd > maxSignedDist) maxSignedDist = sd
    }

    val diagonal = hypot(pageWidth, pageHeight).coerceAtLeast(1f)
    val shadowRate = (maxSignedDist / diagonal).coerceIn(0f, 1f)
    val edgeFade =
      when {
        progress < 0.08f -> (progress / 0.08f).coerceIn(0f, 1f)
        progress > 0.92f -> ((1f - progress) / 0.08f).coerceIn(0f, 1f)
        else -> 1f
      }

    return CurlGeometry(
      side = side,
      isFlat = false,
      origin = clampedOrigin,
      constrainedTip = tip,
      foldMidpoint = mid,
      foldNormal = normal,
      frontClipPolygon = frontPoly,
      liftedCornerPolygon = liftedPoly,
      curledBackPolygon = curledBackPoly,
      reflectionMatrix3x3 = reflectionMatrix,
      frontShadowDistance = maxSignedDist,
      shadowRate = shadowRate,
      edgeFade = edgeFade,
      progress = progress,
    )
  }

  /**
   * Computes AnyFlip's graceful elliptical arc trajectory for tap/button auto-flips:
   * `x = easeInOutSine(t, startX, targetX)` and `y = H - arcLift * sqrt(W^2 - x^2)`.
   */
  fun autoFlipArcPoint(
    pageWidth: Float,
    pageHeight: Float,
    startX: Float,
    targetX: Float,
    fraction: Float,
    fromTopCorner: Boolean = false,
    arcRatio: Float = 0.075f,
  ): Vec2 {
    val t = fraction.coerceIn(0f, 1f)
    val eased = easeInOutSine(t)
    val x = startX + (targetX - startX) * eased
    val underRoot = (pageWidth * pageWidth - x * x).coerceAtLeast(0f)
    val lift = arcRatio * sqrt(underRoot)
    val y = if (fromTopCorner) lift else pageHeight - lift
    return Vec2(x, y)
  }

  /**
   * AnyFlip's `meetFlipCondition`: commits page turn when either dragged past threshold OR flicked
   * with sufficient velocity in the turn direction.
   */
  fun shouldCommitFlip(
    progress: Float,
    velocityX: Float,
    isForward: Boolean,
    progressThreshold: Float = 0.30f,
    velocityThresholdPxPerSec: Float = 360f,
  ): Boolean {
    if (progress >= progressThreshold) return true
    if (progress < 0.04f) return false
    return if (isForward) {
      velocityX <= -velocityThresholdPxPerSec
    } else {
      velocityX >= velocityThresholdPxPerSec
    }
  }

  /**
   * AnyFlip's `movetoCenter` horizontal shift in Double-spread mode so standalone front/back
   * covers stay centered and slide smoothly into an open 2-page spread as the leaf curls.
   */
  fun doubleSpreadCoverCenterShiftX(
    startIsSingleRightCover: Boolean,
    startIsSingleLeftCover: Boolean,
    endIsSingleRightCover: Boolean,
    endIsSingleLeftCover: Boolean,
    progress: Float,
    pageWidth: Float,
  ): Float {
    val fromShift =
      when {
        startIsSingleRightCover -> -pageWidth * 0.5f
        startIsSingleLeftCover -> pageWidth * 0.5f
        else -> 0f
      }
    val toShift =
      when {
        endIsSingleRightCover -> -pageWidth * 0.5f
        endIsSingleLeftCover -> pageWidth * 0.5f
        else -> 0f
      }
    if (abs(toShift - fromShift) < EPSILON) return fromShift
    return fromShift + (toShift - fromShift) * easeInOutSine(progress.coerceIn(0f, 1f))
  }

  fun easeInOutSine(t: Float): Float {
    val clamped = t.coerceIn(0f, 1f)
    return (-0.5f * (cos(PI * clamped).toFloat() - 1f))
  }

  fun easeOutSine(t: Float): Float {
    val clamped = t.coerceIn(0f, 1f)
    return sin(clamped * (PI * 0.5)).toFloat()
  }

  /**
   * Checks whether a local point inside a page lies within AnyFlip's 20% elliptical corner zone.
   */
  fun isInCornerPeelZone(
    localX: Float,
    localY: Float,
    pageWidth: Float,
    pageHeight: Float,
  ): Boolean {
    if (pageWidth <= 0f || pageHeight <= 0f) return false
    val rx = pageWidth * 0.22f
    val ry = pageHeight * 0.22f
    val dxRight = (pageWidth - localX).coerceAtLeast(0f)
    val dxLeft = localX.coerceAtLeast(0f)
    val dyTop = localY.coerceAtLeast(0f)
    val dyBottom = (pageHeight - localY).coerceAtLeast(0f)

    fun insideCorner(dx: Float, dy: Float): Boolean {
      if (dx > rx || dy > ry) return false
      val nx = dx / rx
      val ny = dy / ry
      return nx * nx + ny * ny <= 1f
    }

    return insideCorner(dxRight, dyBottom) ||
      insideCorner(dxRight, dyTop) ||
      insideCorner(dxLeft, dyBottom) ||
      insideCorner(dxLeft, dyTop)
  }

  /**
   * Maps a finger drag position & accumulated displacement to a smooth, jump-free spine-space
   * curl tip coordinate for both direct corner grabs and mid-page swipes (Single & Double modes).
   */
  fun mapDragToCurlTip(
    pageWidth: Float,
    pageHeight: Float,
    originY: Float,
    downSpineX: Float,
    currentSpine: Vec2,
    totalDx: Float,
    totalDy: Float,
    isDoubleMode: Boolean,
    isForward: Boolean,
  ): Vec2 {
    if (!isDoubleMode && !isForward) {
      // Single-page backward uncurl: previous page unrolls smoothly from -W to +W as user drags right
      val x = (-pageWidth + totalDx * 1.85f).coerceIn(-pageWidth, pageWidth)
      val y = (originY + totalDy * 0.55f).coerceIn(0f, pageHeight)
      return Vec2(x, y)
    }

    if (isDoubleMode && !isForward) {
      // Double-spread backward: grab directly near outer left edge, or peel smoothly from -W when mid-page
      return if (downSpineX <= -pageWidth * 0.68f) {
        currentSpine
      } else {
        val x = (-pageWidth + totalDx * 1.65f).coerceIn(-pageWidth, pageWidth)
        val y = (originY + totalDy * 0.65f).coerceIn(0f, pageHeight)
        Vec2(x, y)
      }
    }

    // Forward curl (Single or Double): grab directly near outer right edge, or peel smoothly from +W
    return if (downSpineX >= pageWidth * 0.68f) {
      currentSpine
    } else {
      val x = (pageWidth + totalDx * 1.65f).coerceIn(-pageWidth, pageWidth)
      val y = (originY + totalDy * 0.65f).coerceIn(0f, pageHeight)
      Vec2(x, y)
    }
  }

  private fun pageRectangle(pageWidth: Float, pageHeight: Float, side: CurlSide): List<Vec2> =
    if (side == CurlSide.RIGHT) {
      listOf(
        Vec2(0f, 0f),
        Vec2(pageWidth, 0f),
        Vec2(pageWidth, pageHeight),
        Vec2(0f, pageHeight),
      )
    } else {
      listOf(
        Vec2(-pageWidth, 0f),
        Vec2(0f, 0f),
        Vec2(0f, pageHeight),
        Vec2(-pageWidth, pageHeight),
      )
    }

  /**
   * Sutherland-Hodgman half-plane polygon clipper against `(X - mid) · n <= 0` (when
   * [keepNegativeSide] is true) or `>= 0` (when false).
   */
  internal fun clipPolygonHalfPlane(
    polygon: List<Vec2>,
    mid: Vec2,
    normal: Vec2,
    keepNegativeSide: Boolean,
  ): List<Vec2> {
    if (polygon.isEmpty()) return emptyList()
    val output = ArrayList<Vec2>(polygon.size + 2)

    fun eval(p: Vec2): Float {
      val d = (p.x - mid.x) * normal.x + (p.y - mid.y) * normal.y
      return if (keepNegativeSide) -d else d
    }

    var prev = polygon.last()
    var prevVal = eval(prev)
    for (curr in polygon) {
      val currVal = eval(curr)
      val prevInside = prevVal >= -1e-3f
      val currInside = currVal >= -1e-3f

      if (currInside) {
        if (!prevInside) {
          val denom = prevVal - currVal
          if (abs(denom) > EPSILON) {
            val t = (prevVal / denom).coerceIn(0f, 1f)
            output.add(Vec2(prev.x + (curr.x - prev.x) * t, prev.y + (curr.y - prev.y) * t))
          }
        }
        output.add(curr)
      } else if (prevInside) {
        val denom = prevVal - currVal
        if (abs(denom) > EPSILON) {
          val t = (prevVal / denom).coerceIn(0f, 1f)
          output.add(Vec2(prev.x + (curr.x - prev.x) * t, prev.y + (curr.y - prev.y) * t))
        }
      }

      prev = curr
      prevVal = currVal
    }
    return output
  }

  /**
   * Computes a large stage-covering half-plane clip polygon on either the stationary front side
   * (`keepStationarySide = true`, `(X - foldMidpoint) · foldNormal <= 0`) or the lifted/revealed
   * side (`keepStationarySide = false`, `>= 0`). Unlike page-rect clipping, this preserves outer
   * protruding sticky flags so they bend seamlessly along the exact fold line.
   */
  fun computeHalfPlaneClipPolygon(
    pageWidth: Float,
    pageHeight: Float,
    foldMidpoint: Vec2,
    foldNormal: Vec2,
    keepStationarySide: Boolean,
  ): List<Vec2> {
    val margin = maxOf(pageWidth, pageHeight) * 2.5f
    val stageQuad =
      listOf(
        Vec2(-pageWidth - margin, -margin),
        Vec2(pageWidth + margin, -margin),
        Vec2(pageWidth + margin, pageHeight + margin),
        Vec2(-pageWidth - margin, pageHeight + margin),
      )
    return clipPolygonHalfPlane(
      polygon = stageQuad,
      mid = foldMidpoint,
      normal = foldNormal,
      keepNegativeSide = keepStationarySide,
    )
  }

  private fun identityMatrix3x3(): FloatArray =
    floatArrayOf(
      1f, 0f, 0f,
      0f, 1f, 0f,
      0f, 0f, 1f,
    )
}
