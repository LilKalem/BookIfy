package com.bookify.app.ui.reader

import android.graphics.Bitmap
import android.graphics.Canvas as NativeCanvas
import android.graphics.Color as NativeColor
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path as NativePath
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Shader
import android.text.TextPaint
import android.text.TextUtils
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlightGeometry
import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.reader.CurlGeometry
import com.bookify.app.domain.reader.CurlSide
import com.bookify.app.domain.reader.FlagEdge
import com.bookify.app.domain.reader.PageCurlPhysics
import com.bookify.app.domain.reader.PaperColorFilter
import com.bookify.app.domain.reader.PaperTextureStyle
import com.bookify.app.domain.reader.StickyFlagBounds
import com.bookify.app.domain.reader.StickyFlagGeometry
import com.bookify.app.domain.reader.Vec2
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Reusable pure Android Canvas renderer implementing AnyFlip's visual book mechanics:
 * - Page surface + paper color filter + lightweight annotation imprints (highlights & sticky notes)
 *   drawn directly in Canvas (used both during active page curl AND during lag-free zoom mode).
 * - Procedural page-stack edges (`drawBookEdgeStack`, adapted from AnyFlip's `drawThickeness`).
 * - Dual-mask clipped reflection page curl with AnyFlip's 5-layer shadow & specular highlight model
 *   (`PageHighlightsFlipShadow`) and translucent reverse bleed-through (`mirrorSide`) in Single mode.
 */
internal class BookPageCanvasRenderer(private val density: Float) {
  private val bitmapPaint =
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
  private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
  private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
  private val highlightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
  private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
  private val edgeLinePaint = Paint().apply { style = Paint.Style.FILL }
  private val texturePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
  private val textureMatrix = Matrix()
  private val textureFactory = PaperTextureShaderFactory()
  private val guidePaint =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
      style = Paint.Style.STROKE
      strokeWidth = 1.4f * density
      pathEffect = DashPathEffect(floatArrayOf(6f * density, 4f * density), 0f)
    }
  private val noteTitlePaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
      isSubpixelText = true
      isFakeBoldText = true
    }

  private val tmpRect = RectF()
  private val tmpPath = NativePath()
  private val frontClipPath = NativePath()
  private val liftedClipPath = NativePath()
  private val backClipPath = NativePath()
  private val stationaryHalfPlanePath = NativePath()
  private val liftedHalfPlanePath = NativePath()
  private val reflectionMatrix = Matrix()
  private val backFlipMatrix = Matrix()
  private val combinedMatrix = Matrix()

  private var cachedFilterMode: PaperFilterMode? = null
  private var cachedWarmthBucket: Int = -1
  private var cachedNativeColorFilter: ColorMatrixColorFilter? = null

  fun release() {
    textureFactory.release()
  }

  private fun nativeColorFilter(mode: PaperFilterMode, warmth: Float): ColorMatrixColorFilter? {
    val bucket = (warmth.coerceIn(0f, 1f) * 100f).roundToInt()
    if (cachedFilterMode != mode || cachedWarmthBucket != bucket) {
      cachedFilterMode = mode
      cachedWarmthBucket = bucket
      val raw = PaperColorFilter.matrixValues(mode, warmth)
      cachedNativeColorFilter = raw?.let { ColorMatrixColorFilter(ColorMatrix(it)) }
    }
    return cachedNativeColorFilter
  }

  fun paperBaseColorInt(mode: PaperFilterMode, warmth: Float = 0f): Int {
    val base =
      when (mode) {
        PaperFilterMode.NIGHT -> 0xFF171612.toInt()
        PaperFilterMode.WARM_PARCHMENT -> 0xFFF4EFE6.toInt()
        PaperFilterMode.ORIGINAL -> 0xFFFFFFFF.toInt()
      }
    return PaperColorFilter.applyWarmthToRgb(base, mode, warmth)
  }

  fun paperBackTintInt(mode: PaperFilterMode, warmth: Float = 0f): Int {
    val base =
      when (mode) {
        PaperFilterMode.NIGHT -> 0xFF211F19.toInt()
        PaperFilterMode.WARM_PARCHMENT -> 0xFFECE4D6.toInt()
        PaperFilterMode.ORIGINAL -> 0xFFF5F4F0.toInt()
      }
    return PaperColorFilter.applyWarmthToRgb(base, mode, warmth)
  }

  /**
   * Draws outer desk drop-shadow beneath the physical book.
   */
  fun drawBookDeskShadow(
    canvas: NativeCanvas,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    isDarkTheme: Boolean,
  ) {
    val layers = 4
    val baseAlpha = if (isDarkTheme) 0.34f else 0.18f
    for (i in layers downTo 1) {
      val spread = i * 3.5f * density
      val yOff = i * 2.2f * density
      val alpha = (baseAlpha / i).coerceIn(0.02f, 0.45f)
      fillPaint.color = NativeColor.argb((alpha * 255).toInt(), 0, 0, 0)
      tmpRect.set(left - spread * 0.55f, top - spread * 0.2f + yOff, left + width + spread * 0.55f, top + height + spread * 0.7f + yOff)
      canvas.drawRoundRect(tmpRect, 3f * density, 3f * density, fillPaint)
    }
  }

  /**
   * Draws AnyFlip's procedural stacked paper edge (`drawThickeness`: alternating 1px paper stripes
   * with vertical 3D bevel taper `inset = i / 12f`).
   */
  fun drawBookEdgeStack(
    canvas: NativeCanvas,
    edgeX: Float,
    topY: Float,
    height: Float,
    stackWidthPx: Float,
    isLeftEdge: Boolean,
    paperFilterMode: PaperFilterMode,
    warmth: Float = 0f,
  ) {
    val count = floor(stackWidthPx).toInt()
    if (count <= 0 || height <= 2f) return

    val baseColor = paperBaseColorInt(paperFilterMode, warmth)
    val baseR = NativeColor.red(baseColor) / 255f
    val baseG = NativeColor.green(baseColor) / 255f
    val baseB = NativeColor.blue(baseColor) / 255f

    var d = max(3f, count / 6f + count / 4f).coerceAtMost(11f).toInt()
    if (d % 2 == 0) d -= 1

    val dir = if (isLeftEdge) -1f else 1f
    val stepPx = max(1f, density * 0.65f)
    val steps = ceil(stackWidthPx / stepPx).toInt().coerceAtLeast(1)

    for (idx in 0 until steps) {
      val logicalIdx = (idx * count) / steps
      val shade =
        when {
          logicalIdx == 0 -> 243
          logicalIdx < d -> if (logicalIdx % 2 == 0) 231 else 209
          else -> {
            val shifted = (logicalIdx - d) / 2
            val darken = min(28, 6 * (shifted / 2))
            (if (shifted % 2 == 0) 209 - darken else 216 - darken).coerceAtLeast(145)
          }
        }
      val r = (shade * baseR).toInt().coerceIn(0, 255)
      val g = (shade * baseG).toInt().coerceIn(0, 255)
      val b = (shade * baseB).toInt().coerceIn(0, 255)
      edgeLinePaint.color = NativeColor.rgb(r, g, b)

      val distOut = idx * stepPx
      // Vertical bevel taper matching AnyFlip's `l = (1/12) * h`
      val inset = (distOut * 0.16f).coerceAtMost(height * 0.04f)
      val x0 = if (isLeftEdge) edgeX - distOut - stepPx else edgeX + distOut
      val x1 = x0 + stepPx + 0.5f
      canvas.drawRect(x0, topY + inset, x1, topY + height - inset, edgeLinePaint)
    }

    // Subtle outer hairline border on stack edge
    strokePaint.color = NativeColor.argb(if (paperFilterMode == PaperFilterMode.NIGHT) 95 else 55, 0, 0, 0)
    strokePaint.strokeWidth = 0.8f * density
    val outerX = edgeX + dir * stackWidthPx
    val outerInset = (stackWidthPx * 0.16f).coerceAtMost(height * 0.04f)
    canvas.drawLine(outerX, topY + outerInset, outerX, topY + height - outerInset, strokePaint)
  }

  /**
   * Draws a single book page (paper fill + PDF bitmap + subtle border + optional spine crease +
   * optional lightweight annotation imprints for highlights and sticky notes).
   */
  fun drawPageFace(
    canvas: NativeCanvas,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    bitmap: Bitmap?,
    paperFilterMode: PaperFilterMode,
    highlights: List<HighlightAnnotation>,
    stickyNotes: List<StickyNoteAnnotation>,
    drawAnnotationsImprint: Boolean,
    hasLeftSpine: Boolean,
    hasRightSpine: Boolean,
    bitmapAlpha: Float = 1f,
    drawStickyFlagsInsidePage: Boolean = false,
    isLeftPageInDouble: Boolean = false,
    isRightPageInDouble: Boolean = false,
    warmth: Float = 0f,
    paperTexture: PaperTextureStyle = PaperTextureStyle.NONE,
    paperTextureIntensity: Float = 0f,
  ) {
    if (width <= 1f || height <= 1f) return

    // 1. Paper foundation
    fillPaint.color = paperBaseColorInt(paperFilterMode, warmth)
    canvas.drawRect(left, top, left + width, top + height, fillPaint)

    // 2. Rendered PDF bitmap with active paper color filter + warmth
    if (bitmap != null && !bitmap.isRecycled) {
      bitmapPaint.colorFilter = nativeColorFilter(paperFilterMode, warmth)
      bitmapPaint.alpha = (bitmapAlpha.coerceIn(0f, 1f) * 255f).toInt()
      tmpRect.set(left, top, left + width, top + height)
      canvas.drawBitmap(bitmap, null, tmpRect, bitmapPaint)
      bitmapPaint.alpha = 255
      bitmapPaint.colorFilter = null
    }

    // 2b. Procedural paper texture shader locked to page coordinates (moves/curls seamlessly)
    val clampedTexIntensity = paperTextureIntensity.coerceIn(0f, 1f)
    if (paperTexture != PaperTextureStyle.NONE && clampedTexIntensity > 0.01f && bitmapAlpha > 0.35f) {
      val shader = textureFactory.shaderFor(paperTexture, paperFilterMode == PaperFilterMode.NIGHT)
      if (shader != null) {
        textureMatrix.setTranslate(left, top)
        shader.setLocalMatrix(textureMatrix)
        texturePaint.shader = shader
        texturePaint.alpha = (clampedTexIntensity * bitmapAlpha.coerceIn(0f, 1f) * 255f).roundToInt().coerceIn(0, 255)
        canvas.drawRect(left, top, left + width, top + height, texturePaint)
        texturePaint.shader = null
        texturePaint.alpha = 255
      }
    }

    // 3. Lightweight visual annotation imprints (highlights + optional clipped curl sticky flags)
    if (drawAnnotationsImprint) {
      if (highlights.isNotEmpty()) {
        drawHighlightsImprint(canvas, left, top, width, height, highlights, paperFilterMode, bitmapAlpha)
      }
      if (drawStickyFlagsInsidePage && stickyNotes.isNotEmpty() && bitmapAlpha > 0.5f) {
        drawPageStickyFlags(
          canvas = canvas,
          pageLeft = left,
          pageTop = top,
          pageWidthPx = width,
          pageHeightPx = height,
          stickyNotes = stickyNotes,
          isLeftPageInDouble = isLeftPageInDouble,
          isRightPageInDouble = isRightPageInDouble,
          availableMarginPx = 0f,
          clipInsidePage = true,
        )
      }
    }

    // 4. Static physical book spine gutter crease + 3D page-arch convex highlight (F-10)
    val isNightMode = paperFilterMode == PaperFilterMode.NIGHT
    val archHighlightArgb = if (isNightMode) NativeColor.argb(14, 240, 230, 210) else NativeColor.argb(38, 255, 252, 244)
    if (hasRightSpine) {
      val spineW = (width * 0.14f).coerceIn(22f * density, 48f * density)
      shaderPaint.shader =
        LinearGradient(
          left + width - spineW,
          top,
          left + width,
          top,
          intArrayOf(
            NativeColor.TRANSPARENT,
            archHighlightArgb,
            NativeColor.argb(34, 0, 0, 0),
            NativeColor.argb(96, 0, 0, 0),
          ),
          floatArrayOf(0f, 0.34f, 0.72f, 1f),
          Shader.TileMode.CLAMP,
        )
      canvas.drawRect(left + width - spineW, top, left + width, top + height, shaderPaint)
      shaderPaint.shader = null
    }
    if (hasLeftSpine) {
      val spineW = (width * 0.14f).coerceIn(22f * density, 48f * density)
      shaderPaint.shader =
        LinearGradient(
          left,
          top,
          left + spineW,
          top,
          intArrayOf(
            NativeColor.argb(98, 0, 0, 0),
            NativeColor.argb(36, 0, 0, 0),
            archHighlightArgb,
            NativeColor.TRANSPARENT,
          ),
          floatArrayOf(0f, 0.28f, 0.66f, 1f),
          Shader.TileMode.CLAMP,
        )
      canvas.drawRect(left, top, left + spineW, top + height, shaderPaint)
      shaderPaint.shader = null
    }

    // 5. Crisp archival 1px page bevel border
    strokePaint.color =
      if (paperFilterMode == PaperFilterMode.NIGHT) {
        NativeColor.argb(90, 120, 110, 98)
      } else {
        NativeColor.argb(65, 80, 69, 59)
      }
    strokePaint.strokeWidth = 0.8f * density
    canvas.drawRect(left, top, left + width, top + height, strokePaint)
  }

  /**
   * Draws a full active realistic page curl in spine-centered coordinates (where canvas origin
   * `(0, 0)` is the top of the book spine).
   *
   * - For [CurlSide.RIGHT], the turning leaf rests in `[0, pageW] x [0, pageH]`.
   * - For [CurlSide.LEFT], the turning leaf rests in `[-pageW, 0] x [0, pageH]`.
   */
  fun drawTurningLeafCurl(
    canvas: NativeCanvas,
    curl: CurlGeometry,
    pageW: Float,
    pageH: Float,
    paperFilterMode: PaperFilterMode,
    frontBitmap: Bitmap?,
    frontHighlights: List<HighlightAnnotation>,
    frontStickyNotes: List<StickyNoteAnnotation>,
    backBitmap: Bitmap?,
    backHighlights: List<HighlightAnnotation>,
    backStickyNotes: List<StickyNoteAnnotation>,
    useRealBackPage: Boolean,
    underPageBitmap: Bitmap?,
    underHighlights: List<HighlightAnnotation>,
    underStickyNotes: List<StickyNoteAnnotation>,
    hasUnderPage: Boolean,
    showAnnotations: Boolean,
    isDoubleSpread: Boolean,
    warmth: Float = 0f,
    paperTexture: PaperTextureStyle = PaperTextureStyle.NONE,
    paperTextureIntensity: Float = 0f,
  ) {
    val leafLeft = if (curl.side == CurlSide.RIGHT) 0f else -pageW
    val hasLeftSpineOnFront = curl.side == CurlSide.RIGHT && isDoubleSpread
    val hasRightSpineOnFront = curl.side == CurlSide.LEFT && isDoubleSpread
    val isFrontLeftInDouble = isDoubleSpread && curl.side == CurlSide.LEFT
    val isFrontRightInDouble = isDoubleSpread && curl.side == CurlSide.RIGHT

    val stationaryHalfPlane =
      if (!curl.isFlat) {
        PageCurlPhysics.computeHalfPlaneClipPolygon(
          pageWidth = pageW,
          pageHeight = pageH,
          foldMidpoint = curl.foldMidpoint,
          foldNormal = curl.foldNormal,
          keepStationarySide = true,
        ).also { buildPath(stationaryHalfPlanePath, it) }
      } else {
        emptyList()
      }
    val liftedHalfPlane =
      if (!curl.isFlat) {
        PageCurlPhysics.computeHalfPlaneClipPolygon(
          pageWidth = pageW,
          pageHeight = pageH,
          foldMidpoint = curl.foldMidpoint,
          foldNormal = curl.foldNormal,
          keepStationarySide = false,
        ).also { buildPath(liftedHalfPlanePath, it) }
      } else {
        emptyList()
      }

    // 1. Revealed under-page occupying the leaf's slot
    if (hasUnderPage) {
      drawPageFace(
        canvas = canvas,
        left = leafLeft,
        top = 0f,
        width = pageW,
        height = pageH,
        bitmap = underPageBitmap,
        paperFilterMode = paperFilterMode,
        highlights = underHighlights,
        stickyNotes = emptyList(),
        drawAnnotationsImprint = showAnnotations,
        hasLeftSpine = hasLeftSpineOnFront,
        hasRightSpine = hasRightSpineOnFront,
        warmth = warmth,
        paperTexture = paperTexture,
        paperTextureIntensity = paperTextureIntensity,
      )

      // Under-page sticky flags revealed progressively as the turning sheet lifts past the fold line
      if (showAnnotations && !curl.isFlat && underStickyNotes.isNotEmpty() && liftedHalfPlane.size >= 3) {
        canvas.save()
        canvas.clipPath(liftedHalfPlanePath)
        drawPageStickyFlags(
          canvas = canvas,
          pageLeft = leafLeft,
          pageTop = 0f,
          pageWidthPx = pageW,
          pageHeightPx = pageH,
          stickyNotes = underStickyNotes,
          isLeftPageInDouble = isFrontLeftInDouble,
          isRightPageInDouble = isFrontRightInDouble,
          availableMarginPx = Float.POSITIVE_INFINITY,
          clipInsidePage = false,
        )
        canvas.restore()
      }

      // AnyFlip Layer 1 (`flipBackShadow`): cast shadow thrown onto the revealed under-page
      if (!curl.isFlat && curl.liftedCornerPolygon.size >= 3 && curl.edgeFade > 0.01f) {
        buildPath(liftedClipPath, curl.liftedCornerPolygon)
        val castWidth = (pageW * 0.24f * (0.35f + 0.65f * curl.shadowRate)).coerceIn(14f * density, pageW * 0.32f)
        val sx = curl.foldMidpoint.x
        val sy = curl.foldMidpoint.y
        val ex = sx + curl.foldNormal.x * castWidth
        val ey = sy + curl.foldNormal.y * castWidth
        val a0 = (0.38f * curl.edgeFade * 255f).toInt().coerceIn(0, 255)
        val a1 = (0.14f * curl.edgeFade * 255f).toInt().coerceIn(0, 255)

        canvas.save()
        canvas.clipPath(liftedClipPath)
        shaderPaint.shader =
          LinearGradient(
            sx,
            sy,
            ex,
            ey,
            intArrayOf(
              NativeColor.argb(a0, 0, 0, 0),
              NativeColor.argb(a1, 0, 0, 0),
              NativeColor.TRANSPARENT,
            ),
            floatArrayOf(0f, 0.42f, 1f),
            Shader.TileMode.CLAMP,
          )
        canvas.drawPath(liftedClipPath, shaderPaint)
        shaderPaint.shader = null
        canvas.restore()
      }
    }

    // 2. Stationary front portion of the turning leaf (`downMask` clipped to `frontClipPolygon`)
    if (curl.frontClipPolygon.size >= 3) {
      buildPath(frontClipPath, curl.frontClipPolygon)
      canvas.save()
      canvas.clipPath(frontClipPath)
      drawPageFace(
        canvas = canvas,
        left = leafLeft,
        top = 0f,
        width = pageW,
        height = pageH,
        bitmap = frontBitmap,
        paperFilterMode = paperFilterMode,
        highlights = frontHighlights,
        stickyNotes = emptyList(),
        drawAnnotationsImprint = showAnnotations,
        hasLeftSpine = hasLeftSpineOnFront,
        hasRightSpine = hasRightSpineOnFront,
        warmth = warmth,
        paperTexture = paperTexture,
        paperTextureIntensity = paperTextureIntensity,
      )
      canvas.restore()

      // Stationary half of front sticky flags (unclipped outside page edges, clipped strictly at fold line)
      if (showAnnotations && frontStickyNotes.isNotEmpty()) {
        if (curl.isFlat) {
          drawPageStickyFlags(
            canvas = canvas,
            pageLeft = leafLeft,
            pageTop = 0f,
            pageWidthPx = pageW,
            pageHeightPx = pageH,
            stickyNotes = frontStickyNotes,
            isLeftPageInDouble = isFrontLeftInDouble,
            isRightPageInDouble = isFrontRightInDouble,
            availableMarginPx = Float.POSITIVE_INFINITY,
            clipInsidePage = false,
          )
        } else if (stationaryHalfPlane.size >= 3) {
          canvas.save()
          canvas.clipPath(stationaryHalfPlanePath)
          drawPageStickyFlags(
            canvas = canvas,
            pageLeft = leafLeft,
            pageTop = 0f,
            pageWidthPx = pageW,
            pageHeightPx = pageH,
            stickyNotes = frontStickyNotes,
            isLeftPageInDouble = isFrontLeftInDouble,
            isRightPageInDouble = isFrontRightInDouble,
            availableMarginPx = Float.POSITIVE_INFINITY,
            clipInsidePage = false,
          )
          canvas.restore()
        }
      }
    }

    // 3. Curled-over reverse face (`upMask` clipped to `curledBackPolygon`)
    if (!curl.isFlat && curl.curledBackPolygon.size >= 3) {
      buildPath(backClipPath, curl.curledBackPolygon)

      // Soft lift shadow directly behind the curled-over polygon onto the stationary sheet
      if (curl.edgeFade > 0.02f) {
        val shadowShift = (6f + 10f * curl.shadowRate) * density
        canvas.save()
        canvas.translate(-curl.foldNormal.x * shadowShift * 0.45f, -curl.foldNormal.y * shadowShift * 0.25f + 3f * density)
        fillPaint.color = NativeColor.argb((0.18f * curl.edgeFade * 255f).toInt().coerceIn(0, 120), 0, 0, 0)
        canvas.drawPath(backClipPath, fillPaint)
        canvas.restore()
      }

      canvas.save()
      canvas.clipPath(backClipPath)

      // Reverse paper base tone
      fillPaint.color = paperBackTintInt(paperFilterMode, warmth)
      canvas.drawPath(backClipPath, fillPaint)

      reflectionMatrix.setValues(curl.reflectionMatrix3x3)

      if (useRealBackPage) {
        // Double-spread real reverse page: pre-flip horizontally onto the leaf slot, then reflect
        // across fold line so total determinant is +1 (readable upright text landing cleanly).
        backFlipMatrix.reset()
        if (curl.side == CurlSide.RIGHT) {
          // Local [0, pageW] -> [pageW, 0] before reflection -> lands upright on [-pageW, 0]
          backFlipMatrix.setScale(-1f, 1f)
          backFlipMatrix.postTranslate(pageW, 0f)
        } else {
          // Local [0, pageW] -> [0, -pageW] before reflection -> lands upright on [0, pageW]
          backFlipMatrix.setScale(-1f, 1f)
        }
        combinedMatrix.set(backFlipMatrix)
        combinedMatrix.postConcat(reflectionMatrix)

        canvas.save()
        canvas.concat(combinedMatrix)
        drawPageFace(
          canvas = canvas,
          left = 0f,
          top = 0f,
          width = pageW,
          height = pageH,
          bitmap = backBitmap,
          paperFilterMode = paperFilterMode,
          highlights = backHighlights,
          stickyNotes = emptyList(),
          drawAnnotationsImprint = showAnnotations,
          hasLeftSpine = curl.side == CurlSide.LEFT && isDoubleSpread,
          hasRightSpine = curl.side == CurlSide.RIGHT && isDoubleSpread,
          warmth = warmth,
          paperTexture = paperTexture,
          paperTextureIntensity = paperTextureIntensity,
        )
        canvas.restore()
      } else {
        // Single-page translucent reverse bleed-through (AnyFlip `mirrorSide`: opacity ~0.18)
        canvas.save()
        canvas.concat(reflectionMatrix)
        drawPageFace(
          canvas = canvas,
          left = leafLeft,
          top = 0f,
          width = pageW,
          height = pageH,
          bitmap = frontBitmap,
          paperFilterMode = paperFilterMode,
          highlights = frontHighlights,
          stickyNotes = emptyList(),
          drawAnnotationsImprint = showAnnotations,
          hasLeftSpine = false,
          hasRightSpine = false,
          bitmapAlpha = 0.18f,
          warmth = warmth,
          paperTexture = paperTexture,
          paperTextureIntensity = paperTextureIntensity * 0.5f,
        )
        canvas.restore()
      }

      // AnyFlip Layers 2-5 (`PageHighlightsFlipShadow`) + F-10 Dynamic Angle-Responsive Lighting:
      // Edge crease shadow + bright specular paper ridge + top arch highlight + ambient curl shade
      if (curl.edgeFade > 0.01f) {
        val reach = curl.frontShadowDistance.coerceAtLeast(28f * density)
        val sx = curl.foldMidpoint.x
        val sy = curl.foldMidpoint.y
        val ex = sx - curl.foldNormal.x * reach
        val ey = sy - curl.foldNormal.y * reach
        val fade = curl.edgeFade
        val angleLight = (0.78f + 0.34f * abs(curl.foldNormal.x)) * (0.72f + 0.42f * curl.shadowRate)

        val isNight = paperFilterMode == PaperFilterMode.NIGHT
        val specR = if (isNight) 220 else 255
        val specG = if (isNight) 208 else 251
        val specB = if (isNight) 190 else 242
        val specPeak = ((if (isNight) 0.18f else 0.38f) * angleLight).coerceIn(0.10f, 0.50f)

        shaderPaint.shader =
          LinearGradient(
            sx,
            sy,
            ex,
            ey,
            intArrayOf(
              // 0.00: sharp fold crease (`flipFrontEdgeShadow`)
              NativeColor.argb((0.44f * fade * 255f).toInt().coerceIn(0, 255), 0, 0, 0),
              // 0.04: inner transition
              NativeColor.argb((0.12f * fade * 255f).toInt().coerceIn(0, 255), 0, 0, 0),
              // 0.12: bright curved specular highlight ridge (`flipFrontHighlightShadow`)
              NativeColor.argb((specPeak * fade * 255f).toInt().coerceIn(0, 255), specR, specG, specB),
              // 0.30: secondary light arch falloff (`flipFrontTopHighlightShadow`)
              NativeColor.argb((specPeak * 0.30f * fade * 255f).toInt().coerceIn(0, 255), specR, specG, specB),
              // 0.62: neutral center of reverse sheet
              NativeColor.TRANSPARENT,
              // 1.00: subtle ambient curl depth (`flipFrontShadow`)
              NativeColor.argb((0.16f * fade * 255f).toInt().coerceIn(0, 255), 0, 0, 0),
            ),
            floatArrayOf(0f, 0.045f, 0.12f, 0.30f, 0.64f, 1f),
            Shader.TileMode.CLAMP,
          )
        canvas.drawPath(backClipPath, shaderPaint)
        shaderPaint.shader = null
      }

      // Crisp hairline edge along curled-over leaf boundary
      strokePaint.color = NativeColor.argb(72, 60, 50, 40)
      strokePaint.strokeWidth = 0.8f * density
      canvas.drawPath(backClipPath, strokePaint)

      canvas.restore()

      // Curled-over sticky flags (outside backClipPath so protruding tips remain intact across the fold!)
      if (showAnnotations && liftedHalfPlane.size >= 3) {
        if (useRealBackPage) {
          // Turning front page's sticky flag mirrored on the back while curling, fading cleanly before landing
          if (frontStickyNotes.isNotEmpty()) {
            val frontBackFade = 1f - ((curl.progress - 0.60f) / 0.36f).coerceIn(0f, 1f)
            if (frontBackFade > 0.02f) {
              canvas.save()
              canvas.concat(reflectionMatrix)
              canvas.clipPath(liftedHalfPlanePath)
              drawPageStickyFlags(
                canvas = canvas,
                pageLeft = leafLeft,
                pageTop = 0f,
                pageWidthPx = pageW,
                pageHeightPx = pageH,
                stickyNotes = frontStickyNotes,
                isLeftPageInDouble = isFrontLeftInDouble,
                isRightPageInDouble = isFrontRightInDouble,
                availableMarginPx = Float.POSITIVE_INFINITY,
                clipInsidePage = false,
                alpha = 0.82f * frontBackFade,
                titleAlpha = 0.32f * frontBackFade,
              )
              canvas.restore()
            }
          }
          // Real reverse page's sticky flags landing upright onto the opposite side of the spread
          if (backStickyNotes.isNotEmpty()) {
            canvas.save()
            canvas.concat(reflectionMatrix)
            canvas.clipPath(liftedHalfPlanePath)
            canvas.concat(backFlipMatrix)
            drawPageStickyFlags(
              canvas = canvas,
              pageLeft = 0f,
              pageTop = 0f,
              pageWidthPx = pageW,
              pageHeightPx = pageH,
              stickyNotes = backStickyNotes,
              isLeftPageInDouble = isDoubleSpread && curl.side == CurlSide.RIGHT,
              isRightPageInDouble = isDoubleSpread && curl.side == CurlSide.LEFT,
              availableMarginPx = Float.POSITIVE_INFINITY,
              clipInsidePage = false,
            )
            canvas.restore()
          }
        } else if (frontStickyNotes.isNotEmpty()) {
          // Single-page mode: mirrored sticky flag bends with the curled sheet & fades out upon commit
          val endFade = if (curl.progress > 0.88f) ((1f - curl.progress) / 0.12f).coerceIn(0f, 1f) else 1f
          if (endFade > 0.02f) {
            canvas.save()
            canvas.concat(reflectionMatrix)
            canvas.clipPath(liftedHalfPlanePath)
            drawPageStickyFlags(
              canvas = canvas,
              pageLeft = leafLeft,
              pageTop = 0f,
              pageWidthPx = pageW,
              pageHeightPx = pageH,
              stickyNotes = frontStickyNotes,
              isLeftPageInDouble = false,
              isRightPageInDouble = false,
              availableMarginPx = Float.POSITIVE_INFINITY,
              clipInsidePage = false,
              alpha = 0.88f * endFade,
              titleAlpha = 0.36f * endFade,
            )
            canvas.restore()
          }
        }
      }
    }
  }

  private fun drawHighlightsImprint(
    canvas: NativeCanvas,
    left: Float,
    top: Float,
    width: Float,
    height: Float,
    highlights: List<HighlightAnnotation>,
    paperFilterMode: PaperFilterMode,
    alphaScale: Float,
  ) {
    if (highlights.isEmpty()) return
    val isNight = paperFilterMode == PaperFilterMode.NIGHT
    // Use opaque white-preblended MULTIPLY on light/warm paper so HWUI/GPU drivers preserve black
    // ink text and bright pastel yellow/mint/coral/lavender identically across idle, zoom, and curl.
    highlightPaint.xfermode = if (isNight) null else PorterDuffXfermode(PorterDuff.Mode.MULTIPLY)
    val corner = 2f * density
    val tintStrength = (0.46f * alphaScale).coerceIn(0f, 1f)

    try {
      for (annotation in highlights) {
        val swatchArgb = annotation.color.swatchArgb.toInt()
        val sr = NativeColor.red(swatchArgb)
        val sg = NativeColor.green(swatchArgb)
        val sb = NativeColor.blue(swatchArgb)

        highlightPaint.color =
          if (isNight) {
            val a = (0x5C * alphaScale).toInt().coerceIn(0, 255)
            NativeColor.argb(a, sr, sg, sb)
          } else {
            val r = (255f + (sr - 255f) * tintStrength).toInt().coerceIn(0, 255)
            val g = (255f + (sg - 255f) * tintStrength).toInt().coerceIn(0, 255)
            val b = (255f + (sb - 255f) * tintStrength).toInt().coerceIn(0, 255)
            NativeColor.argb(255, r, g, b)
          }

        when (val geo = annotation.geometry) {
          is HighlightGeometry.TextRects -> {
            highlightPaint.style = Paint.Style.FILL
            for (rect in geo.rects) {
              tmpRect.set(
                left + rect.left * width,
                top + rect.top * height,
                left + rect.right * width,
                top + rect.bottom * height,
              )
              if (tmpRect.width() < 2f) tmpRect.right = tmpRect.left + 2f
              if (tmpRect.height() < 2f) tmpRect.bottom = tmpRect.top + 2f
              canvas.drawRoundRect(tmpRect, corner, corner, highlightPaint)
            }
          }
          is HighlightGeometry.FreehandStroke -> {
            if (geo.points.size >= 2) {
              highlightPaint.style = Paint.Style.STROKE
              highlightPaint.strokeCap = Paint.Cap.ROUND
              highlightPaint.strokeJoin = Paint.Join.ROUND
              highlightPaint.strokeWidth = (geo.strokeWidthFraction * width).coerceAtLeast(6f)
              tmpPath.reset()
              tmpPath.moveTo(left + geo.points[0].x * width, top + geo.points[0].y * height)
              for (i in 1 until geo.points.size) {
                tmpPath.lineTo(left + geo.points[i].x * width, top + geo.points[i].y * height)
              }
              canvas.drawPath(tmpPath, highlightPaint)
            }
          }
        }
      }
    } finally {
      highlightPaint.xfermode = null
    }
  }

  /**
   * Draws all pointed arrow page-flag tabs attached to one page edge. Drawn unclipped after page
   * faces and page stacks during resting/zoomed states so the pointed tip protrudes neatly into
   * the side margin.
   */
  fun drawPageStickyFlags(
    canvas: NativeCanvas,
    pageLeft: Float,
    pageTop: Float,
    pageWidthPx: Float,
    pageHeightPx: Float,
    stickyNotes: List<StickyNoteAnnotation>,
    isLeftPageInDouble: Boolean,
    isRightPageInDouble: Boolean,
    availableMarginPx: Float,
    clipInsidePage: Boolean = false,
    hiddenNoteId: Long? = null,
    alpha: Float = 1f,
    titleAlpha: Float = alpha,
  ) {
    if (stickyNotes.isEmpty()) return
    for (note in stickyNotes) {
      if (hiddenNoteId != null && note.id == hiddenNoteId) continue
      val bounds =
        StickyFlagGeometry.computeFlagBounds(
          pageLeft = pageLeft,
          pageTop = pageTop,
          pageWidthPx = pageWidthPx,
          pageHeightPx = pageHeightPx,
          normX = note.normX,
          normY = note.normY,
          size = note.size,
          density = density,
          isLeftPageInDouble = isLeftPageInDouble,
          isRightPageInDouble = isRightPageInDouble,
          availableMarginPx = availableMarginPx,
          clipInsidePage = clipInsidePage,
        )
      drawSingleStickyFlag(
        canvas = canvas,
        bounds = bounds,
        title = note.title,
        color = note.color,
        alpha = alpha,
        titleAlpha = titleAlpha,
      )
    }
  }

  /**
   * Draws a single pointed arrow/chevron stationery page flag showing ONLY the ellipsized title.
   */
  fun drawSingleStickyFlag(
    canvas: NativeCanvas,
    bounds: StickyFlagBounds,
    title: String,
    color: StickyNoteColor,
    alpha: Float = 1f,
    isGhost: Boolean = false,
    titleAlpha: Float = alpha,
  ) {
    val aScale = alpha.coerceIn(0f, 1f)
    val l = bounds.left
    val t = bounds.top
    val r = bounds.left + bounds.width
    val b = bounds.top + bounds.height
    val midY = t + bounds.height * 0.5f

    tmpPath.reset()
    if (bounds.edge == FlagEdge.LEFT) {
      val bodyLeft = l + bounds.tipWidth
      tmpPath.moveTo(l, midY)
      tmpPath.lineTo(bodyLeft, t)
      tmpPath.lineTo(r, t)
      tmpPath.lineTo(r, b)
      tmpPath.lineTo(bodyLeft, b)
      tmpPath.close()
    } else {
      val bodyRight = r - bounds.tipWidth
      tmpPath.moveTo(l, t)
      tmpPath.lineTo(bodyRight, t)
      tmpPath.lineTo(r, midY)
      tmpPath.lineTo(bodyRight, b)
      tmpPath.lineTo(l, b)
      tmpPath.close()
    }

    // 1. Soft physical drop shadow
    canvas.save()
    canvas.translate(if (bounds.edge == FlagEdge.LEFT) -1.2f * density else 1.2f * density, 2f * density)
    fillPaint.color = NativeColor.argb((64f * aScale).toInt().coerceIn(0, 255), 0, 0, 0)
    canvas.drawPath(tmpPath, fillPaint)
    canvas.restore()

    // 2. Crisp stationery flag fill
    val fillArgb = color.surfaceArgb.toInt()
    fillPaint.color =
      NativeColor.argb(
        ((if (isGhost) 216f else 242f) * aScale).toInt().coerceIn(0, 255),
        NativeColor.red(fillArgb),
        NativeColor.green(fillArgb),
        NativeColor.blue(fillArgb),
      )
    canvas.drawPath(tmpPath, fillPaint)

    // 3. Subtle translucent adhesive tail tint over the adhered ~40% edge section inside page
    val edgeX = bounds.pageEdgeX
    if (bounds.edge == FlagEdge.LEFT && edgeX in l..r) {
      fillPaint.color = NativeColor.argb((38f * aScale).toInt(), 255, 255, 255)
      canvas.drawRect(edgeX, t, r, b, fillPaint)
      strokePaint.color = NativeColor.argb((45f * aScale).toInt(), 0, 0, 0)
      strokePaint.strokeWidth = 0.6f * density
      canvas.drawLine(edgeX, t, edgeX, b, strokePaint)
    } else if (bounds.edge == FlagEdge.RIGHT && edgeX in l..r) {
      fillPaint.color = NativeColor.argb((38f * aScale).toInt(), 255, 255, 255)
      canvas.drawRect(l, t, edgeX, b, fillPaint)
      strokePaint.color = NativeColor.argb((45f * aScale).toInt(), 0, 0, 0)
      strokePaint.strokeWidth = 0.6f * density
      canvas.drawLine(edgeX, t, edgeX, b, strokePaint)
    }

    // 4. Crisp subtle outline
    val borderArgb = color.headerArgb.toInt()
    strokePaint.color =
      NativeColor.argb(
        (210f * aScale).toInt().coerceIn(0, 255),
        NativeColor.red(borderArgb),
        NativeColor.green(borderArgb),
        NativeColor.blue(borderArgb),
      )
    strokePaint.strokeWidth = (if (isGhost) 1.2f else 0.7f) * density
    canvas.drawPath(tmpPath, strokePaint)

    // 5. Title text ONLY (ellipsized cleanly inside available body)
    val tScale = titleAlpha.coerceIn(0f, 1f)
    if (title.isNotBlank() && tScale > 0.01f) {
      val inkColor = color.inkArgb.toInt()
      noteTitlePaint.color =
        NativeColor.argb(
          (255f * tScale).toInt().coerceIn(0, 255),
          NativeColor.red(inkColor),
          NativeColor.green(inkColor),
          NativeColor.blue(inkColor),
        )
      noteTitlePaint.textSize = (bounds.height * 0.45f).coerceIn(8.5f * density, 12.5f * density)
      val availW = (bounds.textRight - bounds.textLeft).coerceAtLeast(8f)
      val ellipsized = TextUtils.ellipsize(title, noteTitlePaint, availW, TextUtils.TruncateAt.END)
      val fm = noteTitlePaint.fontMetrics
      val baseline = midY - (fm.ascent + fm.descent) * 0.5f
      canvas.drawText(
        ellipsized,
        0,
        ellipsized.length,
        bounds.textLeft,
        baseline,
        noteTitlePaint,
      )
    }
  }

  fun drawDragGuideLine(
    canvas: NativeCanvas,
    y: Float,
    startX: Float,
    endX: Float,
    color: StickyNoteColor,
  ) {
    val c = color.headerArgb.toInt()
    guidePaint.color = NativeColor.argb(170, NativeColor.red(c), NativeColor.green(c), NativeColor.blue(c))
    canvas.drawLine(startX, y, endX, y, guidePaint)
  }

  private fun buildPath(path: NativePath, points: List<Vec2>) {
    path.reset()
    if (points.isEmpty()) return
    path.moveTo(points[0].x, points[0].y)
    for (i in 1 until points.size) {
      path.lineTo(points[i].x, points[i].y)
    }
    path.close()
  }
}
