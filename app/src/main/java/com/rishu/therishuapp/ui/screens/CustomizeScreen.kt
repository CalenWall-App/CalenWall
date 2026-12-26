package com.rishu.therishuapp.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rishu.therishuapp.model.BackgroundType
import com.rishu.therishuapp.model.DaysRange
import com.rishu.therishuapp.model.WallpaperConfig
import com.rishu.therishuapp.model.WallpaperLayoutMode
import com.rishu.therishuapp.ui.MainViewModel
import com.rishu.therishuapp.ui.components.ColorPickerRow
import kotlin.math.roundToInt

@Composable
fun CustomizeScreen(viewModel: MainViewModel) {
    val config by viewModel.wallpaperConfig.collectAsState()
    val context = LocalContext.current
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }
            viewModel.updateConfig {
                it.copy(
                    backgroundType = BackgroundType.CUSTOM_IMAGE,
                    customImageUri = uri.toString()
                )
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Background Section
        item("bg") {
        SectionCard("Background & Custom Wallpaper") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = config.backgroundType == BackgroundType.SOLID,
                    onClick = { viewModel.updateConfig { it.copy(backgroundType = BackgroundType.SOLID) } },
                    label = { Text("Solid Color") }
                )
                FilterChip(
                    selected = config.backgroundType == BackgroundType.CUSTOM_IMAGE,
                    onClick = { viewModel.updateConfig { it.copy(backgroundType = BackgroundType.CUSTOM_IMAGE) } },
                    label = { Text("Custom Image") }
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (config.backgroundType == BackgroundType.SOLID) {
                ColorPickerRow(
                    label = "Background Color",
                    selectedHex = config.backgroundColorHex,
                    presets = listOf("#FAFAFA", "#FFFFFF", "#F3F4F6", "#111827", "#1E293B", "#FFFBEB", "#F0FDF4"),
                    onColorSelected = { hex -> viewModel.updateConfig { it.copy(backgroundColorHex = hex) } }
                )
            } else {
                Button(
                    onClick = { imagePickerLauncher.launch(arrayOf("image/*")) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (config.customImageUri == null) "Choose Custom Wallpaper" else "Change Custom Wallpaper")
                }
                Spacer(modifier = Modifier.height(8.dp))
                SliderRow(
                    label = "Background Dim Overlay",
                    value = config.backgroundDimAlpha,
                    valueRange = 0f..0.85f,
                    displayValue = "${(config.backgroundDimAlpha * 100).roundToInt()}%",
                    onValueChange = { v -> viewModel.updateConfig { it.copy(backgroundDimAlpha = v) } }
                )
            }
        }
        }

        // 2. Event Boxes Customization
        item("boxes") {
        SectionCard("Event Boxes Style") {
            ColorPickerRow(
                label = "Event Box Color",
                selectedHex = config.boxColorHex,
                presets = listOf("#517A53", "#2E5A88", "#6B4E71", "#B45309", "#1F2937", "#0F766E", "#BE123C"),
                onColorSelected = { hex -> viewModel.updateConfig { it.copy(boxColorHex = hex) } }
            )
            ColorPickerRow(
                label = "Break Box Color",
                selectedHex = config.breakBoxColorHex,
                presets = listOf("#E5E7EB", "#D1D5DB", "#F3F4F6", "#374151", "#FDE68A"),
                onColorSelected = { hex -> viewModel.updateConfig { it.copy(breakBoxColorHex = hex) } }
            )
            ColorPickerRow(
                label = "Box Text Color",
                selectedHex = config.boxTextColorHex,
                presets = listOf("#FFFFFF", "#111827", "#F9FAFB", "#FEF3C7"),
                onColorSelected = { hex -> viewModel.updateConfig { it.copy(boxTextColorHex = hex) } }
            )

            SliderRow(
                label = "Box Opacity",
                value = config.boxAlpha,
                valueRange = 0.25f..1.0f,
                displayValue = "${(config.boxAlpha * 100).roundToInt()}%",
                onValueChange = { v -> viewModel.updateConfig { it.copy(boxAlpha = v) } }
            )
            SliderRow(
                label = "Box Corner Radius",
                value = config.boxCornerRadiusDp,
                valueRange = 0f..24f,
                displayValue = "${config.boxCornerRadiusDp.roundToInt()}dp",
                onValueChange = { v -> viewModel.updateConfig { it.copy(boxCornerRadiusDp = v) } }
            )
            FontSizeRow(
                label = "Event / Box Font Size",
                value = config.boxFontSizeScale,
                onValueChange = { v -> viewModel.updateConfig { it.copy(boxFontSizeScale = v) } }
            )
            FontSizeRow(
                label = "Title & Labels Font Size",
                value = config.headerFontSizeScale,
                onValueChange = { v -> viewModel.updateConfig { it.copy(headerFontSizeScale = v) } }
            )

            ToggleRow(
                label = "Use Calendar/Event Colors",
                checked = config.useEventColors,
                onCheckedChange = { c -> viewModel.updateConfig { it.copy(useEventColors = c) } }
            )
            ToggleRow(
                label = "Show Room / Location",
                checked = config.showLocation,
                onCheckedChange = { c -> viewModel.updateConfig { it.copy(showLocation = c) } }
            )
            ToggleRow(
                label = "Show Time Inside Box",
                checked = config.showTimeInBox,
                onCheckedChange = { c -> viewModel.updateConfig { it.copy(showTimeInBox = c) } }
            )
        }
        }

        // 3. Header, Footer & Grid
        item("grid") {
        SectionCard("Header, Footer & Grid") {
            OutlinedTextField(
                value = config.title,
                onValueChange = { t -> viewModel.updateConfig { it.copy(title = t) } },
                label = { Text("Title") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = config.subtitle,
                onValueChange = { s -> viewModel.updateConfig { it.copy(subtitle = s) } },
                label = { Text("Subtitle") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = config.footer,
                onValueChange = { f -> viewModel.updateConfig { it.copy(footer = f) } },
                label = { Text("Footer Name / Text") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(10.dp))

            ColorPickerRow(
                label = "Title & Accent Color",
                selectedHex = config.headerColorHex,
                presets = listOf("#4E6851", "#1E293B", "#FFFFFF", "#2E5A88", "#6B4E71", "#B45309"),
                onColorSelected = { hex -> viewModel.updateConfig { it.copy(headerColorHex = hex) } }
            )
            ColorPickerRow(
                label = "Time & Subtitle Color",
                selectedHex = config.timeLabelColorHex,
                presets = listOf("#4A5568", "#111827", "#E2E8F0", "#FFFFFF", "#64748B"),
                onColorSelected = { hex -> viewModel.updateConfig { it.copy(timeLabelColorHex = hex) } }
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text("Wallpaper Layout", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WallpaperLayoutMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.layoutMode == mode,
                        onClick = { viewModel.updateConfig { it.copy(layoutMode = mode) } },
                        label = { Text(mode.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text("Days Shown (Weekly Grid)", style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DaysRange.entries.forEach { range ->
                    FilterChip(
                        selected = config.daysRange == range,
                        onClick = { viewModel.updateConfig { it.copy(daysRange = range) } },
                        label = { Text(range.label) }
                    )
                }
            }

            ToggleRow(
                label = "Auto-fit Hours to Events",
                checked = config.autoFitHours,
                onCheckedChange = { c -> viewModel.updateConfig { it.copy(autoFitHours = c) } }
            )
            ToggleRow(
                label = "Show Grid Lines",
                checked = config.showGridLines,
                onCheckedChange = { c -> viewModel.updateConfig { it.copy(showGridLines = c) } }
            )

            SliderRow(
                label = "Top Position (Below Clock)",
                value = config.topPaddingRatio,
                valueRange = 0.03f..0.60f,
                displayValue = "${(config.topPaddingRatio * 100).roundToInt()}%",
                onValueChange = { v -> viewModel.updateConfig { it.copy(topPaddingRatio = v) } }
            )
            SliderRow(
                label = "Bottom Safe Padding",
                value = config.bottomPaddingRatio,
                valueRange = 0.02f..0.35f,
                displayValue = "${(config.bottomPaddingRatio * 100).roundToInt()}%",
                onValueChange = { v -> viewModel.updateConfig { it.copy(bottomPaddingRatio = v) } }
            )
            SliderRow(
                label = "Schedule Scale (Anti-Crop Margin)",
                value = config.contentScaleRatio,
                valueRange = 0.72f..1.0f,
                displayValue = "${(config.contentScaleRatio * 100).roundToInt()}%",
                onValueChange = { v -> viewModel.updateConfig { it.copy(contentScaleRatio = v) } }
            )
        }
        }

        item("reset") {
        OutlinedButton(
            onClick = { viewModel.resetDesignToDefault() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.RestartAlt, contentDescription = null)
            Spacer(modifier = Modifier.width(6.dp))
            Text("Reset Style to Sample Default")
        }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun FontSizeRow(
    label: String,
    value: Float,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { onValueChange((value - 0.1f).coerceIn(0.6f, 1.8f)) }) {
                    Text("−")
                }
                Text(
                    "${(value * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                TextButton(onClick = { onValueChange((value + 0.1f).coerceIn(0.6f, 1.8f)) }) {
                    Text("+")
                }
            }
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = 0.6f..1.8f)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    displayValue: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(displayValue, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
        }
        Slider(value = value, onValueChange = onValueChange, valueRange = valueRange)
    }
}

@Composable
private fun ToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
