package com.example.liftfuel.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.BuildConfig
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.Reminder
import com.example.liftfuel.ui.AppViewModelProvider
import com.example.liftfuel.ui.components.GhostButton
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.ScreenTitle
import com.example.liftfuel.ui.components.SectionLabel
import com.example.liftfuel.ui.components.weekdayShortOf
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.DangerContainer
import com.example.liftfuel.ui.theme.OnAmber
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.SurfaceHigh
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter

@Composable
fun MoreRoute(viewModel: MoreViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var confirmReset by rememberSaveable { mutableStateOf(false) }

    MoreScreen(
        state = state,
        onToggleReminder = viewModel::setReminderEnabled,
        onResetData = { confirmReset = true },
    )

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            containerColor = Surface,
            title = { Text(stringResource(R.string.more_reset_title)) },
            text = {
                Text(stringResource(if (BuildConfig.SEED_DEMO_DATA) R.string.more_reset_body_demo else R.string.more_reset_body))
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.resetAllData()
                    confirmReset = false
                }) { Text(stringResource(R.string.more_reset_confirm), color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.action_cancel), color = TextPrimary) }
            },
        )
    }
}

@Composable
fun MoreScreen(
    state: MoreUiState,
    onToggleReminder: (Long, Boolean) -> Unit,
    onResetData: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { ScreenTitle(stringResource(R.string.more_title)) }

        item { SectionLabel(stringResource(R.string.more_reminders)) }
        item {
            LfCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
                state.reminders.forEachIndexed { index, reminder ->
                    if (index > 0) HorizontalDivider(color = Outline)
                    ReminderRow(reminder, onToggle = { onToggleReminder(reminder.id, it) })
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
                Text(stringResource(R.string.more_reset_hint), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(14.dp))
                GhostButton(
                    text = stringResource(if (state.isResetting) R.string.more_resetting else R.string.more_reset_button),
                    onClick = { if (!state.isResetting) onResetData() },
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
private fun ReminderRow(reminder: Reminder, onToggle: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(reminder.label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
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
