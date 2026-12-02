package com.example.engine

import com.example.model.AnimatableProperty
import com.example.model.AspectRatioPreset
import com.example.model.CompositionSettings
import com.example.model.CubicBezierEasing
import com.example.model.Keyframe
import com.example.model.LayerType
import com.example.model.MaskConfig
import com.example.model.MaskMode
import com.example.model.MotionLayer
import com.example.model.ShapeKind
import com.example.model.ShatterEffectConfig
import com.example.model.SliceEffectConfig
import com.example.model.StudioFont
import com.example.model.StudioProject
import com.example.model.TextAlignMode
import com.example.model.TextDirectionMode
import com.example.model.TimelineMarker

object StarterSceneFactory {

    fun createDefaultProject(): StudioProject {
        val masterNullId = "layer_cam_null"
        val accentBarId = "layer_accent_bar"
        val arabicTitleId = "layer_arabic_title"
        val subtitleId = "layer_bilingual_sub"

        val masterNull = MotionLayer(
            id = masterNullId,
            name = "Camera Master Null",
            type = LayerType.NULL,
            x = 640f,
            y = 360f,
            scaleX = 100f,
            scaleY = 100f,
            tracks = mapOf(
                AnimatableProperty.SCALE_X to listOf(
                    Keyframe("kf_cam_sx_0", 0, 92f, CubicBezierEasing.SHARP_EXPO_OUT),
                    Keyframe("kf_cam_sx_1", 50, 100f, CubicBezierEasing.EASY_EASE),
                    Keyframe("kf_cam_sx_2", 140, 104f, CubicBezierEasing.LINEAR)
                ),
                AnimatableProperty.SCALE_Y to listOf(
                    Keyframe("kf_cam_sy_0", 0, 92f, CubicBezierEasing.SHARP_EXPO_OUT),
                    Keyframe("kf_cam_sy_1", 50, 100f, CubicBezierEasing.EASY_EASE),
                    Keyframe("kf_cam_sy_2", 140, 104f, CubicBezierEasing.LINEAR)
                )
            )
        )

        val accentBar = MotionLayer(
            id = accentBarId,
            name = "Amber Rule",
            type = LayerType.SHAPE,
            parentId = masterNullId,
            followDelayFrames = 3,
            x = 0f,
            y = 48f,
            shapeKind = ShapeKind.RECTANGLE,
            shapeWidth = 420f,
            shapeHeight = 5f,
            fillColorHex = "#F59E0B",
            cornerRadius = 2f,
            tracks = mapOf(
                AnimatableProperty.SCALE_X to listOf(
                    Keyframe("kf_bar_sx_0", 6, 0f, CubicBezierEasing.SHARP_EXPO_OUT),
                    Keyframe("kf_bar_sx_1", 40, 100f, CubicBezierEasing.EASY_EASE)
                ),
                AnimatableProperty.OPACITY to listOf(
                    Keyframe("kf_bar_op_0", 6, 0f, CubicBezierEasing.EASY_EASE),
                    Keyframe("kf_bar_op_1", 20, 100f, CubicBezierEasing.LINEAR)
                )
            )
        )

        val arabicTitle = MotionLayer(
            id = arabicTitleId,
            name = "العنوان الرئيسي",
            type = LayerType.TEXT,
            parentId = masterNullId,
            followDelayFrames = 0,
            x = 0f,
            y = -28f,
            text = "حركة وإبداع بلا حدود",
            font = StudioFont.CAIRO,
            fontSize = 86f,
            fontWeightBold = true,
            textColorHex = "#F3F4F6",
            textDirection = TextDirectionMode.AUTO,
            textAlign = TextAlignMode.CENTER,
            tracking = 0f,
            mask = MaskConfig(
                mode = MaskMode.NONE,
                x = 0f,
                y = -28f,
                width = 860f,
                height = 170f,
                rotation = 0f,
                feather = 0f
            ),
            sliceEffect = SliceEffectConfig(
                enabled = true,
                cutAngleDeg = 14f,
                cutOffset = 0f,
                splitDistance = 0f,
                slideOffset = 0f
            ),
            shatterEffect = ShatterEffectConfig(
                enabled = false,
                shardCount = 16,
                seed = 42,
                forceAngleDeg = -55f,
                forceStrength = 240f,
                gravity = 220f,
                rotationSpread = 220f,
                progress = 0f
            ),
            tracks = mapOf(
                AnimatableProperty.POSITION_X to listOf(
                    Keyframe(
                        id = "kf_title_x_0",
                        frame = 0,
                        value = -130f,
                        easingOut = CubicBezierEasing.SHARP_EXPO_OUT,
                        spatialOutTangent = 52f
                    ),
                    Keyframe(
                        id = "kf_title_x_1",
                        frame = 34,
                        value = 0f,
                        easingOut = CubicBezierEasing.EASY_EASE,
                        spatialInTangent = -56f
                    )
                ),
                AnimatableProperty.POSITION_Y to listOf(
                    Keyframe(
                        id = "kf_title_y_0",
                        frame = 0,
                        value = 46f,
                        easingOut = CubicBezierEasing.SHARP_EXPO_OUT,
                        spatialOutTangent = -68f
                    ),
                    Keyframe(
                        id = "kf_title_y_1",
                        frame = 34,
                        value = -28f,
                        easingOut = CubicBezierEasing.EASY_EASE,
                        spatialInTangent = -16f
                    )
                ),
                AnimatableProperty.OPACITY to listOf(
                    Keyframe("kf_title_op_0", 0, 0f, CubicBezierEasing.EASY_EASE),
                    Keyframe("kf_title_op_1", 20, 100f, CubicBezierEasing.LINEAR)
                ),
                AnimatableProperty.SLICE_SPLIT_DISTANCE to listOf(
                    Keyframe("kf_title_sp_0", 65, 0f, CubicBezierEasing.SNAPPY_IN_OUT),
                    Keyframe("kf_title_sp_1", 92, 24f, CubicBezierEasing.OVERSHOOT),
                    Keyframe("kf_title_sp_2", 125, 0f, CubicBezierEasing.EASY_EASE)
                ),
                AnimatableProperty.SLICE_SLIDE_OFFSET to listOf(
                    Keyframe("kf_title_sl_0", 65, 0f, CubicBezierEasing.SNAPPY_IN_OUT),
                    Keyframe("kf_title_sl_1", 92, 54f, CubicBezierEasing.OVERSHOOT),
                    Keyframe("kf_title_sl_2", 125, 0f, CubicBezierEasing.EASY_EASE)
                )
            )
        )

        val subtitle = MotionLayer(
            id = subtitleId,
            name = "Bilingual Subtitle",
            type = LayerType.TEXT,
            parentId = arabicTitleId,
            followDelayFrames = 5,
            x = 0f,
            y = 114f,
            text = "KINETIC TYPOGRAPHY STUDIO",
            font = StudioFont.MONTSERRAT,
            fontSize = 24f,
            fontWeightBold = false,
            textColorHex = "#9AA1B2",
            textDirection = TextDirectionMode.LTR,
            textAlign = TextAlignMode.CENTER,
            tracking = 9f,
            tracks = mapOf(
                AnimatableProperty.OPACITY to listOf(
                    Keyframe("kf_sub_op_0", 14, 0f, CubicBezierEasing.EASY_EASE),
                    Keyframe("kf_sub_op_1", 36, 100f, CubicBezierEasing.LINEAR)
                ),
                AnimatableProperty.TRACKING to listOf(
                    Keyframe("kf_sub_tr_0", 14, 22f, CubicBezierEasing.SHARP_EXPO_OUT),
                    Keyframe("kf_sub_tr_1", 48, 9f, CubicBezierEasing.EASY_EASE)
                )
            )
        )

        val starterMarkers = listOf(
            TimelineMarker("mk_intro_land", 34, "Title Land", "#22D3EE"),
            TimelineMarker("mk_slice_hit", 65, "Slice Hit", "#F59E0B")
        )

        return StudioProject(
            schemaVersion = 2,
            name = "FrameCut Title 01",
            composition = CompositionSettings(
                aspectRatio = AspectRatioPreset.RATIO_16_9,
                fps = 30,
                durationFrames = 150,
                backgroundColorHex = "#101217"
            ),
            layers = listOf(masterNull, accentBar, subtitle, arabicTitle),
            markers = starterMarkers
        )
    }
}
