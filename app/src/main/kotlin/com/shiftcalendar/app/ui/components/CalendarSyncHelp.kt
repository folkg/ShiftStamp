package com.shiftcalendar.app.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shiftcalendar.core.domain.model.CalendarAccountCategory
import com.shiftcalendar.core.domain.model.CalendarDescriptor

@Immutable
data class DetectedCalendarApps(
    val hasGoogleCalendar: Boolean = false,
    val hasOutlook: Boolean = false,
    val hasDavx5: Boolean = false,
)

data class CalendarDisplayGroup(
    val category: CalendarAccountCategory,
    val title: String,
    val calendars: List<CalendarDescriptor>,
)

fun groupCalendarsByCategory(calendars: List<CalendarDescriptor>): List<CalendarDisplayGroup> {
    val grouped = calendars.groupBy { cal -> cal.category }
    return listOf(
        CalendarAccountCategory.LOCAL to "On this device (Local)",
        CalendarAccountCategory.GOOGLE to "Google",
        CalendarAccountCategory.OUTLOOK to "Outlook / Exchange",
        CalendarAccountCategory.OTHER to "Other calendars",
    ).mapNotNull { (category, title) ->
        val items = grouped[category].orEmpty()
        if (items.isEmpty()) null else CalendarDisplayGroup(category, title, items)
    }
}

fun hasWritableLocalCalendar(calendars: List<CalendarDescriptor>): Boolean =
    calendars.any { cal -> cal.isWritable && cal.category == CalendarAccountCategory.LOCAL }

fun detectInstalledCalendarApps(context: Context): DetectedCalendarApps =
    DetectedCalendarApps(
        hasGoogleCalendar = isPackageInstalled(context, GOOGLE_CALENDAR_PKG),
        hasOutlook = isPackageInstalled(context, OUTLOOK_PKG),
        hasDavx5 = isPackageInstalled(context, DAVX5_PKG),
    )

@Composable
fun CalendarSyncHelpDialog(
    detectedApps: DetectedCalendarApps,
    hasOutlookCalendar: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    showCreateLocalAction: Boolean = false,
    onCreateLocalCalendar: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier.testTag("calendar_sync_help_dialog"),
        title = {
            Text(
                text = "Calendar Sync Guide",
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "ShiftStamp reads and writes directly through your device's calendars:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (detectedApps.hasOutlook || hasOutlookCalendar) {
                    val outlookBody =
                        if (hasOutlookCalendar) {
                            "Your Outlook calendar is connected. Select it in the picker to sync " +
                                "shifts with Microsoft 365."
                        } else {
                            "Outlook is installed on this phone, but its calendars aren't shared yet. " +
                                "Open Outlook > Settings > select your account > turn on Sync " +
                                "calendars, then tap Refresh."
                        }
                    SyncTipCard(
                        title = "Outlook for Android",
                        body = outlookBody,
                        actionLabel = if (detectedApps.hasOutlook) "Open Outlook" else null,
                        onAction = { launchInstalledApp(context, OUTLOOK_PKG) },
                        actionTag = "sync_help_open_outlook_btn",
                    )
                }
                if (detectedApps.hasGoogleCalendar || !detectedApps.hasOutlook) {
                    SyncTipCard(
                        title = "Google Calendar",
                        body =
                            "Pick any calendar under your Google account to sync across phones and the web. " +
                                "Creating a dedicated 'Shifts' calendar in Google Calendar keeps shifts organized. " +
                                "Subscribed URL calendars may need per-calendar Sync turned on inside Google " +
                                "Calendar's Settings.",
                        actionLabel = if (detectedApps.hasGoogleCalendar) "Open Google Calendar" else null,
                        onAction = { launchInstalledApp(context, GOOGLE_CALENDAR_PKG) },
                        actionTag = "sync_help_open_google_btn",
                    )
                }
                if (detectedApps.hasDavx5) {
                    SyncTipCard(
                        title = "DAVx5 / CalDAV",
                        body = "Your DAVx5 calendars appear automatically after syncing in the DAVx5 app.",
                        actionLabel = "Open DAVx5",
                        onAction = { launchInstalledApp(context, DAVX5_PKG) },
                        actionTag = "sync_help_open_davx5_btn",
                    )
                }
                LocalCalendarTipCard(
                    showCreateLocalAction = showCreateLocalAction,
                    onCreateLocalCalendar = onCreateLocalCalendar,
                    onDismiss = onDismiss,
                )
                TextButton(
                    onClick = { openDeviceSyncSettings(context) },
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp),
                    modifier = Modifier.testTag("sync_help_device_sync_btn"),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = null,
                        modifier = Modifier.size(LINK_ICON_SIZE_DP.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = "Open Android sync settings")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(text = "Got it")
            }
        },
    )
}

@Composable
private fun LocalCalendarTipCard(
    showCreateLocalAction: Boolean,
    onCreateLocalCalendar: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "On this device (Local)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text =
                    "Local calendars stay strictly on this phone with zero cloud sync and work with offline " +
                        "calendar apps like Etar or Fossify Calendar.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (showCreateLocalAction && onCreateLocalCalendar != null) {
                OutlinedButton(
                    onClick = {
                        onCreateLocalCalendar()
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("sync_help_create_local_btn"),
                ) {
                    Text(text = "Create local 'Shifts' calendar")
                }
            } else {
                Text(
                    text =
                        "A local calendar is already available on this device — select it under " +
                            "'On this device (Local)'.",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun SyncTipCard(
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    actionTag: String? = null,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (actionLabel != null && onAction != null) {
                TextButton(
                    onClick = onAction,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                    modifier = if (actionTag != null) Modifier.testTag(actionTag) else Modifier,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(LINK_ICON_SIZE_DP.dp),
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = actionLabel)
                }
            }
        }
    }
}

private fun launchInstalledApp(
    context: Context,
    packageName: String,
) {
    val intent =
        context.packageManager
            .getLaunchIntentForPackage(packageName)
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            ?: return
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        openDeviceSyncSettings(context)
    } catch (_: SecurityException) {
        openDeviceSyncSettings(context)
    }
}

private fun openDeviceSyncSettings(context: Context) {
    val syncIntent =
        Intent(Settings.ACTION_SYNC_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    try {
        context.startActivity(syncIntent)
    } catch (_: ActivityNotFoundException) {
        val fallback =
            Intent(Settings.ACTION_SETTINGS).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        try {
            context.startActivity(fallback)
        } catch (_: ActivityNotFoundException) {
            Unit
        }
    } catch (_: SecurityException) {
        Unit
    }
}

private fun isPackageInstalled(
    context: Context,
    packageName: String,
): Boolean =
    try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageInfo(
                packageName,
                PackageManager.PackageInfoFlags.of(0L),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageInfo(packageName, 0)
        }
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

@Composable
fun ReadOnlyCalendarBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(READ_ONLY_BADGE_CORNER_DP.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier.testTag("read_only_badge"),
    ) {
        Text(
            text = "View only",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun NotSyncedCalendarBadge(modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(READ_ONLY_BADGE_CORNER_DP.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = modifier.testTag("not_synced_badge"),
    ) {
        Text(
            text = "Not synced",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

@Composable
fun NotSyncedCalendarHintCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val hasGoogleCalendar = remember(context) { isPackageInstalled(context, GOOGLE_CALENDAR_PKG) }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier.fillMaxWidth().testTag("not_synced_hint_card"),
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text =
                    "Calendars marked 'Not synced' aren't downloading events to this phone yet. " +
                        "Open Google Calendar \u2192 Settings \u2192 tap the calendar \u2192 turn Sync on, " +
                        "then tap Refresh.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(
                onClick = {
                    if (hasGoogleCalendar) {
                        launchInstalledApp(context, GOOGLE_CALENDAR_PKG)
                    } else {
                        openDeviceSyncSettings(context)
                    }
                },
                contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                modifier = Modifier.testTag("not_synced_open_calendar_btn"),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(LINK_ICON_SIZE_DP.dp),
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(text = if (hasGoogleCalendar) "Open Google Calendar" else "Open sync settings")
            }
        }
    }
}

private const val READ_ONLY_BADGE_CORNER_DP = 6
private const val LINK_ICON_SIZE_DP = 16
private const val GOOGLE_CALENDAR_PKG = "com.google.android.calendar"
private const val OUTLOOK_PKG = "com.microsoft.office.outlook"
private const val DAVX5_PKG = "at.bitfire.davdroid"
