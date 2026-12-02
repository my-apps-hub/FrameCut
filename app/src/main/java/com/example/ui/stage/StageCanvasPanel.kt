package com.example.ui.stage

import android.graphics.BlurMaskFilter
import android.graphics.Color as AndroidColor
import android.graphics.Paint as AndroidPaint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitScreen
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.EvaluatedLayerState
import com.example.engine.GuideOrientation
import com.example.engine.LayerCompositor
import com.example.engine.Matrix2D
import com.example.engine.OffscreenEffectsEngine
import com.example.engine.SnappingEngine
import com.example.engine.SpatialPathEngine
import com.example.engine.TransformEngine
import com.example.model.AnimatableProperty
import com.example.model.LayerType
import com.example.model.MaskMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StageTool
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private enum class GizmoDragMode {
    NONE,
    PAN,
    MOVE_LAYER,
    SCALE_LAYER,
    ROTATE_LAYER,
    MOVE_PIVOT,
    DRAG_SPATIAL_TANGENT,
    MASK_MOVE,
    MASK_RESIZE,
    MASK_ROTATE
}

private data class ViewportTransform(
    val scale: Float,
    val originX: Float,
    val originY: Float,
    val compW: Float,
    val compH: Float
) {
    fun compToScreen(cx: Float, cy: Float): Offset =
        Offset(originX + cx * scale, originY + cy * scale)

    fun screenToComp(sx: Float, sy: Float): Pair<Float, Float> =
        ((sx - originX) / scale) to ((sy - originY) / scale)
}

private data class TangentHandleVisual(
    val frame: Int,
    val isOut: Boolean,
    val anchorParentX: Float,
    val anchorParentY: Float,
    val handleParentX: Float,
    val handleParentY: Float,
    val isZeroStub: Boolean
)

@Composable
fun StageCanvasPanel(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    isSpaceHeld: Boolean,
    isShiftHeld: Boolean,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val hitHandleRadiusPx = with(density) { 48.dp.toPx() }
    val rotHandleOffsetPx = with(density) { 26.dp.toPx() }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }
    var dragHudText by remember { mutableStateOf<String?>(null) }

    val latestState by rememberUpdatedState(uiState)
    val latestSpace by rememberUpdatedState(isSpaceHeld)
    val latestShift by rememberUpdatedState(isShiftHeld)

    val evaluatedMap: Map<String, EvaluatedLayerState> = remember(
        uiState.project.layers,
        uiState.currentFrame,
        uiState.project.composition.fps
    ) {
        TransformEngine.evaluateAll(
            layers = uiState.project.layers,
            frame = uiState.currentFrame.toFloat(),
            fps = uiState.project.composition.fps
        )
    }
    val latestEvaluated by rememberUpdatedState(evaluatedMap)
    val activeMatteSources = remember(uiState.project.layers) { uiState.activeTrackMatteSourceIds }

    fun computeViewport(size: IntSize, state: StudioUiState): ViewportTransform {
        val compW = state.project.composition.width.toFloat()
        val compH = state.project.composition.height.toFloat()
        val vw = max(1f, size.width.toFloat())
        val vh = max(1f, size.height.toFloat())
        val pad = 36f
        val fit = min((vw - pad) / compW, (vh - pad) / compH).coerceAtLeast(0.05f)
        val scale = fit * state.stageZoom
        val ox = vw * 0.5f + state.stagePanX - compW * scale * 0.5f
        val oy = vh * 0.5f + state.stagePanY - compH * scale * 0.5f
        return ViewportTransform(scale, ox, oy, compW, compH)
    }

    fun buildTangentVisuals(layer: com.example.model.MotionLayer): List<TangentHandleVisual> {
        val pathData = SpatialPathEngine.buildMotionPathData(layer) ?: return emptyList()
        val wps = pathData.waypoints
        val list = mutableListOf<TangentHandleVisual>()
        for (i in wps.indices) {
            val w = wps[i]
            if (i < wps.lastIndex) {
                val next = wps[i + 1]
                val hasOut = hypot(w.outDx, w.outDy) > 0.5f
                val hx = if (hasOut) w.x + w.outDx else w.x + (next.x - w.x) * 0.24f
                val hy = if (hasOut) w.y + w.outDy else w.y + (next.y - w.y) * 0.24f
                list.add(TangentHandleVisual(w.frame, true, w.x, w.y, hx, hy, !hasOut))
            }
            if (i > 0) {
                val prev = wps[i - 1]
                val hasIn = hypot(w.inDx, w.inDy) > 0.5f
                val hx = if (hasIn) w.x + w.inDx else w.x + (prev.x - w.x) * 0.24f
                val hy = if (hasIn) w.y + w.inDy else w.y + (prev.y - w.y) * 0.24f
                list.add(TangentHandleVisual(w.frame, false, w.x, w.y, hx, hy, !hasIn))
            }
        }
        return list
    }

    Box(
        modifier = modifier
            .background(StudioColors.BgDeep)
            .clipToBounds()
            .testTag("stage_canvas")
            .onSizeChanged { viewportSize = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val firstDown = awaitFirstDown(requireUnconsumed = false)
                    val state = latestState
                    val vp = computeViewport(viewportSize, state)
                    val evals = latestEvaluated
                    val downScreen = firstDown.position
                    val (downCompX, downCompY) = vp.screenToComp(downScreen.x, downScreen.y)

                    var dragMode = GizmoDragMode.NONE
                    var activeLayerId = state.selectedLayerId

                    // Captured drag state
                    var startScaleX = 100f
                    var startScaleY = 100f
                    var startRotDeg = 0f
                    var startAngleFromPivot = 0f
                    var startDistFromPivot = 1f
                    var startLocalVecX = 1f
                    var startLocalVecY = 1f
                    var pivotWorldX = 0f
                    var pivotWorldY = 0f
                    var lastScreen = downScreen

                    // Spatial tangent drag state
                    var dragTangentFrame = 0
                    var dragTangentIsOut = true
                    var dragTangentAnchorX = 0f
                    var dragTangentAnchorY = 0f

                    // Mask drag state
                    var maskStartRot = 0f
                    var maskCenterWorldX = 0f
                    var maskCenterWorldY = 0f
                    var maskStartAngle = 0f

                    // Generous 48dp invisible hit-target radius for finger & stylus ergonomics
                    val hitHandleRadius = hitHandleRadiusPx

                    if (latestSpace || state.activeTool == StageTool.PAN) {
                        dragMode = GizmoDragMode.PAN
                    } else {
                        val selLayer = state.selectedLayer
                        val selEval = selLayer?.let { evals[it.id] }

                        // 1. Mask Edit Mode handles (when tool == MASK and layer has BOX_WIPE)
                        if (state.activeTool == StageTool.MASK && selLayer != null && selEval != null &&
                            selLayer.mask.mode == MaskMode.BOX_WIPE && !selLayer.locked
                        ) {
                            val maskToWorld = selEval.parentToWorld *
                                Matrix2D.translate(selEval.maskX, selEval.maskY) *
                                Matrix2D.rotateDeg(selEval.maskRotation)
                            val mhw = selEval.maskWidth * 0.5f
                            val mhh = selEval.maskHeight * 0.5f
                            val mCornersScreen = listOf(
                                maskToWorld.mapPoint(-mhw, -mhh),
                                maskToWorld.mapPoint(mhw, -mhh),
                                maskToWorld.mapPoint(mhw, mhh),
                                maskToWorld.mapPoint(-mhw, mhh)
                            ).map { (cx, cy) -> vp.compToScreen(cx, cy) }

                            val topMid = Offset(
                                (mCornersScreen[0].x + mCornersScreen[1].x) * 0.5f,
                                (mCornersScreen[0].y + mCornersScreen[1].y) * 0.5f
                            )
                            val rdx = mCornersScreen[1].x - mCornersScreen[0].x
                            val rdy = mCornersScreen[1].y - mCornersScreen[0].y
                            val elen = max(1f, hypot(rdx, rdy))
                            val rotHandleScreen = Offset(
                                topMid.x + (rdy / elen) * rotHandleOffsetPx,
                                topMid.y + (-rdx / elen) * rotHandleOffsetPx
                            )
                            val (mcwx, mcwy) = maskToWorld.mapPoint(0f, 0f)
                            maskCenterWorldX = mcwx
                            maskCenterWorldY = mcwy

                            val distMaskRot = hypot(downScreen.x - rotHandleScreen.x, downScreen.y - rotHandleScreen.y)
                            val minCornerDist = mCornersScreen.minOfOrNull { c ->
                                hypot(downScreen.x - c.x, downScreen.y - c.y)
                            } ?: Float.MAX_VALUE

                            when {
                                distMaskRot <= hitHandleRadius && distMaskRot <= minCornerDist -> {
                                    dragMode = GizmoDragMode.MASK_ROTATE
                                    activeLayerId = selLayer.id
                                    maskStartRot = selEval.maskRotation
                                    maskStartAngle = atan2(
                                        (downCompY - maskCenterWorldY).toDouble(),
                                        (downCompX - maskCenterWorldX).toDouble()
                                    ).toFloat()
                                }
                                minCornerDist <= hitHandleRadius -> {
                                    dragMode = GizmoDragMode.MASK_RESIZE
                                    activeLayerId = selLayer.id
                                }
                                else -> {
                                    dragMode = GizmoDragMode.MASK_MOVE
                                    activeLayerId = selLayer.id
                                }
                            }
                        }

                        // 2. Spatial Bezier Motion Path Tangent Handles (closest handle within 48dp)
                        if (dragMode == GizmoDragMode.NONE && state.activeTool == StageTool.SELECT &&
                            selLayer != null && selEval != null && selLayer.visible && !selLayer.locked
                        ) {
                            val tangents = buildTangentVisuals(selLayer)
                            var bestTangent: TangentHandleVisual? = null
                            var bestDist = hitHandleRadius
                            for (th in tangents) {
                                val (hwx, hwy) = selEval.parentToWorld.mapPoint(th.handleParentX, th.handleParentY)
                                val hScreen = vp.compToScreen(hwx, hwy)
                                val d = hypot(downScreen.x - hScreen.x, downScreen.y - hScreen.y)
                                if (d <= bestDist) {
                                    bestDist = d
                                    bestTangent = th
                                }
                            }
                            if (bestTangent != null) {
                                dragMode = GizmoDragMode.DRAG_SPATIAL_TANGENT
                                activeLayerId = selLayer.id
                                dragTangentFrame = bestTangent.frame
                                dragTangentIsOut = bestTangent.isOut
                                dragTangentAnchorX = bestTangent.anchorParentX
                                dragTangentAnchorY = bestTangent.anchorParentY
                            }
                        }

                        // 3. Selected layer standard Transform / Pivot handles (48dp invisible hit radius)
                        if (dragMode == GizmoDragMode.NONE && selLayer != null && selEval != null && selLayer.visible && !selLayer.locked) {
                            val (cw, ch) = OffscreenEffectsEngine.measureLayerContentSize(context, selLayer, selEval.tracking)
                            val hw = cw * 0.5f
                            val hh = ch * 0.5f
                            val cornersScreen = listOf(
                                selEval.contentToWorld.mapPoint(-hw, -hh),
                                selEval.contentToWorld.mapPoint(hw, -hh),
                                selEval.contentToWorld.mapPoint(hw, hh),
                                selEval.contentToWorld.mapPoint(-hw, hh)
                            ).map { (cx, cy) -> vp.compToScreen(cx, cy) }

                            val topMidScreen = Offset(
                                (cornersScreen[0].x + cornersScreen[1].x) * 0.5f,
                                (cornersScreen[0].y + cornersScreen[1].y) * 0.5f
                            )
                            val rightDirX = cornersScreen[1].x - cornersScreen[0].x
                            val rightDirY = cornersScreen[1].y - cornersScreen[0].y
                            val edgeLen = max(1f, hypot(rightDirX, rightDirY))
                            val upX = rightDirY / edgeLen
                            val upY = -rightDirX / edgeLen
                            val rotHandleScreen = Offset(
                                topMidScreen.x + upX * rotHandleOffsetPx,
                                topMidScreen.y + upY * rotHandleOffsetPx
                            )

                            val (pwx, pwy) = selEval.pivotToWorld.mapPoint(0f, 0f)
                            pivotWorldX = pwx
                            pivotWorldY = pwy
                            if (state.activeTool == StageTool.PIVOT) {
                                dragMode = GizmoDragMode.MOVE_PIVOT
                                activeLayerId = selLayer.id
                            } else {
                                val distRot = hypot(downScreen.x - rotHandleScreen.x, downScreen.y - rotHandleScreen.y)
                                val minCornerDist = cornersScreen.minOfOrNull { corner ->
                                    hypot(downScreen.x - corner.x, downScreen.y - corner.y)
                                } ?: Float.MAX_VALUE

                                when {
                                    distRot <= hitHandleRadius && distRot <= minCornerDist -> {
                                        dragMode = GizmoDragMode.ROTATE_LAYER
                                        activeLayerId = selLayer.id
                                        startRotDeg = selEval.localRotation
                                        startAngleFromPivot = atan2(
                                            (downCompY - pivotWorldY).toDouble(),
                                            (downCompX - pivotWorldX).toDouble()
                                        ).toFloat()
                                    }
                                    minCornerDist <= hitHandleRadius -> {
                                        dragMode = GizmoDragMode.SCALE_LAYER
                                        activeLayerId = selLayer.id
                                        startScaleX = selEval.localScaleX
                                        startScaleY = selEval.localScaleY
                                        startDistFromPivot = max(12f, hypot(downCompX - pivotWorldX, downCompY - pivotWorldY))
                                        val inv = selEval.pivotToWorld.invert()
                                        val (lx, ly) = inv?.mapPoint(downCompX, downCompY) ?: (1f to 1f)
                                        startLocalVecX = if (abs(lx) < 8f) 8f else lx
                                        startLocalVecY = if (abs(ly) < 8f) 8f else ly
                                    }
                                }
                            }
                        }

                        // 4. Hit-test layers top-to-bottom (excluding hidden matte sources)
                        if (dragMode == GizmoDragMode.NONE) {
                            val matteSources = state.activeTrackMatteSourceIds
                            val topToBottom = state.project.layers.asReversed()
                            var hitLayerId: String? = null
                            for (layer in topToBottom) {
                                if (!layer.visible || layer.id in matteSources) continue
                                val ev = evals[layer.id] ?: continue
                                val inv = ev.contentToWorld.invert() ?: continue
                                val (lx, ly) = inv.mapPoint(downCompX, downCompY)
                                val (cw, ch) = OffscreenEffectsEngine.measureLayerContentSize(context, layer, ev.tracking)
                                val padHit = 16f / max(0.2f, vp.scale)
                                if (abs(lx) <= cw * 0.5f + padHit && abs(ly) <= ch * 0.5f + padHit) {
                                    hitLayerId = layer.id
                                    break
                                }
                            }

                            if (hitLayerId != null) {
                                viewModel.selectLayer(hitLayerId)
                                val hitLayer = state.project.layers.firstOrNull { it.id == hitLayerId }
                                if (hitLayer != null && !hitLayer.locked) {
                                    activeLayerId = hitLayerId
                                    dragMode = if (state.activeTool == StageTool.PIVOT) {
                                        GizmoDragMode.MOVE_PIVOT
                                    } else {
                                        GizmoDragMode.MOVE_LAYER
                                    }
                                }
                            } else {
                                viewModel.selectLayer(null)
                                dragMode = GizmoDragMode.PAN
                            }
                        }
                    }

                    var multiTouchActive = false
                    var dragStarted = false

                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break

                        if (pressed.size >= 2) {
                            multiTouchActive = true
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = true)
                            val curState = latestState
                            if (abs(zoomChange - 1f) > 0.0015f || panChange != Offset.Zero) {
                                val oldZoom = curState.stageZoom
                                val newZoom = (oldZoom * zoomChange).coerceIn(0.25f, 4f)
                                val appliedRatio = newZoom / oldZoom.coerceAtLeast(0.01f)
                                val vwHalf = viewportSize.width * 0.5f
                                val vhHalf = viewportSize.height * 0.5f
                                // Anchor zoom smoothly around the 2-finger centroid while panning
                                val cxOffset = centroid.x - vwHalf
                                val cyOffset = centroid.y - vhHalf
                                val nextPanX = cxOffset - (cxOffset - curState.stagePanX) * appliedRatio + panChange.x
                                val nextPanY = cyOffset - (cyOffset - curState.stagePanY) * appliedRatio + panChange.y
                                viewModel.setStageZoomAndPan(
                                    zoom = newZoom,
                                    panX = nextPanX,
                                    panY = nextPanY
                                )
                            }
                            pressed.forEach { it.consume() }
                            continue
                        }

                        if (multiTouchActive) continue

                        val change = pressed.first()
                        val curScreen = change.position
                        val screenDelta = curScreen - lastScreen
                        if (screenDelta == Offset.Zero) continue
                        lastScreen = curScreen
                        change.consume()

                        if (!dragStarted && dragMode != GizmoDragMode.PAN) {
                            viewModel.beginContinuousEdit()
                            dragStarted = true
                        }

                        val curState = latestState
                        val curVp = computeViewport(viewportSize, curState)
                        val curEvals = latestEvaluated

                        when (dragMode) {
                            GizmoDragMode.PAN -> {
                                viewModel.panStageBy(screenDelta.x, screenDelta.y)
                            }
                            GizmoDragMode.DRAG_SPATIAL_TANGENT -> {
                                val layerId = activeLayerId ?: continue
                                val ev = curEvals[layerId] ?: continue
                                val (curCompX, curCompY) = curVp.screenToComp(curScreen.x, curScreen.y)
                                val invParent = ev.parentToWorld.invert() ?: Matrix2D.IDENTITY
                                val (parentPtX, parentPtY) = invParent.mapPoint(curCompX, curCompY)
                                val dx = parentPtX - dragTangentAnchorX
                                val dy = parentPtY - dragTangentAnchorY
                                viewModel.updateSpatialTangent(
                                    layerId = layerId,
                                    frame = dragTangentFrame,
                                    isOutHandle = dragTangentIsOut,
                                    dx = dx,
                                    dy = dy,
                                    recordUndo = false
                                )
                                val tag = if (dragTangentIsOut) "OUT" else "IN"
                                dragHudText = String.format(Locale.US, "PATH %s  (%+.0f, %+.0f)", tag, dx, dy)
                            }
                            GizmoDragMode.MASK_MOVE -> {
                                val layerId = activeLayerId ?: continue
                                val ev = curEvals[layerId] ?: continue
                                val worldDx = screenDelta.x / curVp.scale
                                val worldDy = screenDelta.y / curVp.scale
                                val invParent = ev.parentToWorld.invert() ?: Matrix2D.IDENTITY
                                val (ldx, ldy) = invParent.mapVector(worldDx, worldDy)
                                val nextMx = ev.maskX + ldx
                                val nextMy = ev.maskY + ldy
                                viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.MASK_X, nextMx, recordUndo = false)
                                viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.MASK_Y, nextMy, recordUndo = false)
                                dragHudText = String.format(Locale.US, "MASK POS  X: %.0f  Y: %.0f", nextMx, nextMy)
                            }
                            GizmoDragMode.MASK_RESIZE -> {
                                val layerId = activeLayerId ?: continue
                                val ev = curEvals[layerId] ?: continue
                                val (curCompX, curCompY) = curVp.screenToComp(curScreen.x, curScreen.y)
                                val maskToWorld = ev.parentToWorld *
                                    Matrix2D.translate(ev.maskX, ev.maskY) *
                                    Matrix2D.rotateDeg(ev.maskRotation)
                                val invMask = maskToWorld.invert() ?: Matrix2D.IDENTITY
                                val (lx, ly) = invMask.mapPoint(curCompX, curCompY)
                                val newW = (abs(lx) * 2f).coerceIn(16f, 2200f)
                                val newH = (abs(ly) * 2f).coerceIn(16f, 2200f)
                                viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.MASK_WIDTH, newW, recordUndo = false)
                                viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.MASK_HEIGHT, newH, recordUndo = false)
                                dragHudText = String.format(Locale.US, "MASK SIZE  %.0f × %.0f", newW, newH)
                            }
                            GizmoDragMode.MASK_ROTATE -> {
                                val layerId = activeLayerId ?: continue
                                val (curCompX, curCompY) = curVp.screenToComp(curScreen.x, curScreen.y)
                                val curAngle = atan2(
                                    (curCompY - maskCenterWorldY).toDouble(),
                                    (curCompX - maskCenterWorldX).toDouble()
                                ).toFloat()
                                val deltaDeg = ((curAngle - maskStartAngle) * 180.0 / PI).toFloat()
                                val rawRot = maskStartRot + deltaDeg
                                val finalRot = if (latestShift) (kotlin.math.round(rawRot / 15f) * 15f) else rawRot
                                viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.MASK_ROTATION, finalRot, recordUndo = false)
                                dragHudText = String.format(Locale.US, "MASK ROT  %+.1f°", finalRot)
                            }
                            GizmoDragMode.MOVE_LAYER -> {
                                val layerId = activeLayerId ?: continue
                                val ev = curEvals[layerId] ?: continue
                                var worldDx = screenDelta.x / curVp.scale
                                var worldDy = screenDelta.y / curVp.scale

                                if (curState.snappingEnabled) {
                                    val (cw, ch) = OffscreenEffectsEngine.measureLayerContentSize(context, ev.layer, ev.tracking)
                                    val curBox = TransformEngine.computeWorldAabb(cw * 0.5f, ch * 0.5f, ev.contentToWorld)
                                    val proposedBox = curBox.copy(
                                        left = curBox.left + worldDx,
                                        right = curBox.right + worldDx,
                                        top = curBox.top + worldDy,
                                        bottom = curBox.bottom + worldDy
                                    )
                                    val otherBoxes = curState.project.layers
                                        .filter { it.visible && it.id != layerId && it.id !in curState.activeTrackMatteSourceIds }
                                        .mapNotNull { other ->
                                            val oEv = curEvals[other.id] ?: return@mapNotNull null
                                            val (ow, oh) = OffscreenEffectsEngine.measureLayerContentSize(context, other, oEv.tracking)
                                            TransformEngine.computeWorldAabb(ow * 0.5f, oh * 0.5f, oEv.contentToWorld)
                                        }
                                    val snapThreshold = (10f / curVp.scale).coerceIn(6f, 22f)
                                    val snap = SnappingEngine.computeSnap(
                                        draggedBounds = proposedBox,
                                        otherLayerBounds = otherBoxes,
                                        compWidth = curVp.compW,
                                        compHeight = curVp.compH,
                                        threshold = snapThreshold
                                    )
                                    worldDx += snap.deltaX
                                    worldDy += snap.deltaY
                                    viewModel.setActiveSnapGuides(snap.guides)
                                }

                                viewModel.applyWorldDeltaToLayer(layerId, worldDx, worldDy, recordUndo = false)
                                val updatedEval = latestEvaluated[layerId] ?: ev
                                dragHudText = String.format(
                                    Locale.US,
                                    "POS  X: %.1f  Y: %.1f",
                                    updatedEval.localX + worldDx,
                                    updatedEval.localY + worldDy
                                )
                            }
                            GizmoDragMode.SCALE_LAYER -> {
                                val layerId = activeLayerId ?: continue
                                val (curCompX, curCompY) = curVp.screenToComp(curScreen.x, curScreen.y)
                                val uniform = curState.uniformScaleLock || latestShift
                                if (uniform) {
                                    val curDist = max(8f, hypot(curCompX - pivotWorldX, curCompY - pivotWorldY))
                                    val ratio = curDist / startDistFromPivot
                                    val nextSx = (startScaleX * ratio).coerceIn(5f, 800f)
                                    val nextSy = (startScaleY * ratio).coerceIn(5f, 800f)
                                    viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.SCALE_X, nextSx, recordUndo = false)
                                    viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.SCALE_Y, nextSy, recordUndo = false)
                                    dragHudText = String.format(Locale.US, "SCALE (LOCK)  %.0f%% × %.0f%%", nextSx, nextSy)
                                } else {
                                    val ev = curEvals[layerId] ?: continue
                                    val inv = ev.pivotToWorld.invert()
                                    val (lx, ly) = inv?.mapPoint(curCompX, curCompY) ?: (startLocalVecX to startLocalVecY)
                                    val rx = (abs(lx) / abs(startLocalVecX)).coerceIn(0.05f, 8f)
                                    val ry = (abs(ly) / abs(startLocalVecY)).coerceIn(0.05f, 8f)
                                    val nextSx = (startScaleX * rx).coerceIn(5f, 800f)
                                    val nextSy = (startScaleY * ry).coerceIn(5f, 800f)
                                    viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.SCALE_X, nextSx, recordUndo = false)
                                    viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.SCALE_Y, nextSy, recordUndo = false)
                                    dragHudText = String.format(Locale.US, "SCALE  %.0f%% × %.0f%%", nextSx, nextSy)
                                }
                            }
                            GizmoDragMode.ROTATE_LAYER -> {
                                val layerId = activeLayerId ?: continue
                                val (curCompX, curCompY) = curVp.screenToComp(curScreen.x, curScreen.y)
                                val curAngle = atan2(
                                    (curCompY - pivotWorldY).toDouble(),
                                    (curCompX - pivotWorldX).toDouble()
                                ).toFloat()
                                val deltaDeg = ((curAngle - startAngleFromPivot) * 180.0 / PI).toFloat()
                                val rawRot = startRotDeg + deltaDeg
                                val finalRot = if (latestShift) (kotlin.math.round(rawRot / 15f) * 15f) else rawRot
                                viewModel.setPropertyValueAtCurrentFrame(layerId, AnimatableProperty.ROTATION, finalRot, recordUndo = false)
                                dragHudText = String.format(Locale.US, "ROT  %+.1f°", finalRot)
                            }
                            GizmoDragMode.MOVE_PIVOT -> {
                                val layerId = activeLayerId ?: continue
                                val ev = curEvals[layerId] ?: continue
                                val worldDx = screenDelta.x / curVp.scale
                                val worldDy = screenDelta.y / curVp.scale
                                val invContent = ev.contentToWorld.invert()
                                val (localAnchorDx, localAnchorDy) = invContent?.mapVector(worldDx, worldDy) ?: (worldDx to worldDy)
                                viewModel.moveAnchorZeroJump(layerId, localAnchorDx, localAnchorDy, recordUndo = false)
                                dragHudText = String.format(
                                    Locale.US,
                                    "PIVOT  X: %.1f  Y: %.1f",
                                    ev.anchorX + localAnchorDx,
                                    ev.anchorY + localAnchorDy
                                )
                            }
                            GizmoDragMode.NONE -> Unit
                        }
                    }

                    if (dragStarted) {
                        viewModel.endContinuousEdit()
                    }
                    dragHudText = null
                }
            }
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val vp = computeViewport(IntSize(size.width.toInt(), size.height.toInt()), uiState)
            val compRectTopLeft = Offset(vp.originX, vp.originY)
            val compRectSize = Size(vp.compW * vp.scale, vp.compH * vp.scale)
            val compRectF = RectF(
                vp.originX,
                vp.originY,
                vp.originX + compRectSize.width,
                vp.originY + compRectSize.height
            )
            val layersById = uiState.project.layers.associateBy { it.id }

            // 1. Composition Background + Layers (with Offscreen saveLayer Mask / Track Matte compositing)
            drawIntoCanvas { composeCanvas ->
                val native = composeCanvas.nativeCanvas
                native.save()
                native.clipRect(compRectF)

                if (uiState.showCheckerboard) {
                    val cell = 14.dp.toPx()
                    val lightPaint = AndroidPaint().apply { color = AndroidColor.parseColor("#252932") }
                    val darkPaint = AndroidPaint().apply { color = AndroidColor.parseColor("#181B22") }
                    var y = vp.originY
                    var row = 0
                    while (y < vp.originY + compRectSize.height) {
                        var x = vp.originX
                        var col = row % 2
                        while (x < vp.originX + compRectSize.width) {
                            native.drawRect(x, y, x + cell, y + cell, if (col % 2 == 0) lightPaint else darkPaint)
                            x += cell
                            col++
                        }
                        y += cell
                        row++
                    }
                } else {
                    val bgPaint = AndroidPaint().apply {
                        color = OffscreenEffectsEngine.parseColorSafe(
                            uiState.project.composition.backgroundColorHex,
                            AndroidColor.parseColor("#101217")
                        )
                    }
                    native.drawRect(compRectF, bgPaint)
                }

                // 2. Render Layers Bottom-to-Top via shared LayerCompositor
                // (Blend Modes, Glow, Trim Paths, Echo Trails, Deterministic Shake, Masks & Track Mattes)
                LayerCompositor.renderCompositionLayers(
                    context = context,
                    canvas = native,
                    project = uiState.project,
                    compFrame = uiState.currentFrame.toFloat(),
                    boundsRect = compRectF,
                    preEvaluatedMap = evaluatedMap
                ) { targetCanvas ->
                    targetCanvas.translate(vp.originX, vp.originY)
                    targetCanvas.scale(vp.scale, vp.scale)
                }
                native.restore()
            }

            // 3. Composition Border Hairline
            drawRect(
                color = StudioColors.BorderStrong,
                topLeft = compRectTopLeft,
                size = compRectSize,
                style = Stroke(width = 1.dp.toPx())
            )

            // 4. Null / Camera Controller Wireframes
            for (layer in uiState.project.layers) {
                if (!layer.visible || layer.type != LayerType.NULL) continue
                val ev = evaluatedMap[layer.id] ?: continue
                val isSel = layer.id == uiState.selectedLayerId
                val color = if (isSel) StudioColors.AccentAmber else StudioColors.AccentCyan.copy(alpha = 0.55f)
                val hw = 36f
                val corners = listOf(
                    ev.contentToWorld.mapPoint(-hw, -hw),
                    ev.contentToWorld.mapPoint(hw, -hw),
                    ev.contentToWorld.mapPoint(hw, hw),
                    ev.contentToWorld.mapPoint(-hw, hw)
                ).map { (x, y) -> vp.compToScreen(x, y) }

                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 4f))
                for (i in 0 until 4) {
                    drawLine(color, corners[i], corners[(i + 1) % 4], strokeWidth = 1.2.dp.toPx(), pathEffect = dash)
                }
                val (cx, cy) = ev.pivotToWorld.mapPoint(0f, 0f)
                val centerScr = vp.compToScreen(cx, cy)
                drawLine(color, Offset(centerScr.x - 9.dp.toPx(), centerScr.y), Offset(centerScr.x + 9.dp.toPx(), centerScr.y), 1.dp.toPx())
                drawLine(color, Offset(centerScr.x, centerScr.y - 9.dp.toPx()), Offset(centerScr.x, centerScr.y + 9.dp.toPx()), 1.dp.toPx())
            }

            // 5. Title & Action Safe Guides
            if (uiState.showSafeGuides) {
                val actionMarginX = compRectSize.width * 0.05f
                val actionMarginY = compRectSize.height * 0.05f
                drawRect(
                    color = StudioColors.AccentCyan.copy(alpha = 0.28f),
                    topLeft = Offset(vp.originX + actionMarginX, vp.originY + actionMarginY),
                    size = Size(compRectSize.width - actionMarginX * 2f, compRectSize.height - actionMarginY * 2f),
                    style = Stroke(width = 1.dp.toPx())
                )
                val titleMarginX = compRectSize.width * 0.10f
                val titleMarginY = compRectSize.height * 0.10f
                drawRect(
                    color = StudioColors.AccentAmber.copy(alpha = 0.28f),
                    topLeft = Offset(vp.originX + titleMarginX, vp.originY + titleMarginY),
                    size = Size(compRectSize.width - titleMarginX * 2f, compRectSize.height - titleMarginY * 2f),
                    style = Stroke(
                        width = 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f))
                    )
                )
                val midX = vp.originX + compRectSize.width * 0.5f
                val midY = vp.originY + compRectSize.height * 0.5f
                val crossLen = 10.dp.toPx()
                drawLine(StudioColors.TextMuted.copy(alpha = 0.45f), Offset(midX - crossLen, midY), Offset(midX + crossLen, midY), 1.dp.toPx())
                drawLine(StudioColors.TextMuted.copy(alpha = 0.45f), Offset(midX, midY - crossLen), Offset(midX, midY + crossLen), 1.dp.toPx())
            }

            // 6. Smart Snapping Alignment Guide Lines
            for (guide in uiState.activeSnapGuides) {
                val guideColor = if (guide.isCanvasCenter) StudioColors.AccentAmber else StudioColors.AccentCyan
                if (guide.orientation == GuideOrientation.VERTICAL) {
                    val sx = vp.compToScreen(guide.position, 0f).x
                    drawLine(guideColor, Offset(sx, vp.originY), Offset(sx, vp.originY + compRectSize.height), 1.2.dp.toPx())
                } else {
                    val sy = vp.compToScreen(0f, guide.position).y
                    drawLine(guideColor, Offset(vp.originX, sy), Offset(vp.originX + compRectSize.width, sy), 1.2.dp.toPx())
                }
            }

            // 7. Selected Layer Overlays: Spatial Motion Path + Mask Box Gizmo + Transform Gizmo
            val selLayer = uiState.selectedLayer
            val selEval = selLayer?.let { evaluatedMap[it.id] }
            if (selLayer != null && selEval != null && selLayer.visible) {

                // 7A. Curved Spatial Motion Path with Frame-Spaced Speed Dots & Draggable Bezier Tangents
                val motionPath = SpatialPathEngine.buildMotionPathData(selLayer)
                if (motionPath != null) {
                    for (polyline in motionPath.curvePolylines) {
                        if (polyline.size < 2) continue
                        val composePath = Path()
                        polyline.forEachIndexed { idx, (px, py) ->
                            val (wx, wy) = selEval.parentToWorld.mapPoint(px, py)
                            val scr = vp.compToScreen(wx, wy)
                            if (idx == 0) composePath.moveTo(scr.x, scr.y) else composePath.lineTo(scr.x, scr.y)
                        }
                        drawPath(
                            path = composePath,
                            color = StudioColors.AccentAmber.copy(alpha = 0.65f),
                            style = Stroke(width = 1.4.dp.toPx())
                        )
                    }

                    // Frame-spaced speed dots (dense = slow, wide = fast!)
                    for ((dx, dy) in motionPath.frameSpeedDots) {
                        val (wx, wy) = selEval.parentToWorld.mapPoint(dx, dy)
                        val scr = vp.compToScreen(wx, wy)
                        drawCircle(
                            color = StudioColors.TextPrimary.copy(alpha = 0.8f),
                            radius = 2.dp.toPx(),
                            center = scr
                        )
                    }

                    // Keyframe waypoints
                    val rWp = 4.dp.toPx()
                    for (wp in motionPath.waypoints) {
                        val (wx, wy) = selEval.parentToWorld.mapPoint(wp.x, wp.y)
                        val scr = vp.compToScreen(wx, wy)
                        drawRect(
                            color = StudioColors.BgDeep,
                            topLeft = Offset(scr.x - rWp, scr.y - rWp),
                            size = Size(rWp * 2f, rWp * 2f)
                        )
                        drawRect(
                            color = StudioColors.AccentAmber,
                            topLeft = Offset(scr.x - rWp, scr.y - rWp),
                            size = Size(rWp * 2f, rWp * 2f),
                            style = Stroke(1.4.dp.toPx())
                        )
                    }

                    // Draggable spatial Bezier tangent handles
                    if (!selLayer.locked && uiState.activeTool == StageTool.SELECT) {
                        val tangents = buildTangentVisuals(selLayer)
                        for (th in tangents) {
                            val (awx, awy) = selEval.parentToWorld.mapPoint(th.anchorParentX, th.anchorParentY)
                            val (hwx, hwy) = selEval.parentToWorld.mapPoint(th.handleParentX, th.handleParentY)
                            val aScr = vp.compToScreen(awx, awy)
                            val hScr = vp.compToScreen(hwx, hwy)
                            val alpha = if (th.isZeroStub) 0.42f else 0.95f
                            drawLine(
                                color = StudioColors.AccentCyan.copy(alpha = alpha * 0.75f),
                                start = aScr,
                                end = hScr,
                                strokeWidth = 1.1.dp.toPx(),
                                pathEffect = if (th.isZeroStub) PathEffect.dashPathEffect(floatArrayOf(4f, 4f)) else null
                            )
                            drawCircle(
                                color = if (th.isZeroStub) StudioColors.BgDeep else StudioColors.AccentCyan,
                                radius = if (th.isZeroStub) 4.dp.toPx() else 5.dp.toPx(),
                                center = hScr
                            )
                            drawCircle(
                                color = StudioColors.AccentCyan.copy(alpha = alpha),
                                radius = if (th.isZeroStub) 4.dp.toPx() else 5.dp.toPx(),
                                center = hScr,
                                style = Stroke(1.5.dp.toPx())
                            )
                        }
                    }
                }

                // 7B. Mask Box Dashed Outline + Interactive Handles
                if (selLayer.mask.mode == MaskMode.BOX_WIPE) {
                    val isMaskEdit = uiState.activeTool == StageTool.MASK
                    val maskToWorld = selEval.parentToWorld *
                        Matrix2D.translate(selEval.maskX, selEval.maskY) *
                        Matrix2D.rotateDeg(selEval.maskRotation)
                    val mhw = selEval.maskWidth * 0.5f
                    val mhh = selEval.maskHeight * 0.5f
                    val mCorners = listOf(
                        maskToWorld.mapPoint(-mhw, -mhh),
                        maskToWorld.mapPoint(mhw, -mhh),
                        maskToWorld.mapPoint(mhw, mhh),
                        maskToWorld.mapPoint(-mhw, mhh)
                    ).map { (cx, cy) -> vp.compToScreen(cx, cy) }

                    val maskStrokeColor = if (isMaskEdit) StudioColors.AccentCyan else StudioColors.AccentCyan.copy(alpha = 0.55f)
                    val maskDash = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
                    val maskPoly = Path().apply {
                        moveTo(mCorners[0].x, mCorners[0].y)
                        lineTo(mCorners[1].x, mCorners[1].y)
                        lineTo(mCorners[2].x, mCorners[2].y)
                        lineTo(mCorners[3].x, mCorners[3].y)
                        close()
                    }
                    if (isMaskEdit) {
                        drawPath(maskPoly, color = StudioColors.AccentCyan.copy(alpha = 0.08f))
                    }
                    drawPath(
                        path = maskPoly,
                        color = maskStrokeColor,
                        style = Stroke(width = if (isMaskEdit) 1.8.dp.toPx() else 1.2.dp.toPx(), pathEffect = maskDash)
                    )

                    if (isMaskEdit && !selLayer.locked) {
                        val hHalf = 5.dp.toPx()
                        for (c in mCorners) {
                            drawRect(StudioColors.BgDeep, Offset(c.x - hHalf, c.y - hHalf), Size(hHalf * 2f, hHalf * 2f))
                            drawRect(StudioColors.AccentCyan, Offset(c.x - hHalf, c.y - hHalf), Size(hHalf * 2f, hHalf * 2f), style = Stroke(1.6.dp.toPx()))
                        }
                        val topMid = Offset((mCorners[0].x + mCorners[1].x) * 0.5f, (mCorners[0].y + mCorners[1].y) * 0.5f)
                        val rdx = mCorners[1].x - mCorners[0].x
                        val rdy = mCorners[1].y - mCorners[0].y
                        val elen = max(1f, hypot(rdx, rdy))
                        val mRotHandle = Offset(topMid.x + (rdy / elen) * 26.dp.toPx(), topMid.y + (-rdx / elen) * 26.dp.toPx())
                        drawLine(StudioColors.AccentCyan, topMid, mRotHandle, 1.3.dp.toPx())
                        drawCircle(StudioColors.BgDeep, 5.5.dp.toPx(), mRotHandle)
                        drawCircle(StudioColors.AccentCyan, 5.5.dp.toPx(), mRotHandle, style = Stroke(1.7.dp.toPx()))
                    }
                }

                // 7C. Direct On-Canvas Layer Transform Gizmo
                val (cw, ch) = OffscreenEffectsEngine.measureLayerContentSize(context, selLayer, selEval.tracking)
                val hw = cw * 0.5f
                val hh = ch * 0.5f
                val cornersScreen = listOf(
                    selEval.contentToWorld.mapPoint(-hw, -hh),
                    selEval.contentToWorld.mapPoint(hw, -hh),
                    selEval.contentToWorld.mapPoint(hw, hh),
                    selEval.contentToWorld.mapPoint(-hw, hh)
                ).map { (cx, cy) -> vp.compToScreen(cx, cy) }

                val boxColor = when {
                    selLayer.locked -> StudioColors.TextMuted
                    uiState.activeTool == StageTool.MASK -> StudioColors.AccentAmber.copy(alpha = 0.35f)
                    else -> StudioColors.AccentAmber
                }
                for (i in 0 until 4) {
                    drawLine(boxColor, cornersScreen[i], cornersScreen[(i + 1) % 4], strokeWidth = 1.3.dp.toPx())
                }

                // Slice cut line indicator if Slice effect enabled
                if (selLayer.sliceEffect.enabled && selLayer.type != LayerType.NULL) {
                    val rad = selLayer.sliceEffect.cutAngleDeg * PI / 180.0
                    val tx = cos(rad).toFloat()
                    val ty = sin(rad).toFloat()
                    val nx = -ty
                    val ny = tx
                    val cutLen = max(cw, ch) * 0.72f
                    val ox = nx * selLayer.sliceEffect.cutOffset
                    val oy = ny * selLayer.sliceEffect.cutOffset
                    val (s1x, s1y) = selEval.contentToWorld.mapPoint(ox - tx * cutLen, oy - ty * cutLen)
                    val (s2x, s2y) = selEval.contentToWorld.mapPoint(ox + tx * cutLen, oy + ty * cutLen)
                    drawLine(
                        color = StudioColors.AccentCyan.copy(alpha = 0.8f),
                        start = vp.compToScreen(s1x, s1y),
                        end = vp.compToScreen(s2x, s2y),
                        strokeWidth = 1.2.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 5f))
                    )
                }

                // Parent link dashed tether line
                if (selLayer.parentId != null) {
                    val parentEval = evaluatedMap[selLayer.parentId]
                    if (parentEval != null) {
                        val (p1x, p1y) = parentEval.pivotToWorld.mapPoint(0f, 0f)
                        val (c1x, c1y) = selEval.pivotToWorld.mapPoint(0f, 0f)
                        drawLine(
                            color = StudioColors.AccentCyan.copy(alpha = 0.45f),
                            start = vp.compToScreen(p1x, p1y),
                            end = vp.compToScreen(c1x, c1y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f))
                        )
                    }
                }

                if (!selLayer.locked && uiState.activeTool != StageTool.MASK) {
                    val handleHalf = 4.5.dp.toPx()
                    for (corner in cornersScreen) {
                        drawRect(StudioColors.BgDeep, Offset(corner.x - handleHalf, corner.y - handleHalf), Size(handleHalf * 2f, handleHalf * 2f))
                        drawRect(StudioColors.AccentAmber, Offset(corner.x - handleHalf, corner.y - handleHalf), Size(handleHalf * 2f, handleHalf * 2f), style = Stroke(1.5.dp.toPx()))
                    }

                    val topMid = Offset(
                        (cornersScreen[0].x + cornersScreen[1].x) * 0.5f,
                        (cornersScreen[0].y + cornersScreen[1].y) * 0.5f
                    )
                    val rightDx = cornersScreen[1].x - cornersScreen[0].x
                    val rightDy = cornersScreen[1].y - cornersScreen[0].y
                    val edgeLen = max(1f, hypot(rightDx, rightDy))
                    val upX = rightDy / edgeLen
                    val upY = -rightDx / edgeLen
                    val rotHandle = Offset(topMid.x + upX * 26.dp.toPx(), topMid.y + upY * 26.dp.toPx())
                    drawLine(StudioColors.AccentAmber, topMid, rotHandle, strokeWidth = 1.2.dp.toPx())
                    drawCircle(StudioColors.BgDeep, 5.5.dp.toPx(), rotHandle)
                    drawCircle(StudioColors.AccentAmber, 5.5.dp.toPx(), rotHandle, style = Stroke(1.6.dp.toPx()))
                }

                // Anchor / Pivot Crosshair Reticle
                val (pwx, pwy) = selEval.pivotToWorld.mapPoint(0f, 0f)
                val pivotScreen = vp.compToScreen(pwx, pwy)
                val isPivotMode = uiState.activeTool == StageTool.PIVOT
                val pivotColor = StudioColors.AccentCyan
                val pivotRadius = if (isPivotMode) 9.dp.toPx() else 5.dp.toPx()
                val arm = if (isPivotMode) 15.dp.toPx() else 9.dp.toPx()
                drawCircle(pivotColor.copy(alpha = if (isPivotMode) 0.25f else 0.12f), pivotRadius, pivotScreen)
                drawCircle(pivotColor, pivotRadius, pivotScreen, style = Stroke(if (isPivotMode) 2.dp.toPx() else 1.2.dp.toPx()))
                drawLine(pivotColor, Offset(pivotScreen.x - arm, pivotScreen.y), Offset(pivotScreen.x + arm, pivotScreen.y), 1.4.dp.toPx())
                drawLine(pivotColor, Offset(pivotScreen.x, pivotScreen.y - arm), Offset(pivotScreen.x, pivotScreen.y + arm), 1.4.dp.toPx())
            }
        }

        // Top-left live HUD badge
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val comp = uiState.project.composition
            Text(
                text = "${comp.aspectRatio.label}  ${comp.width}×${comp.height}  ${(uiState.stageZoom * 100).toInt()}%",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = StudioColors.TextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(3.dp))
                    .background(StudioColors.SurfacePanel.copy(alpha = 0.88f))
                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(3.dp))
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            )
            if (uiState.activeTool == StageTool.PIVOT) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "PIVOT MODE",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.AccentCyan,
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(StudioColors.AccentCyanMuted)
                        .border(1.dp, StudioColors.AccentCyan, RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            } else if (uiState.activeTool == StageTool.MASK) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "MASK EDIT MODE",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.AccentCyan,
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(StudioColors.AccentCyanMuted)
                        .border(1.dp, StudioColors.AccentCyan, RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
            if (dragHudText != null) {
                Spacer(Modifier.width(6.dp))
                Text(
                    text = dragHudText!!,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.AccentAmber,
                    modifier = Modifier
                        .clip(RoundedCornerShape(3.dp))
                        .background(StudioColors.SurfacePanel.copy(alpha = 0.94f))
                        .border(1.dp, StudioColors.AccentAmber, RoundedCornerShape(3.dp))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }
        }

        // Bottom-left subtle Zoom % & Fit-to-Screen (Shift+Z) pill
        Row(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(StudioColors.SurfacePanel.copy(alpha = 0.9f))
                .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                .clickable { viewModel.resetStageView() }
                .heightIn(min = 34.dp)
                .padding(horizontal = 8.dp, vertical = 4.dp)
                .testTag("stage_fit_to_screen"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.FitScreen,
                contentDescription = "Fit stage to screen (Shift+Z)",
                tint = if (abs(uiState.stageZoom - 1f) > 0.02f || abs(uiState.stagePanX) > 2f || abs(uiState.stagePanY) > 2f) {
                    StudioColors.AccentAmber
                } else {
                    StudioColors.TextMuted
                },
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = "${(uiState.stageZoom * 100).toInt()}% · Fit",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = StudioColors.TextSecondary
            )
        }

        // Bottom-right transient status banner
        uiState.statusMessage?.let { msg ->
            Text(
                text = msg,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = StudioColors.TextPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(StudioColors.SurfaceElevated.copy(alpha = 0.95f))
                    .border(1.dp, StudioColors.AccentAmber.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}
