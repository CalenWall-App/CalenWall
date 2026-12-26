package com.rishu.therishuapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Wallpaper
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import com.rishu.therishuapp.ui.MainViewModel
import com.rishu.therishuapp.ui.screens.CalendarsScreen
import com.rishu.therishuapp.ui.screens.CustomizeScreen
import com.rishu.therishuapp.ui.screens.PreviewScreen
import com.rishu.therishuapp.ui.theme.TheRishuAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TheRishuAppTheme {
                TheRishuAppRoot()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TheRishuAppRoot(viewModel: MainViewModel = viewModel()) {
    val config by viewModel.wallpaperConfig.collectAsState()
    val sources by viewModel.calendarSources.collectAsState()
    val syncStatus by viewModel.syncStatus.collectAsState()
    val previewBitmap by viewModel.previewBitmap.collectAsState()
    val deviceCalendars by viewModel.deviceCalendars.collectAsState()
    val localEvents by viewModel.localEvents.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(title = { Text("CalenWall") })
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    icon = { Icon(Icons.Default.Wallpaper, contentDescription = null) },
                    label = { Text("Preview") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    icon = { Icon(Icons.Default.Palette, contentDescription = null) },
                    label = { Text("Customize") }
                )
                NavigationBarItem(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null) },
                    label = { Text("Calendars") }
                )
            }
        }
    ) { innerPadding ->
        AnimatedContent(
            targetState = selectedTab,
            modifier = Modifier.padding(innerPadding),
            transitionSpec = {
                val direction = if (targetState > initialState) 1 else -1
                (slideInHorizontally(animationSpec = tween(260)) { it / 3 * direction } +
                    fadeIn(animationSpec = tween(260))) togetherWith
                    (slideOutHorizontally(animationSpec = tween(220)) { -it / 3 * direction } +
                        fadeOut(animationSpec = tween(220)))
            },
            label = "tabTransition"
        ) { tab ->
            when (tab) {
                0 -> PreviewScreen(
                    viewModel = viewModel,
                    config = config,
                    syncStatus = syncStatus,
                    previewBitmap = previewBitmap,
                    isBusy = isBusy
                )
                1 -> CustomizeScreen(
                    viewModel = viewModel,
                    config = config
                )
                2 -> CalendarsScreen(
                    viewModel = viewModel,
                    sources = sources,
                    deviceCalendars = deviceCalendars,
                    localEvents = localEvents,
                    isBusy = isBusy
                )
            }
        }
    }
}
