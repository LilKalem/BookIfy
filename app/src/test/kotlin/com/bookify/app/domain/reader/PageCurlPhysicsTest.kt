package com.bookify.app.domain.reader

import com.bookify.app.ui.reader.PageFlipSoundPlayer
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PageCurlPhysicsTest {
  @Test
  fun constrainTipToSpine_enforcesDualCircleBindingPinsForAllExtremeDrags() {
    val w = 400f
    val h = 600f
    val origin = Vec2(w, h)
    val rBot = hypot(origin.x, origin.y - h)
    val rTop = hypot(origin.x, origin.y)

    val extremePulls =
      listOf(
        Vec2(-900f, -500f),
        Vec2(900f, 1200f),
        Vec2(-200f, -300f),
        Vec2(100f, 1000f),
        Vec2(0f, -200f),
      )

    for (raw in extremePulls) {
      val constrained = PageCurlPhysics.constrainTipToSpine(w, h, origin, raw)
      assertTrue("x must stay within [-W, W]: ${constrained.x}", constrained.x in -w..w)
      assertTrue(
        "Distance to bottom spine pin must not exceed radius",
        hypot(constrained.x, constrained.y - h) <= rBot + 0.5f,
      )
      assertTrue(
        "Distance to top spine pin must not exceed radius",
        hypot(constrained.x, constrained.y) <= rTop + 0.5f,
      )
    }
  }

  @Test
  fun computeCurl_reflectionMatrixMapsOriginExactlyToConstrainedTip() {
    val w = 400f
    val h = 600f
    val origin = Vec2(w, h)
    val curl = PageCurlPhysics.computeCurl(w, h, CurlSide.RIGHT, origin, Vec2(80f, 490f))

    assertFalse(curl.isFlat)
    assertTrue(curl.frontClipPolygon.size >= 3)
    assertTrue(curl.liftedCornerPolygon.size >= 3)
    assertEquals(curl.liftedCornerPolygon.size, curl.curledBackPolygon.size)

    val m = curl.reflectionMatrix3x3
    val reflectedX = m[0] * origin.x + m[1] * origin.y + m[2]
    val reflectedY = m[3] * origin.x + m[4] * origin.y + m[5]

    assertEquals(curl.constrainedTip.x, reflectedX, 0.25f)
    assertEquals(curl.constrainedTip.y, reflectedY, 0.25f)
    assertTrue(curl.progress in 0.25f..0.6f)
    assertTrue(curl.shadowRate > 0f)
    assertEquals(1f, curl.edgeFade, 0.01f)
  }

  @Test
  fun computeCurl_leftSideBackwardCurlProducesValidPolygonsAndReflection() {
    val w = 360f
    val h = 520f
    val origin = Vec2(-w, h)
    val curl = PageCurlPhysics.computeCurl(w, h, CurlSide.LEFT, origin, Vec2(120f, 440f))

    assertFalse(curl.isFlat)
    assertTrue(curl.curledBackPolygon.size >= 3)
    val m = curl.reflectionMatrix3x3
    val rx = m[0] * origin.x + m[1] * origin.y + m[2]
    val ry = m[3] * origin.x + m[4] * origin.y + m[5]
    assertEquals(curl.constrainedTip.x, rx, 0.25f)
    assertEquals(curl.constrainedTip.y, ry, 0.25f)
  }

  @Test
  fun computeCurl_whenTipAtOriginReturnsFlatWithoutArtifacts() {
    val curl = PageCurlPhysics.computeCurl(400f, 600f, CurlSide.RIGHT, Vec2(400f, 600f), Vec2(400f, 600f))
    assertTrue(curl.isFlat)
    assertEquals(0f, curl.progress, 0.001f)
    assertEquals(0f, curl.edgeFade, 0.001f)
    assertTrue(curl.curledBackPolygon.isEmpty())
    assertEquals(4, curl.frontClipPolygon.size)
  }

  @Test
  fun dampedChaseFactor_matchesAnyFlip022At60HzAndScalesWithFrameRate() {
    val at60Hz = PageCurlPhysics.dampedChaseFactor(16.667f)
    val at120Hz = PageCurlPhysics.dampedChaseFactor(8.333f)
    val at30Hz = PageCurlPhysics.dampedChaseFactor(33.333f)

    assertEquals(0.22f, at60Hz, 0.005f)
    assertTrue("120Hz per-frame step should be smaller than 60Hz", at120Hz < at60Hz)
    assertTrue("30Hz per-frame step should be larger than 60Hz", at30Hz > at60Hz)
  }

  @Test
  fun autoFlipArcPoint_liftsCornerGracefullyMidwayAndLandsCleanly() {
    val w = 400f
    val h = 600f
    val start = PageCurlPhysics.autoFlipArcPoint(w, h, w, -w, 0f, fromTopCorner = false)
    val mid = PageCurlPhysics.autoFlipArcPoint(w, h, w, -w, 0.5f, fromTopCorner = false)
    val end = PageCurlPhysics.autoFlipArcPoint(w, h, w, -w, 1f, fromTopCorner = false)

    assertEquals(w, start.x, 0.5f)
    assertEquals(h, start.y, 0.5f)
    assertEquals(0f, mid.x, 0.5f)
    assertTrue("Midpoint should arc upward above bottom edge", mid.y < h - 10f)
    assertEquals(-w, end.x, 0.5f)
    assertEquals(h, end.y, 0.5f)
  }

  @Test
  fun shouldCommitFlip_honorsBothProgressThresholdAndVelocityFlick() {
    assertTrue(PageCurlPhysics.shouldCommitFlip(progress = 0.35f, velocityX = 0f, isForward = true))
    assertFalse(PageCurlPhysics.shouldCommitFlip(progress = 0.15f, velocityX = -100f, isForward = true))
    assertTrue(PageCurlPhysics.shouldCommitFlip(progress = 0.12f, velocityX = -520f, isForward = true))
    assertFalse(PageCurlPhysics.shouldCommitFlip(progress = 0.02f, velocityX = -900f, isForward = true))
    assertTrue(PageCurlPhysics.shouldCommitFlip(progress = 0.14f, velocityX = 480f, isForward = false))
    assertFalse(PageCurlPhysics.shouldCommitFlip(progress = 0.14f, velocityX = -480f, isForward = false))
  }

  @Test
  fun doubleSpreadCoverCenterShift_interpolatesSmoothlyFromCoverToSpread() {
    val w = 400f
    val start = PageCurlPhysics.doubleSpreadCoverCenterShiftX(true, false, false, false, 0f, w)
    val mid = PageCurlPhysics.doubleSpreadCoverCenterShiftX(true, false, false, false, 0.5f, w)
    val end = PageCurlPhysics.doubleSpreadCoverCenterShiftX(true, false, false, false, 1f, w)

    assertEquals(-200f, start, 0.1f)
    assertEquals(-100f, mid, 0.5f)
    assertEquals(0f, end, 0.1f)
  }

  @Test
  fun cornerPeelZone_detectsAllFourCornersAndRejectsCenter() {
    assertTrue(PageCurlPhysics.isInCornerPeelZone(390f, 590f, 400f, 600f))
    assertTrue(PageCurlPhysics.isInCornerPeelZone(10f, 10f, 400f, 600f))
    assertTrue(PageCurlPhysics.isInCornerPeelZone(390f, 10f, 400f, 600f))
    assertTrue(PageCurlPhysics.isInCornerPeelZone(10f, 590f, 400f, 600f))
    assertFalse(PageCurlPhysics.isInCornerPeelZone(200f, 300f, 400f, 600f))
  }

  @Test
  fun mapDragToCurlTip_preventsSuddenJumpOnMidPageSwipeAndSingleBackwardUncurl() {
    val w = 400f
    val h = 600f
    // Mid-page forward swipe of -25px should peel gently from right edge (~358), NOT jump to 200
    val midForward =
      PageCurlPhysics.mapDragToCurlTip(
        pageWidth = w,
        pageHeight = h,
        originY = h,
        downSpineX = 200f,
        currentSpine = Vec2(175f, h),
        totalDx = -25f,
        totalDy = 0f,
        isDoubleMode = false,
        isForward = true,
      )
    assertTrue("Mid-page drag should start smoothly near +W (got ${midForward.x})", midForward.x > 340f)

    // Single-page backward drag of +30px should unroll gently from -W (~ -344), NOT jump past 0
    val singleBack =
      PageCurlPhysics.mapDragToCurlTip(
        pageWidth = w,
        pageHeight = h,
        originY = h,
        downSpineX = 40f,
        currentSpine = Vec2(70f, h),
        totalDx = 30f,
        totalDy = 0f,
        isDoubleMode = false,
        isForward = false,
      )
    assertTrue("Single backward unroll should start smoothly near -W (got ${singleBack.x})", singleBack.x < -300f)

    // Direct corner grab near outer right edge tracks finger directly
    val cornerGrab =
      PageCurlPhysics.mapDragToCurlTip(
        pageWidth = w,
        pageHeight = h,
        originY = h,
        downSpineX = 360f,
        currentSpine = Vec2(280f, 540f),
        totalDx = -80f,
        totalDy = -60f,
        isDoubleMode = false,
        isForward = true,
      )
    assertEquals(280f, cornerGrab.x, 0.01f)
    assertEquals(540f, cornerGrab.y, 0.01f)
  }

  @Test
  fun computeHalfPlaneClipPolygon_partitionsStageIncludingProtrudingFlagsAcrossFoldLine() {
    val w = 400f
    val h = 600f
    val curl = PageCurlPhysics.computeCurl(w, h, CurlSide.RIGHT, Vec2(w, h), Vec2(120f, 520f))

    val stationaryPoly =
      PageCurlPhysics.computeHalfPlaneClipPolygon(
        pageWidth = w,
        pageHeight = h,
        foldMidpoint = curl.foldMidpoint,
        foldNormal = curl.foldNormal,
        keepStationarySide = true,
      )
    val liftedPoly =
      PageCurlPhysics.computeHalfPlaneClipPolygon(
        pageWidth = w,
        pageHeight = h,
        foldMidpoint = curl.foldMidpoint,
        foldNormal = curl.foldNormal,
        keepStationarySide = false,
      )

    assertTrue(stationaryPoly.size >= 3)
    assertTrue(liftedPoly.size >= 3)

    // Spine center lies strictly on the stationary side; protruding outer-edge flag lies on lifted side
    assertTrue(isPointInsideConvexPolygon(Vec2(0f, h * 0.5f), stationaryPoly))
    assertFalse(isPointInsideConvexPolygon(Vec2(0f, h * 0.5f), liftedPoly))
    assertTrue(isPointInsideConvexPolygon(Vec2(w + 80f, h), liftedPoly))
    assertFalse(isPointInsideConvexPolygon(Vec2(w + 80f, h), stationaryPoly))
  }

  private fun isPointInsideConvexPolygon(p: Vec2, polygon: List<Vec2>): Boolean {
    if (polygon.size < 3) return false
    var sign = 0f
    for (i in polygon.indices) {
      val a = polygon[i]
      val b = polygon[(i + 1) % polygon.size]
      val cross = (b.x - a.x) * (p.y - a.y) - (b.y - a.y) * (p.x - a.x)
      if (abs(cross) > 1e-2f) {
        if (sign == 0f) {
          sign = cross
        } else if (sign * cross < 0f) {
          return false
        }
      }
    }
    return true
  }

  @Test
  fun synthesizePaperSwishPcm_generatesAudibleNormalizedWaveformAndValidWavHeader() {
    val pcm = PageFlipSoundPlayer.synthesizePaperSwishPcm()
    assertTrue("PCM buffer should cover ~210ms at 22050Hz", pcm.size > 4000)
    val peak = pcm.maxOf { abs(it.toInt()) }
    assertTrue("Peak should be clearly audible after normalization (peak=$peak)", peak > 20000)
    assertTrue("Peak must stay below clipping threshold (peak=$peak)", peak < Short.MAX_VALUE)

    val wav = PageFlipSoundPlayer.encodeMonoPcm16Wav(pcm, 22050)
    assertEquals(44 + pcm.size * 2, wav.size)
    assertEquals("RIFF", String(wav, 0, 4, Charsets.US_ASCII))
    assertEquals("WAVE", String(wav, 8, 4, Charsets.US_ASCII))
    assertEquals("fmt ", String(wav, 12, 4, Charsets.US_ASCII))
    assertEquals("data", String(wav, 36, 4, Charsets.US_ASCII))
  }
}
