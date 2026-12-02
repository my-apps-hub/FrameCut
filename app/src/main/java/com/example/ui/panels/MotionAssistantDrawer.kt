package com.example.ui.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.assistant.AssistantMode
import com.example.assistant.AssistantQuickChips
import com.example.assistant.MotionIdeaConcept
import com.example.assistant.ValidatedMotionDraft
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors
import com.example.viewmodel.StudioUiState
import com.example.viewmodel.StudioViewModel
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MotionAssistantDrawer(
    uiState: StudioUiState,
    viewModel: StudioViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var keyDraftInput by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxHeight()
            .background(StudioColors.SurfacePanel)
            .border(1.dp, StudioColors.BorderStrong)
            .testTag("motion_assistant_drawer")
    ) {
        // Drawer Header (subtle pro NLE matte dark styling — zero flashy gradients)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(StudioColors.SurfaceElevated)
                .border(1.dp, StudioColors.BorderSubtle)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(
                            if (uiState.hasGeminiApiKey) StudioColors.AccentCyan else StudioColors.TextMuted
                        )
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = "MOTION IDEAS",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = StudioColors.TextPrimary
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Row(
                    modifier = Modifier
                        .heightIn(min = 32.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            if (uiState.showApiKeyEditor) StudioColors.AccentCyanMuted else StudioColors.SurfaceControl
                        )
                        .border(
                            1.dp,
                            if (uiState.showApiKeyEditor) StudioColors.AccentCyan else StudioColors.BorderSubtle,
                            RoundedCornerShape(4.dp)
                        )
                        .clickable { viewModel.setApiKeyEditorVisible(!uiState.showApiKeyEditor) }
                        .padding(horizontal = 7.dp, vertical = 4.dp)
                        .testTag("ai_key_settings_button"),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Key,
                        contentDescription = "Configure local Gemini API key",
                        tint = if (uiState.hasGeminiApiKey) StudioColors.AccentCyan else StudioColors.TextMuted,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (uiState.hasGeminiApiKey) "Key Set" else "API Key",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = if (uiState.hasGeminiApiKey) StudioColors.AccentCyan else StudioColors.TextSecondary
                    )
                }

                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(StudioColors.SurfaceControl)
                        .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                        .clickable { viewModel.setAssistantDrawerOpen(false) }
                        .testTag("ai_drawer_close"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = "Close Motion Ideas drawer",
                        tint = StudioColors.TextSecondary,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Safe Local Encrypted API Key Setup (non-blocking inline card)
            if (!uiState.hasGeminiApiKey || uiState.showApiKeyEditor) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(StudioColors.BgDeep)
                        .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                        .padding(9.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "GEMINI API KEY (OPTIONAL)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            color = StudioColors.TextSecondary
                        )
                        if (uiState.maskedApiKey != null) {
                            Text(
                                text = uiState.maskedApiKey,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = StudioColors.AccentCyan
                            )
                        }
                    }

                    Text(
                        text = "Stored encrypted locally via Android Keystore (never backed up). Manual editing works 100% offline without a key.",
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioColors.TextMuted,
                        lineHeight = 15.sp
                    )

                    OutlinedTextField(
                        value = keyDraftInput,
                        onValueChange = { keyDraftInput = it },
                        placeholder = {
                            Text(
                                text = "Paste your Gemini API key...",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = StudioColors.TextMuted
                            )
                        },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = JetBrainsMonoFontFamily,
                            color = StudioColors.TextPrimary
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioColors.AccentCyan,
                            unfocusedBorderColor = StudioColors.BorderStrong,
                            focusedContainerColor = StudioColors.SurfaceControl,
                            unfocusedContainerColor = StudioColors.SurfaceControl
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_api_key_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ToolPillButton(
                            label = "Save Key",
                            icon = Icons.Default.Check,
                            selected = true,
                            accentColor = StudioColors.AccentCyan,
                            onClick = {
                                if (viewModel.saveGeminiApiKey(context, keyDraftInput)) {
                                    keyDraftInput = ""
                                }
                            },
                            modifier = Modifier.weight(1f),
                            testTagName = "ai_save_key_button"
                        )
                        if (uiState.hasGeminiApiKey) {
                            ToolPillButton(
                                label = "Clear",
                                icon = Icons.Default.DeleteOutline,
                                selected = false,
                                accentColor = StudioColors.DangerRed,
                                onClick = {
                                    keyDraftInput = ""
                                    viewModel.clearGeminiApiKey(context)
                                },
                                testTagName = "ai_clear_key_button"
                            )
                        }
                    }
                }
            }

            // Mode A vs Mode B Switcher
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    AssistantMode.entries.forEach { mode ->
                        val icon = if (mode == AssistantMode.IDEAS) {
                            Icons.Default.Lightbulb
                        } else {
                            Icons.Default.AutoFixHigh
                        }
                        ToolPillButton(
                            label = mode.label,
                            icon = icon,
                            selected = uiState.assistantMode == mode,
                            accentColor = if (mode == AssistantMode.IDEAS) StudioColors.AccentCyan else StudioColors.AccentAmber,
                            onClick = { viewModel.setAssistantMode(mode) },
                            modifier = Modifier.weight(1f),
                            testTagName = "ai_mode_${mode.name.lowercase()}"
                        )
                    }
                }

                val modeHint = if (uiState.assistantMode == AssistantMode.IDEAS) {
                    "Mode A · Advice only — returns 3 tailored concepts with exact Bezier numbers. Zero auto-edits."
                } else {
                    "Mode B · Opt-in draft — validates JSON schema & shows preview before applying (1 Undo step)."
                }
                Text(
                    text = modeHint,
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioColors.TextMuted,
                    lineHeight = 15.sp
                )
            }

            // Mode B Target Scope (Selected Layer vs All Unlocked Layers)
            if (uiState.assistantMode == AssistantMode.DRAFT) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(StudioColors.BgDeep)
                        .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                        .padding(6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ToolPillButton(
                        label = "Selected (${uiState.selectedLayer?.name?.take(10) ?: "None"})",
                        selected = uiState.draftTargetSelectedOnly,
                        accentColor = StudioColors.AccentAmber,
                        onClick = { viewModel.setDraftTargetSelectedOnly(true) },
                        modifier = Modifier.weight(1f),
                        testTagName = "ai_target_selected"
                    )
                    ToolPillButton(
                        label = "All Unlocked",
                        selected = !uiState.draftTargetSelectedOnly,
                        accentColor = StudioColors.AccentAmber,
                        onClick = { viewModel.setDraftTargetSelectedOnly(false) },
                        modifier = Modifier.weight(1f),
                        testTagName = "ai_target_all"
                    )
                }
            }

            // 4 Quick Easing & Timing Chips
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(
                    text = "QUICK PROMPTS",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = StudioColors.TextMuted
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    AssistantQuickChips.forEach { chip ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(4.dp))
                                .background(StudioColors.SurfaceControl)
                                .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                                .clickable(enabled = !uiState.isAssistantLoading) {
                                    viewModel.submitAssistantPrompt(
                                        context = context,
                                        overridePrompt = chip.prompt,
                                        overrideMode = chip.preferredMode ?: uiState.assistantMode
                                    )
                                }
                                .padding(horizontal = 8.dp, vertical = 6.dp)
                                .testTag(chip.id)
                        ) {
                            Text(
                                text = chip.label,
                                style = MaterialTheme.typography.labelSmall,
                                color = StudioColors.TextSecondary
                            )
                        }
                    }
                }
            }

            // Prompt Input + Submit / Cancel
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = uiState.assistantPrompt,
                    onValueChange = { viewModel.setAssistantPrompt(it) },
                    placeholder = {
                        Text(
                            text = if (uiState.assistantMode == AssistantMode.IDEAS) {
                                "e.g. cinematic slow reveal synced to markers..."
                            } else {
                                "e.g. staggered entrance synced to my markers..."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.TextMuted
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    textStyle = MaterialTheme.typography.bodySmall.copy(color = StudioColors.TextPrimary),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = if (uiState.assistantMode == AssistantMode.IDEAS) {
                            StudioColors.AccentCyan
                        } else {
                            StudioColors.AccentAmber
                        },
                        unfocusedBorderColor = StudioColors.BorderStrong,
                        focusedContainerColor = StudioColors.BgDeep,
                        unfocusedContainerColor = StudioColors.BgDeep
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_prompt_input")
                )

                val ctxMeta = "${uiState.project.layers.size} layers · ${uiState.project.markers.size} markers · read-only JSON (no audio bytes)"
                Text(
                    text = ctxMeta,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = StudioColors.TextMuted
                )

                if (uiState.isAssistantLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(StudioColors.BgDeep)
                            .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(4.dp))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = StudioColors.AccentCyan
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = if (uiState.assistantMode == AssistantMode.IDEAS) {
                                    "Analyzing composition..."
                                } else {
                                    "Drafting keyframes..."
                                },
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = StudioColors.TextSecondary
                            )
                        }
                        ToolPillButton(
                            label = "Stop",
                            icon = Icons.Default.Stop,
                            selected = false,
                            accentColor = StudioColors.DangerRed,
                            onClick = { viewModel.cancelAssistantRequest() },
                            testTagName = "ai_cancel_request"
                        )
                    }
                } else {
                    val accent = if (uiState.assistantMode == AssistantMode.IDEAS) {
                        StudioColors.AccentCyan
                    } else {
                        StudioColors.AccentAmber
                    }
                    ToolPillButton(
                        label = if (uiState.assistantMode == AssistantMode.IDEAS) {
                            "Get 3 Motion Concepts"
                        } else {
                            "Preview Keyframe Draft"
                        },
                        icon = Icons.Default.Send,
                        selected = true,
                        accentColor = accent,
                        onClick = { viewModel.submitAssistantPrompt(context) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 42.dp),
                        testTagName = "ai_submit_prompt"
                    )
                }
            }

            // Error Message
            if (uiState.assistantError != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(StudioColors.DangerRed.copy(alpha = 0.14f))
                        .border(1.dp, StudioColors.DangerRed.copy(alpha = 0.65f), RoundedCornerShape(4.dp))
                        .padding(8.dp)
                ) {
                    Text(
                        text = uiState.assistantError,
                        style = MaterialTheme.typography.bodySmall,
                        color = StudioColors.DangerRed
                    )
                }
            }

            // Mode B: Validated Opt-In Draft Preview (NEVER auto-applied)
            val draft = uiState.pendingDraft
            if (draft != null) {
                DraftPreviewCard(
                    draft = draft,
                    onApply = { viewModel.applyPendingDraft() },
                    onDiscard = { viewModel.discardPendingDraft() }
                )
            }

            // Mode A: Motion Ideas Cards (Advice Only, Zero Auto-Edits)
            val ideas = uiState.assistantIdeas
            if (ideas != null && uiState.assistantMode == AssistantMode.IDEAS) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (ideas.overview.isNotBlank()) {
                        Text(
                            text = ideas.overview,
                            style = MaterialTheme.typography.bodySmall,
                            color = StudioColors.TextSecondary,
                            lineHeight = 16.sp
                        )
                    }
                    ideas.concepts.forEachIndexed { idx, concept ->
                        MotionConceptCard(index = idx + 1, concept = concept)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MotionConceptCard(
    index: Int,
    concept: MotionIdeaConcept
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.BgDeep)
            .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
            .padding(9.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "0$index",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = StudioColors.AccentCyan
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = concept.title,
                style = MaterialTheme.typography.labelLarge,
                color = StudioColors.TextPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        if (concept.summary.isNotBlank()) {
            Text(
                text = concept.summary,
                style = MaterialTheme.typography.bodySmall,
                color = StudioColors.TextSecondary,
                lineHeight = 16.sp
            )
        }

        ConceptDetailRow("Type & Anchor", concept.typographyAndAnchor)
        ConceptDetailRow("Parent & Delay", concept.parentingAndDelay)
        ConceptDetailRow("Slice / Shatter", concept.effectsTiming)

        if (concept.bezierCurves.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                concept.bezierCurves.forEach { curve ->
                    val coords = String.format(
                        Locale.US,
                        "%.2f, %.2f, %.2f, %.2f",
                        curve.x1,
                        curve.y1,
                        curve.x2,
                        curve.y2
                    )
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(3.dp))
                            .background(StudioColors.SurfaceElevated)
                            .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(3.dp))
                            .padding(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = curve.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = StudioColors.TextMuted
                        )
                        Text(
                            text = "($coords)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = StudioColors.AccentAmber
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConceptDetailRow(label: String, text: String) {
    if (text.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(
            text = label.uppercase(Locale.US),
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 9.sp,
            color = StudioColors.TextMuted
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = StudioColors.TextSecondary,
            lineHeight = 15.sp
        )
    }
}

@Composable
private fun DraftPreviewCard(
    draft: ValidatedMotionDraft,
    onApply: () -> Unit,
    onDiscard: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(4.dp))
            .background(StudioColors.SurfaceElevated)
            .border(1.dp, StudioColors.AccentAmber.copy(alpha = 0.75f), RoundedCornerShape(4.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "DRAFT PREVIEW (NOT APPLIED)",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.sp,
                color = StudioColors.AccentAmber
            )
            Text(
                text = "${draft.totalKeyframesCount} KFs · 1 Undo",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 10.sp,
                color = StudioColors.TextSecondary
            )
        }

        Text(
            text = draft.summary,
            style = MaterialTheme.typography.bodySmall,
            color = StudioColors.TextPrimary,
            lineHeight = 16.sp
        )

        draft.layerEdits.forEach { edit ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(4.dp))
                    .background(StudioColors.BgDeep)
                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                    .padding(7.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = edit.layerName,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    color = StudioColors.TextPrimary
                )
                if (edit.rationale.isNotBlank()) {
                    Text(
                        text = edit.rationale,
                        style = MaterialTheme.typography.labelSmall,
                        color = StudioColors.TextSecondary
                    )
                }
                val badges = buildList {
                    edit.tracks.forEach { (prop, kfs) ->
                        add("${prop.shortLabel} (${kfs.size}f: F${kfs.first().frame}→F${kfs.last().frame})")
                    }
                    if (edit.followDelayFrames != null) add("Follow Delay ${edit.followDelayFrames}f")
                    if (edit.enableSlice == true) add("Slice ON")
                    if (edit.enableShatter == true) add("Shatter ON")
                }
                Text(
                    text = badges.joinToString(" · "),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = StudioColors.AccentCyan
                )
            }
        }

        if (draft.skippedLockedLayers.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = "Locked layers skipped",
                    tint = StudioColors.TextMuted,
                    modifier = Modifier.size(12.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = "Skipped locked: ${draft.skippedLockedLayers.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = StudioColors.TextMuted
                )
            }
        }

        if (draft.sanitizationNotes.isNotEmpty()) {
            Text(
                text = draft.sanitizationNotes.joinToString("\n"),
                style = MaterialTheme.typography.labelSmall,
                color = StudioColors.TextMuted
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ToolPillButton(
                label = "Apply Draft",
                icon = Icons.Default.Check,
                selected = true,
                accentColor = StudioColors.AccentAmber,
                onClick = onApply,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 42.dp),
                testTagName = "ai_apply_draft_button"
            )
            ToolPillButton(
                label = "Discard",
                icon = Icons.Default.Close,
                selected = false,
                accentColor = StudioColors.TextSecondary,
                onClick = onDiscard,
                modifier = Modifier.heightIn(min = 42.dp),
                testTagName = "ai_discard_draft_button"
            )
        }
    }
}
