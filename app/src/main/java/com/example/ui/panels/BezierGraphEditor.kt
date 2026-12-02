package com.example.ui.panels

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.BezierSolver
import com.example.model.CubicBezierEasing
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.SelectedBezierSpan
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import java.util.Locale
import kotlin.math.hypot

@Composable
fun BezierGraphEditor(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    // Collect all available spans across the selected layer (or project) for quick switching
    val availableSpans = remember(uiState.project.layers, uiState.selectedLayerId) {
        val orderedLayers = listOfNotNull(uiState.selectedLayer) +
            uiState.project.layers.filterNot { it.id == uiState.selectedLayerId }
        buildList {
            for (layer in orderedLayers) {
                for ((prop, kfs) in layer.tracks) {
                    if (kfs.size >= 2) {
                        for (i in 0 until kfs.lastIndex) {
                            add(
                                Triple(
                                    "${layer.name.take(10)} · ${prop.shortLabel} F${kfs[i].frame}→${kfs[i + 1].frame}",
                                    SelectedBezierSpan(layer.id, prop, kfs[i].id, kfs[i + 1].id),
                                    kfs[i] to kfs[i + 1]
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    val activeEntry = remember(uiState.selectedBezierSpan, availableSpans) {
        val req = uiState.selectedBezierSpan
        availableSpans.firstOrNull { (_, span, _) ->
            req != null &&
                span.layerId == req.layerId &&
                span.property == req.property &&
                span.startKeyframeId == req.startKeyframeId
        } ?: availableSpans.firstOrNull()
    }

    Column(
        modifier = modifier
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderSubtle)
            .testTag("bezier_graph_editor")
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (activeEntry == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "Add at least 2 keyframes on any property to edit its Cubic-Bezier curve.",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextMuted
                )
            }
            return
        }

        val (spanTitle, spanRef, kfPair) = activeEntry
        val (startKf, endKf) = kfPair
        val easing = startKf.easingOut
        val latestEasing by rememberUpdatedState(easing)

        // Header: Span selector chips + Cubic-Bezier readout
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                availableSpans.take(8).forEach { (label, ref, _) ->
                    val isSelected = ref == spanRef
                    ToolPillButton(
                        label = label,
                        selected = isSelected,
                        accentColor = StudioColors.AccentCyan,
                        onClick = {
                            viewModel.selectBezierSpan(ref.layerId, ref.property, ref.startKeyframeId, ref.endKeyframeId, openGraph = true)
                        }
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = String.format(
                    Locale.US,
                    "bezier(%.2f, %.2f, %.2f, %.2f)",
                    easing.x1, easing.y1, easing.x2, easing.y2
                ),
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = StudioColors.AccentAmber
            )
        }

        // Preset buttons strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            CubicBezierEasing.PRESETS.forEach { (presetName, presetEasing) ->
                val isMatch = hypot(easing.x1 - presetEasing.x1, easing.y1 - presetEasing.y1) < 0.02f &&
                    hypot(easing.x2 - presetEasing.x2, easing.y2 - presetEasing.y2) < 0.02f
                ToolPillButton(
                    label = presetName,
                    selected = isMatch,
                    accentColor = StudioColors.AccentAmber,
                    onClick = {
                        viewModel.selectBezierSpan(spanRef.layerId, spanRef.property, spanRef.startKeyframeId, spanRef.endKeyframeId, openGraph = true)
                        viewModel.updateSpanEasing(presetEasing, recordUndo = true)
                    },
                    testTagName = "bezier_preset_${presetName.lowercase().replace(" ", "_")}"
                )
            }
        }

        // Interactive 2-Handle Draggable Cubic-Bezier Canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(4.dp))
                .background(StudioColors.BgDeep)
                .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(4.dp))
                .pointerInput(spanRef) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val padX = 28f
                        val padY = 26f
                        val plotW = (size.width - padX * 2f).coerceAtLeast(1f)
                        val plotH = (size.height - padY * 2f).coerceAtLeast(1f)
                        val yMin = -0.55f
                        val yMax = 1.65f
                        val yRange = yMax - yMin

                        fun toScreen(nx: Float, ny: Float): Offset {
                            val sx = padX + nx * plotW
                            val sy = padY + (1f - (ny - yMin) / yRange) * plotH
                            return Offset(sx, sy)
                        }

                        fun fromScreen(pos: Offset): Pair<Float, Float> {
                            val nx = ((pos.x - padX) / plotW).coerceIn(0f, 1f)
                            val ny = (yMin + (1f - (pos.y - padY) / plotH) * yRange).coerceIn(-0.55f, 1.65f)
                            return nx to ny
                        }

                        val cur = latestEasing
                        val p1Screen = toScreen(cur.x1, cur.y1)
                        val p2Screen = toScreen(cur.x2, cur.y2)
                        val d1 = hypot(down.position.x - p1Screen.x, down.position.y - p1Screen.y)
                        val d2 = hypot(down.position.x - p2Screen.x, down.position.y - p2Screen.y)
                        val handleIndex = when {
                            d1 <= d2 && d1 <= 64f -> 1
                            d2 < d1 && d2 <= 64f -> 2
                            else -> if (d1 <= d2) 1 else 2
                        }

                        viewModel.selectBezierSpan(spanRef.layerId, spanRef.property, spanRef.startKeyframeId, spanRef.endKeyframeId, openGraph = true)
                        viewModel.beginContinuousEdit()

                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.pressed } ?: break
                            change.consume()
                            val (nx, ny) = fromScreen(change.position)
                            val prev = latestEasing
                            val next = if (handleIndex == 1) {
                                prev.copy(x1 = nx, y1 = ny)
                            } else {
                                prev.copy(x2 = nx, y2 = ny)
                            }
                            viewModel.updateSpanEasing(next, recordUndo = false)
                        }
                        viewModel.endContinuousEdit()
                    }
                }
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val padX = 28f
                val padY = 26f
                val plotW = (size.width - padX * 2f).coerceAtLeast(1f)
                val plotH = (size.height - padY * 2f).coerceAtLeast(1f)
                val yMin = -0.55f
                val yMax = 1.65f
                val yRange = yMax - yMin

                fun toScreen(nx: Float, ny: Float): Offset = Offset(
                    x = padX + nx * plotW,
                    y = padY + (1f - (ny - yMin) / yRange) * plotH
                )

                // Subtle 4x4 grid inside [0..1] box
                for (i in 0..4) {
                    val f = i / 4f
                    val gx = toScreen(f, 0f).x
                    drawLine(
                        StudioColors.BorderSubtle.copy(alpha = 0.65f),
                        Offset(gx, padY),
                        Offset(gx, padY + plotH),
                        1.dp.toPx()
                    )
                    val gy = toScreen(0f, f).y
                    drawLine(
                        StudioColors.BorderSubtle.copy(alpha = if (i == 0 || i == 4) 0.95f else 0.55f),
                        Offset(padX, gy),
                        Offset(padX + plotW, gy),
                        if (i == 0 || i == 4) 1.2.dp.toPx() else 0.8.dp.toPx()
                    )
                }

                // Unit square dashed guide + linear diagonal
                val p0 = toScreen(0f, 0f)
                val p3 = toScreen(1f, 1f)
                drawLine(
                    color = StudioColors.TextMuted.copy(alpha = 0.35f),
                    start = p0,
                    end = p3,
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f))
                )

                // Sampled real Cubic-Bezier curve
                val points = BezierSolver.sampleCurvePoints(easing, steps = 56)
                val path = Path()
                points.forEachIndexed { idx, (cx, cy) ->
                    val scr = toScreen(cx, cy)
                    if (idx == 0) path.moveTo(scr.x, scr.y) else path.lineTo(scr.x, scr.y)
                }
                drawPath(
                    path = path,
                    color = StudioColors.AccentAmber,
                    style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                )

                // Tangent lines & Draggable Cyan Handles
                val h1 = toScreen(easing.x1, easing.y1)
                val h2 = toScreen(easing.x2, easing.y2)
                drawLine(StudioColors.AccentCyan.copy(alpha = 0.75f), p0, h1, 1.4.dp.toPx())
                drawLine(StudioColors.AccentCyan.copy(alpha = 0.75f), p3, h2, 1.4.dp.toPx())

                // Endpoints
                drawCircle(StudioColors.TextPrimary, radius = 4.dp.toPx(), center = p0)
                drawCircle(StudioColors.TextPrimary, radius = 4.dp.toPx(), center = p3)

                // Control Handles P1, P2
                drawCircle(StudioColors.BgDeep, radius = 7.dp.toPx(), center = h1)
                drawCircle(StudioColors.AccentCyan, radius = 7.dp.toPx(), center = h1, style = Stroke(2.2.dp.toPx()))
                drawCircle(StudioColors.BgDeep, radius = 7.dp.toPx(), center = h2)
                drawCircle(StudioColors.AccentCyan, radius = 7.dp.toPx(), center = h2, style = Stroke(2.2.dp.toPx()))

                // Live Playhead Marker on the Bezier Curve if currentFrame is in span
                val spanFrames = (endKf.frame - startKf.frame).toFloat()
                if (spanFrames > 0f && uiState.currentFrame in startKf.frame..endKf.frame) {
                    val normT = ((uiState.currentFrame - startKf.frame) / spanFrames).coerceIn(0f, 1f)
                    val easedY = BezierSolver.evaluate(normT, easing)
                    val marker = toScreen(normT, easedY)
                    drawLine(
                        StudioColors.PlayheadRed.copy(alpha = 0.75f),
                        Offset(marker.x, padY),
                        Offset(marker.x, padY + plotH),
                        1.dp.toPx()
                    )
                    drawCircle(StudioColors.PlayheadRed, radius = 4.5.dp.toPx(), center = marker)
                }
            }

            // Corner label
            Text(
                text = spanTitle,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = StudioColors.TextMuted,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            )
            Text(
                text = "Drag cyan handles (supports Overshoot > 1.0)",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = StudioColors.TextMuted,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
            )
        }
    }
}
