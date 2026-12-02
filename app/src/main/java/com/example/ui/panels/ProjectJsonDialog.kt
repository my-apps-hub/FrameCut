package com.example.ui.panels

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.ui.components.ToolPillButton
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.StudioColors

@Composable
fun ProjectJsonDialog(
    initialJson: String,
    onDismiss: () -> Unit,
    onApplyJson: (String) -> Result<Unit>,
    onCopied: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var editableJson by remember(initialJson) { mutableStateOf(initialJson) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(6.dp))
                .background(StudioColors.SurfacePanel)
                .border(1.dp, StudioColors.BorderStrong, RoundedCornerShape(6.dp))
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "SERIALIZABLE PROJECT STATE (JSON)",
                style = MaterialTheme.typography.titleSmall,
                color = StudioColors.AccentCyan
            )
            Text(
                text = "Inspect, copy, or edit the complete composition JSON schema.",
                style = MaterialTheme.typography.bodySmall,
                color = StudioColors.TextSecondary
            )

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(280.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(StudioColors.BgDeep)
                    .border(1.dp, StudioColors.BorderSubtle, RoundedCornerShape(4.dp))
                    .verticalScroll(rememberScrollState())
                    .padding(8.dp)
            ) {
                BasicTextField(
                    value = editableJson,
                    onValueChange = {
                        editableJson = it
                        errorMsg = null
                    },
                    textStyle = TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = StudioColors.TextPrimary
                    ),
                    cursorBrush = SolidColor(StudioColors.AccentAmber),
                    modifier = Modifier.fillMaxWidth()
                )
            }

            if (errorMsg != null) {
                Text(
                    text = errorMsg!!,
                    style = MaterialTheme.typography.bodySmall,
                    color = StudioColors.PlayheadRed
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ToolPillButton(
                    label = "Copy JSON",
                    selected = false,
                    accentColor = StudioColors.AccentCyan,
                    onClick = {
                        clipboard.setText(AnnotatedString(editableJson))
                        onCopied()
                    },
                    modifier = Modifier.weight(1f)
                )
                ToolPillButton(
                    label = "Load JSON",
                    selected = true,
                    accentColor = StudioColors.AccentAmber,
                    onClick = {
                        val res = onApplyJson(editableJson)
                        res.onFailure { err ->
                            errorMsg = "Invalid JSON: ${err.message ?: "parse error"}"
                        }
                    },
                    modifier = Modifier.weight(1f)
                )
                ToolPillButton(
                    label = "Close",
                    selected = false,
                    onClick = onDismiss
                )
            }
        }
    }
}
