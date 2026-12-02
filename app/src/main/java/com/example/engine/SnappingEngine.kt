package com.example.engine

import kotlin.math.abs

enum class GuideOrientation { VERTICAL, HORIZONTAL }

data class SnapGuideLine(
    val orientation: GuideOrientation,
    val position: Float,
    val isCanvasCenter: Boolean = false
)

data class SnapResult(
    val deltaX: Float,
    val deltaY: Float,
    val guides: List<SnapGuideLine>
)

object SnappingEngine {

    fun computeSnap(
        draggedBounds: RectBounds,
        otherLayerBounds: List<RectBounds>,
        compWidth: Float,
        compHeight: Float,
        threshold: Float
    ): SnapResult {
        val xTargets = mutableListOf<Pair<Float, Boolean>>().apply {
            add(0f to false)
            add((compWidth * 0.5f) to true)
            add(compWidth to false)
            for (b in otherLayerBounds) {
                add(b.left to false)
                add(b.centerX to false)
                add(b.right to false)
            }
        }
        val yTargets = mutableListOf<Pair<Float, Boolean>>().apply {
            add(0f to false)
            add((compHeight * 0.5f) to true)
            add(compHeight to false)
            for (b in otherLayerBounds) {
                add(b.top to false)
                add(b.centerY to false)
                add(b.bottom to false)
            }
        }

        val draggedXPoints = listOf(draggedBounds.centerX, draggedBounds.left, draggedBounds.right)
        val draggedYPoints = listOf(draggedBounds.centerY, draggedBounds.top, draggedBounds.bottom)

        var bestDx = 0f
        var minAbsDx = threshold + 1f
        var bestXGuide: SnapGuideLine? = null

        for (pt in draggedXPoints) {
            for ((target, isCenter) in xTargets) {
                val diff = target - pt
                val absDiff = abs(diff)
                if (absDiff <= threshold && absDiff < minAbsDx) {
                    minAbsDx = absDiff
                    bestDx = diff
                    bestXGuide = SnapGuideLine(GuideOrientation.VERTICAL, target, isCenter)
                }
            }
        }

        var bestDy = 0f
        var minAbsDy = threshold + 1f
        var bestYGuide: SnapGuideLine? = null

        for (pt in draggedYPoints) {
            for ((target, isCenter) in yTargets) {
                val diff = target - pt
                val absDiff = abs(diff)
                if (absDiff <= threshold && absDiff < minAbsDy) {
                    minAbsDy = absDiff
                    bestDy = diff
                    bestYGuide = SnapGuideLine(GuideOrientation.HORIZONTAL, target, isCenter)
                }
            }
        }

        val guides = buildList {
            bestXGuide?.let { add(it) }
            bestYGuide?.let { add(it) }
        }
        return SnapResult(deltaX = bestDx, deltaY = bestDy, guides = guides)
    }
}
