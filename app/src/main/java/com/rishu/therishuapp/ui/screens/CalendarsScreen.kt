package com.rishu.therishuapp.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.rishu.therishuapp.model.CalendarEvent
import com.rishu.therishuapp.model.CalendarSourcesConfig
import com.rishu.therishuapp.sync.DeviceCalendarInfo
import com.rishu.therishuapp.ui.MainViewModel

@Composable
fun CalendarsScreen(viewModel: MainViewModel) {
    val sources by viewModel.calendarSources.collectAsState()
    val deviceCalendars by viewModel.deviceCalendars.collectAsState()
    val localEvents by viewModel.localEvents.collectAsState()
    val kgmaDir by viewModel.kgmaDirectory.collectAsState()
    val isLoadingKgma by viewModel.isLoadingKgma.collectAsState()
    val isBusy by viewModel.isBusy.collectAsState()
    val context = LocalContext.current
    var showAddIcalDialog by remember { mutableStateOf(false) }
    var showAddCalDavDialog by remember { mutableStateOf(false) }
    var showLocalEventsDialog by remember { mutableStateOf(false) }
    var showExportKgmaDialog by remember { mutableStateOf(false) }

    val calendarPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.setDeviceCalendarEnabled(true)
        }
    }

    val writeCalendarPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        if (perms[Manifest.permission.READ_CALENDAR] == true &&
            perms[Manifest.permission.WRITE_CALENDAR] == true
        ) {
            viewModel.refreshDeviceCalendars()
            showExportKgmaDialog = true
        }
    }

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val task = GoogleSignIn.getSignedInAccountFromIntent(result.data)
        runCatching { task.result }.onSuccess { account ->
            account.email?.let { email ->
                viewModel.setGoogleAccount(email = email, useRestApi = true)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 0. Offline Mode & Local In-App Calendar
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Offline Mode", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Skip online sync (Google API / iCal / CalDAV) and use local calendars only",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    Switch(
                        checked = sources.offlineModeOnly,
                        onCheckedChange = { viewModel.setOfflineMode(it) }
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Local In-App Calendar", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Use events stored offline inside CalenWall (${localEvents.size} events)",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    Switch(
                        checked = sources.useLocalInAppCalendar,
                        onCheckedChange = { viewModel.setUseLocalInAppCalendar(it) }
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { showLocalEventsDialog = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Manage Local Calendar Events (${localEvents.size})")
                }
            }
        }

        // 0b. University Schedule (KGMA)
        Card(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("KGMA Class Schedule", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Fetch from kgma.kg/en/student/schedule",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    Switch(
                        checked = sources.kgma.enabled,
                        onCheckedChange = { viewModel.setKgmaEnabled(it) }
                    )
                }

                if (sources.kgma.enabled) {
                    if (isLoadingKgma) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Loading streams & groups...", style = MaterialTheme.typography.bodySmall)
                        }
                    } else if (kgmaDir == null) {
                        OutlinedButton(
                            onClick = { viewModel.loadKgmaDirectory() },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Load Streams, Courses & Groups")
                        }
                    } else {
                        val dir = kgmaDir!!
                        val faculties = dir.faculties
                        val courses = dir.coursesByFaculty[sources.kgma.facultyId].orEmpty()
                        val groups = dir.groupsByFacultyCourse[sources.kgma.facultyId]
                            ?.get(sources.kgma.course).orEmpty()

                        DropdownSelector(
                            label = "Stream / Faculty",
                            selectedText = sources.kgma.facultyName.ifBlank { "Select stream" },
                            items = faculties.map { it.id to it.name },
                            onSelect = { id, name -> viewModel.selectKgmaFaculty(id, name) }
                        )

                        DropdownSelector(
                            label = "Course",
                            selectedText = sources.kgma.course.ifBlank { "Select course" },
                            items = courses.map { it to "Course $it" },
                            onSelect = { c, _ -> viewModel.selectKgmaCourse(c) }
                        )

                        DropdownSelector(
                            label = "Group",
                            selectedText = sources.kgma.groupName.ifBlank { "Select group" },
                            items = groups.map { it.id to it.name },
                            onSelect = { id, name -> viewModel.selectKgmaGroup(id, name) }
                        )

                        Button(
                            onClick = { viewModel.fetchKgmaAndSwitchLayout() },
                            enabled = !isBusy && sources.kgma.groupId.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Sync, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Fetch & Show Today + 2 Days")
                        }

                        OutlinedButton(
                            onClick = {
                                val hasRead = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.READ_CALENDAR
                                ) == PackageManager.PERMISSION_GRANTED
                                val hasWrite = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.WRITE_CALENDAR
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasRead && hasWrite) {
                                    viewModel.refreshDeviceCalendars()
                                    showExportKgmaDialog = true
                                } else {
                                    writeCalendarPermLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.READ_CALENDAR,
                                            Manifest.permission.WRITE_CALENDAR
                                        )
                                    )
                                }
                            },
                            enabled = !isBusy && sources.kgma.groupId.isNotBlank(),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Save KGMA Classes to Phone/Google Calendar")
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Auto-refresh website", style = MaterialTheme.typography.bodyMedium)
                            Switch(
                                checked = sources.autoSyncEnabled,
                                onCheckedChange = { viewModel.setAutoSync(it, sources.syncIntervalMinutes) }
                            )
                        }
                    }
                }
            }
        }

        // 1. Device / Google Synced Calendars (Android CalendarContract)
        Card(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Phone & Google Calendars", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Reads Google Calendar & other accounts already synced on your phone",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    Switch(
                        checked = sources.useDeviceCalendar,
                        onCheckedChange = { enabled ->
                            if (enabled) {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.READ_CALENDAR
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    viewModel.setDeviceCalendarEnabled(true)
                                } else {
                                    calendarPermLauncher.launch(Manifest.permission.READ_CALENDAR)
                                }
                            } else {
                                viewModel.setDeviceCalendarEnabled(false)
                            }
                        }
                    )
                }

                if (sources.useDeviceCalendar && deviceCalendars.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text("Select calendars (none = all):", style = MaterialTheme.typography.labelMedium)
                    deviceCalendars.forEach { cal ->
                        val checked = cal.id in sources.selectedDeviceCalendarIds
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { viewModel.toggleDeviceCalendarId(cal.id) }
                            )
                            Column {
                                Text(cal.displayName, style = MaterialTheme.typography.bodyMedium)
                                if (cal.accountName.isNotBlank()) {
                                    Text(cal.accountName, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. Direct Google Calendar OAuth2 REST API
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Google Calendar Direct OAuth", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Connect directly via Google Sign-In (Calendar API v3)",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.Gray
                )
                Spacer(modifier = Modifier.height(10.dp))

                if (sources.googleAccountEmail != null) {
                    Text("Signed in: ${sources.googleAccountEmail}", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = sources.useGoogleRestApi,
                            onClick = {
                                viewModel.setGoogleAccount(sources.googleAccountEmail, !sources.useGoogleRestApi)
                            },
                            label = { Text(if (sources.useGoogleRestApi) "Enabled" else "Paused") }
                        )
                        TextButton(onClick = { viewModel.setGoogleAccount(null, false) }) {
                            Text("Disconnect")
                        }
                    }
                } else {
                    OutlinedButton(
                        onClick = {
                            val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
                                .requestEmail()
                                .requestScopes(Scope("https://www.googleapis.com/auth/calendar.readonly"))
                                .build()
                            val client = GoogleSignIn.getClient(context, gso)
                            googleSignInLauncher.launch(client.signInIntent)
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Sign in with Google")
                    }
                }
            }
        }

        // 3. iCal (.ics / webcal://) Feeds
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("iCal (.ics / webcal) Links", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Google secret iCal URL, Outlook, iCloud, or university timetable",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    IconButton(onClick = { showAddIcalDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add iCal")
                    }
                }

                sources.icalFeeds.forEach { feed ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = feed.enabled,
                            onCheckedChange = { viewModel.toggleIcalFeed(feed.id) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(feed.name, style = MaterialTheme.typography.bodyMedium)
                            Text(feed.url, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 1)
                        }
                        IconButton(onClick = { viewModel.removeIcalFeed(feed.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                }
            }
        }

        // 4. CalDAV Servers
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("CalDAV Accounts", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Nextcloud, iCloud, Fastmail, Radicale",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.Gray
                        )
                    }
                    IconButton(onClick = { showAddCalDavDialog = true }) {
                        Icon(Icons.Default.Add, contentDescription = "Add CalDAV")
                    }
                }

                sources.calDavAccounts.forEach { acc ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Switch(
                            checked = acc.enabled,
                            onCheckedChange = { viewModel.toggleCalDavAccount(acc.id) }
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(acc.name, style = MaterialTheme.typography.bodyMedium)
                            Text(acc.serverUrl, style = MaterialTheme.typography.bodySmall, color = Color.Gray, maxLines = 1)
                        }
                        IconButton(onClick = { viewModel.removeCalDavAccount(acc.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete")
                        }
                    }
                }
            }
        }

        // 5. Auto-Sync Schedule
        Card(
            modifier = Modifier.fillMaxWidth().animateContentSize(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-Update Wallpaper", style = MaterialTheme.typography.titleMedium)
                    Switch(
                        checked = sources.autoSyncEnabled,
                        onCheckedChange = { viewModel.setAutoSync(it, sources.syncIntervalMinutes) }
                    )
                }
                if (sources.autoSyncEnabled) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(15L to "15m", 60L to "1h", 360L to "6h", 1440L to "24h").forEach { (mins, label) ->
                            FilterChip(
                                selected = sources.syncIntervalMinutes == mins,
                                onClick = { viewModel.setAutoSync(true, mins) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        }

        Button(
            onClick = { viewModel.syncAndApply(applyWallpaper = true) },
            enabled = !isBusy,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Sync, contentDescription = null)
            Spacer(modifier = Modifier.width(8.dp))
            Text(if (isBusy) "Syncing..." else "Sync Now & Update Wallpaper")
        }
    }

    if (showAddIcalDialog) {
        var name by remember { mutableStateOf("") }
        var url by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddIcalDialog = false },
            title = { Text("Add iCal (.ics) Feed") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Name (e.g. Classes)") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        label = { Text("https://... or webcal://...") }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.addIcalFeed(name, url, "#517A53")
                    showAddIcalDialog = false
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddIcalDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddCalDavDialog) {
        var name by remember { mutableStateOf("") }
        var serverUrl by remember { mutableStateOf("") }
        var username by remember { mutableStateOf("") }
        var password by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddCalDavDialog = false },
            title = { Text("Add CalDAV Account") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Label") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("CalDAV Calendar URL") }
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username / Email") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("App Password") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.addCalDavAccount(name, serverUrl, username, password, "#3B6E8C")
                    showAddCalDavDialog = false
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddCalDavDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showLocalEventsDialog) {
        var title by remember { mutableStateOf("") }
        var location by remember { mutableStateOf("") }
        var dayOfWeek by remember { mutableStateOf(1) }
        var startHour by remember { mutableStateOf("9") }
        var startMin by remember { mutableStateOf("00") }
        var endHour by remember { mutableStateOf("10") }
        var endMin by remember { mutableStateOf("30") }
        var isBreak by remember { mutableStateOf(false) }

        val dayNames = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

        AlertDialog(
            onDismissRequest = { showLocalEventsDialog = false },
            title = { Text("Local Calendar Events") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Event Title") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = location,
                        onValueChange = { location = it },
                        label = { Text("Room / Location (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        dayNames.forEachIndexed { idx, label ->
                            FilterChip(
                                selected = dayOfWeek == idx + 1,
                                onClick = { dayOfWeek = idx + 1 },
                                label = { Text(label) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = startHour,
                            onValueChange = { startHour = it.filter(Char::isDigit).take(2) },
                            label = { Text("Start H") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = startMin,
                            onValueChange = { startMin = it.filter(Char::isDigit).take(2) },
                            label = { Text("Start M") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endHour,
                            onValueChange = { endHour = it.filter(Char::isDigit).take(2) },
                            label = { Text("End H") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endMin,
                            onValueChange = { endMin = it.filter(Char::isDigit).take(2) },
                            label = { Text("End M") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Break / Lunch block", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = isBreak, onCheckedChange = { isBreak = it })
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                val sh = (startHour.toIntOrNull() ?: 9).coerceIn(0, 23)
                                val sm = (startMin.toIntOrNull() ?: 0).coerceIn(0, 59)
                                val eh = (endHour.toIntOrNull() ?: 10).coerceIn(0, 23)
                                val em = (endMin.toIntOrNull() ?: 0).coerceIn(0, 59)
                                viewModel.addLocalEvent(
                                    title = title,
                                    location = location,
                                    dayOfWeek = dayOfWeek,
                                    startMinuteOfDay = sh * 60 + sm,
                                    endMinuteOfDay = eh * 60 + em,
                                    isBreak = isBreak
                                )
                                title = ""
                                location = ""
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Add Event")
                        }
                        OutlinedButton(
                            onClick = { viewModel.loadSampleIntoLocalEvents() }
                        ) {
                            Text("Load Sample")
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))
                    localEvents.forEach { ev ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(ev.title, style = MaterialTheme.typography.bodyMedium)
                                val dName = dayNames.getOrElse(ev.dayOfWeek - 1) { "Day" }
                                val timeStr = String.format(
                                    "%s %02d:%02d–%02d:%02d",
                                    dName,
                                    ev.startMinuteOfDay / 60,
                                    ev.startMinuteOfDay % 60,
                                    ev.endMinuteOfDay / 60,
                                    ev.endMinuteOfDay % 60
                                )
                                Text(timeStr, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                            }
                            IconButton(onClick = { viewModel.removeLocalEvent(ev.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Delete")
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLocalEventsDialog = false }) { Text("Done") }
            }
        )
    }

    if (showExportKgmaDialog) {
        AlertDialog(
            onDismissRequest = { showExportKgmaDialog = false },
            title = { Text("Choose Calendar to Save KGMA Classes") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (deviceCalendars.isEmpty()) {
                        Text("No writable calendars found on device.")
                    } else {
                        deviceCalendars.forEach { cal ->
                            OutlinedButton(
                                onClick = {
                                    showExportKgmaDialog = false
                                    viewModel.exportKgmaToDeviceCalendar(cal.id)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    Text(cal.displayName, style = MaterialTheme.typography.bodyMedium)
                                    if (cal.accountName.isNotBlank()) {
                                        Text(cal.accountName, style = MaterialTheme.typography.bodySmall, color = Color.Gray)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportKgmaDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun DropdownSelector(
    label: String,
    selectedText: String,
    items: List<Pair<String, String>>,
    onSelect: (id: String, name: String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selectedText,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null) },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
        )
        // Transparent overlay to ensure taps anywhere on the read-only field open the menu
        Box(
            modifier = Modifier
                .matchParentSize()
                .clickable { expanded = true }
        )
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            items.forEach { (id, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = {
                        expanded = false
                        onSelect(id, name)
                    }
                )
            }
        }
    }
}
