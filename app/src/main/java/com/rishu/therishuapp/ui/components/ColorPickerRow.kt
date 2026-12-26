package com.rishu.therishuapp.ui.components

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.rishu.therishuapp.renderer.ScheduleWallpaperRenderer

private val fullPaletteSwatches = listOf(
    "#FFFFFF", "#F8FAFC", "#E5E7EB", "#9CA3AF", "#4B5563", "#111827",
    "#517A53", "#2E7D32", "#0F766E", "#0284C7", "#1D4ED8", "#312E81",
    "#6B4E71", "#7E22CE", "#BE185D", "#DC2626", "#EA580C", "#D97706",
    "#FEF3C7", "#DCFCE7", "#DBEAFE", "#FCE7F3", "#EDE9FE", "#FFEDD5"
)

@Composable
fun ColorPickerRow(
    label: String,
    selectedHex: String,
    presets: List<String>,
    onColorSelected: (String) -> Unit
) {
    var showPaletteDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                text = "More Colors",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable { showPaletteDialog = true }
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            presets.forEach { hex ->
                val isSelected = hex.equals(selectedHex, ignoreCase = true)
                val colorInt = ScheduleWallpaperRenderer.parseColorSafe(hex, "#517A53")
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(colorInt))
                        .border(
                            width = if (isSelected) 3.dp else 1.dp,
                            color = if (isSelected) MaterialTheme.colorScheme.primary else Color.LightGray,
                            shape = CircleShape
                        )
                        .clickable { onColorSelected(hex) }
                )
            }
            TextButton(onClick = { showPaletteDialog = true }) {
                Text("Palette")
            }
        }
    }

    if (showPaletteDialog) {
        val initialInt = ScheduleWallpaperRenderer.parseColorSafe(selectedHex, "#517A53")
        val initialHsv = FloatArray(3).also { AndroidColor.colorToHSV(initialInt, it) }

        var hue by remember { mutableFloatStateOf(initialHsv[0]) }
        var sat by remember { mutableFloatStateOf(initialHsv[1]) }
        var value by remember { mutableFloatStateOf(initialHsv[2]) }
        var hexInput by remember { mutableStateOf(selectedHex.uppercase()) }

        fun syncHexFromHsv() {
            val argb = AndroidColor.HSVToColor(floatArrayOf(hue, sat, value))
            hexInput = String.format("#%06X", 0xFFFFFF and argb)
        }

        val currentColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, sat, value)))

        AlertDialog(
            onDismissRequest = { showPaletteDialog = false },
            title = { Text("Choose Color") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    // 2D Saturation / Brightness canvas
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Color.LightGray, RoundedCornerShape(12.dp))
                    ) {
                        Canvas(
                            modifier = Modifier
                                .matchParentSize()
                                .pointerInput(hue) {
                                    detectTapGestures { offset ->
                                        sat = (offset.x / size.width).coerceIn(0f, 1f)
                                        value = 1f - (offset.y / size.height).coerceIn(0f, 1f)
                                        syncHexFromHsv()
                                    }
                                }
                                .pointerInput(hue) {
                                    detectDragGestures { change, _ ->
                                        change.consume()
                                        sat = (change.position.x / size.width).coerceIn(0f, 1f)
                                        value = 1f - (change.position.y / size.height).coerceIn(0f, 1f)
                                        syncHexFromHsv()
                                    }
                                }
                        ) {
                            val hueColor = Color(AndroidColor.HSVToColor(floatArrayOf(hue, 1f, 1f)))
                            drawRect(Brush.horizontalGradient(listOf(Color.White, hueColor)))
                            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black)))
                            drawCircle(
                                color = Color.White,
                                radius = 10f,
                                center = Offset(sat * size.width, (1f - value) * size.height)
                            )
                        }
                    }

                    // Hue Slider
                    Text("Hue", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = hue,
                        onValueChange = {
                            hue = it
                            syncHexFromHsv()
                        },
                        valueRange = 0f..360f
                    )

                    // Multi-color Swatch Grid (24 colors)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        fullPaletteSwatches.chunked(6).forEach { rowColors ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                rowColors.forEach { hex ->
                                    val cInt = ScheduleWallpaperRenderer.parseColorSafe(hex, "#517A53")
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(Color(cInt))
                                            .border(1.dp, Color.LightGray, CircleShape)
                                            .clickable {
                                                val hsv = FloatArray(3)
                                                AndroidColor.colorToHSV(cInt, hsv)
                                                hue = hsv[0]
                                                sat = hsv[1]
                                                value = hsv[2]
                                                hexInput = hex
                                            }
                                    )
                                }
                            }
                        }
                    }

                    // Preview + Optional Hex
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(currentColor)
                                .border(1.dp, Color.Gray, CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        OutlinedTextField(
                            value = hexInput,
                            onValueChange = { raw ->
                                hexInput = raw
                                val parsed = runCatching {
                                    val norm = if (raw.startsWith("#")) raw else "#$raw"
                                    AndroidColor.parseColor(norm)
                                }.getOrNull()
                                if (parsed != null) {
                                    val hsv = FloatArray(3)
                                    AndroidColor.colorToHSV(parsed, hsv)
                                    hue = hsv[0]
                                    sat = hsv[1]
                                    value = hsv[2]
                                }
                            },
                            label = { Text("Hex") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    val argb = currentColor.toArgb()
                    onColorSelected(String.format("#%06X", 0xFFFFFF and argb))
                    showPaletteDialog = false
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPaletteDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}
