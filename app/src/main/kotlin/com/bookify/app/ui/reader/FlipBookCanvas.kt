package com.bookify.app.ui.reader

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.bookify.app.R
import com.bookify.app.data.settings.AppThemeMode
import com.bookify.app.data.settings.PaperFilterMode
import com.bookify.app.domain.annotation.HighlightAnnotation
import com.bookify.app.domain.annotation.HighlightGeometry
import com.bookify.app.domain.annotation.HighlighterColor
import com.bookify.app.domain.annotation.NormalizedPoint
import com.bookify.app.domain.annotation.NormalizedRect
import com.bookify.app.domain.annotation.StickyNoteAnnotation
import com.bookify.app.domain.annotation.StickyNoteColor
import com.bookify.app.domain.annotation.StickyNoteSize
import com.bookify.app.domain.reader.BookSpread
import com.bookify.app.domain.reader.BookStageLayout
import com.bookify.app.domain.reader.BookStageMetrics
import com.bookify.app.domain.reader.CurlSide
import com.bookify.app.domain.reader.FlagEdge
import com.bookify.app.domain.reader.PageCurlPhysics
import com.bookify.app.domain.reader.SnappedFlagTarget
import com.bookify.app.domain.reader.StickyFlagBounds
import com.bookify.app.domain.reader.StickyFlagGeometry
import com.bookify.app.domain.reader.Vec2
import com.bookify.app.ui.reader.annotation.AnnotationOverlayLayer
import com.bookify.app.ui.reader.annotation.findHitHighlight
import com.bookify.app.ui.theme.BookIfyTheme
import com.bookify.app.ui.theme.ReaderCanvasDark
import com.bookify.app.ui.theme.ReaderCanvasLight
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

private enum class TurnDirection {
  FORWARD,
  BACKWARD,
}

@Stable
private class ActiveCurlSession {
  var isActive by mutableStateOf(false)
  var isDragging by mutableStateOf(false)
  var direction by mutableStateOf(TurnDirection.FORWARD)
  var targetSpreadIndex by mutableIntStateOf(0)
  var origin by mutableStateOf(Vec2(0f, 0f))
  var targetTip by mutableStateOf(Vec2(0f, 0f))
  var currentTip by mutableStateOf(Vec2(0f, 0f))
  var fromTopCorner by mutableStateOf(false)
  var reduceMotionAlpha by mutableFloatStateOf(1f)
}

private data class VisiblePageSlot(
  val pageIndex: Int,
  val pageLeft: Float,
  val pageTop: Float,
  val isLeftPageInDouble: Boolean,
  val isRightPageInDouble: Boolean,
  val availableMarginPx: Float,
)

private data class ExistingFlagDragState(
  val slot: VisiblePageSlot,
  val note: StickyNoteAnnotation,
  val previewNormX: Float,
  val previewNormY: Float,
)

@Composable
fun FlipBookCanvas(
  state: ReaderUiState,
  spreads: List<BookSpread>,
  currentSpreadIndex: Int,
  zoomState: BookZoomState,
  flagDragController: StickyFlagDragController,
  onSpreadIndexChanged: (Int) -> Unit,
  onRequestSpreadWindow: (spreadIndex: Int, pageWidthPx: Int, scaleBucket: Int) -> Unit,
  onRequestPageText: (pageIndex: Int) -> Unit,
  onToggleHud: () -> Unit,
  onCreateTextHighlight: (pageIndex: Int, rects: List<NormalizedRect>, text: String?) -> Unit,
  onCreateFreehandHighlight: (pageIndex: Int, points: List<NormalizedPoint>) -> Unit,
  onHighlightTapped: (HighlightAnnotation) -> Unit,
  onCreateStickyNoteAt: (pageIndex: Int, normX: Float, normY: Float, color: StickyNoteColor) -> Unit,
  onOpenStickyNote: (StickyNoteAnnotation) -> Unit,
  onMoveStickyNote: (noteId: Long, normX: Float, normY: Float) -> Unit,
  isDarkTheme: Boolean,
  modifier: Modifier = Modifier,
) {
  val context = LocalContext.current
  val densityObj = LocalDensity.current
  val density = densityObj.density
  val layoutDirection = LocalLayoutDirection.current
  val haptics = LocalHapticFeedback.current
  val scope = rememberCoroutineScope()

  val reduceMotion =
    remember(context) {
      runCatching {
        Settings.Global.getFloat(
          context.contentResolver,
          Settings.Global.ANIMATOR_DURATION_SCALE,
          1f,
        ) == 0f
      }.getOrDefault(false)
    }

  val soundPlayer = remember(context) { PageFlipSoundPlayer(context) }
  DisposableEffect(soundPlayer) {
    onDispose { soundPlayer.release() }
  }

  val canvasRenderer = remember(density) { BookPageCanvasRenderer(density) }
  DisposableEffect(canvasRenderer) {
    onDispose { canvasRenderer.release() }
  }
  val curlSession = remember { ActiveCurlSession() }
  var curlAnimJob by remember { mutableStateOf<Job?>(null) }
  var containerRootOffset by remember { mutableStateOf(Offset.Zero) }
  var draggingExistingFlag by remember { mutableStateOf<ExistingFlagDragState?>(null) }

  // Keep latest values accessible inside long-lived pointerInput without restarting gesture coroutines
  val latestState by rememberUpdatedState(state)
  val latestSpreads by rememberUpdatedState(spreads)
  val latestSpreadIndex by rememberUpdatedState(currentSpreadIndex)
  val latestOnSpreadChanged by rememberUpdatedState(onSpreadIndexChanged)
  val latestOnToggleHud by rememberUpdatedState(onToggleHud)
  val latestOnHighlightTapped by rememberUpdatedState(onHighlightTapped)
  val latestOnCreateStickyNoteAt by rememberUpdatedState(onCreateStickyNoteAt)
  val latestOnOpenStickyNote by rememberUpdatedState(onOpenStickyNote)
  val latestOnMoveStickyNote by rememberUpdatedState(onMoveStickyNote)

  val activeSpread = spreads.getOrNull(currentSpreadIndex)
  val isBookDoubleMode =
    remember(spreads) { spreads.any { it is BookSpread.Double } }
  val canvasBg = if (isDarkTheme) ReaderCanvasDark else ReaderCanvasLight

  // Exclude IME insets so opening/closing the keyboard never resizes or re-renders the PDF stage
  val safeInsets = WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues()
  val safeLeftPx = with(densityObj) { safeInsets.calculateLeftPadding(layoutDirection).toPx() }
  val safeRightPx = with(densityObj) { safeInsets.calculateRightPadding(layoutDirection).toPx() }
  val safeTopPx = with(densityObj) { safeInsets.calculateTopPadding().toPx() }
  val safeBottomPx = with(densityObj) { safeInsets.calculateBottomPadding().toPx() }

  // Debounce high-resolution PDF re-rendering until after pinch/zoom settles (~190ms)
  LaunchedEffect(zoomState.zoom, zoomState.isActivelyZooming) {
    if (zoomState.isActivelyZooming) return@LaunchedEffect
    delay(190L)
    zoomState.commitSettledBucket()
  }

  // Mount Highlight draft overlay ONLY when Highlight tool is active and stage is settled
  val showHighlightDraftOverlay by remember(state.activeTool, state.showAnnotations) {
    derivedStateOf {
      state.showAnnotations &&
        state.activeTool == ReaderTool.HIGHLIGHT &&
        !curlSession.isActive &&
        !zoomState.isActivelyZooming
    }
  }

  // AnyFlip's 0.22 damped exponential chase loop running only while the user actively drags a curl
  LaunchedEffect(curlSession.isDragging) {
    if (!curlSession.isDragging) return@LaunchedEffect
    var lastNanos = withFrameNanos { it }
    while (isActive && curlSession.isDragging) {
      val nowNanos = withFrameNanos { it }
      val dtMs = ((nowNanos - lastNanos) / 1_000_000f).coerceIn(1f, 64f)
      lastNanos = nowNanos
      val factor = PageCurlPhysics.dampedChaseFactor(dtMs)
      val cur = curlSession.currentTip
      val tgt = curlSession.targetTip
      curlSession.currentTip =
        Vec2(
          x = cur.x + (tgt.x - cur.x) * factor,
          y = cur.y + (tgt.y - cur.y) * factor,
        )
    }
  }

  BoxWithConstraints(
    modifier =
      modifier
        .fillMaxSize()
        .background(canvasBg)
        .onGloballyPositioned { coords -> containerRootOffset = coords.positionInRoot() },
    contentAlignment = Alignment.Center,
  ) {
    val viewportW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
    val viewportH = constraints.maxHeight.toFloat().coerceAtLeast(1f)

    val primaryPageAspect =
      remember(activeSpread, state.pageDimensions) {
        val pageIdx = activeSpread?.pages?.firstOrNull() ?: 0
        state.pageDimensions.getOrNull(pageIdx)?.aspectRatio ?: 0.707f
      }
    val renderAsDoubleStage =
      isBookDoubleMode &&
        (activeSpread is BookSpread.Double ||
          (activeSpread is BookSpread.Single &&
            state.pageDimensions.getOrNull(activeSpread.pageIndex)?.isLandscape != true))

    val stageMetrics =
      remember(
        viewportW,
        viewportH,
        safeLeftPx,
        safeTopPx,
        safeRightPx,
        safeBottomPx,
        primaryPageAspect,
        renderAsDoubleStage,
        state.pageDimensions.size,
        state.currentPageIndex,
        density,
      ) {
        BookStageLayout.computeStageMetrics(
          viewportWidthPx = viewportW,
          viewportHeightPx = viewportH,
          safeInsetLeftPx = safeLeftPx,
          safeInsetTopPx = safeTopPx,
          safeInsetRightPx = safeRightPx,
          safeInsetBottomPx = safeBottomPx,
          pageAspectRatio = primaryPageAspect,
          isDoubleSpread = renderAsDoubleStage,
          totalPages = state.pageDimensions.size,
          currentPageIndex = state.currentPageIndex,
          maxStackWidthPx = 11f * density,
        )
      }

    val isSingleFrontCoverInDouble =
      renderAsDoubleStage && activeSpread is BookSpread.Single && currentSpreadIndex == 0
    val isSingleBackCoverInDouble =
      renderAsDoubleStage &&
        activeSpread is BookSpread.Single &&
        currentSpreadIndex == spreads.lastIndex &&
        currentSpreadIndex > 0

    val visiblePageSlots =
      remember(
        activeSpread,
        renderAsDoubleStage,
        currentSpreadIndex,
        spreads.size,
        stageMetrics,
        viewportW,
        isSingleFrontCoverInDouble,
        isSingleBackCoverInDouble,
      ) {
        resolveVisiblePageSlots(
          spread = activeSpread,
          renderAsDoubleStage = renderAsDoubleStage,
          spreadIndex = currentSpreadIndex,
          lastSpreadIndex = spreads.lastIndex,
          isSingleFrontCoverInDouble = isSingleFrontCoverInDouble,
          isSingleBackCoverInDouble = isSingleBackCoverInDouble,
          metrics = stageMetrics,
          viewportWidthPx = viewportW,
        )
      }

    val latestStageMetrics by rememberUpdatedState(stageMetrics)
    val latestRenderAsDouble by rememberUpdatedState(renderAsDoubleStage)
    val latestVisibleSlots by rememberUpdatedState(visiblePageSlots)
    val latestViewportW by rememberUpdatedState(viewportW)
    val latestViewportH by rememberUpdatedState(viewportH)

    fun viewportToStage(viewportPos: Offset): Offset {
      val z = zoomState.zoom.coerceAtLeast(1f)
      val cx = latestViewportW * 0.5f
      val cy = latestViewportH * 0.5f
      return Offset(
        x = (viewportPos.x - cx - zoomState.panX) / z + cx,
        y = (viewportPos.y - cy - zoomState.panY) / z + cy,
      )
    }

    fun snapStagePointToCurrentBook(
      stagePos: Offset,
      rejectBottomMarginPx: Float,
    ): SnappedFlagTarget? {
      val slots = latestVisibleSlots
      if (slots.isEmpty()) return null
      val metrics = latestStageMetrics
      val doubleMode = latestRenderAsDouble
      return if (doubleMode) {
        val leftSlot = slots.firstOrNull { it.isLeftPageInDouble }
        val rightSlot = slots.firstOrNull { it.isRightPageInDouble }
        StickyFlagGeometry.snapStagePointToEdge(
          stageX = stagePos.x,
          stageY = stagePos.y,
          bookTop = metrics.bookTopPx,
          pageWidthPx = metrics.pageWidthPx,
          pageHeightPx = metrics.pageHeightPx,
          isDoubleSpread = true,
          leftPageIndex = leftSlot?.pageIndex,
          leftPageLeft = leftSlot?.pageLeft ?: 0f,
          rightPageIndex = rightSlot?.pageIndex,
          rightPageLeft = rightSlot?.pageLeft ?: 0f,
          singlePageIndex = null,
          singlePageLeft = 0f,
          rejectMarginBottomPx = rejectBottomMarginPx,
        )
      } else {
        val singleSlot = slots.first()
        StickyFlagGeometry.snapStagePointToEdge(
          stageX = stagePos.x,
          stageY = stagePos.y,
          bookTop = metrics.bookTopPx,
          pageWidthPx = metrics.pageWidthPx,
          pageHeightPx = metrics.pageHeightPx,
          isDoubleSpread = false,
          leftPageIndex = null,
          leftPageLeft = 0f,
          rightPageIndex = null,
          rightPageLeft = 0f,
          singlePageIndex = singleSlot.pageIndex,
          singlePageLeft = singleSlot.pageLeft,
          rejectMarginBottomPx = rejectBottomMarginPx,
        )
      }
    }

    fun findHitFlag(stagePos: Offset): Pair<VisiblePageSlot, StickyNoteAnnotation>? {
      val m = latestStageMetrics
      val notesByPage = latestState.stickyNotesByPage
      for (slot in latestVisibleSlots) {
        val notes = notesByPage[slot.pageIndex].orEmpty()
        if (notes.isEmpty()) continue
        val hit =
          StickyFlagGeometry.hitTestFlag(
            stageX = stagePos.x,
            stageY = stagePos.y,
            notes = notes,
            pageLeft = slot.pageLeft,
            pageTop = slot.pageTop,
            pageWidthPx = m.pageWidthPx,
            pageHeightPx = m.pageHeightPx,
            density = density,
            isLeftPageInDouble = slot.isLeftPageInDouble,
            isRightPageInDouble = slot.isRightPageInDouble,
            availableMarginPx = slot.availableMarginPx,
          )
        if (hit != null) return slot to hit
      }
      return null
    }

    SideEffect {
      flagDragController.resolveDropTarget = { rootOffset ->
        val viewportPos = rootOffset - containerRootOffset
        val stagePos = viewportToStage(viewportPos)
        snapStagePointToCurrentBook(stagePos, rejectBottomMarginPx = 18f * density)
      }
    }

    // Sync zoom clamping bounds cleanly without recomposition loop
    LaunchedEffect(viewportW, viewportH, stageMetrics.bookWidthPx, stageMetrics.bookHeightPx) {
      zoomState.updateBounds(
        viewportWidthPx = viewportW,
        viewportHeightPx = viewportH,
        contentWidthPx = stageMetrics.bookWidthPx,
        contentHeightPx = stageMetrics.bookHeightPx,
      )
    }

    // Request bitmaps for active spread + neighboring spreads (up to 4-page double-flip readiness!)
    LaunchedEffect(
      currentSpreadIndex,
      spreads.size,
      zoomState.settledScaleBucket,
      stageMetrics.pageWidthPx.roundToInt(),
      state.activeTool,
    ) {
      val spread = spreads.getOrNull(currentSpreadIndex) ?: return@LaunchedEffect
      onRequestSpreadWindow(
        currentSpreadIndex,
        stageMetrics.pageWidthPx.roundToInt(),
        zoomState.settledScaleBucket,
      )
      if (state.activeTool == ReaderTool.HIGHLIGHT) {
        spread.pages.forEach { onRequestPageText(it) }
      }
    }

    // Helper: smooth animated flip (for corner taps, next/prev buttons, or post-drag completion)
    fun launchAnimatedFlip(
      direction: TurnDirection,
      fromDragRelease: Boolean,
      commitTurn: Boolean,
      fromTopCorner: Boolean = false,
    ) {
      val curIdx = latestSpreadIndex
      val allSpreads = latestSpreads
      val targetIdx =
        if (direction == TurnDirection.FORWARD) curIdx + 1 else curIdx - 1
      if (commitTurn && targetIdx !in allSpreads.indices) return

      curlAnimJob?.cancel()
      val metrics = latestStageMetrics
      val pageW = metrics.pageWidthPx
      val pageH = metrics.pageHeightPx
      val doubleMode = latestRenderAsDouble

      if (commitTurn) {
        soundPlayer.playFlipSound(latestState.flipSoundEnabled)
      }

      curlAnimJob =
        scope.launch {
          try {
            if (reduceMotion) {
              if (commitTurn) {
                val fadeAnim = Animatable(1f)
                curlSession.isActive = true
                curlSession.isDragging = false
                fadeAnim.animateTo(0.35f, tween(110)) { curlSession.reduceMotionAlpha = value }
                latestOnSpreadChanged(targetIdx)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                fadeAnim.animateTo(1f, tween(110)) { curlSession.reduceMotionAlpha = value }
                curlSession.isActive = false
                curlSession.reduceMotionAlpha = 1f
              } else {
                curlSession.isDragging = false
                curlSession.isActive = false
              }
              return@launch
            }

            curlSession.isDragging = false
            curlSession.direction = direction
            curlSession.targetSpreadIndex = targetIdx.coerceIn(0, allSpreads.lastIndex.coerceAtLeast(0))
            curlSession.fromTopCorner = fromTopCorner

            val originPoint: Vec2
            val startTip: Vec2
            val endX: Float
            if (doubleMode && direction == TurnDirection.BACKWARD) {
              originPoint =
                if (fromDragRelease) curlSession.origin else Vec2(-pageW, if (fromTopCorner) 0f else pageH)
              startTip =
                if (fromDragRelease) curlSession.currentTip else Vec2(-pageW + 2f, originPoint.y)
              endX = if (commitTurn) pageW else -pageW
            } else if (!doubleMode && direction == TurnDirection.BACKWARD) {
              originPoint =
                if (fromDragRelease) curlSession.origin else Vec2(pageW, if (fromTopCorner) 0f else pageH)
              startTip =
                if (fromDragRelease) curlSession.currentTip else Vec2(-pageW + 2f, originPoint.y)
              endX = if (commitTurn) pageW else -pageW
            } else {
              originPoint =
                if (fromDragRelease) curlSession.origin else Vec2(pageW, if (fromTopCorner) 0f else pageH)
              startTip =
                if (fromDragRelease) curlSession.currentTip else Vec2(pageW - 2f, originPoint.y)
              endX = if (commitTurn) -pageW else pageW
            }

            curlSession.origin = originPoint
            curlSession.currentTip = startTip
            curlSession.isActive = true

            val remainingFrac = (abs(endX - startTip.x) / (2f * pageW).coerceAtLeast(1f)).coerceIn(0.18f, 1f)
            val baseMs = if (fromDragRelease) 290f else 370f
            val durationMs = (baseMs * remainingFrac).roundToInt().coerceIn(140, 420)
            val endY = originPoint.y

            val progressAnim = Animatable(0f)
            progressAnim.animateTo(
              targetValue = 1f,
              animationSpec = tween(durationMillis = durationMs),
            ) {
              val t = value
              curlSession.currentTip =
                if (fromDragRelease) {
                  val eased = PageCurlPhysics.easeOutSine(t)
                  Vec2(
                    x = startTip.x + (endX - startTip.x) * eased,
                    y = startTip.y + (endY - startTip.y) * eased,
                  )
                } else {
                  PageCurlPhysics.autoFlipArcPoint(
                    pageWidth = pageW,
                    pageHeight = pageH,
                    startX = startTip.x,
                    targetX = endX,
                    fraction = t,
                    fromTopCorner = fromTopCorner,
                  )
                }
            }

            if (commitTurn) {
              latestOnSpreadChanged(targetIdx)
              haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
          } catch (e: CancellationException) {
            throw e
          } finally {
            curlSession.isDragging = false
            curlSession.isActive = false
          }
        }
    }

    // 1. High-priority Initial-pass 2-finger pinch detector (works across all tools with zero restarts)
    val pinchGestureModifier =
      Modifier.pointerInput(Unit) {
        awaitEachGesture {
          awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
          var pinchActive = false
          do {
            val event = awaitPointerEvent(pass = PointerEventPass.Initial)
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount >= 2) {
              if (!pinchActive) {
                pinchActive = true
                draggingExistingFlag = null
                if (curlSession.isActive || curlSession.isDragging) {
                  curlAnimJob?.cancel()
                  curlSession.isDragging = false
                  curlSession.isActive = false
                }
                zoomState.beginPinch()
              }
              val zoomChange = event.calculateZoom()
              val panChange = event.calculatePan()
              val centroid = event.calculateCentroid(useCurrent = true)
              if (abs(zoomChange - 1f) > 0.001f || panChange != Offset.Zero) {
                zoomState.applyPinchDelta(
                  zoomFactor = zoomChange,
                  panDeltaX = panChange.x,
                  panDeltaY = panChange.y,
                  centroidX = centroid.x,
                  centroidY = centroid.y,
                )
              }
              event.changes.forEach { it.consume() }
            }
          } while (event.changes.any { it.pressed })

          if (pinchActive) {
            zoomState.endPinch()
          }
        }
      }

    // 2. Main-pass single-finger sticky-flag drag (1x only), pan (zoom > 1x), & page curl (READ 1x)
    val gestureModifier =
      pinchGestureModifier.pointerInput(Unit) {
        awaitEachGesture {
          val firstDown = awaitFirstDown(requireUnconsumed = false)
          val velocityTracker = VelocityTracker()
          velocityTracker.addPosition(firstDown.uptimeMillis, firstDown.position)

          var multiTouchSeen = false
          var curlStarted = false
          var flagDragStarted = false
          var totalDx = 0f
          var totalDy = 0f
          val downPosition = firstDown.position

          val metricsAtDown = latestStageMetrics
          val doubleAtDown = latestRenderAsDouble
          val spineX =
            if (doubleAtDown) {
              metricsAtDown.bookLeftPx + metricsAtDown.pageWidthPx
            } else {
              metricsAtDown.bookLeftPx
            }
          val downSpineX = downPosition.x - spineX

          val hitFlagAtDown =
            if (
              !zoomState.isZoomed &&
              !zoomState.isActivelyZooming &&
              !curlSession.isActive &&
              latestState.showAnnotations &&
              latestState.activeTool != ReaderTool.HIGHLIGHT
            ) {
              findHitFlag(viewportToStage(downPosition))
            } else {
              null
            }

          fun toSpineCoords(screenPos: Offset): Vec2 =
            Vec2(
              x = screenPos.x - spineX,
              y = screenPos.y - metricsAtDown.bookTopPx,
            )

          val canCurlAtDown =
            hitFlagAtDown == null &&
              latestState.activeTool == ReaderTool.READ &&
              !zoomState.isZoomed &&
              !zoomState.isActivelyZooming &&
              !curlSession.isActive

          do {
            val event = awaitPointerEvent()
            val pressedPointers = event.changes.filter { it.pressed }
            val pointerCount = pressedPointers.size

            if (pointerCount >= 2 || zoomState.isActivelyZooming) {
              multiTouchSeen = true
              curlStarted = false
              if (flagDragStarted) {
                flagDragStarted = false
                draggingExistingFlag = null
              }
            } else if (pointerCount == 1 && !multiTouchSeen) {
              val change = pressedPointers.first()
              if (change.isConsumed) continue
              val delta = change.position - change.previousPosition
              velocityTracker.addPosition(change.uptimeMillis, change.position)
              totalDx += delta.x
              totalDy += delta.y

              if (hitFlagAtDown != null && !zoomState.isZoomed) {
                if (!flagDragStarted && hypot(totalDx, totalDy) > 10f * density) {
                  flagDragStarted = true
                  haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                }
                if (flagDragStarted) {
                  change.consume()
                  val (slot, note) = hitFlagAtDown
                  val stagePos = viewportToStage(change.position)
                  val normY =
                    ((stagePos.y - slot.pageTop) / metricsAtDown.pageHeightPx.coerceAtLeast(1f))
                      .coerceIn(StickyFlagGeometry.MIN_NORM_Y, StickyFlagGeometry.MAX_NORM_Y)
                  val normX =
                    when {
                      slot.isLeftPageInDouble -> 0f
                      slot.isRightPageInDouble -> 1f
                      stagePos.x < slot.pageLeft + metricsAtDown.pageWidthPx * 0.5f -> 0f
                      else -> 1f
                    }
                  draggingExistingFlag =
                    ExistingFlagDragState(
                      slot = slot,
                      note = note,
                      previewNormX = normX,
                      previewNormY = normY,
                    )
                }
              } else if (zoomState.isZoomed && latestState.activeTool != ReaderTool.HIGHLIGHT) {
                if (delta != Offset.Zero) {
                  zoomState.applyPanDelta(delta.x, delta.y)
                  change.consume()
                }
              } else if (canCurlAtDown && !reduceMotion) {
                if (!curlStarted) {
                  val localX = downPosition.x - metricsAtDown.bookLeftPx
                  val localY = downPosition.y - metricsAtDown.bookTopPx
                  val inCorner =
                    PageCurlPhysics.isInCornerPeelZone(
                      localX = localX,
                      localY = localY,
                      pageWidth = metricsAtDown.bookWidthPx,
                      pageHeight = metricsAtDown.bookHeightPx,
                    )
                  val startThreshold = if (inCorner) 8f else 18f
                  if (abs(totalDx) > startThreshold && abs(totalDx) > abs(totalDy) * 0.85f) {
                    val isForward = totalDx < 0f
                    val curIdx = latestSpreadIndex
                    val allSpreads = latestSpreads
                    val targetIdx = if (isForward) curIdx + 1 else curIdx - 1
                    if (targetIdx in allSpreads.indices) {
                      curlStarted = true
                      val pageW = metricsAtDown.pageWidthPx
                      val pageH = metricsAtDown.pageHeightPx
                      val touchSpine = toSpineCoords(change.position)
                      val originY =
                        when {
                          touchSpine.y < pageH * 0.25f -> 0f
                          touchSpine.y > pageH * 0.75f -> pageH
                          else -> touchSpine.y.coerceIn(pageH * 0.12f, pageH * 0.88f)
                        }

                      curlSession.direction =
                        if (isForward) TurnDirection.FORWARD else TurnDirection.BACKWARD
                      curlSession.targetSpreadIndex = targetIdx
                      curlSession.fromTopCorner = originY < pageH * 0.5f

                      if (doubleAtDown && !isForward) {
                        curlSession.origin = Vec2(-pageW, originY)
                        curlSession.currentTip = Vec2(-pageW + 4f, originY)
                      } else if (!doubleAtDown && !isForward) {
                        curlSession.origin = Vec2(pageW, originY)
                        curlSession.currentTip = Vec2(-pageW + 4f, originY)
                      } else {
                        curlSession.origin = Vec2(pageW, originY)
                        curlSession.currentTip = Vec2(pageW - 4f, originY)
                      }
                      curlSession.targetTip =
                        PageCurlPhysics.mapDragToCurlTip(
                          pageWidth = pageW,
                          pageHeight = pageH,
                          originY = originY,
                          downSpineX = downSpineX,
                          currentSpine = touchSpine,
                          totalDx = totalDx,
                          totalDy = totalDy,
                          isDoubleMode = doubleAtDown,
                          isForward = isForward,
                        )
                      curlSession.isActive = true
                      curlSession.isDragging = true
                      change.consume()
                    }
                  }
                } else {
                  val pageW = metricsAtDown.pageWidthPx
                  val pageH = metricsAtDown.pageHeightPx
                  val isForward = curlSession.direction == TurnDirection.FORWARD
                  curlSession.targetTip =
                    PageCurlPhysics.mapDragToCurlTip(
                      pageWidth = pageW,
                      pageHeight = pageH,
                      originY = curlSession.origin.y,
                      downSpineX = downSpineX,
                      currentSpine = toSpineCoords(change.position),
                      totalDx = totalDx,
                      totalDy = totalDy,
                      isDoubleMode = doubleAtDown,
                      isForward = isForward,
                    )
                  change.consume()
                }
              } else if (canCurlAtDown && reduceMotion && abs(totalDx) > 48f && abs(totalDx) > abs(totalDy)) {
                curlStarted = true
                curlSession.direction = if (totalDx < 0f) TurnDirection.FORWARD else TurnDirection.BACKWARD
                change.consume()
              }
            }
          } while (event.changes.any { it.pressed })

          if (flagDragStarted) {
            val completed = draggingExistingFlag
            draggingExistingFlag = null
            if (!multiTouchSeen && completed != null) {
              latestOnMoveStickyNote(
                completed.note.id,
                completed.previewNormX,
                completed.previewNormY,
              )
            }
          } else if (!multiTouchSeen && curlStarted) {
            val velX = velocityTracker.calculateVelocity().x
            val isForward = curlSession.direction == TurnDirection.FORWARD
            if (reduceMotion) {
              val shouldCommit = abs(totalDx) > 48f
              launchAnimatedFlip(
                direction = curlSession.direction,
                fromDragRelease = true,
                commitTurn = shouldCommit,
              )
            } else {
              val pageW = metricsAtDown.pageWidthPx
              val pageH = metricsAtDown.pageHeightPx
              val curlSide =
                if (doubleAtDown && !isForward) CurlSide.LEFT else CurlSide.RIGHT
              val geometry =
                PageCurlPhysics.computeCurl(
                  pageWidth = pageW,
                  pageHeight = pageH,
                  side = curlSide,
                  origin = curlSession.origin,
                  rawTip = curlSession.currentTip,
                )
              val turnProgress =
                if (!doubleAtDown && !isForward) {
                  1f - geometry.progress
                } else {
                  geometry.progress
                }
              val commit =
                PageCurlPhysics.shouldCommitFlip(
                  progress = turnProgress,
                  velocityX = velX,
                  isForward = isForward,
                )
              launchAnimatedFlip(
                direction = curlSession.direction,
                fromDragRelease = true,
                commitTurn = commit,
                fromTopCorner = curlSession.fromTopCorner,
              )
            }
          }
        }
      }.pointerInput(Unit) {
        detectTapGestures(
          onDoubleTap = { tapOffset ->
            if (latestState.activeTool == ReaderTool.READ && !curlSession.isActive) {
              scope.launch {
                val target = if (zoomState.isZoomed) 1f else 2.25f
                zoomState.animateTo(
                  targetZoom = target,
                  focalX = tapOffset.x,
                  focalY = tapOffset.y,
                  reduceMotion = reduceMotion,
                )
              }
            }
          },
          onTap = { tapOffset ->
            if (curlSession.isActive) return@detectTapGestures
            val stageTap = viewportToStage(tapOffset)

            // 1. Sticky flag tap hit-test works cleanly in both 1x and zoomed states!
            if (latestState.showAnnotations && latestState.activeTool != ReaderTool.HIGHLIGHT) {
              val hitFlag = findHitFlag(stageTap)
              if (hitFlag != null) {
                latestOnOpenStickyNote(hitFlag.second)
                return@detectTapGestures
              }
            }

            // 2. Highlight tap hit-test in READ mode
            if (latestState.showAnnotations && latestState.activeTool == ReaderTool.READ) {
              val m = latestStageMetrics
              for (slot in latestVisibleSlots) {
                if (
                  stageTap.x in slot.pageLeft..(slot.pageLeft + m.pageWidthPx) &&
                  stageTap.y in slot.pageTop..(slot.pageTop + m.pageHeightPx)
                ) {
                  val nx = (stageTap.x - slot.pageLeft) / m.pageWidthPx.coerceAtLeast(1f)
                  val ny = (stageTap.y - slot.pageTop) / m.pageHeightPx.coerceAtLeast(1f)
                  val hitHighlight =
                    findHitHighlight(
                      highlights = latestState.highlightsByPage[slot.pageIndex].orEmpty(),
                      nx = nx,
                      ny = ny,
                    )
                  if (hitHighlight != null) {
                    latestOnHighlightTapped(hitHighlight)
                    return@detectTapGestures
                  }
                }
              }
            }

            // 3. In STICKY_NOTE mode, tapping near/on page also snaps a new flag cleanly to the nearest edge
            if (latestState.activeTool == ReaderTool.STICKY_NOTE) {
              val snapped = snapStagePointToCurrentBook(stageTap, rejectBottomMarginPx = 12f * density)
              if (snapped != null) {
                latestOnCreateStickyNoteAt(
                  snapped.pageIndex,
                  snapped.normX,
                  snapped.normY,
                  latestState.activeStickyColor,
                )
                return@detectTapGestures
              }
            }

            // 4. Corner page-turn tap (1x READ mode) or HUD visibility toggle
            if (latestState.activeTool == ReaderTool.READ) {
              if (!zoomState.isZoomed) {
                val m = latestStageMetrics
                val localX = stageTap.x - m.bookLeftPx
                val localY = stageTap.y - m.bookTopPx
                val insideBook =
                  localX in 0f..m.bookWidthPx && localY in 0f..m.bookHeightPx
                val inCorner =
                  insideBook &&
                    PageCurlPhysics.isInCornerPeelZone(
                      localX = localX,
                      localY = localY,
                      pageWidth = m.bookWidthPx,
                      pageHeight = m.bookHeightPx,
                    )
                if (inCorner) {
                  val isRightCorner = localX >= m.bookWidthPx * 0.5f
                  val fromTop = localY < m.bookHeightPx * 0.5f
                  if (isRightCorner && latestSpreadIndex < latestSpreads.lastIndex) {
                    launchAnimatedFlip(
                      direction = TurnDirection.FORWARD,
                      fromDragRelease = false,
                      commitTurn = true,
                      fromTopCorner = fromTop,
                    )
                    return@detectTapGestures
                  } else if (!isRightCorner && latestSpreadIndex > 0) {
                    launchAnimatedFlip(
                      direction = TurnDirection.BACKWARD,
                      fromDragRelease = false,
                      commitTurn = true,
                      fromTopCorner = fromTop,
                    )
                    return@detectTapGestures
                  }
                }
              }
              latestOnToggleHud()
            }
          },
        )
      }

    // Main GPU-accelerated Book Stage (zoom & pan read ONLY in graphicsLayer -> 0 recompositions!)
    Box(
      modifier =
        Modifier.fillMaxSize()
          .then(gestureModifier)
          .graphicsLayer {
            scaleX = zoomState.zoom
            scaleY = zoomState.zoom
            translationX = zoomState.panX
            translationY = zoomState.panY
            alpha = curlSession.reduceMotionAlpha
          },
    ) {
      if (activeSpread != null) {
        val pageW = stageMetrics.pageWidthPx
        val pageH = stageMetrics.pageHeightPx
        val bookLeft = stageMetrics.bookLeftPx
        val bookTop = stageMetrics.bookTopPx

        // Unified single GPU Canvas: renders pages, page stacks, live 2D/3D curl, highlights,
        // protruding arrow sticky flags, and live drag-to-add snapping ghost preview!
        Canvas(modifier = Modifier.fillMaxSize()) {
          val drawHighlightsOnCanvas = state.showAnnotations
          val curSpread = activeSpread
          val targetSpread = spreads.getOrNull(curlSession.targetSpreadIndex)
          var drawnCurlFrame = false

          drawIntoCanvas { composeCanvas ->
            val nc = composeCanvas.nativeCanvas

            if (!renderAsDoubleStage) {
              // === SINGLE-PAGE MODE ===
              val curPageIdx = curSpread.pages.first()
              canvasRenderer.drawBookDeskShadow(nc, bookLeft, bookTop, pageW, pageH, isDarkTheme)
              canvasRenderer.drawBookEdgeStack(
                canvas = nc,
                edgeX = bookLeft,
                topY = bookTop,
                height = pageH,
                stackWidthPx = stageMetrics.leftStackPx,
                isLeftEdge = true,
                paperFilterMode = state.paperFilter,
                warmth = state.readerWarmth,
              )
              canvasRenderer.drawBookEdgeStack(
                canvas = nc,
                edgeX = bookLeft + pageW,
                topY = bookTop,
                height = pageH,
                stackWidthPx = stageMetrics.rightStackPx,
                isLeftEdge = false,
                paperFilterMode = state.paperFilter,
                warmth = state.readerWarmth,
              )

              if (curlSession.isActive && !reduceMotion && targetSpread != null) {
                drawnCurlFrame = true
                val targetPageIdx = targetSpread.pages.first()
                val curl =
                  PageCurlPhysics.computeCurl(
                    pageWidth = pageW,
                    pageHeight = pageH,
                    side = CurlSide.RIGHT,
                    origin = curlSession.origin,
                    rawTip = curlSession.currentTip,
                  )
                val isForward = curlSession.direction == TurnDirection.FORWARD
                val frontIdx = if (isForward) curPageIdx else targetPageIdx
                val underIdx = if (isForward) targetPageIdx else curPageIdx

                nc.save()
                nc.translate(bookLeft, bookTop)
                canvasRenderer.drawTurningLeafCurl(
                  canvas = nc,
                  curl = curl,
                  pageW = pageW,
                  pageH = pageH,
                  paperFilterMode = state.paperFilter,
                  frontBitmap = state.pageBitmaps[frontIdx],
                  frontHighlights = state.highlightsByPage[frontIdx].orEmpty(),
                  frontStickyNotes = state.stickyNotesByPage[frontIdx].orEmpty(),
                  backBitmap = null,
                  backHighlights = emptyList(),
                  backStickyNotes = emptyList(),
                  useRealBackPage = false,
                  underPageBitmap = state.pageBitmaps[underIdx],
                  underHighlights = state.highlightsByPage[underIdx].orEmpty(),
                  underStickyNotes = state.stickyNotesByPage[underIdx].orEmpty(),
                  hasUnderPage = true,
                  showAnnotations = state.showAnnotations,
                  isDoubleSpread = false,
                  warmth = state.readerWarmth,
                  paperTexture = state.paperTexture,
                  paperTextureIntensity = state.paperTextureIntensity,
                )
                nc.restore()
              } else {
                canvasRenderer.drawPageFace(
                  canvas = nc,
                  left = bookLeft,
                  top = bookTop,
                  width = pageW,
                  height = pageH,
                  bitmap = state.pageBitmaps[curPageIdx],
                  paperFilterMode = state.paperFilter,
                  highlights = state.highlightsByPage[curPageIdx].orEmpty(),
                  stickyNotes = emptyList(),
                  drawAnnotationsImprint = drawHighlightsOnCanvas,
                  hasLeftSpine = false,
                  hasRightSpine = false,
                  warmth = state.readerWarmth,
                  paperTexture = state.paperTexture,
                  paperTextureIntensity = state.paperTextureIntensity,
                )
              }
            } else {
              // === DOUBLE-SPREAD BOOK MODE ===
              val spineX = bookLeft + pageW
              val isActiveCurl = curlSession.isActive && !reduceMotion && targetSpread != null

              val targetIsFrontCover =
                targetSpread is BookSpread.Single && curlSession.targetSpreadIndex == 0
              val targetIsBackCover =
                targetSpread is BookSpread.Single &&
                  curlSession.targetSpreadIndex == spreads.lastIndex &&
                  curlSession.targetSpreadIndex > 0

              val curlGeo =
                if (isActiveCurl) {
                  val side =
                    if (curlSession.direction == TurnDirection.FORWARD) {
                      CurlSide.RIGHT
                    } else {
                      CurlSide.LEFT
                    }
                  PageCurlPhysics.computeCurl(
                    pageWidth = pageW,
                    pageHeight = pageH,
                    side = side,
                    origin = curlSession.origin,
                    rawTip = curlSession.currentTip,
                  )
                } else {
                  null
                }

              val centerShiftX =
                PageCurlPhysics.doubleSpreadCoverCenterShiftX(
                  startIsSingleRightCover = isSingleFrontCoverInDouble,
                  startIsSingleLeftCover = isSingleBackCoverInDouble,
                  endIsSingleRightCover = if (isActiveCurl) targetIsFrontCover else isSingleFrontCoverInDouble,
                  endIsSingleLeftCover = if (isActiveCurl) targetIsBackCover else isSingleBackCoverInDouble,
                  progress = curlGeo?.progress ?: 0f,
                  pageWidth = pageW,
                )

              nc.save()
              nc.translate(spineX + centerShiftX, bookTop)

              val shadowLeft = if (isSingleFrontCoverInDouble && !isActiveCurl) 0f else -pageW
              val shadowW =
                if ((isSingleFrontCoverInDouble || isSingleBackCoverInDouble) && !isActiveCurl) {
                  pageW
                } else {
                  pageW * 2f
                }
              canvasRenderer.drawBookDeskShadow(nc, shadowLeft, 0f, shadowW, pageH, isDarkTheme)

              if (!isSingleFrontCoverInDouble || isActiveCurl) {
                canvasRenderer.drawBookEdgeStack(
                  canvas = nc,
                  edgeX = -pageW,
                  topY = 0f,
                  height = pageH,
                  stackWidthPx = stageMetrics.leftStackPx,
                  isLeftEdge = true,
                  paperFilterMode = state.paperFilter,
                  warmth = state.readerWarmth,
                )
              }
              if (!isSingleBackCoverInDouble || isActiveCurl) {
                canvasRenderer.drawBookEdgeStack(
                  canvas = nc,
                  edgeX = pageW,
                  topY = 0f,
                  height = pageH,
                  stackWidthPx = stageMetrics.rightStackPx,
                  isLeftEdge = false,
                  paperFilterMode = state.paperFilter,
                  warmth = state.readerWarmth,
                )
              }

              val curLeftIdx = curSpread.leftPageOrNull(currentSpreadIndex, spreads.lastIndex)
              val curRightIdx = curSpread.rightPageOrNull(currentSpreadIndex, spreads.lastIndex)

              if (curlGeo != null && targetSpread != null) {
                drawnCurlFrame = true
                val targetLeftIdx =
                  targetSpread.leftPageOrNull(curlSession.targetSpreadIndex, spreads.lastIndex)
                val targetRightIdx =
                  targetSpread.rightPageOrNull(curlSession.targetSpreadIndex, spreads.lastIndex)

                if (curlSession.direction == TurnDirection.FORWARD) {
                  if (curLeftIdx != null) {
                    val leftStickyNotes = state.stickyNotesByPage[curLeftIdx].orEmpty()
                    canvasRenderer.drawPageFace(
                      canvas = nc,
                      left = -pageW,
                      top = 0f,
                      width = pageW,
                      height = pageH,
                      bitmap = state.pageBitmaps[curLeftIdx],
                      paperFilterMode = state.paperFilter,
                      highlights = state.highlightsByPage[curLeftIdx].orEmpty(),
                      stickyNotes = emptyList(),
                      drawAnnotationsImprint = state.showAnnotations,
                      hasLeftSpine = false,
                      hasRightSpine = true,
                      warmth = state.readerWarmth,
                      paperTexture = state.paperTexture,
                      paperTextureIntensity = state.paperTextureIntensity,
                    )
                    if (state.showAnnotations && leftStickyNotes.isNotEmpty()) {
                      canvasRenderer.drawPageStickyFlags(
                        canvas = nc,
                        pageLeft = -pageW,
                        pageTop = 0f,
                        pageWidthPx = pageW,
                        pageHeightPx = pageH,
                        stickyNotes = leftStickyNotes,
                        isLeftPageInDouble = true,
                        isRightPageInDouble = false,
                        availableMarginPx = Float.POSITIVE_INFINITY,
                        clipInsidePage = false,
                      )
                    }
                  }
                  canvasRenderer.drawTurningLeafCurl(
                    canvas = nc,
                    curl = curlGeo,
                    pageW = pageW,
                    pageH = pageH,
                    paperFilterMode = state.paperFilter,
                    frontBitmap = curRightIdx?.let { state.pageBitmaps[it] },
                    frontHighlights = curRightIdx?.let { state.highlightsByPage[it] }.orEmpty(),
                    frontStickyNotes = curRightIdx?.let { state.stickyNotesByPage[it] }.orEmpty(),
                    backBitmap = targetLeftIdx?.let { state.pageBitmaps[it] },
                    backHighlights = targetLeftIdx?.let { state.highlightsByPage[it] }.orEmpty(),
                    backStickyNotes = targetLeftIdx?.let { state.stickyNotesByPage[it] }.orEmpty(),
                    useRealBackPage = targetLeftIdx != null,
                    underPageBitmap = targetRightIdx?.let { state.pageBitmaps[it] },
                    underHighlights = targetRightIdx?.let { state.highlightsByPage[it] }.orEmpty(),
                    underStickyNotes = targetRightIdx?.let { state.stickyNotesByPage[it] }.orEmpty(),
                    hasUnderPage = targetRightIdx != null,
                    showAnnotations = state.showAnnotations,
                    isDoubleSpread = true,
                    warmth = state.readerWarmth,
                    paperTexture = state.paperTexture,
                    paperTextureIntensity = state.paperTextureIntensity,
                  )
                } else {
                  if (curRightIdx != null) {
                    val rightStickyNotes = state.stickyNotesByPage[curRightIdx].orEmpty()
                    canvasRenderer.drawPageFace(
                      canvas = nc,
                      left = 0f,
                      top = 0f,
                      width = pageW,
                      height = pageH,
                      bitmap = state.pageBitmaps[curRightIdx],
                      paperFilterMode = state.paperFilter,
                      highlights = state.highlightsByPage[curRightIdx].orEmpty(),
                      stickyNotes = emptyList(),
                      drawAnnotationsImprint = state.showAnnotations,
                      hasLeftSpine = true,
                      hasRightSpine = false,
                      warmth = state.readerWarmth,
                      paperTexture = state.paperTexture,
                      paperTextureIntensity = state.paperTextureIntensity,
                    )
                    if (state.showAnnotations && rightStickyNotes.isNotEmpty()) {
                      canvasRenderer.drawPageStickyFlags(
                        canvas = nc,
                        pageLeft = 0f,
                        pageTop = 0f,
                        pageWidthPx = pageW,
                        pageHeightPx = pageH,
                        stickyNotes = rightStickyNotes,
                        isLeftPageInDouble = false,
                        isRightPageInDouble = true,
                        availableMarginPx = Float.POSITIVE_INFINITY,
                        clipInsidePage = false,
                      )
                    }
                  }
                  canvasRenderer.drawTurningLeafCurl(
                    canvas = nc,
                    curl = curlGeo,
                    pageW = pageW,
                    pageH = pageH,
                    paperFilterMode = state.paperFilter,
                    frontBitmap = curLeftIdx?.let { state.pageBitmaps[it] },
                    frontHighlights = curLeftIdx?.let { state.highlightsByPage[it] }.orEmpty(),
                    frontStickyNotes = curLeftIdx?.let { state.stickyNotesByPage[it] }.orEmpty(),
                    backBitmap = targetRightIdx?.let { state.pageBitmaps[it] },
                    backHighlights = targetRightIdx?.let { state.highlightsByPage[it] }.orEmpty(),
                    backStickyNotes = targetRightIdx?.let { state.stickyNotesByPage[it] }.orEmpty(),
                    useRealBackPage = targetRightIdx != null,
                    underPageBitmap = targetLeftIdx?.let { state.pageBitmaps[it] },
                    underHighlights = targetLeftIdx?.let { state.highlightsByPage[it] }.orEmpty(),
                    underStickyNotes = targetLeftIdx?.let { state.stickyNotesByPage[it] }.orEmpty(),
                    hasUnderPage = targetLeftIdx != null,
                    showAnnotations = state.showAnnotations,
                    isDoubleSpread = true,
                    warmth = state.readerWarmth,
                    paperTexture = state.paperTexture,
                    paperTextureIntensity = state.paperTextureIntensity,
                  )
                }
              } else {
                if (curLeftIdx != null) {
                  canvasRenderer.drawPageFace(
                    canvas = nc,
                    left = -pageW,
                    top = 0f,
                    width = pageW,
                    height = pageH,
                    bitmap = state.pageBitmaps[curLeftIdx],
                    paperFilterMode = state.paperFilter,
                    highlights = state.highlightsByPage[curLeftIdx].orEmpty(),
                    stickyNotes = emptyList(),
                    drawAnnotationsImprint = drawHighlightsOnCanvas,
                    hasLeftSpine = false,
                    hasRightSpine = curRightIdx != null,
                    warmth = state.readerWarmth,
                    paperTexture = state.paperTexture,
                    paperTextureIntensity = state.paperTextureIntensity,
                  )
                }
                if (curRightIdx != null) {
                  canvasRenderer.drawPageFace(
                    canvas = nc,
                    left = 0f,
                    top = 0f,
                    width = pageW,
                    height = pageH,
                    bitmap = state.pageBitmaps[curRightIdx],
                    paperFilterMode = state.paperFilter,
                    highlights = state.highlightsByPage[curRightIdx].orEmpty(),
                    stickyNotes = emptyList(),
                    drawAnnotationsImprint = drawHighlightsOnCanvas,
                    hasLeftSpine = curLeftIdx != null,
                    hasRightSpine = false,
                    warmth = state.readerWarmth,
                    paperTexture = state.paperTexture,
                    paperTextureIntensity = state.paperTextureIntensity,
                  )
                }
              }

              nc.restore()
            }

            // Protruding arrow sticky flags drawn after pages & stacks when NOT actively curling
            if (!drawnCurlFrame && state.showAnnotations) {
              val hiddenId = draggingExistingFlag?.note?.id
              for (slot in visiblePageSlots) {
                val notes = state.stickyNotesByPage[slot.pageIndex].orEmpty()
                if (notes.isNotEmpty()) {
                  canvasRenderer.drawPageStickyFlags(
                    canvas = nc,
                    pageLeft = slot.pageLeft,
                    pageTop = slot.pageTop,
                    pageWidthPx = pageW,
                    pageHeightPx = pageH,
                    stickyNotes = notes,
                    isLeftPageInDouble = slot.isLeftPageInDouble,
                    isRightPageInDouble = slot.isRightPageInDouble,
                    availableMarginPx = slot.availableMarginPx,
                    clipInsidePage = false,
                    hiddenNoteId = hiddenId,
                  )
                }
              }
            }

            // Live existing sticky flag drag preview (1x repositioning)
            draggingExistingFlag?.let { drag ->
              val bounds =
                StickyFlagGeometry.computeFlagBounds(
                  pageLeft = drag.slot.pageLeft,
                  pageTop = drag.slot.pageTop,
                  pageWidthPx = pageW,
                  pageHeightPx = pageH,
                  normX = drag.previewNormX,
                  normY = drag.previewNormY,
                  size = drag.note.size,
                  density = density,
                  isLeftPageInDouble = drag.slot.isLeftPageInDouble,
                  isRightPageInDouble = drag.slot.isRightPageInDouble,
                  availableMarginPx = drag.slot.availableMarginPx,
                )
              canvasRenderer.drawDragGuideLine(
                canvas = nc,
                y = bounds.top + bounds.height * 0.5f,
                startX = drag.slot.pageLeft,
                endX = drag.slot.pageLeft + pageW,
                color = drag.note.color,
              )
              canvasRenderer.drawSingleStickyFlag(
                canvas = nc,
                bounds = bounds,
                title = drag.note.title,
                color = drag.note.color,
                alpha = 0.96f,
              )
            }

            // Live Drag-to-Add ghost preview when dragging a colored flag off the HUD tray
            if (flagDragController.isDragging) {
              val dragViewportPos = flagDragController.rootPosition - containerRootOffset
              val stageDragPos = viewportToStage(dragViewportPos)
              val snapped = snapStagePointToCurrentBook(stageDragPos, rejectBottomMarginPx = 18f * density)
              if (snapped != null) {
                val targetSlot = visiblePageSlots.firstOrNull { it.pageIndex == snapped.pageIndex }
                if (targetSlot != null) {
                  val bounds =
                    StickyFlagGeometry.computeFlagBounds(
                      pageLeft = targetSlot.pageLeft,
                      pageTop = targetSlot.pageTop,
                      pageWidthPx = pageW,
                      pageHeightPx = pageH,
                      normX = snapped.normX,
                      normY = snapped.normY,
                      size = state.activeStickySize,
                      density = density,
                      isLeftPageInDouble = targetSlot.isLeftPageInDouble,
                      isRightPageInDouble = targetSlot.isRightPageInDouble,
                      availableMarginPx = targetSlot.availableMarginPx,
                    )
                  canvasRenderer.drawDragGuideLine(
                    canvas = nc,
                    y = bounds.top + bounds.height * 0.5f,
                    startX = targetSlot.pageLeft,
                    endX = targetSlot.pageLeft + pageW,
                    color = flagDragController.activeColor,
                  )
                  canvasRenderer.drawSingleStickyFlag(
                    canvas = nc,
                    bounds = bounds,
                    title = "",
                    color = flagDragController.activeColor,
                    alpha = 0.92f,
                    isGhost = true,
                  )
                }
              } else {
                // Floating arrow flag directly under the thumb before reaching page edges
                val w = 54f * density
                val h = 23f * density
                val tipW = h * 0.48f
                val l = stageDragPos.x - w * 0.5f
                val t = stageDragPos.y - h - 14f * density
                canvasRenderer.drawSingleStickyFlag(
                  canvas = nc,
                  bounds =
                    StickyFlagBounds(
                      left = l,
                      top = t,
                      width = w,
                      height = h,
                      tipWidth = tipW,
                      edge = FlagEdge.RIGHT,
                      textLeft = l + 4f * density,
                      textRight = l + w - tipW - 4f * density,
                      pageEdgeX = -1f,
                    ),
                  title = "",
                  color = flagDragController.activeColor,
                  alpha = 0.9f,
                  isGhost = true,
                )
              }
            }
          }
        }

        // Loading spinner only when an active page bitmap hasn't arrived yet
        val activeMissingBitmap =
          !curlSession.isActive &&
            activeSpread.pages.any { idx ->
              val bmp = state.pageBitmaps[idx]
              bmp == null || bmp.isRecycled
            }
        if (activeMissingBitmap) {
          CircularProgressIndicator(
            modifier = Modifier.align(Alignment.Center).size(28.dp),
            strokeWidth = 2.5.dp,
            color = MaterialTheme.colorScheme.primary,
          )
        }

        // Mount lightweight live-draft AnnotationOverlayLayer ONLY in Highlight mode
        if (showHighlightDraftOverlay) {
          val pageWDp = with(densityObj) { pageW.toDp() }
          val pageHDp = with(densityObj) { pageH.toDp() }
          visiblePageSlots.forEach { slot ->
            Box(
              modifier =
                Modifier.offset { IntOffset(slot.pageLeft.roundToInt(), slot.pageTop.roundToInt()) }
                  .size(pageWDp, pageHDp),
            ) {
              AnnotationOverlayLayer(
                pageIndex = slot.pageIndex,
                highlightInputMode = state.highlightInputMode,
                activeHighlightColor = state.activeHighlightColor,
                paperFilter = state.paperFilter,
                pageTextResult = state.pageTextStates[slot.pageIndex],
                onCreateTextHighlight = onCreateTextHighlight,
                onCreateFreehandHighlight = onCreateFreehandHighlight,
              )
            }
          }
        }
      }
    }

    // Compact corner page-turn hotspots (1x READ mode only)
    if (state.activeTool == ReaderTool.READ && !zoomState.isZoomed && !zoomState.isActivelyZooming) {
      if (currentSpreadIndex > 0) {
        CornerTurnHotspot(
          isNext = false,
          onClick = {
            if (!curlSession.isActive) {
              launchAnimatedFlip(
                direction = TurnDirection.BACKWARD,
                fromDragRelease = false,
                commitTurn = true,
                fromTopCorner = false,
              )
            }
          },
          modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 104.dp),
        )
      }
      if (currentSpreadIndex < spreads.lastIndex) {
        CornerTurnHotspot(
          isNext = true,
          onClick = {
            if (!curlSession.isActive) {
              launchAnimatedFlip(
                direction = TurnDirection.FORWARD,
                fromDragRelease = false,
                commitTurn = true,
                fromTopCorner = false,
              )
            }
          },
          modifier = Modifier.align(Alignment.BottomEnd).padding(end = 8.dp, bottom = 104.dp),
        )
      }
    }
  }
}

private fun resolveVisiblePageSlots(
  spread: BookSpread?,
  renderAsDoubleStage: Boolean,
  spreadIndex: Int,
  lastSpreadIndex: Int,
  isSingleFrontCoverInDouble: Boolean,
  isSingleBackCoverInDouble: Boolean,
  metrics: BookStageMetrics,
  viewportWidthPx: Float,
): List<VisiblePageSlot> {
  if (spread == null) return emptyList()
  val pageW = metrics.pageWidthPx
  val bookLeft = metrics.bookLeftPx
  val bookTop = metrics.bookTopPx

  if (!renderAsDoubleStage) {
    val pageIdx = spread.pages.firstOrNull() ?: return emptyList()
    val availMargin = minOf(bookLeft, (viewportWidthPx - (bookLeft + pageW)).coerceAtLeast(0f))
    return listOf(
      VisiblePageSlot(
        pageIndex = pageIdx,
        pageLeft = bookLeft,
        pageTop = bookTop,
        isLeftPageInDouble = false,
        isRightPageInDouble = false,
        availableMarginPx = availMargin,
      ),
    )
  }

  val centerShiftX =
    PageCurlPhysics.doubleSpreadCoverCenterShiftX(
      startIsSingleRightCover = isSingleFrontCoverInDouble,
      startIsSingleLeftCover = isSingleBackCoverInDouble,
      endIsSingleRightCover = isSingleFrontCoverInDouble,
      endIsSingleLeftCover = isSingleBackCoverInDouble,
      progress = 0f,
      pageWidth = pageW,
    )
  val spineX = bookLeft + pageW + centerShiftX
  val leftIdx = spread.leftPageOrNull(spreadIndex, lastSpreadIndex)
  val rightIdx = spread.rightPageOrNull(spreadIndex, lastSpreadIndex)

  return buildList {
    if (leftIdx != null) {
      val leftX = spineX - pageW
      add(
        VisiblePageSlot(
          pageIndex = leftIdx,
          pageLeft = leftX,
          pageTop = bookTop,
          isLeftPageInDouble = true,
          isRightPageInDouble = false,
          availableMarginPx = leftX.coerceAtLeast(0f),
        ),
      )
    }
    if (rightIdx != null) {
      val rightMargin = (viewportWidthPx - (spineX + pageW)).coerceAtLeast(0f)
      add(
        VisiblePageSlot(
          pageIndex = rightIdx,
          pageLeft = spineX,
          pageTop = bookTop,
          isLeftPageInDouble = false,
          isRightPageInDouble = true,
          availableMarginPx = rightMargin,
        ),
      )
    }
  }
}

private fun BookSpread.leftPageOrNull(spreadIndex: Int, lastSpreadIndex: Int): Int? =
  when (this) {
    is BookSpread.Double -> leftPageIndex
    is BookSpread.Single ->
      if (spreadIndex == lastSpreadIndex && spreadIndex > 0) pageIndex else null
  }

private fun BookSpread.rightPageOrNull(spreadIndex: Int, lastSpreadIndex: Int): Int? =
  when (this) {
    is BookSpread.Double -> rightPageIndex
    is BookSpread.Single ->
      if (spreadIndex == 0 || spreadIndex != lastSpreadIndex) pageIndex else null
  }

@Composable
private fun CornerTurnHotspot(
  isNext: Boolean,
  onClick: () -> Unit,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier.size(40.dp).clickable(onClick = onClick),
    shape = RoundedCornerShape(8.dp),
    color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.45f),
    border = BorderStroke(0.8.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
  ) {
    Box(contentAlignment = Alignment.Center) {
      Icon(
        painter =
          painterResource(
            if (isNext) R.drawable.ic_chevron_right else R.drawable.ic_chevron_left,
          ),
        contentDescription =
          stringResource(
            if (isNext) R.string.reader_next_page else R.string.reader_prev_page,
          ),
        tint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 780)
@Composable
private fun FlipBookSinglePageMidCurlPreview() {
  BookIfyTheme(themeMode = AppThemeMode.DARK) {
    val density = LocalDensity.current.density
    val renderer = remember(density) { BookPageCanvasRenderer(density) }
    val sampleHighlight =
      HighlightAnnotation(
        id = 1L,
        bookId = 1L,
        pageIndex = 10,
        color = HighlighterColor.SOLAR_YELLOW,
        geometry = HighlightGeometry.TextRects(listOf(NormalizedRect(0.14f, 0.28f, 0.82f, 0.33f))),
        selectedText = "Contoh stabilo",
        createdAtMs = 0L,
      )
    val sampleNote =
      StickyNoteAnnotation(
        id = 2L,
        bookId = 1L,
        pageIndex = 10,
        title = "Bab 2",
        body = "Ikut melengkung",
        normX = 1f,
        normY = 0.50f,
        color = StickyNoteColor.LEMON_YELLOW,
        size = StickyNoteSize.COMPACT,
        createdAtMs = 0L,
        updatedAtMs = 0L,
      )
    Canvas(modifier = Modifier.fillMaxSize().background(ReaderCanvasDark)) {
      val metrics =
        BookStageLayout.computeStageMetrics(
          viewportWidthPx = size.width,
          viewportHeightPx = size.height,
          safeInsetLeftPx = 0f,
          safeInsetTopPx = 32f * density,
          safeInsetRightPx = 0f,
          safeInsetBottomPx = 32f * density,
          pageAspectRatio = 0.707f,
          isDoubleSpread = false,
          totalPages = 120,
          currentPageIndex = 36,
          maxStackWidthPx = 11f * density,
        )
      val curl =
        PageCurlPhysics.computeCurl(
          pageWidth = metrics.pageWidthPx,
          pageHeight = metrics.pageHeightPx,
          side = CurlSide.RIGHT,
          origin = Vec2(metrics.pageWidthPx, metrics.pageHeightPx),
          rawTip = Vec2(metrics.pageWidthPx * 0.25f, metrics.pageHeightPx * 0.84f),
        )
      drawIntoCanvas { c ->
        val nc = c.nativeCanvas
        renderer.drawBookDeskShadow(nc, metrics.bookLeftPx, metrics.bookTopPx, metrics.bookWidthPx, metrics.bookHeightPx, true)
        renderer.drawBookEdgeStack(nc, metrics.bookLeftPx, metrics.bookTopPx, metrics.pageHeightPx, metrics.leftStackPx, true, PaperFilterMode.WARM_PARCHMENT)
        renderer.drawBookEdgeStack(nc, metrics.bookLeftPx + metrics.pageWidthPx, metrics.bookTopPx, metrics.pageHeightPx, metrics.rightStackPx, false, PaperFilterMode.WARM_PARCHMENT)
        nc.save()
        nc.translate(metrics.bookLeftPx, metrics.bookTopPx)
        renderer.drawTurningLeafCurl(
          canvas = nc,
          curl = curl,
          pageW = metrics.pageWidthPx,
          pageH = metrics.pageHeightPx,
          paperFilterMode = PaperFilterMode.WARM_PARCHMENT,
          frontBitmap = null,
          frontHighlights = listOf(sampleHighlight),
          frontStickyNotes = listOf(sampleNote),
          backBitmap = null,
          backHighlights = emptyList(),
          backStickyNotes = emptyList(),
          useRealBackPage = false,
          underPageBitmap = null,
          underHighlights = emptyList(),
          underStickyNotes = emptyList(),
          hasUnderPage = true,
          showAnnotations = true,
          isDoubleSpread = false,
        )
        nc.restore()
      }
    }
  }
}
