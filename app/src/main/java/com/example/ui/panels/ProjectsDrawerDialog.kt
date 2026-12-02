package com.example.ui.panels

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
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.ExportFileHelper
import com.example.model.AspectRatioPreset
import com.example.model.SavedProjectMeta
import com.example.ui.components.CompactIconToggle
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ProjectsDrawerDialog(
    uiState: StudioUiState,
    viewModel: StudioViewModel
) {
    val context = LocalContext.current
    var showNewForm by remember { mutableStateOf(false) }
    var newName by remember { mutableStateOf("") }
    var newAspect by remember { mutableStateOf(AspectRatioPreset.RATIO_16_9) }
    var newFps by remember { mutableIntStateOf(30) }
    var newDurationFrames by remember { mutableIntStateOf(150) }

    var renamingId by remember { mutableStateOf<String?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var confirmDeleteMeta by remember { mutableStateOf<SavedProjectMeta?>(null) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importProjectBackup(context, uri)
        }
    }

    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            viewModel.exportProjectBackup(context, uri)
        }
    }

    Dialog(
        onDismissRequest = { viewModel.setProjectsDialogVisible(false) },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 560.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.SurfacePanel)
                .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(6.dp))
                .testTag("projects_dialog")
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
                        text = "PROJECTS",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        letterSpacing = 1.sp,
                        color = StudioColors.TextPrimary
                    )
                    Spacer(Modifier.width(8.dp))
                    val savedStamp = uiState.lastAutoSavedMs?.let { "Auto-saved ${formatProjectTime(it)}" } ?: "Local library"
                    Text(
                        text = savedStamp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = StudioColors.AccentCyan
                    )
                }

                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(StudioColors.SurfaceControl)
                        .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable { viewModel.setProjectsDialogVisible(false) }
                        .testTag("projects_close_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close projects",
                        tint = StudioColors.TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Primary Actions Bar: New Project / Import .framecut or .kinegraph / Backup .framecut
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioColors.BgDeep)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolPillButton(
                    label = "New Project",
                    icon = Icons.Default.Add,
                    selected = showNewForm,
                    accentColor = StudioColors.AccentAmber,
                    onClick = { showNewForm = !showNewForm },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp),
                    testTagName = "projects_new_toggle"
                )
                ToolPillButton(
                    label = "Import .framecut",
                    icon = Icons.Default.FileUpload,
                    selected = false,
                    accentColor = StudioColors.AccentCyan,
                    onClick = { importLauncher.launch(arrayOf("application/json", "application/octet-stream", "*/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 40.dp),
                    testTagName = "projects_import_saf"
                )
                ToolPillButton(
                    label = "Backup",
                    icon = Icons.Default.FileDownload,
                    selected = false,
                    accentColor = StudioColors.AccentCyan,
                    onClick = {
                        val base = ExportFileHelper.sanitizeFileBaseName(uiState.project.name)
                        backupLauncher.launch("$base.framecut")
                    },
                    modifier = Modifier.heightIn(min = 40.dp),
                    testTagName = "projects_backup_saf"
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 500.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Inline New Project Form
                if (showNewForm) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(StudioColors.BgDeep)
                            .border(1.dp, StudioColors.AccentAmber.copy(alpha = 0.7f), RoundedCornerShape(4.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "CREATE NEW PROJECT",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = StudioColors.AccentAmber
                        )

                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            placeholder = {
                                Text(
                                    text = "Project name (e.g. FrameCut Reel)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = StudioColors.TextMuted
                                )
                            },
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(color = StudioColors.TextPrimary),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = StudioColors.AccentAmber,
                                unfocusedBorderColor = StudioColors.BorderStrong,
                                focusedContainerColor = StudioColors.SurfaceControl,
                                unfocusedContainerColor = StudioColors.SurfaceControl
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("new_project_name_input")
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            AspectRatioPreset.entries.forEach { preset ->
                                ToolPillButton(
                                    label = preset.label,
                                    selected = newAspect == preset,
                                    onClick = { newAspect = preset },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            listOf(30, 60).forEach { fps ->
                                ToolPillButton(
                                    label = "${fps}fps",
                                    selected = newFps == fps,
                                    accentColor = StudioColors.AccentCyan,
                                    onClick = { newFps = fps },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            listOf(90 to "3s", 150 to "5s", 300 to "10s").forEach { (frames, lbl) ->
                                val scaled = if (newFps == 60) frames * 2 else frames
                                ToolPillButton(
                                    label = lbl,
                                    selected = newDurationFrames == scaled,
                                    onClick = { newDurationFrames = scaled },
                                    modifier = Modifier.weight(0.8f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ToolPillButton(
                                label = "Create Project",
                                icon = Icons.Default.Check,
                                selected = true,
                                accentColor = StudioColors.AccentAmber,
                                onClick = {
                                    viewModel.createNewProject(
                                        context = context,
                                        name = newName,
                                        aspectRatio = newAspect,
                                        fps = newFps,
                                        durationFrames = newDurationFrames
                                    )
                                    newName = ""
                                    showNewForm = false
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 42.dp),
                                testTagName = "projects_create_confirm"
                            )
                            ToolPillButton(
                                label = "Cancel",
                                selected = false,
                                onClick = { showNewForm = false },
                                modifier = Modifier.heightIn(min = 42.dp)
                            )
                        }
                    }
                }

                // Inline Delete Confirmation Banner
                val pendingDelete = confirmDeleteMeta
                if (pendingDelete != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(4.dp))
                            .background(StudioColors.DangerRed.copy(alpha = 0.14f))
                            .border(1.dp, StudioColors.DangerRed, RoundedCornerShape(4.dp))
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Delete '${pendingDelete.name}' permanently?",
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.TextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ToolPillButton(
                                label = "Delete",
                                icon = Icons.Default.DeleteOutline,
                                selected = true,
                                accentColor = StudioColors.DangerRed,
                                onClick = {
                                    viewModel.deleteSavedProject(context, pendingDelete.id)
                                    confirmDeleteMeta = null
                                },
                                modifier = Modifier.weight(1f),
                                testTagName = "projects_delete_confirm"
                            )
                            ToolPillButton(
                                label = "Keep",
                                selected = false,
                                onClick = { confirmDeleteMeta = null },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                // Saved Local Projects List
                if (uiState.savedProjects.isEmpty()) {
                    Text(
                        text = "No saved projects yet. Tap New Project or start editing to auto-save.",
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.TextMuted,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    uiState.savedProjects.forEach { meta ->
                        val isActive = meta.id == uiState.activeProjectId
                        val isRenaming = renamingId == meta.id
                        val durSec = meta.durationFrames.toFloat() / meta.fps.coerceAtLeast(1)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(4.dp))
                                .background(if (isActive) StudioColors.SurfaceElevated else StudioColors.BgDeep)
                                .border(
                                    1.dp,
                                    if (isActive) StudioColors.AccentAmber.copy(alpha = 0.75f) else StudioColors.BorderSubtle,
                                    RoundedCornerShape(4.dp)
                                )
                                .clickable(enabled = !isRenaming && !isActive) {
                                    viewModel.openSavedProject(context, meta.id)
                                }
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (isRenaming) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedTextField(
                                        value = renameInput,
                                        onValueChange = { renameInput = it },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodySmall.copy(color = StudioColors.TextPrimary),
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = StudioColors.AccentAmber,
                                            unfocusedBorderColor = StudioColors.BorderStrong,
                                            focusedContainerColor = StudioColors.SurfaceControl,
                                            unfocusedContainerColor = StudioColors.SurfaceControl
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                    CompactIconToggle(
                                        icon = Icons.Default.Check,
                                        contentDescription = "Confirm rename",
                                        selected = true,
                                        accentColor = StudioColors.AccentAmber,
                                        onClick = {
                                            viewModel.renameSavedProject(context, meta.id, renameInput)
                                            renamingId = null
                                        }
                                    )
                                    CompactIconToggle(
                                        icon = Icons.Default.Close,
                                        contentDescription = "Cancel rename",
                                        selected = false,
                                        onClick = { renamingId = null }
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = meta.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = if (isActive) StudioColors.AccentAmber else StudioColors.TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (isActive) {
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = "ACTIVE",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontSize = 9.sp,
                                                color = StudioColors.AccentAmber,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(3.dp))
                                                    .background(StudioColors.AccentAmberMuted)
                                                    .padding(horizontal = 5.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Text(
                                        text = formatProjectTime(meta.lastModifiedMs),
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = StudioColors.TextMuted
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${meta.aspectRatio.label} · ${meta.fps}fps · ${String.format(Locale.US, "%.1fs", durSec)} (${meta.durationFrames}f) · ${meta.layerCount} layers",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = StudioColors.TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (!isActive) {
                                            CompactIconToggle(
                                                icon = Icons.Default.FolderOpen,
                                                contentDescription = "Open project ${meta.name}",
                                                selected = false,
                                                accentColor = StudioColors.AccentCyan,
                                                onClick = { viewModel.openSavedProject(context, meta.id) }
                                            )
                                        }
                                        CompactIconToggle(
                                            icon = Icons.Default.Edit,
                                            contentDescription = "Rename project ${meta.name}",
                                            selected = false,
                                            onClick = {
                                                renamingId = meta.id
                                                renameInput = meta.name
                                            }
                                        )
                                        CompactIconToggle(
                                            icon = Icons.Default.ContentCopy,
                                            contentDescription = "Duplicate project ${meta.name}",
                                            selected = false,
                                            onClick = { viewModel.duplicateSavedProject(context, meta.id) }
                                        )
                                        CompactIconToggle(
                                            icon = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete project ${meta.name}",
                                            selected = false,
                                            accentColor = StudioColors.DangerRed,
                                            onClick = { confirmDeleteMeta = meta }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatProjectTime(epochMs: Long): String {
    return runCatching {
        SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(epochMs))
    }.getOrDefault("")
}
