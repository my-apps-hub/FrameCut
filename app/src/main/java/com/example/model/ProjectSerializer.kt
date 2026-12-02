package com.example.model

import org.json.JSONArray
import org.json.JSONObject

object ProjectSerializer {

    fun toJson(project: StudioProject, indentSpaces: Int = 2): String {
        val root = JSONObject()
        root.put("schemaVersion", project.schemaVersion)
        root.put("name", project.name)

        val comp = JSONObject().apply {
            put("aspectRatio", project.composition.aspectRatio.name)
            put("fps", project.composition.fps)
            put("durationFrames", project.composition.durationFrames)
            put("backgroundColorHex", project.composition.backgroundColorHex)
        }
        root.put("composition", comp)

        val audioObj = JSONObject().apply {
            if (project.audioTrack.uriString != null) {
                put("uriString", project.audioTrack.uriString)
            } else {
                put("uriString", JSONObject.NULL)
            }
            put("displayName", project.audioTrack.displayName)
            put("durationMs", project.audioTrack.durationMs)
            put("volume", project.audioTrack.volume.toDouble())
            put("muted", project.audioTrack.muted)
            val peaksArr = JSONArray()
            project.audioTrack.peaks.forEach { peaksArr.put(it.toDouble()) }
            put("peaks", peaksArr)
        }
        root.put("audioTrack", audioObj)

        val markersArr = JSONArray()
        project.markers.sortedBy { it.frame }.forEach { m ->
            markersArr.put(JSONObject().apply {
                put("id", m.id)
                put("frame", m.frame)
                put("label", m.label)
                put("colorHex", m.colorHex)
            })
        }
        root.put("markers", markersArr)

        val layersArr = JSONArray()
        project.layers.forEach { layer ->
            layersArr.put(serializeLayer(layer))
        }
        root.put("layers", layersArr)
        return root.toString(indentSpaces)
    }

    fun fromJson(jsonString: String): Result<StudioProject> = runCatching {
        val root = JSONObject(jsonString)
        val schemaVersion = root.optInt("schemaVersion", 2)
        val name = root.optString("name", "Imported Composition")

        val compObj = root.optJSONObject("composition") ?: JSONObject()
        val aspectRatio = enumValueOrDefault(
            compObj.optString("aspectRatio", AspectRatioPreset.RATIO_16_9.name),
            AspectRatioPreset.RATIO_16_9
        )
        val composition = CompositionSettings(
            aspectRatio = aspectRatio,
            fps = if (compObj.optInt("fps", 30) == 60) 60 else 30,
            durationFrames = compObj.optInt("durationFrames", 150).coerceIn(15, 3600),
            backgroundColorHex = compObj.optString("backgroundColorHex", "#101217")
        )

        val audioObj = root.optJSONObject("audioTrack")
        val audioTrack = if (audioObj != null) {
            val uriStr = if (audioObj.isNull("uriString")) null else audioObj.optString("uriString").takeIf { it.isNotBlank() }
            val peaksArr = audioObj.optJSONArray("peaks")
            val peaks = buildList {
                if (peaksArr != null) {
                    for (i in 0 until peaksArr.length()) {
                        add(peaksArr.optDouble(i, 0.0).toFloat().coerceIn(0f, 1f))
                    }
                }
            }
            AudioTrackConfig(
                uriString = uriStr,
                displayName = audioObj.optString("displayName", ""),
                durationMs = audioObj.optLong("durationMs", 0L).coerceAtLeast(0L),
                volume = audioObj.optDouble("volume", 0.85).toFloat().coerceIn(0f, 1f),
                muted = audioObj.optBoolean("muted", false),
                peaks = peaks
            )
        } else {
            AudioTrackConfig()
        }

        val markersArr = root.optJSONArray("markers")
        val markers = buildList {
            if (markersArr != null) {
                for (i in 0 until markersArr.length()) {
                    val mObj = markersArr.getJSONObject(i)
                    add(
                        TimelineMarker(
                            id = mObj.optString("id", "mk_$i"),
                            frame = mObj.optInt("frame", 0).coerceAtLeast(0),
                            label = mObj.optString("label", ""),
                            colorHex = mObj.optString("colorHex", "#22D3EE")
                        )
                    )
                }
            }
        }.sortedBy { it.frame }

        val layersArr = root.optJSONArray("layers") ?: JSONArray()
        val layers = buildList {
            for (i in 0 until layersArr.length()) {
                add(deserializeLayer(layersArr.getJSONObject(i)))
            }
        }

        StudioProject(
            schemaVersion = schemaVersion,
            name = name,
            composition = composition,
            layers = layers,
            audioTrack = audioTrack,
            markers = markers
        )
    }

    private fun serializeLayer(layer: MotionLayer): JSONObject = JSONObject().apply {
        put("id", layer.id)
        put("name", layer.name)
        put("type", layer.type.name)
        put("visible", layer.visible)
        put("locked", layer.locked)
        if (layer.parentId != null) put("parentId", layer.parentId) else put("parentId", JSONObject.NULL)
        put("followDelayFrames", layer.followDelayFrames)
        put("blendMode", layer.blendMode.name)

        put("x", layer.x.toDouble())
        put("y", layer.y.toDouble())
        put("anchorX", layer.anchorX.toDouble())
        put("anchorY", layer.anchorY.toDouble())
        put("scaleX", layer.scaleX.toDouble())
        put("scaleY", layer.scaleY.toDouble())
        put("rotation", layer.rotation.toDouble())
        put("opacity", layer.opacity.toDouble())

        put("text", layer.text)
        put("font", layer.font.name)
        if (layer.customFontId != null) put("customFontId", layer.customFontId) else put("customFontId", JSONObject.NULL)
        if (layer.customFontName != null) put("customFontName", layer.customFontName) else put("customFontName", JSONObject.NULL)
        put("fontSize", layer.fontSize.toDouble())
        put("fontWeightBold", layer.fontWeightBold)
        put("textColorHex", layer.textColorHex)
        put("textDirection", layer.textDirection.name)
        put("textAlign", layer.textAlign.name)
        put("tracking", layer.tracking.toDouble())
        put("lineHeightMultiplier", layer.lineHeightMultiplier.toDouble())

        put("shapeKind", layer.shapeKind.name)
        put("shapeWidth", layer.shapeWidth.toDouble())
        put("shapeHeight", layer.shapeHeight.toDouble())
        put("fillEnabled", layer.fillEnabled)
        put("fillColorHex", layer.fillColorHex)
        put("strokeColorHex", layer.strokeColorHex)
        put("strokeWidth", layer.strokeWidth.toDouble())
        put("strokeLineCap", layer.strokeLineCap.name)
        put("cornerRadius", layer.cornerRadius.toDouble())

        put("mask", JSONObject().apply {
            put("mode", layer.mask.mode.name)
            put("invert", layer.mask.invert)
            put("x", layer.mask.x.toDouble())
            put("y", layer.mask.y.toDouble())
            put("width", layer.mask.width.toDouble())
            put("height", layer.mask.height.toDouble())
            put("rotation", layer.mask.rotation.toDouble())
            put("feather", layer.mask.feather.toDouble())
            if (layer.mask.trackMatteLayerId != null) {
                put("trackMatteLayerId", layer.mask.trackMatteLayerId)
            } else {
                put("trackMatteLayerId", JSONObject.NULL)
            }
        })

        put("sliceEffect", JSONObject().apply {
            put("enabled", layer.sliceEffect.enabled)
            put("cutAngleDeg", layer.sliceEffect.cutAngleDeg.toDouble())
            put("cutOffset", layer.sliceEffect.cutOffset.toDouble())
            put("splitDistance", layer.sliceEffect.splitDistance.toDouble())
            put("slideOffset", layer.sliceEffect.slideOffset.toDouble())
        })

        put("shatterEffect", JSONObject().apply {
            put("enabled", layer.shatterEffect.enabled)
            put("shardCount", layer.shatterEffect.shardCount)
            put("seed", layer.shatterEffect.seed)
            put("forceAngleDeg", layer.shatterEffect.forceAngleDeg.toDouble())
            put("forceStrength", layer.shatterEffect.forceStrength.toDouble())
            put("gravity", layer.shatterEffect.gravity.toDouble())
            put("rotationSpread", layer.shatterEffect.rotationSpread.toDouble())
            put("progress", layer.shatterEffect.progress.toDouble())
        })

        put("glowEffect", JSONObject().apply {
            put("enabled", layer.glowEffect.enabled)
            put("intensity", layer.glowEffect.intensity.toDouble())
            put("radius", layer.glowEffect.radius.toDouble())
            put("useLayerColor", layer.glowEffect.useLayerColor)
            put("colorHex", layer.glowEffect.colorHex)
        })

        put("trimPath", JSONObject().apply {
            put("enabled", layer.trimPath.enabled)
            put("start", layer.trimPath.start.toDouble())
            put("end", layer.trimPath.end.toDouble())
            put("offset", layer.trimPath.offset.toDouble())
        })

        put("echoEffect", JSONObject().apply {
            put("enabled", layer.echoEffect.enabled)
            put("copies", layer.echoEffect.copies)
            put("delayFrames", layer.echoEffect.delayFrames.toDouble())
            put("decay", layer.echoEffect.decay.toDouble())
            put("useTint", layer.echoEffect.useTint)
            put("tintColorHex", layer.echoEffect.tintColorHex)
        })

        put("shakeEffect", JSONObject().apply {
            put("enabled", layer.shakeEffect.enabled)
            put("amplitude", layer.shakeEffect.amplitude.toDouble())
            put("frequency", layer.shakeEffect.frequency.toDouble())
            put("rotation", layer.shakeEffect.rotation.toDouble())
            put("seed", layer.shakeEffect.seed)
        })

        val tracksObj = JSONObject()
        layer.tracks.forEach { (prop, kfs) ->
            val arr = JSONArray()
            kfs.sortedBy { it.frame }.forEach { kf ->
                arr.put(JSONObject().apply {
                    put("id", kf.id)
                    put("frame", kf.frame)
                    put("value", kf.value.toDouble())
                    put("spatialInTangent", kf.spatialInTangent.toDouble())
                    put("spatialOutTangent", kf.spatialOutTangent.toDouble())
                    put("easingOut", JSONObject().apply {
                        put("x1", kf.easingOut.x1.toDouble())
                        put("y1", kf.easingOut.y1.toDouble())
                        put("x2", kf.easingOut.x2.toDouble())
                        put("y2", kf.easingOut.y2.toDouble())
                    })
                })
            }
            tracksObj.put(prop.name, arr)
        }
        put("tracks", tracksObj)
    }

    private fun deserializeLayer(obj: JSONObject): MotionLayer {
        val maskObj = obj.optJSONObject("mask") ?: JSONObject()
        val sliceObj = obj.optJSONObject("sliceEffect") ?: JSONObject()
        val shatterObj = obj.optJSONObject("shatterEffect") ?: JSONObject()
        val glowObj = obj.optJSONObject("glowEffect") ?: JSONObject()
        val trimObj = obj.optJSONObject("trimPath") ?: JSONObject()
        val echoObj = obj.optJSONObject("echoEffect") ?: JSONObject()
        val shakeObj = obj.optJSONObject("shakeEffect") ?: JSONObject()
        val tracksObj = obj.optJSONObject("tracks") ?: JSONObject()

        val tracks = buildMap<AnimatableProperty, List<Keyframe>> {
            val keys = tracksObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val prop = runCatching { AnimatableProperty.valueOf(key) }.getOrNull() ?: continue
                val arr = tracksObj.optJSONArray(key) ?: continue
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        val kfObj = arr.getJSONObject(i)
                        val easingObj = kfObj.optJSONObject("easingOut")
                        val easing = if (easingObj != null) {
                            CubicBezierEasing(
                                x1 = easingObj.optDouble("x1", 0.42).toFloat().coerceIn(0f, 1f),
                                y1 = easingObj.optDouble("y1", 0.0).toFloat().coerceIn(-1f, 2f),
                                x2 = easingObj.optDouble("x2", 0.58).toFloat().coerceIn(0f, 1f),
                                y2 = easingObj.optDouble("y2", 1.0).toFloat().coerceIn(-1f, 2f)
                            )
                        } else {
                            CubicBezierEasing.EASY_EASE
                        }
                        add(
                            Keyframe(
                                id = kfObj.optString("id", "kf_${prop.name}_$i"),
                                frame = kfObj.optInt("frame", 0),
                                value = kfObj.optDouble("value", 0.0).toFloat(),
                                easingOut = easing,
                                spatialInTangent = kfObj.optDouble("spatialInTangent", 0.0).toFloat(),
                                spatialOutTangent = kfObj.optDouble("spatialOutTangent", 0.0).toFloat()
                            )
                        )
                    }
                }.sortedBy { it.frame }
                if (list.isNotEmpty()) put(prop, list)
            }
        }

        val parentIdRaw = if (obj.isNull("parentId")) null else obj.optString("parentId").takeIf { it.isNotBlank() }
        val matteIdRaw = if (maskObj.isNull("trackMatteLayerId")) null else maskObj.optString("trackMatteLayerId").takeIf { it.isNotBlank() }

        return MotionLayer(
            id = obj.optString("id", "layer_${System.nanoTime()}"),
            name = obj.optString("name", "Layer"),
            type = enumValueOrDefault(obj.optString("type", LayerType.TEXT.name), LayerType.TEXT),
            visible = obj.optBoolean("visible", true),
            locked = obj.optBoolean("locked", false),
            parentId = parentIdRaw,
            followDelayFrames = obj.optInt("followDelayFrames", 0).coerceIn(0, 60),
            blendMode = enumValueOrDefault(obj.optString("blendMode", LayerBlendMode.NORMAL.name), LayerBlendMode.NORMAL),
            x = obj.optDouble("x", 640.0).toFloat(),
            y = obj.optDouble("y", 360.0).toFloat(),
            anchorX = obj.optDouble("anchorX", 0.0).toFloat(),
            anchorY = obj.optDouble("anchorY", 0.0).toFloat(),
            scaleX = obj.optDouble("scaleX", 100.0).toFloat(),
            scaleY = obj.optDouble("scaleY", 100.0).toFloat(),
            rotation = obj.optDouble("rotation", 0.0).toFloat(),
            opacity = obj.optDouble("opacity", 100.0).toFloat().coerceIn(0f, 100f),
            text = obj.optString("text", ""),
            font = enumValueOrDefault(obj.optString("font", StudioFont.CAIRO.name), StudioFont.CAIRO),
            customFontId = if (obj.isNull("customFontId")) null else obj.optString("customFontId").takeIf { it.isNotBlank() },
            customFontName = if (obj.isNull("customFontName")) null else obj.optString("customFontName").takeIf { it.isNotBlank() },
            fontSize = obj.optDouble("fontSize", 76.0).toFloat().coerceIn(12f, 300f),
            fontWeightBold = obj.optBoolean("fontWeightBold", true),
            textColorHex = obj.optString("textColorHex", "#F3F4F6"),
            textDirection = enumValueOrDefault(obj.optString("textDirection", TextDirectionMode.AUTO.name), TextDirectionMode.AUTO),
            textAlign = enumValueOrDefault(obj.optString("textAlign", TextAlignMode.CENTER.name), TextAlignMode.CENTER),
            tracking = obj.optDouble("tracking", 0.0).toFloat(),
            lineHeightMultiplier = obj.optDouble("lineHeightMultiplier", 1.25).toFloat().coerceIn(0.8f, 2.5f),
            shapeKind = enumValueOrDefault(obj.optString("shapeKind", ShapeKind.RECTANGLE.name), ShapeKind.RECTANGLE),
            shapeWidth = obj.optDouble("shapeWidth", 240.0).toFloat().coerceAtLeast(2f),
            shapeHeight = obj.optDouble("shapeHeight", 10.0).toFloat().coerceAtLeast(2f),
            fillEnabled = obj.optBoolean("fillEnabled", true),
            fillColorHex = obj.optString("fillColorHex", "#F59E0B"),
            strokeColorHex = obj.optString("strokeColorHex", "#E6E8EE"),
            strokeWidth = obj.optDouble("strokeWidth", 0.0).toFloat().coerceAtLeast(0f),
            strokeLineCap = enumValueOrDefault(obj.optString("strokeLineCap", StrokeLineCap.ROUND.name), StrokeLineCap.ROUND),
            cornerRadius = obj.optDouble("cornerRadius", 2.0).toFloat().coerceAtLeast(0f),
            mask = MaskConfig(
                mode = enumValueOrDefault(maskObj.optString("mode", MaskMode.NONE.name), MaskMode.NONE),
                invert = maskObj.optBoolean("invert", false),
                x = maskObj.optDouble("x", 0.0).toFloat(),
                y = maskObj.optDouble("y", 0.0).toFloat(),
                width = maskObj.optDouble("width", 480.0).toFloat().coerceAtLeast(4f),
                height = maskObj.optDouble("height", 180.0).toFloat().coerceAtLeast(4f),
                rotation = maskObj.optDouble("rotation", 0.0).toFloat(),
                feather = maskObj.optDouble("feather", 0.0).toFloat().coerceIn(0f, 80f),
                trackMatteLayerId = matteIdRaw
            ),
            sliceEffect = SliceEffectConfig(
                enabled = sliceObj.optBoolean("enabled", false),
                cutAngleDeg = sliceObj.optDouble("cutAngleDeg", 18.0).toFloat(),
                cutOffset = sliceObj.optDouble("cutOffset", 0.0).toFloat(),
                splitDistance = sliceObj.optDouble("splitDistance", 0.0).toFloat(),
                slideOffset = sliceObj.optDouble("slideOffset", 0.0).toFloat()
            ),
            shatterEffect = ShatterEffectConfig(
                enabled = shatterObj.optBoolean("enabled", false),
                shardCount = shatterObj.optInt("shardCount", 14).coerceIn(4, 36),
                seed = shatterObj.optInt("seed", 42),
                forceAngleDeg = shatterObj.optDouble("forceAngleDeg", -65.0).toFloat(),
                forceStrength = shatterObj.optDouble("forceStrength", 220.0).toFloat(),
                gravity = shatterObj.optDouble("gravity", 260.0).toFloat(),
                rotationSpread = shatterObj.optDouble("rotationSpread", 240.0).toFloat(),
                progress = shatterObj.optDouble("progress", 0.0).toFloat().coerceIn(0f, 100f)
            ),
            glowEffect = GlowEffectConfig(
                enabled = glowObj.optBoolean("enabled", false),
                intensity = glowObj.optDouble("intensity", 85.0).toFloat().coerceIn(0f, 200f),
                radius = glowObj.optDouble("radius", 22.0).toFloat().coerceIn(0f, 80f),
                useLayerColor = glowObj.optBoolean("useLayerColor", true),
                colorHex = glowObj.optString("colorHex", "#F59E0B")
            ),
            trimPath = TrimPathConfig(
                enabled = trimObj.optBoolean("enabled", false),
                start = trimObj.optDouble("start", 0.0).toFloat().coerceIn(0f, 100f),
                end = trimObj.optDouble("end", 100.0).toFloat().coerceIn(0f, 100f),
                offset = trimObj.optDouble("offset", 0.0).toFloat().coerceIn(-360f, 360f)
            ),
            echoEffect = EchoEffectConfig(
                enabled = echoObj.optBoolean("enabled", false),
                copies = echoObj.optInt("copies", 0).coerceIn(0, 10),
                delayFrames = echoObj.optDouble("delayFrames", 2.0).toFloat().coerceIn(0.5f, 10f),
                decay = echoObj.optDouble("decay", 0.65).toFloat().coerceIn(0.1f, 0.95f),
                useTint = echoObj.optBoolean("useTint", false),
                tintColorHex = echoObj.optString("tintColorHex", "#22D3EE")
            ),
            shakeEffect = ShakeEffectConfig(
                enabled = shakeObj.optBoolean("enabled", false),
                amplitude = shakeObj.optDouble("amplitude", 0.0).toFloat().coerceIn(0f, 200f),
                frequency = shakeObj.optDouble("frequency", 8.0).toFloat().coerceIn(0.1f, 30f),
                rotation = shakeObj.optDouble("rotation", 0.0).toFloat().coerceIn(0f, 45f),
                seed = shakeObj.optInt("seed", 17)
            ),
            tracks = tracks
        )
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(name: String, default: T): T =
        runCatching { enumValueOf<T>(name) }.getOrDefault(default)
}
