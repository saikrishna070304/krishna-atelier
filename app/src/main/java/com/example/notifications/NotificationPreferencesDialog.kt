package com.example.notifications

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EspressoInk

private data class ReminderTimePreset(
    val label: String,
    val hour: Int,
    val minute: Int,
)

private val DefaultTimePresets = listOf(
    ReminderTimePreset("7:00 AM", 7, 0),
    ReminderTimePreset("7:30 AM", 7, 30),
    ReminderTimePreset("8:00 AM", 8, 0),
    ReminderTimePreset("8:30 AM", 8, 30),
    ReminderTimePreset("9:00 AM", 9, 0),
    ReminderTimePreset("8:00 PM", 20, 0),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NotificationPreferencesDialog(
    preferences: NotificationPreferences,
    resolvedTransitionTimeLabel: String? = null,
    onSetDailyReminderEnabled: (Boolean) -> Unit,
    onSetReminderTime: (hour: Int, minute: Int) -> Unit,
    onSetDayToNightAlertsEnabled: (Boolean) -> Unit,
    onSetTransitionAlertTime: (hour: Int, minute: Int) -> Unit = { _, _ -> },
    onSendTestDailyReminder: () -> Boolean,
    onSendTestDayToNightAlert: () -> Boolean,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(AtelierNotificationHelper.hasNotificationPermission(context))
    }
    var pendingActionAfterGrant by remember { mutableStateOf<(() -> Unit)?>(null) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }

    val deniedFeedback = stringResource(R.string.notif_permission_denied_feedback)
    val sentDailyFeedback = stringResource(R.string.notif_test_daily_sent)
    val sentTransitionFeedback = stringResource(R.string.notif_test_transition_sent)

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasPermission = granted
        if (granted) {
            pendingActionAfterGrant?.invoke()
            pendingActionAfterGrant = null
            feedbackMessage = null
        } else {
            pendingActionAfterGrant = null
            feedbackMessage = deniedFeedback
        }
    }

    fun requirePermissionThen(action: () -> Unit) {
        if (hasPermission || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            action()
        } else {
            pendingActionAfterGrant = action
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Default.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        },
        title = {
            Text(
                text = stringResource(R.string.notif_dialog_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Surface(
                        color = EspressoInk,
                        contentColor = ChampagneGold,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.notif_permission_banner_body),
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Button(
                                onClick = {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ChampagneGold,
                                    contentColor = EspressoInk,
                                ),
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.testTag("notif_grant_permission_button"),
                            ) {
                                Text(
                                    text = stringResource(R.string.notif_permission_allow_cta),
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            }
                        }
                    }
                }

                // Daily Calendar Reminder Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.notif_daily_toggle_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = stringResource(R.string.notif_daily_toggle_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.dailyReminderEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled) {
                                requirePermissionThen { onSetDailyReminderEnabled(true) }
                            } else {
                                onSetDailyReminderEnabled(false)
                            }
                        },
                        modifier = Modifier.testTag("notif_daily_toggle"),
                    )
                }

                // Daily Reminder Time Selector
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column {
                                Text(
                                    text = stringResource(R.string.notif_time_label),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = preferences.formattedTime,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("notif_selected_time_text"),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = {
                                        val totalMinutes = (preferences.reminderHour * 60 + preferences.reminderMinute - 15 + 1440) % 1440
                                        onSetReminderTime(totalMinutes / 60, totalMinutes % 60)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("notif_time_minus_15"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Remove,
                                        contentDescription = stringResource(R.string.notif_time_earlier_cd),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        val totalMinutes = (preferences.reminderHour * 60 + preferences.reminderMinute + 15) % 1440
                                        onSetReminderTime(totalMinutes / 60, totalMinutes % 60)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("notif_time_plus_15"),
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Add,
                                        contentDescription = stringResource(R.string.notif_time_later_cd),
                                    )
                                }
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            DefaultTimePresets.forEach { preset ->
                                val selected = preferences.reminderHour == preset.hour &&
                                    preferences.reminderMinute == preset.minute
                                Surface(
                                    onClick = { onSetReminderTime(preset.hour, preset.minute) },
                                    color = if (selected) EspressoInk else MaterialTheme.colorScheme.surface,
                                    contentColor = if (selected) ChampagneGold else MaterialTheme.colorScheme.onSurface,
                                    shape = RoundedCornerShape(999.dp),
                                    border = BorderStroke(
                                        1.dp,
                                        if (selected) ChampagneGold else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                    ),
                                ) {
                                    Text(
                                        text = preset.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                // Day-to-Night Transition Alerts Toggle
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Default.NightsStay,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                            Text(
                                text = stringResource(R.string.notif_transition_toggle_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Text(
                            text = stringResource(R.string.notif_transition_toggle_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = preferences.dayToNightAlertsEnabled,
                        onCheckedChange = { wantEnabled ->
                            if (wantEnabled) {
                                requirePermissionThen { onSetDayToNightAlertsEnabled(true) }
                            } else {
                                onSetDayToNightAlertsEnabled(false)
                            }
                        },
                        modifier = Modifier.testTag("notif_transition_toggle"),
                    )
                }

                // Calendar-Driven Day-to-Night Pre-Transition Schedule Row
                if (preferences.dayToNightAlertsEnabled) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.notif_transition_time_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Text(
                                        text = resolvedTransitionTimeLabel ?: preferences.formattedTransitionTime,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    IconButton(
                                        onClick = {
                                            val total = (preferences.transitionHour * 60 + preferences.transitionMinute - 30 + 1440) % 1440
                                            onSetTransitionAlertTime(total / 60, total % 60)
                                        },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Remove,
                                            contentDescription = stringResource(R.string.notif_time_earlier_cd),
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val total = (preferences.transitionHour * 60 + preferences.transitionMinute + 30) % 1440
                                            onSetTransitionAlertTime(total / 60, total % 60)
                                        },
                                        modifier = Modifier.size(48.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Add,
                                            contentDescription = stringResource(R.string.notif_time_later_cd),
                                        )
                                    }
                                }
                            }
                            Text(
                                text = stringResource(R.string.notif_transition_auto_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))

                // Preview / Test Local Notifications
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.notif_preview_section_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = {
                            requirePermissionThen {
                                if (onSendTestDailyReminder()) {
                                    feedbackMessage = sentDailyFeedback
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notif_test_daily_button"),
                    ) {
                        Text(text = stringResource(R.string.notif_test_daily_cta))
                    }
                    OutlinedButton(
                        onClick = {
                            requirePermissionThen {
                                if (onSendTestDayToNightAlert()) {
                                    feedbackMessage = sentTransitionFeedback
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notif_test_transition_button"),
                    ) {
                        Text(text = stringResource(R.string.notif_test_transition_cta))
                    }
                }

                if (!feedbackMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        color = EspressoInk,
                        contentColor = ChampagneGold,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            text = feedbackMessage.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("notif_dialog_done_button"),
            ) {
                Text(text = stringResource(R.string.closet_batch_done_cta))
            }
        },
    )
}
