package com.example.ui.panels

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.ExportArtifact
import com.example.engine.ExportBackgroundMode
import com.example.engine.ExportFileHelper
import com.example.engine.ExportProgress
import com.example.engine.ExportResolution
import com.example.engine.ExportTab
import com.example.engine.MotionBlurSamples
import com.example.engine.SpatialPathEngine
import com.example.model.LayerType
import com.example.model.MaskMode
import com.example.ui.components.ColorSwatchRow
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import java.util.Locale
import kotlin.math.ceil

@Composable
fun ExportModalDialog(
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    val comp = uiState.project.composition

    val zipSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) viewModel.saveArtifactToSaf(context, uri)
    }
    val jsxSaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/javascript")
    ) { uri ->
        if (uri != null) viewModel.saveArtifactToSaf(context, uri)
    }
    val mp4SaveLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("video/mp4")
    ) { uri ->
        if (uri != null) viewModel.saveArtifactToSaf(context, uri)
    }

    Dialog(
        onDismissRequest = {
            if (!uiState.isExporting) viewModel.setExportDialogVisible(false)
        },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = !uiState.isExporting,
            dismissOnClickOutside = !uiState.isExporting
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.SurfacePanel)
                .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(6.dp))
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioColors.SurfaceElevated)
                    .border(1.dp, StudioColors.BorderSubtle)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(16.dp)
                            .background(StudioColors.AccentAmber)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "EXPORT PIPELINE",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp,
                        color = StudioColors.TextPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "${comp.aspectRatio.label} · ${comp.durationFrames}f",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = StudioColors.TextMuted
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(StudioColors.SurfaceControl)
                        .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable(enabled = !uiState.isExporting) {
                            viewModel.setExportDialogVisible(false)
                        }
                        .testTag("export_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close export dialog",
                        tint = if (uiState.isExporting) StudioColors.TextMuted else StudioColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // 3-Tab Switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioColors.BgDeep)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ExportTab.entries.forEach { tab ->
                    val icon = when (tab) {
                        ExportTab.PNG_SEQUENCE -> Icons.Default.Image
                        ExportTab.AFTER_EFFECTS -> Icons.Default.Code
                        ExportTab.MP4_PREVIEW -> Icons.Default.Movie
                    }
                    ToolPillButton(
                        label = tab.label,
                        icon = icon,
                        selected = uiState.activeExportTab == tab,
                        accentColor = if (tab == ExportTab.AFTER_EFFECTS) StudioColors.AccentCyan else StudioColors.AccentAmber,
                        onClick = { viewModel.setExportTab(tab) },
                        modifier = Modifier.weight(1f),
                        testTagName = "export_tab_${tab.name.lowercase()}"
                    )
                }
            }

            // Scrollable Body
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                when (uiState.activeExportTab) {
                    ExportTab.PNG_SEQUENCE -> PngSequenceTabContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        onStartExport = { viewModel.startPngSequenceExport(context) }
                    )
                    ExportTab.AFTER_EFFECTS -> AfterEffectsJsxTabContent(
                        uiState = uiState,
                        onStartExport = { viewModel.startAfterEffectsJsxExport(context) }
                    )
                    ExportTab.MP4_PREVIEW -> Mp4PreviewTabContent(
                        uiState = uiState,
                        viewModel = viewModel,
                        onStartExport = { viewModel.startMp4PreviewExport(context) }
                    )
                }

                // Live Progress & Cancel Bar
                if (uiState.isExporting) {
                    ExportProgressCard(
                        progress = uiState.exportProgress,
                        onCancel = { viewModel.cancelActiveExport() }
                    )
                }

                // Error Banner
                if (uiState.exportError != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(StudioColors.DangerRed.copy(alpha = 0.14f))
                            .border(1.dp, StudioColors.DangerRed.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                            .padding(10.dp)
                    ) {
                        Text(
                            text = uiState.exportError,
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.DangerRed
                        )
                    }
                }

                // Completed Artifact Actions (Save As SAF / Save to Downloads / Share)
                val artifact = uiState.exportArtifact
                if (artifact != null && !uiState.isExporting) {
                    ExportArtifactReadyCard(
                        artifact = artifact,
                        onSaveAsSaf = {
                            when (artifact.mimeType) {
                                "application/zip" -> zipSaveLauncher.launch(artifact.suggestedFileName)
                                "text/javascript" -> jsxSaveLauncher.launch(artifact.suggestedFileName)
                                else -> mp4SaveLauncher.launch(artifact.suggestedFileName)
                            }
                        },
                        onSaveToDownloads = { viewModel.saveArtifactToDownloads(context) },
                        onShare = { viewModel.shareArtifact(context) }
                    )
                }
            }
        }
    }
}

@Composable
private fun PngSequenceTabContent(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onStartExport: () -> Unit
) {
    val comp = uiState.project.composition
    val cfg = uiState.pngExportConfig
    val (w, h) = cfg.resolution.dimensionsFor(comp.aspectRatio)
    val durationSec = comp.durationFrames.toDouble() / comp.fps.coerceAtLeast(1).toDouble()
    val totalFrames = ceil(durationSec * cfg.fps).toInt().coerceAtLeast(1)

    ExportSectionCard(title = "OUTPUT RESOLUTION & FRAMERATE") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(ExportResolution.HD_1080P, ExportResolution.UHD_4K).forEach { res ->
                val (rw, rh) = res.dimensionsFor(comp.aspectRatio)
                ToolPillButton(
                    label = "${res.label} (${rw}×${rh})",
                    selected = cfg.resolution == res,
                    onClick = { viewModel.updatePngExportConfig { it.copy(resolution = res) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "png_res_${res.name.lowercase()}"
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(30, 60).forEach { fps ->
                ToolPillButton(
                    label = "${fps} fps",
                    selected = cfg.fps == fps,
                    onClick = { viewModel.updatePngExportConfig { it.copy(fps = fps) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "png_fps_$fps"
                )
            }
            Text(
                text = "$totalFrames PNGs · ${String.format(Locale.US, "%.2fs", durationSec)}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = StudioColors.TextSecondary,
                modifier = Modifier.padding(start = 6.dp)
            )
        }
    }

    ExportSectionCard(title = "ALPHA & BACKGROUND") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ExportBackgroundMode.entries.forEach { mode ->
                ToolPillButton(
                    label = mode.label,
                    selected = cfg.backgroundMode == mode,
                    accentColor = if (mode == ExportBackgroundMode.TRANSPARENT) StudioColors.AccentCyan else StudioColors.AccentAmber,
                    onClick = { viewModel.updatePngExportConfig { it.copy(backgroundMode = mode) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "png_bg_${mode.name.lowercase()}"
                )
            }
        }
        if (cfg.backgroundMode == ExportBackgroundMode.SOLID_CUSTOM) {
            Spacer(Modifier.height(8.dp))
            ColorSwatchRow(
                selectedHex = cfg.customBackgroundHex,
                onSelectHex = { hex -> viewModel.updatePngExportConfig { it.copy(customBackgroundHex = hex) } }
            )
        }
        Spacer(Modifier.height(4.dp))
        val bgHint = when (cfg.backgroundMode) {
            ExportBackgroundMode.TRANSPARENT -> "ARGB_8888 straight alpha — drop directly onto Adobe Premiere / AE timelines."
            ExportBackgroundMode.CHROMA_GREEN -> "Pure #00FF00 Chroma Key backdrop for fast Ultra Key / Keylight compositing."
            ExportBackgroundMode.SOLID_CUSTOM -> "Opaque RGB backdrop using ${cfg.customBackgroundHex.uppercase(Locale.US)}."
        }
        Text(
            text = bgHint,
            style = MaterialTheme.typography.labelSmall,
            color = StudioColors.TextMuted
        )
    }

    ExportSectionCard(title = "REAL MULTI-SAMPLE MOTION BLUR") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MotionBlurSamples.entries.forEach { mb ->
                ToolPillButton(
                    label = mb.label,
                    selected = cfg.motionBlur == mb,
                    accentColor = StudioColors.AccentCyan,
                    onClick = { viewModel.updatePngExportConfig { it.copy(motionBlur = mb) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "png_blur_${mb.name.lowercase()}"
                )
            }
        }

        if (cfg.motionBlur != MotionBlurSamples.OFF) {
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Shutter Angle",
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.TextSecondary
                )
                Text(
                    text = "${cfg.shutterAngleDeg.toInt()}°",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = StudioColors.AccentCyan
                )
            }
            Slider(
                value = cfg.shutterAngleDeg,
                onValueChange = { deg ->
                    viewModel.updatePngExportConfig { it.copy(shutterAngleDeg = deg.coerceIn(0f, 360f)) }
                },
                valueRange = 0f..360f,
                enabled = !uiState.isExporting,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp),
                colors = SliderDefaults.colors(
                    thumbColor = StudioColors.AccentCyan,
                    activeTrackColor = StudioColors.AccentCyan,
                    inactiveTrackColor = StudioColors.BgDeep
                )
            )
            Text(
                text = "Premultiplied row-striped accumulation (zero dark alpha fringes, fixed 4K-safe Bitmap pool).",
                style = MaterialTheme.typography.labelSmall,
                color = StudioColors.TextMuted
            )
        }
    }

    ExportPrimaryButton(
        label = "Render PNG Sequence (.zip) — ${w}×${h}",
        icon = Icons.Default.Image,
        enabled = !uiState.isExporting,
        accentColor = StudioColors.AccentAmber,
        onClick = onStartExport,
        testTagName = "export_start_png"
    )
}

@Composable
private fun AfterEffectsJsxTabContent(
    uiState: StudioUiState,
    onStartExport: () -> Unit
) {
    val project = uiState.project
    val comp = project.composition
    val textCount = project.layers.count { it.type == LayerType.TEXT }
    val shapeCount = project.layers.count { it.type == LayerType.SHAPE }
    val nullCount = project.layers.count { it.type == LayerType.NULL }
    val followDelayCount = project.layers.count { !it.parentId.isNullOrBlank() && it.followDelayFrames > 0 }
    val maskCount = project.layers.count { it.mask.mode != MaskMode.NONE }
    val spatialCurveCount = project.layers.count { SpatialPathEngine.hasCurvedSpatialTangents(it) }
    val fxCount = project.layers.count { it.sliceEffect.enabled || it.shatterEffect.enabled }

    ExportSectionCard(title = "AFTER EFFECTS EXTENDSCRIPT AUDIT") {
        MetadataRow("Composition", "${comp.width}×${comp.height} @ ${comp.fps}fps (${comp.durationFrames}f)")
        MetadataRow("Layers", "$textCount Text · $shapeCount Shape · $nullCount Null/Camera")
        MetadataRow("Beat Markers", "${project.markers.size} composition markers")
        MetadataRow("Parenting & Delay", "$followDelayCount native valueAtTime(time - delay) expressions")
        MetadataRow("Masks & Track Mattes", "$maskCount animated masks / matte links")
        MetadataRow("Spatial Motion Paths", "$spatialCurveCount curved Bezier paths + dimension-matched eases")
        MetadataRow("Effects Mapping", "$fxCount Slice/Shatter layers (Linear Wipe / Shatter + Sliders)")
    }

    ExportSectionCard(title = "COMPATIBILITY GUARANTEES") {
        Text(
            text = "• UTF-8 with BOM (\\uFEFF) so connected Arabic RTL text imports intact on Windows & macOS.\n" +
                "• Strict ES3 ExtendScript (var & function() ONLY — zero let/const/arrow functions/backticks).\n" +
                "• Wrapped in app.beginUndoGroup(\"Import FrameCut\") for single-step Undo in AE.\n" +
                "• Run in After Effects via File → Scripts → Run Script File...",
            style = MaterialTheme.typography.bodySmall,
            color = StudioColors.TextSecondary,
            lineHeight = 18.sp
        )
    }

    ExportPrimaryButton(
        label = "Generate After Effects Script (.jsx)",
        icon = Icons.Default.Code,
        enabled = !uiState.isExporting,
        accentColor = StudioColors.AccentCyan,
        onClick = onStartExport,
        testTagName = "export_start_jsx"
    )
}

@Composable
private fun Mp4PreviewTabContent(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    onStartExport: () -> Unit
) {
    val comp = uiState.project.composition
    val cfg = uiState.mp4ExportConfig
    val audio = uiState.project.audioTrack
    val (rawW, rawH) = cfg.resolution.dimensionsFor(comp.aspectRatio)
    val w = (rawW / 16) * 16
    val h = (rawH / 16) * 16

    ExportSectionCard(title = "H.264 PREVIEW SETTINGS") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(ExportResolution.HD_720P, ExportResolution.HD_1080P).forEach { res ->
                val (rw, rh) = res.dimensionsFor(comp.aspectRatio)
                ToolPillButton(
                    label = "${res.label} (${rw}×${rh})",
                    selected = cfg.resolution == res,
                    onClick = { viewModel.updateMp4ExportConfig { it.copy(resolution = res) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "mp4_res_${res.name.lowercase()}"
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(30, 60).forEach { fps ->
                ToolPillButton(
                    label = "${fps} fps",
                    selected = cfg.fps == fps,
                    onClick = { viewModel.updateMp4ExportConfig { it.copy(fps = fps) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "mp4_fps_$fps"
                )
            }
        }
    }

    ExportSectionCard(title = "BACKDROP") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(ExportBackgroundMode.SOLID_CUSTOM, ExportBackgroundMode.CHROMA_GREEN).forEach { mode ->
                ToolPillButton(
                    label = mode.label,
                    selected = cfg.backgroundMode == mode,
                    onClick = { viewModel.updateMp4ExportConfig { it.copy(backgroundMode = mode) } },
                    modifier = Modifier.weight(1f),
                    testTagName = "mp4_bg_${mode.name.lowercase()}"
                )
            }
        }
        if (cfg.backgroundMode == ExportBackgroundMode.SOLID_CUSTOM) {
            Spacer(Modifier.height(8.dp))
            ColorSwatchRow(
                selectedHex = cfg.customBackgroundHex,
                onSelectHex = { hex -> viewModel.updateMp4ExportConfig { it.copy(customBackgroundHex = hex) } }
            )
        }
    }

    ExportSectionCard(title = "AUDIO MUXING") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (audio.hasAudio && !audio.muted) Icons.Default.VolumeUp else Icons.Default.VolumeOff,
                    contentDescription = "Audio track status",
                    tint = if (audio.hasAudio && !audio.muted) StudioColors.AccentCyan else StudioColors.TextMuted,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(
                        text = "Include Imported Audio",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.TextPrimary
                    )
                    Text(
                        text = when {
                            !audio.hasAudio -> "No audio track loaded (video-only MP4)"
                            audio.muted -> "${audio.displayName} (currently muted in timeline)"
                            else -> audio.displayName
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioColors.TextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Switch(
                checked = cfg.includeAudio && audio.hasAudio && !audio.muted,
                onCheckedChange = { checked ->
                    viewModel.updateMp4ExportConfig { it.copy(includeAudio = checked) }
                },
                enabled = audio.hasAudio && !audio.muted && !uiState.isExporting,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = StudioColors.BgDeep,
                    checkedTrackColor = StudioColors.AccentCyan
                )
            )
        }
    }

    ExportPrimaryButton(
        label = "Encode H.264 Preview (.mp4) — ${w}×${h}",
        icon = Icons.Default.Movie,
        enabled = !uiState.isExporting,
        accentColor = StudioColors.AccentAmber,
        onClick = onStartExport,
        testTagName = "export_start_mp4"
    )
}

@Composable
private fun ExportProgressCard(
    progress: ExportProgress?,
    onCancel: () -> Unit
) {
    val pct = ((progress?.fraction ?: 0f) * 100f).toInt()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.BgDeep)
            .border(1.dp, StudioColors.AccentAmber.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = progress?.statusText ?: "Preparing export...",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = StudioColors.TextPrimary
            )
            Text(
                text = "$pct%",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = StudioColors.AccentAmber
            )
        }

        LinearProgressIndicator(
            progress = { progress?.fraction ?: 0f },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp)),
            color = StudioColors.AccentAmber,
            trackColor = StudioColors.SurfaceControl
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val elapsedStr = formatDurationShort(progress?.elapsedMs ?: 0L)
            val etaStr = progress?.etaMs?.let { "ETA ${formatDurationShort(it)}" } ?: "Calculating ETA..."
            Text(
                text = "Elapsed $elapsedStr · $etaStr",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = StudioColors.TextSecondary
            )

            Row(
                modifier = Modifier
                    .heightIn(min = 36.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(StudioColors.DangerRed.copy(alpha = 0.16f))
                    .border(1.dp, StudioColors.DangerRed, RoundedCornerShape(4.dp))
                    .clickable(onClick = onCancel)
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .testTag("export_cancel_button"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Cancel,
                    contentDescription = "Cancel export",
                    tint = StudioColors.DangerRed,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Cancel",
                    style = MaterialTheme.typography.labelMedium,
                    color = StudioColors.DangerRed
                )
            }
        }
    }
}

@Composable
private fun ExportArtifactReadyCard(
    artifact: ExportArtifact,
    onSaveAsSaf: () -> Unit,
    onSaveToDownloads: () -> Unit,
    onShare: () -> Unit
) {
    val fileSizeText = ExportFileHelper.formatFileSize(artifact.file.length())
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.AccentCyan.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Export complete",
                tint = StudioColors.AccentCyan,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = artifact.suggestedFileName,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = StudioColors.TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "$fileSizeText · ${artifact.summaryDetail}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioColors.TextSecondary
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ToolPillButton(
                label = "Save As...",
                icon = Icons.Default.FolderOpen,
                selected = true,
                accentColor = StudioColors.AccentAmber,
                onClick = onSaveAsSaf,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp),
                testTagName = "export_save_as"
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ToolPillButton(
                    label = "Downloads",
                    icon = Icons.Default.Download,
                    selected = false,
                    accentColor = StudioColors.AccentCyan,
                    onClick = onSaveToDownloads,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp),
                    testTagName = "export_save_downloads"
                )
            }
            ToolPillButton(
                label = "Share",
                icon = Icons.Default.Share,
                selected = false,
                accentColor = StudioColors.AccentCyan,
                onClick = onShare,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp),
                testTagName = "export_share"
            )
        }
    }
}

@Composable
private fun ExportSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.BgDeep)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text(
            text = title,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            letterSpacing = 0.8.sp,
            color = StudioColors.TextMuted
        )
        Spacer(Modifier.height(2.dp))
        content()
    }
}

@Composable
private fun MetadataRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = StudioColors.TextMuted
        )
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = StudioColors.TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ExportPrimaryButton(
    label: String,
    icon: ImageVector,
    enabled: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    testTagName: String
) {
    val bg = if (enabled) accentColor.copy(alpha = 0.22f) else StudioColors.SurfaceControl
    val border = if (enabled) accentColor else StudioColors.BorderSubtle
    val fg = if (enabled) accentColor else StudioColors.TextMuted

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(4.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .testTag(testTagName),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = fg
        )
    }
}

private fun formatDurationShort(ms: Long): String {
    val totalSec = (ms / 1000L).coerceAtLeast(0L)
    val mins = totalSec / 60L
    val secs = totalSec % 60L
    return String.format(Locale.US, "%02d:%02d", mins, secs)
}
