package com.example.assistant

import com.example.engine.ArabicTextEngine
import com.example.model.LayerType
import com.example.model.StudioProject
import java.util.Locale

/**
 * Builds a lightweight, strictly read-only JSON summary of the current composition for the
 * optional AI Motion Assistant. Includes ONLY layer metadata, text strings, aspect ratio,
 * FPS, duration, and beat marker timestamps. Strictly excludes audio URIs, waveform peaks,
 * and raw audio bytes.
 */
object MotionAssistantContextBuilder {

    fun buildContextJson(
        project: StudioProject,
        currentFrame: Int,
        selectedLayerId: String?
    ): String {
        val comp = project.composition
        val sb = StringBuilder(2048)
        sb.append("{")
        sb.append("\"projectName\":").append(jsonStr(project.name)).append(",")
        sb.append("\"composition\":{")
        sb.append("\"aspectRatio\":").append(jsonStr(comp.aspectRatio.label)).append(",")
        sb.append("\"width\":").append(comp.width).append(",")
        sb.append("\"height\":").append(comp.height).append(",")
        sb.append("\"fps\":").append(comp.fps).append(",")
        sb.append("\"durationFrames\":").append(comp.durationFrames).append(",")
        sb.append("\"currentFrame\":").append(currentFrame).append(",")
        sb.append("\"selectedLayerId\":").append(if (selectedLayerId != null) jsonStr(selectedLayerId) else "null")
        sb.append("},")

        // Beat markers only (frame + label) — never audio URIs or raw audio bytes
        sb.append("\"beatMarkers\":[")
        val sortedMarkers = project.markers.sortedBy { it.frame }
        sortedMarkers.forEachIndexed { idx, m ->
            if (idx > 0) sb.append(",")
            sb.append("{\"frame\":").append(m.frame)
                .append(",\"timeSec\":").append(fmt(m.frame.toFloat() / comp.fps.coerceAtLeast(1)))
                .append(",\"label\":").append(jsonStr(m.label))
                .append("}")
        }
        sb.append("],")

        sb.append("\"layers\":[")
        project.layers.forEachIndexed { idx, layer ->
            if (idx > 0) sb.append(",")
            sb.append("{")
            sb.append("\"id\":").append(jsonStr(layer.id)).append(",")
            sb.append("\"name\":").append(jsonStr(layer.name)).append(",")
            sb.append("\"type\":").append(jsonStr(layer.type.name)).append(",")
            sb.append("\"visible\":").append(layer.visible).append(",")
            sb.append("\"locked\":").append(layer.locked).append(",")
            sb.append("\"parentId\":").append(if (layer.parentId != null) jsonStr(layer.parentId) else "null").append(",")
            sb.append("\"followDelayFrames\":").append(layer.followDelayFrames).append(",")
            if (layer.type == LayerType.TEXT) {
                sb.append("\"text\":").append(jsonStr(layer.text)).append(",")
                sb.append("\"isArabicRtl\":").append(ArabicTextEngine.containsArabic(layer.text)).append(",")
                sb.append("\"font\":").append(jsonStr(layer.font.displayName)).append(",")
                sb.append("\"fontSize\":").append(fmt(layer.fontSize)).append(",")
            } else if (layer.type == LayerType.SHAPE) {
                sb.append("\"shapeKind\":").append(jsonStr(layer.shapeKind.name)).append(",")
                sb.append("\"shapeSize\":[").append(fmt(layer.shapeWidth)).append(",").append(fmt(layer.shapeHeight)).append("],")
            }
            sb.append("\"transform\":{")
                .append("\"x\":").append(fmt(layer.x)).append(",")
                .append("\"y\":").append(fmt(layer.y)).append(",")
                .append("\"anchorX\":").append(fmt(layer.anchorX)).append(",")
                .append("\"anchorY\":").append(fmt(layer.anchorY)).append(",")
                .append("\"scaleX\":").append(fmt(layer.scaleX)).append(",")
                .append("\"scaleY\":").append(fmt(layer.scaleY)).append(",")
                .append("\"rotation\":").append(fmt(layer.rotation)).append(",")
                .append("\"opacity\":").append(fmt(layer.opacity))
                .append("},")
            sb.append("\"maskMode\":").append(jsonStr(layer.mask.mode.name)).append(",")
            sb.append("\"sliceEnabled\":").append(layer.sliceEffect.enabled).append(",")
            sb.append("\"shatterEnabled\":").append(layer.shatterEffect.enabled).append(",")
            sb.append("\"animatedProperties\":[")
            layer.tracks.keys.forEachIndexed { pIdx, prop ->
                if (pIdx > 0) sb.append(",")
                sb.append(jsonStr(prop.name))
            }
            sb.append("]}")
        }
        sb.append("]}")
        return sb.toString()
    }

    private fun jsonStr(input: String): String {
        val out = StringBuilder(input.length + 2)
        out.append('"')
        for (ch in input) {
            when (ch) {
                '\\' -> out.append("\\\\")
                '"' -> out.append("\\\"")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (ch < ' ') out.append(String.format(Locale.US, "\\u%04x", ch.code)) else out.append(ch)
            }
        }
        out.append('"')
        return out.toString()
    }

    private fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)
}
