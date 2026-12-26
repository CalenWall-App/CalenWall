package com.rishu.therishuapp.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.rishu.therishuapp.model.SyncStatus
import com.rishu.therishuapp.model.WallpaperConfig
import com.rishu.therishuapp.model.WallpaperTarget
import com.rishu.therishuapp.renderer.ScheduleWallpaperRenderer
import com.rishu.therishuapp.ui.MainViewModel
import java.text.DateFormat
import java.util.Date

@Composable
fun PreviewScreen(viewModel: MainViewModel) {
    val config by viewModel.wallpaperConfig.collectAsState()
    val events by viewModel.events.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val previewBitmap by viewModel.previewBitmap.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val context = LocalContext.current
    var pendingConfirmAction by remember { mutableStateOf<String?>(null) }
    var isDraggingPreview by remember { mutableStateOf(false) }

    val maxTopRatio = remember(config, events) {
        ScheduleWallpaperRenderer.computeMaxTopRatio(context, config, events)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), enabled = !isDraggingPreview)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Phone Wallpaper Preview Frame matching actual device aspect ratio
        val previewAspect = previewBitmap?.let {
            (it.width.toFloat() / it.height.toFloat()).coerceIn(0.35f, 0.75f)
        } ?: (9f / 20f)
        var previewHeightPx by remember { mutableStateOf(1f) }

        Box(
            modifier = Modifier
                .fillMaxWidth(0.68f)
                .aspectRatio(previewAspect)
                .clip(RoundedCornerShape(24.dp))
                .border(3.dp, Color(0xFF2D3748), RoundedCornerShape(24.dp))
                .background(Color(0xFFFAFAFA))
                .onSizeChanged { size -> previewHeightPx = size.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(maxTopRatio) {
                    detectVerticalDragGestures(
                        onDragStart = { isDraggingPreview = true },
                        onDragEnd = { isDraggingPreview = false },
                        onDragCancel = { isDraggingPreview = false }
                    ) { change, dragAmount ->
                        change.consume()
                        val deltaRatio = dragAmount / previewHeightPx
                        viewModel.updateConfig { cur ->
                            val base = cur.topPaddingRatio.coerceIn(0.03f, maxTopRatio)
                            cur.copy(
                                topPaddingRatio = (base + deltaRatio).coerceIn(0.03f, maxTopRatio)
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val bmp = previewBitmap
            if (bmp != null) {
                val imageBitmap = remember(bmp) { bmp.asImageBitmap() }
                Image(
                    bitmap = imageBitmap,
                    contentDescription = "Wallpaper Preview",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Fit
                )
            } else {
                CircularProgressIndicator()
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Drag preview up/down to position below clock (${(config.topPaddingRatio * 100).toInt()}%)",
            style = MaterialTheme.typography.labelSmall,
            color = Color.Gray
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Target Screen Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
        ) {
            WallpaperTarget.entries.forEach { target ->
                FilterChip(
                    selected = config.targetScreen == target,
                    onClick = { viewModel.updateConfig { it.copy(targetScreen = target) } },
                    label = { Text(target.label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Primary Actions
        Button(
            onClick = { pendingConfirmAction = "sync_apply" },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Sync, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (isBusy) "Working..." else "Sync Calendars & Set Wallpaper")
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { pendingConfirmAction = "apply_only" },
                enabled = !isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Wallpaper, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Apply Only")
            }

            OutlinedButton(
                onClick = { viewModel.saveWallpaperToGallery() },
                enabled = !isBusy,
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Download, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Save PNG")
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Sync Status Card
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text("Sync Status", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(4.dp))
                val lastSyncStr = if (syncStatus.lastSyncEpochMillis > 0L) {
                    DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                        .format(Date(syncStatus.lastSyncEpochMillis))
                } else {
                    "Not synced yet (showing sample schedule)"
                }
                Text(
                    text = "Last sync: $lastSyncStr",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
                if (syncStatus.syncedEventCount > 0) {
                    Text(
                        text = "Events loaded: ${syncStatus.syncedEventCount}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                syncStatus.lastError?.let { err ->
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }

    pendingConfirmAction?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingConfirmAction = null },
            title = { Text("Apply Wallpaper?") },
            text = {
                Text("This will update your ${config.targetScreen.label.lowercase()} wallpaper with your current CalenWall schedule.")
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingConfirmAction = null
                    if (action == "sync_apply") {
                        viewModel.syncAndApply(applyWallpaper = true)
                    } else {
                        viewModel.applyCurrentWallpaper()
                    }
                }) {
                    Text("Apply")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingConfirmAction = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}
