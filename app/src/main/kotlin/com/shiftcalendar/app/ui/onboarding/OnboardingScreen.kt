package com.shiftcalendar.app.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.shiftcalendar.app.ui.components.CalendarSyncHelpDialog
import com.shiftcalendar.app.ui.components.NotSyncedCalendarBadge
import com.shiftcalendar.app.ui.components.NotSyncedCalendarHintCard
import com.shiftcalendar.app.ui.components.ReadOnlyCalendarBadge
import com.shiftcalendar.app.ui.components.detectInstalledCalendarApps
import com.shiftcalendar.app.ui.components.groupCalendarsByCategory
import com.shiftcalendar.app.ui.components.hasWritableLocalCalendar
import com.shiftcalendar.app.ui.home.formatDetailedSchedule
import com.shiftcalendar.app.ui.shifttypes.ShiftTypeDraft
import com.shiftcalendar.app.ui.shifttypes.ShiftTypeEditorDialog
import com.shiftcalendar.app.ui.theme.ShiftMotion
import com.shiftcalendar.core.domain.model.CalendarAccountCategory
import com.shiftcalendar.core.domain.model.CalendarDescriptor
import com.shiftcalendar.core.domain.model.CalendarId
import com.shiftcalendar.core.domain.model.ShiftType
import com.shiftcalendar.core.domain.model.ShiftTypeId
import com.shiftcalendar.core.domain.time.ScheduleCalculator
import kotlinx.collections.immutable.ImmutableList

@Composable
fun OnboardingRoute(
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionLauncher =
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestMultiplePermissions(),
        ) { results ->
            val granted =
                results[Manifest.permission.READ_CALENDAR] == true &&
                    results[Manifest.permission.WRITE_CALENDAR] == true
            viewModel.syncPermission(granted)
        }

    LaunchedEffect(Unit) {
        viewModel.syncPermission(hasCalendarPermissions(context))
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.syncPermission(hasCalendarPermissions(context))
    }

    OnboardingScreen(
        uiState = uiState,
        onGrantPermission = {
            permissionLauncher.launch(
                arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR),
            )
        },
        onOpenAppSettings = { openAppSettings(context) },
        onRefreshCalendars = viewModel::refreshCalendars,
        onCreateLocalCalendar = viewModel::createLocalCalendar,
        onSelectTargetCalendar = viewModel::selectTargetCalendar,
        onToggleOverlayCalendar = viewModel::toggleOverlayCalendar,
        onStepChange = viewModel::goToStep,
        onAddStarterType = viewModel::addStarterType,
        onUpdateStarterType = viewModel::updateStarterType,
        onRemoveStarterType = viewModel::removeStarterType,
        onFinish = { viewModel.finishOnboarding(onComplete) },
        modifier = modifier,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(
    uiState: OnboardingUiState,
    onGrantPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRefreshCalendars: () -> Unit,
    onSelectTargetCalendar: (CalendarId) -> Unit,
    onToggleOverlayCalendar: (CalendarId) -> Unit,
    onStepChange: (OnboardingStep) -> Unit,
    onAddStarterType: (ShiftTypeDraft) -> Unit,
    onUpdateStarterType: (ShiftType, ShiftTypeDraft) -> Unit,
    onRemoveStarterType: (ShiftTypeId) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    onCreateLocalCalendar: () -> Unit = {},
) {
    val context = LocalContext.current
    var showSyncHelp by remember { mutableStateOf(false) }

    val previousStep =
        when (uiState.step) {
            OnboardingStep.PERMISSION,
            OnboardingStep.TARGET_CALENDAR,
            -> null

            OnboardingStep.OVERLAY_CALENDARS -> OnboardingStep.TARGET_CALENDAR

            OnboardingStep.STARTER_TYPES -> OnboardingStep.OVERLAY_CALENDARS
        }
    BackHandler(enabled = previousStep != null) {
        previousStep?.let(onStepChange)
    }

    val targetProgress = (uiState.step.ordinal + 1f) / OnboardingStep.entries.size.toFloat()
    val animatedProgress by animateFloatAsState(
        targetValue = targetProgress,
        animationSpec = ShiftMotion.spatialDefault(),
        label = "onboarding_step_progress",
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(text = "Set Up ShiftStamp") },
                )
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
    ) { innerPadding ->
        AnimatedContent(
            targetState = uiState.step,
            transitionSpec = {
                val isForward = targetState.ordinal >= initialState.ordinal
                val enter =
                    slideInHorizontally(animationSpec = ShiftMotion.navSlideOffset()) { width ->
                        if (isForward) width / ONBOARDING_SLIDE_DIVISOR else -width / ONBOARDING_SLIDE_DIVISOR
                    } + fadeIn(animationSpec = ShiftMotion.navEnterFade())
                val exit =
                    slideOutHorizontally(animationSpec = ShiftMotion.navSlideOffset()) { width ->
                        if (isForward) -width / ONBOARDING_SLIDE_DIVISOR else width / ONBOARDING_SLIDE_DIVISOR
                    } + fadeOut(animationSpec = ShiftMotion.navExitFade())
                enter togetherWith exit
            },
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
            label = "onboarding_step_transition",
        ) { step ->
            when (step) {
                OnboardingStep.PERMISSION -> {
                    PermissionStepContent(
                        onGrantPermission = onGrantPermission,
                        onOpenAppSettings = onOpenAppSettings,
                    )
                }

                OnboardingStep.TARGET_CALENDAR -> {
                    TargetCalendarStepContent(
                        uiState = uiState,
                        onRefresh = onRefreshCalendars,
                        onCreateLocalCalendar = onCreateLocalCalendar,
                        onOpenSyncHelp = { showSyncHelp = true },
                        onSelectCalendar = onSelectTargetCalendar,
                        onContinue = { onStepChange(OnboardingStep.OVERLAY_CALENDARS) },
                    )
                }

                OnboardingStep.OVERLAY_CALENDARS -> {
                    OverlayCalendarsStepContent(
                        uiState = uiState,
                        onRefresh = onRefreshCalendars,
                        onToggleOverlay = onToggleOverlayCalendar,
                        onBack = { onStepChange(OnboardingStep.TARGET_CALENDAR) },
                        onNext = { onStepChange(OnboardingStep.STARTER_TYPES) },
                    )
                }

                OnboardingStep.STARTER_TYPES -> {
                    StarterTypesStepContent(
                        starterTypes = uiState.starterTypes,
                        onAddType = onAddStarterType,
                        onUpdateType = onUpdateStarterType,
                        onRemoveType = onRemoveStarterType,
                        onBack = { onStepChange(OnboardingStep.OVERLAY_CALENDARS) },
                        onFinish = onFinish,
                    )
                }
            }
        }
    }

    if (showSyncHelp) {
        val detectedApps = remember(context) { detectInstalledCalendarApps(context) }
        val hasOutlookCalendar =
            uiState.calendars.any { cal -> cal.category == CalendarAccountCategory.OUTLOOK }
        CalendarSyncHelpDialog(
            detectedApps = detectedApps,
            hasOutlookCalendar = hasOutlookCalendar,
            onDismiss = { showSyncHelp = false },
            showCreateLocalAction = !hasWritableLocalCalendar(uiState.calendars),
            onCreateLocalCalendar = onCreateLocalCalendar,
        )
    }
}

@Composable
private fun PermissionStepContent(
    onGrantPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Filled.CalendarMonth,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(56.dp),
        )
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "Sync Shifts With Your Calendar",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text =
                "ShiftStamp reads and writes events in the device calendar you choose so your shifts " +
                    "work offline and sync seamlessly with any connected calendar account.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            onClick = onGrantPermission,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_grant_btn"),
        ) {
            Text(text = "Grant Calendar Access")
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedButton(
            onClick = onOpenAppSettings,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_settings_btn"),
        ) {
            Text(text = "Open App Settings")
        }
    }
}

@Composable
private fun TargetCalendarStepContent(
    uiState: OnboardingUiState,
    onRefresh: () -> Unit,
    onCreateLocalCalendar: () -> Unit,
    onOpenSyncHelp: () -> Unit,
    onSelectCalendar: (CalendarId) -> Unit,
    onContinue: () -> Unit,
) {
    val groupedCalendars = remember(uiState.calendars) { groupCalendarsByCategory(uiState.calendars) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Pick Your Shift Calendar",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(
                onClick = onRefresh,
                modifier = Modifier.testTag("onboarding_refresh_btn"),
            ) {
                Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Refresh list")
            }
        }
        Text(
            text = "Choose a synced or local calendar to manage shifts, or a shared calendar to view.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        uiState.errorMessage?.let { msg ->
            Text(text = msg, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (uiState.isLoadingCalendars) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else if (groupedCalendars.isEmpty()) {
            Box(modifier = Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "No calendars found yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = onCreateLocalCalendar,
                        enabled = !uiState.isCreatingLocalCalendar,
                        modifier = Modifier.testTag("onboarding_create_local_btn"),
                    ) {
                        Text(text = "Create local 'Shifts' calendar")
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f).testTag("onboarding_calendar_list"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                groupedCalendars.forEach { group ->
                    item(key = "header_${group.category.name}") {
                        Text(
                            text = group.title,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    items(items = group.calendars, key = { cal -> cal.id.value }) { cal ->
                        CalendarRadioRow(
                            calendar = cal,
                            selected = cal.id == uiState.selectedTargetCalendarId,
                            onSelect = { onSelectCalendar(cal.id) },
                        )
                    }
                }
            }
        }
        TextButton(
            onClick = onOpenSyncHelp,
            modifier = Modifier.align(Alignment.Start).testTag("onboarding_sync_help_btn"),
        ) {
            Text(text = "Missing a calendar? Sync tips")
        }
        Button(
            onClick = onContinue,
            enabled = uiState.selectedTargetCalendarId != null,
            modifier = Modifier.fillMaxWidth().testTag("onboarding_next_to_overlays_btn"),
        ) {
            Text(text = "Continue")
        }
    }
}

@Composable
private fun CalendarRadioRow(
    calendar: CalendarDescriptor,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    Card(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onSelect)
                .testTag("target_cal_${calendar.id.value}"),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(calendar.color.value)),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = calendar.displayName, style = MaterialTheme.typography.bodyLarge)
                Text(
                    text = calendar.accountLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            when {
                !calendar.isSynced -> {
                    NotSyncedCalendarBadge()
                    Spacer(modifier = Modifier.width(6.dp))
                }

                !calendar.isWritable -> {
                    ReadOnlyCalendarBadge()
                    Spacer(modifier = Modifier.width(6.dp))
                }
            }
            RadioButton(selected = selected, onClick = onSelect)
        }
    }
}

@Composable
private fun OverlayCalendarsStepContent(
    uiState: OnboardingUiState,
    onRefresh: () -> Unit,
    onToggleOverlay: (CalendarId) -> Unit,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    val overlayCandidates =
        remember(uiState.calendars, uiState.selectedTargetCalendarId) {
            uiState.calendars.filter { cal -> cal.id != uiState.selectedTargetCalendarId }
        }
    val groupedOverlays = remember(overlayCandidates) { groupCalendarsByCategory(overlayCandidates) }
    val hasUnsynced = overlayCandidates.any { cal -> !cal.isSynced }
    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Overlay Calendars (Optional)",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            IconButton(onClick = onRefresh) {
                Icon(imageVector = Icons.Filled.Refresh, contentDescription = "Refresh list")
            }
        }
        Text(
            text = "Choose other calendars to show read-only underneath your shifts.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            groupedOverlays.forEach { group ->
                item(key = "ov_header_${group.category.name}") {
                    Text(
                        text = group.title,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                items(items = group.calendars, key = { cal -> "ov_${cal.id.value}" }) { cal ->
                    val checked = cal.id in uiState.selectedOverlayCalendarIds
                    Card(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .clickable { onToggleOverlay(cal.id) }
                                .testTag("overlay_cal_${cal.id.value}"),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier =
                                    Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(Color(cal.color.value)),
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = cal.displayName, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = cal.accountLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (!cal.isSynced) {
                                NotSyncedCalendarBadge()
                                Spacer(modifier = Modifier.width(6.dp))
                            }
                            Checkbox(checked = checked, onCheckedChange = { onToggleOverlay(cal.id) })
                        }
                    }
                }
            }
        }
        if (hasUnsynced) {
            NotSyncedCalendarHintCard()
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                Text(text = "Back")
            }
            TextButton(
                onClick = onNext,
                modifier = Modifier.testTag("onboarding_skip_overlays_btn"),
            ) {
                Text(text = "Skip")
            }
            Button(
                onClick = onNext,
                modifier = Modifier.weight(1f).testTag("onboarding_next_to_types_btn"),
            ) {
                Text(text = "Continue")
            }
        }
    }
}

@Composable
private fun StarterTypesStepContent(
    starterTypes: ImmutableList<ShiftType>,
    onAddType: (ShiftTypeDraft) -> Unit,
    onUpdateType: (ShiftType, ShiftTypeDraft) -> Unit,
    onRemoveType: (ShiftTypeId) -> Unit,
    onBack: () -> Unit,
    onFinish: () -> Unit,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var editingType by remember { mutableStateOf<ShiftType?>(null) }

    Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "Starter Shift Types",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold,
            )
            TextButton(onClick = { showAddDialog = true }) {
                Icon(imageVector = Icons.Filled.Add, contentDescription = null)
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = "Add")
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(items = starterTypes, key = { item -> item.id.value }) { type ->
                val fg =
                    if (ScheduleCalculator.shouldUseLightForeground(type.color)) {
                        Color.White
                    } else {
                        Color(DARK_TILE_INK_ARGB)
                    }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier =
                                Modifier
                                    .size(width = 52.dp, height = 36.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(type.color.value)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(text = type.shortCode.value, color = fg, fontWeight = FontWeight.Bold)
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(text = type.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                text = formatDetailedSchedule(type.defaultSchedule),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        IconButton(onClick = { editingType = type }) {
                            Icon(imageVector = Icons.Filled.Edit, contentDescription = "Edit")
                        }
                        IconButton(onClick = { onRemoveType(type.id) }) {
                            Icon(imageVector = Icons.Filled.DeleteOutline, contentDescription = "Remove")
                        }
                    }
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onBack, modifier = Modifier.weight(1f)) {
                Text(text = "Back")
            }
            Button(
                onClick = onFinish,
                modifier = Modifier.weight(1f).testTag("onboarding_start_btn"),
            ) {
                Text(text = "Start")
            }
        }
    }

    if (showAddDialog) {
        ShiftTypeEditorDialog(
            existingType = null,
            onSave = { draft ->
                onAddType(draft)
                showAddDialog = false
            },
            onDismiss = { showAddDialog = false },
        )
    }

    editingType?.let { target ->
        ShiftTypeEditorDialog(
            existingType = target,
            onSave = { draft ->
                onUpdateType(target, draft)
                editingType = null
            },
            onDismiss = { editingType = null },
        )
    }
}

private fun hasCalendarPermissions(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_CALENDAR) ==
        PackageManager.PERMISSION_GRANTED

private fun openAppSettings(context: Context) {
    val intent =
        Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        )
    context.startActivity(intent)
}

private const val DARK_TILE_INK_ARGB = 0xFF111318
private const val ONBOARDING_SLIDE_DIVISOR = 6
