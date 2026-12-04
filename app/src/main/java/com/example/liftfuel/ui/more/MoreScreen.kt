package com.example.liftfuel.ui.more

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.BuildConfig
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.Reminder
import com.example.liftfuel.data.local.entity.ReminderType
import com.example.liftfuel.domain.reminder.ReminderPlanner
import com.example.liftfuel.ui.AppViewModelProvider
import com.example.liftfuel.ui.components.AmberButton
import com.example.liftfuel.ui.components.GhostButton
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.ScreenTitle
import com.example.liftfuel.ui.components.SectionLabel
import com.example.liftfuel.ui.components.weekdayShortOf
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.AmberContainer
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.DangerContainer
import com.example.liftfuel.ui.theme.OnAmber
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.SurfaceHigh
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@Composable
fun MoreRoute(
    showMessage: (String) -> Unit = {},
    viewModel: MoreViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var editingId by rememberSaveable { mutableStateOf<Long?>(null) }
    val context = LocalContext.current
    val blockedMessage = stringResource(R.string.reminders_permission_denied)
    val testSentMessage = stringResource(R.string.reminder_test_sent)

    // Can the app post notifications? Checked again whenever the user comes back (e.g. from Android settings).
    var notificationsAllowed by remember { mutableStateOf(canPostNotifications(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { notificationsAllowed = canPostNotifications(context) }

    // Android 13+ asks for the notification permission first; then the tapped action runs.
    var afterGranted by remember { mutableStateOf<(() -> Unit)?>(null) }
    var afterDenied by remember { mutableStateOf<(() -> Unit)?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = canPostNotifications(context)
        val action = if (granted) afterGranted else afterDenied
        afterGranted = null
        afterDenied = null
        action?.invoke()
    }
    val withPermission: (onDenied: () -> Unit, action: () -> Unit) -> Unit = { onDenied, action ->
        if (needsPermissionRequest(context)) {
            afterGranted = action
            afterDenied = onDenied
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            action()
        }
    }
    val sayBlocked: () -> Unit = { showMessage(blockedMessage) }

    MoreScreen(
        state = state,
        notificationsBlocked = state.anyReminderEnabled && !notificationsAllowed,
        onToggleReminder = { id, enabled ->
            if (enabled) withPermission(sayBlocked) { viewModel.setReminderEnabled(id, true) } else viewModel.setReminderEnabled(id, false)
        },
        onEditReminder = { editingId = it },
        onAllowNotifications = {
            // Denied for good, or blocked in settings: only Android settings can turn them back on.
            val openSettings = { openNotificationSettings(context) }
            withPermission(openSettings) { if (!canPostNotifications(context)) openSettings() }
        },
        onDeleteAccount = { confirmDelete = true },
    )

    state.reminders.firstOrNull { it.id == editingId }?.let { reminder ->
        ReminderDialog(
            reminder = reminder,
            onDismiss = { editingId = null },
            onSave = { time, days ->
                viewModel.updateReminder(reminder.id, time, days)
                editingId = null
            },
            onTest = {
                withPermission(sayBlocked) {
                    if (canPostNotifications(context)) {
                        viewModel.sendTest(reminder.id)
                        showMessage(testSentMessage)
                    } else {
                        sayBlocked()
                    }
                }
            },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Surface,
            title = { Text(stringResource(R.string.more_delete_title), color = TextPrimary) },
            text = { Text(stringResource(R.string.more_delete_body), color = TextSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteAccount()
                    confirmDelete = false
                }) { Text(stringResource(R.string.more_delete_confirm), color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel), color = TextPrimary) }
            },
        )
    }
}

@Composable
fun MoreScreen(
    state: MoreUiState,
    onToggleReminder: (Long, Boolean) -> Unit,
    onDeleteAccount: () -> Unit,
    modifier: Modifier = Modifier,
    notificationsBlocked: Boolean = false,
    onEditReminder: (Long) -> Unit = {},
    onAllowNotifications: () -> Unit = {},
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { ScreenTitle(stringResource(R.string.more_title)) }

        item { SectionLabel(stringResource(R.string.more_reminders)) }
        if (notificationsBlocked) {
            item { NotificationsBlockedCard(onAllowNotifications) }
        }
        item {
            LfCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
                state.reminders.forEachIndexed { index, reminder ->
                    if (index > 0) HorizontalDivider(color = Outline)
                    ReminderRow(reminder, onToggle = { onToggleReminder(reminder.id, it) }, onClick = { onEditReminder(reminder.id) })
                }
                Text(
                    stringResource(R.string.more_reminders_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }

        item { SectionLabel(stringResource(R.string.more_data)) }
        item {
            val counts = state.counts
            LfCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
                if (counts != null) {
                    CountRow(stringResource(R.string.more_count_foods), counts.foods)
                    HorizontalDivider(color = Outline)
                    CountRow(stringResource(R.string.more_count_meals), counts.mealEntries)
                    HorizontalDivider(color = Outline)
                    CountRow(stringResource(R.string.more_count_workouts), counts.workoutSessions)
                    HorizontalDivider(color = Outline)
                    CountRow(stringResource(R.string.more_count_sets), counts.workoutSets)
                    HorizontalDivider(color = Outline)
                    CountRow(stringResource(R.string.more_count_weights), counts.weightEntries)
                    HorizontalDivider(color = Outline)
                    CountRow(stringResource(R.string.more_count_exercises), counts.exercises)
                }
                Text(
                    stringResource(R.string.more_data_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 12.dp),
                )
            }
        }

        item {
            LfCard(containerColor = DangerContainer, borderColor = Danger.copy(alpha = 0.5f)) {
                Text(stringResource(R.string.more_danger_zone).uppercase(), style = MaterialTheme.typography.labelLarge, color = Danger)
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.more_delete_hint), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                GhostButton(
                    text = stringResource(if (state.isDeleting) R.string.more_deleting else R.string.more_delete_button),
                    onClick = { if (!state.isDeleting) onDeleteAccount() },
                    contentColor = Danger,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        item {
            Text(
                stringResource(R.string.more_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            )
        }
    }
}

private val TimeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun ReminderRow(reminder: Reminder, onToggle: (Boolean) -> Unit, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(reminderTitle(reminder.type, reminder.timeOfDay), style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
            Text(
                reminder.timeOfDay.format(TimeFormat) + " · " + daysText(reminder.days),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Switch(
            checked = reminder.enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(
                checkedThumbColor = OnAmber,
                checkedTrackColor = Amber,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = SurfaceHigh,
                uncheckedBorderColor = Outline,
            ),
        )
    }
}

/** "Log your lunch", "Workout day", "Daily summary": from the type (and, for meals, the time). */
@Composable
private fun reminderTitle(type: ReminderType, time: LocalTime): String = stringResource(
    when (type) {
        ReminderType.MEAL_LOGGING -> when (ReminderPlanner.mealTypeFor(time)) {
            MealType.BREAKFAST -> R.string.reminder_row_breakfast
            MealType.LUNCH -> R.string.reminder_row_lunch
            MealType.DINNER, MealType.SNACK -> R.string.reminder_row_dinner
        }
        ReminderType.WORKOUT_DAY -> R.string.reminder_row_workout
        ReminderType.DAILY_SUMMARY -> R.string.reminder_row_summary
    },
)

@Composable
private fun NotificationsBlockedCard(onAllow: () -> Unit) {
    LfCard(containerColor = AmberContainer, borderColor = Amber.copy(alpha = 0.5f)) {
        Text(stringResource(R.string.reminders_blocked_title), style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.reminders_blocked_body), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Spacer(Modifier.height(12.dp))
        AmberButton(text = stringResource(R.string.reminders_blocked_action), onClick = onAllow, modifier = Modifier.fillMaxWidth())
    }
}

/** Change the time and days of one reminder, or see it right away with "Send a test now". */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReminderDialog(
    reminder: Reminder,
    onDismiss: () -> Unit,
    onSave: (LocalTime, Set<DayOfWeek>) -> Unit,
    onTest: () -> Unit,
) {
    val timeState = rememberTimePickerState(
        initialHour = reminder.timeOfDay.hour,
        initialMinute = reminder.timeOfDay.minute,
        is24Hour = true,
    )
    var days by remember(reminder.id) { mutableStateOf(reminder.days) }
    val time = LocalTime.of(timeState.hour, timeState.minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(reminderTitle(reminder.type, time), color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.reminder_edit_time).uppercase(), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                TimeInput(state = timeState)
                Text(stringResource(R.string.reminder_edit_days).uppercase(), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        DayChip(
                            text = weekdayShortOf(day),
                            selected = day in days,
                            onClick = { days = if (day in days) days - day else days + day },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                Text(
                    stringResource(
                        when (reminder.type) {
                            ReminderType.MEAL_LOGGING -> R.string.reminder_hint_meal
                            ReminderType.WORKOUT_DAY -> R.string.reminder_hint_workout
                            ReminderType.DAILY_SUMMARY -> R.string.reminder_hint_summary
                        },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                TextButton(onClick = onTest) { Text(stringResource(R.string.reminder_test), color = Amber) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(time, days) }, enabled = days.isNotEmpty()) {
                Text(stringResource(R.string.action_save), color = if (days.isNotEmpty()) Amber else TextSecondary)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = TextPrimary) }
        },
    )
}

@Composable
private fun DayChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Amber else SurfaceHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text.take(2),
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) OnAmber else TextSecondary,
            maxLines = 1,
        )
    }
}

private fun canPostNotifications(context: Context): Boolean =
    NotificationManagerCompat.from(context).areNotificationsEnabled()

private fun needsPermissionRequest(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

private fun openNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
    )
}

@Composable
private fun daysText(days: Set<DayOfWeek>): String =
    if (days.size == 7) stringResource(R.string.more_every_day) else days.sorted().joinToString(", ") { weekdayShortOf(it) }

@Composable
private fun CountRow(label: String, count: Int) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, modifier = Modifier.weight(1f))
        Text(count.toString(), style = MaterialTheme.typography.titleSmall, color = TextPrimary)
    }
}
