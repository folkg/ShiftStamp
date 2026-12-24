package com.shiftcalendar.app.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftcalendar.app.ui.components.CalendarSyncHelpDialog
import com.shiftcalendar.app.ui.components.DismissibleSnackbarHost
import com.shiftcalendar.app.ui.components.ReadOnlyCalendarBadge
import com.shiftcalendar.app.ui.components.detectInstalledCalendarApps
import com.shiftcalendar.app.ui.components.hasWritableLocalCalendar
import com.shiftcalendar.core.domain.model.CalendarAccountCategory
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.WeekStartPreference

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val exportLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.CreateDocument("application/json"),
        ) { uri ->
            if (uri != null) {
                viewModel.exportShiftTypes { context.contentResolver.openOutputStream(uri) }
            }
        }

    val importLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) {
                viewModel.importShiftTypes { context.contentResolver.openInputStream(uri) }
            }
        }

    SettingsScreen(
        uiState = uiState,
        onBack = onBack,
        onSelectTargetCalendar = viewModel::selectTargetCalendar,
        onToggleOverlayCalendar = viewModel::toggleOverlayCalendar,
        onRefreshCalendars = viewModel::refreshCalendars,
        onCreateLocalCalendar = viewModel::createLocalCalendar,
        onSelectWeekStart = viewModel::setWeekStart,
        onTriggerExport = { exportLauncher.launch("shiftstamp-backup.json") },
        onTriggerImport = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
        onDismissStatus = viewModel::dismissStatus,
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBack: () -> Unit,
    onSelectTargetCalendar: (CalendarId) -> Unit,
    onToggleOverlayCalendar: (CalendarId) -> Unit,
    onRefreshCalendars: () -> Unit,
    onSelectWeekStart: (WeekStartPreference) -> Unit,
    onTriggerExport: () -> Unit,
    onTriggerImport: () -> Unit,
    onDismissStatus: () -> Unit,
    modifier: Modifier = Modifier,
    onCreateLocalCalendar: () -> Unit = {},
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val currentOnDismissStatus by rememberUpdatedState(onDismissStatus)
    var showTargetPicker by remember { mutableStateOf(false) }
    var showOverlayPicker by remember { mutableStateOf(false) }
    var showWeekStartPicker by remember { mutableStateOf(false) }
    var showSyncHelp by remember { mutableStateOf(false) }

    LaunchedEffect(uiState.statusMessage?.id) {
        val status = uiState.statusMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(status.text)
        currentOnDismissStatus()
    }

    Box(modifier = modifier.fillMaxSize()) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = "Settings") },
                    navigationIcon = {
                        IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_btn")) {
                            Icon(imageVector = Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                        }
                    },
                )
            },
            snackbarHost = { DismissibleSnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            Column(
                modifier =
                    Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .verticalScroll(rememberScrollState()),
            ) {
                SectionLabel(text = "Calendars")
                ListItem(
                    headlineContent = { Text(text = "Shift Calendar") },
                    supportingContent = { Text(text = uiState.targetCalendarSummary) },
                    trailingContent =
                        if (uiState.isTargetCalendarReadOnly) {
                            { ReadOnlyCalendarBadge() }
                        } else {
                            null
                        },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { showTargetPicker = true }
                            .testTag("settings_shift_calendar_row"),
                )
                ListItem(
                    headlineContent = { Text(text = "Overlay Calendars") },
                    supportingContent = { Text(text = uiState.overlaySummary) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { showOverlayPicker = true }
                            .testTag("settings_overlay_calendars_row"),
                )
                ListItem(
                    headlineContent = { Text(text = "Week Start Day") },
                    supportingContent = { Text(text = weekStartLabel(uiState.weekStart)) },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable { showWeekStartPicker = true }
                            .testTag("settings_week_start_row"),
                )
                HorizontalDivider()
                SectionLabel(text = "Backup & Restore")
                ListItem(
                    headlineContent = { Text(text = "Back up shift types") },
                    supportingContent = { Text(text = "Save your shift types to a file") },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onTriggerExport)
                            .testTag("settings_export_btn"),
                )
                ListItem(
                    headlineContent = { Text(text = "Restore shift types") },
                    supportingContent = { Text(text = "Load shift types from a backup file") },
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onTriggerImport)
                            .testTag("settings_import_btn"),
                )
            }
        }

        if (showTargetPicker) {
            TargetCalendarPickerDialog(
                calendars = uiState.availableCalendars,
                selectedId = uiState.targetCalendarId,
                onSelect = onSelectTargetCalendar,
                onRefresh = onRefreshCalendars,
                onDismiss = { showTargetPicker = false },
                isCreatingLocalCalendar = uiState.isCreatingLocalCalendar,
                onCreateLocalCalendar = onCreateLocalCalendar,
                onOpenSyncHelp = { showSyncHelp = true },
            )
        }
        if (showOverlayPicker) {
            OverlayCalendarsPickerDialog(
                calendars = uiState.availableCalendars,
                selectedIds = uiState.overlayCalendarIds,
                onToggle = onToggleOverlayCalendar,
                onDismiss = { showOverlayPicker = false },
                excludedCalendarId = uiState.targetCalendarId,
                onRefresh = onRefreshCalendars,
            )
        }
        if (showWeekStartPicker) {
            WeekStartPickerDialog(
                selected = uiState.weekStart,
                onSelect = onSelectWeekStart,
                onDismiss = { showWeekStartPicker = false },
            )
        }
        if (showSyncHelp) {
            val detectedApps = remember(context) { detectInstalledCalendarApps(context) }
            val hasOutlookCalendar =
                uiState.availableCalendars.any { cal -> cal.category == CalendarAccountCategory.OUTLOOK }
            CalendarSyncHelpDialog(
                detectedApps = detectedApps,
                hasOutlookCalendar = hasOutlookCalendar,
                onDismiss = { showSyncHelp = false },
                showCreateLocalAction = !hasWritableLocalCalendar(uiState.availableCalendars),
                onCreateLocalCalendar = onCreateLocalCalendar,
            )
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
    )
}
