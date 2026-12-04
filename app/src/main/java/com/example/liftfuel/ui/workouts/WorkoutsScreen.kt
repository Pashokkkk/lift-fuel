package com.example.liftfuel.ui.workouts

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.R
import com.example.liftfuel.ui.AppViewModelProvider
import com.example.liftfuel.ui.components.AmberButton
import com.example.liftfuel.ui.components.DashedCard
import com.example.liftfuel.ui.components.GhostButton
import com.example.liftfuel.ui.components.InfoChip
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.ScreenTitle
import com.example.liftfuel.ui.components.SquareIconButton
import com.example.liftfuel.ui.components.exerciseLabel
import com.example.liftfuel.ui.components.cardioLabel
import com.example.liftfuel.ui.components.setLabel
import com.example.liftfuel.ui.components.formatInt
import com.example.liftfuel.ui.components.quantityString
import com.example.liftfuel.ui.components.weekRange
import com.example.liftfuel.ui.components.weekdayDayMonth
import com.example.liftfuel.ui.components.weekdayShort
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.AmberContainer
import com.example.liftfuel.ui.theme.Background
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.OnAmber
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.SurfaceHigh
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary
import com.example.liftfuel.ui.theme.TextTertiary
import java.time.LocalDate
import java.util.Locale

/** A set of a saved workout opened for editing. */
private data class EditedSet(val set: SetUi, val exerciseName: String)

@Composable
fun WorkoutsRoute(
    showMessage: (String) -> Unit,
    viewModel: WorkoutsViewModel = viewModel(factory = AppViewModelProvider.Factory),
    logViewModel: LogWorkoutViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val logState by logViewModel.uiState.collectAsStateWithLifecycle()
    var sessionToDelete by rememberSaveable { mutableStateOf<Long?>(null) }
    var logSheetOpen by rememberSaveable { mutableStateOf(false) }
    var editedSet by remember { mutableStateOf<EditedSet?>(null) }

    val resources = LocalContext.current.resources
    val voiceUnavailable = stringResource(R.string.voice_unavailable)
    val voicePrompt = stringResource(R.string.voice_prompt)
    val logDate = state.selectedDate ?: state.today

    // Speech recognition by the phone's voice input (Google); the text then goes through the same parser.
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val spoken = result.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == Activity.RESULT_OK && !spoken.isNullOrBlank()) {
            logViewModel.start(logDate, dictated = spoken)
            logSheetOpen = true
        }
    }
    val startVoice = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, Locale.getDefault().toLanguageTag())
            .putExtra(RecognizerIntent.EXTRA_PROMPT, voicePrompt)
        try {
            voiceLauncher.launch(intent)
        } catch (e: ActivityNotFoundException) {
            showMessage(voiceUnavailable)
        }
    }

    WorkoutsScreen(
        state = state,
        onPreviousWeek = viewModel::previousWeek,
        onNextWeek = viewModel::nextWeek,
        onSelectDay = viewModel::selectDay,
        onCloseDay = viewModel::clearSelection,
        onLogByVoice = startVoice,
        onLogByText = {
            logViewModel.start(logDate)
            logSheetOpen = true
        },
        onAddToSession = { sessionId ->
            logViewModel.start(logDate, targetSessionId = sessionId)
            logSheetOpen = true
        },
        onEditSet = { set, exerciseName -> editedSet = EditedSet(set, exerciseName) },
        onDeleteSession = { sessionToDelete = it },
    )

    if (logSheetOpen) {
        LogWorkoutSheet(
            state = logState,
            onTextChange = logViewModel::onTextChange,
            onAddLine = logViewModel::addLine,
            onRecognise = logViewModel::recognise,
            onBackToText = logViewModel::backToText,
            onChooseExercise = logViewModel::chooseExercise,
            onRemoveEntry = logViewModel::removeEntry,
            onAddSet = logViewModel::addSet,
            onUpdateSet = logViewModel::updateSet,
            onRemoveSet = logViewModel::removeSet,
            onUpdateCardio = logViewModel::updateCardio,
            onSave = { newName ->
                val savedDate = logState.date
                val withCardio = logState.cardioCount > 0
                logViewModel.save(newName) { _, sets ->
                    logSheetOpen = false
                    viewModel.showDay(savedDate)
                    showMessage(
                        if (withCardio) resources.getString(R.string.log_saved_workout) else resources.getQuantityString(R.plurals.log_saved, sets, sets),
                    )
                }
            },
            onDismiss = { logSheetOpen = false },
        )
    }

    editedSet?.takeIf { it.set.isCardio }?.let { edited ->
        CardioEditDialog(
            title = edited.exerciseName,
            initialMinutes = edited.set.durationMin,
            initialKm = edited.set.distanceKm,
            onDismiss = { editedSet = null },
            onSave = { minutes, km ->
                viewModel.updateCardio(edited.set.id, minutes, km)
                editedSet = null
            },
            onDelete = {
                viewModel.deleteSet(edited.set.id)
                editedSet = null
            },
        )
    }

    editedSet?.takeIf { !it.set.isCardio }?.let { edited ->
        SetEditDialog(
            title = edited.exerciseName,
            initialWeightKg = edited.set.weightKg,
            initialReps = edited.set.reps,
            onDismiss = { editedSet = null },
            onSave = { weight, reps ->
                viewModel.updateSet(edited.set.id, weight, reps)
                editedSet = null
            },
            onDelete = {
                viewModel.deleteSet(edited.set.id)
                editedSet = null
            },
        )
    }

    sessionToDelete?.let { id ->
        AlertDialog(
            onDismissRequest = { sessionToDelete = null },
            containerColor = Surface,
            title = { Text(stringResource(R.string.workouts_delete_title)) },
            text = { Text(stringResource(R.string.workouts_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.deleteSession(id)
                    sessionToDelete = null
                }) { Text(stringResource(R.string.action_delete), color = Danger) }
            },
            dismissButton = {
                TextButton(onClick = { sessionToDelete = null }) { Text(stringResource(R.string.action_cancel), color = TextPrimary) }
            },
        )
    }
}

@Composable
fun WorkoutsScreen(
    state: WorkoutsUiState,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onSelectDay: (LocalDate) -> Unit,
    onCloseDay: () -> Unit,
    onLogByVoice: () -> Unit,
    onLogByText: () -> Unit,
    onAddToSession: (Long) -> Unit,
    onEditSet: (SetUi, exerciseName: String) -> Unit,
    onDeleteSession: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onPreviousWeek) {
                    Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = stringResource(R.string.cd_previous_week), tint = TextPrimary)
                }
                ScreenTitle(
                    title = stringResource(R.string.workouts_title),
                    overline = weekRange(state.weekStart, state.weekEnd),
                    modifier = Modifier.weight(1f),
                )
                SquareIconButton(R.drawable.ic_chevron_right, stringResource(R.string.cd_next_week), onNextWeek)
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.days.forEach { day ->
                    DayChip(day, selected = day.date == state.selectedDate, onClick = { onSelectDay(day.date) }, modifier = Modifier.weight(1f))
                }
            }
        }
        if (state.weekSessionCount > 0) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    InfoChip(state.weekSessionCount.toString(), quantityString(R.plurals.workouts_label, state.weekSessionCount))
                    InfoChip(formatInt(state.weekVolumeKg), stringResource(R.string.workouts_volume_label))
                    if (state.weekCardioMinutes > 0.0) {
                        InfoChip(formatInt(state.weekCardioMinutes), stringResource(R.string.workouts_cardio_min_label))
                    }
                    state.weekKcalBurned?.let { InfoChip("≈ $it", stringResource(R.string.workouts_kcal_burned_label)) }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AmberButton(
                    text = stringResource(R.string.workouts_log_voice),
                    onClick = onLogByVoice,
                    icon = R.drawable.ic_mic,
                    badge = "AI",
                    modifier = Modifier.weight(1.6f),
                )
                GhostButton(
                    text = stringResource(R.string.workouts_log_text),
                    onClick = onLogByText,
                    icon = R.drawable.ic_keyboard,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val selected = state.selectedDate
        if (selected == null || state.selectedSessions.isEmpty()) {
            item {
                DashedCard {
                    Text(
                        stringResource(if (selected == null) R.string.workouts_pick_day else R.string.workouts_rest_day),
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.workouts_hint_body), style = MaterialTheme.typography.bodyLarge, color = TextSecondary)
                }
            }
        } else {
            item {
                LfCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(selected.weekdayDayMonth(), style = MaterialTheme.typography.titleLarge, color = TextPrimary, modifier = Modifier.weight(1f))
                        IconButton(onClick = onCloseDay) {
                            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.cd_close), tint = TextPrimary)
                        }
                    }
                }
            }
            items(state.selectedSessions, key = { it.id }) { session ->
                SessionCard(
                    session = session,
                    onAdd = { onAddToSession(session.id) },
                    onEditSet = onEditSet,
                    onDelete = { onDeleteSession(session.id) },
                )
            }
        }
    }
}

@Composable
private fun DayChip(day: WeekDayUi, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) Amber else Background)
            .border(1.dp, if (selected) Amber else Outline, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            day.date.weekdayShort().uppercase(),
            style = MaterialTheme.typography.labelMedium,
            color = when {
                selected -> OnAmber
                day.isToday -> Amber
                else -> TextSecondary
            },
        )
        Spacer(Modifier.height(4.dp))
        Text(day.date.dayOfMonth.toString(), style = MaterialTheme.typography.titleLarge, color = if (selected) OnAmber else TextPrimary)
        Spacer(Modifier.height(4.dp))
        Box(
            Modifier
                .size(5.dp)
                .clip(CircleShape)
                .background(
                    when {
                        !day.hasWorkout -> Color.Transparent
                        selected -> OnAmber
                        else -> Amber
                    },
                ),
        )
    }
}

@Composable
private fun SessionCard(
    session: SessionUi,
    onAdd: () -> Unit,
    onEditSet: (SetUi, exerciseName: String) -> Unit,
    onDelete: () -> Unit,
) {
    LfCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(session.name, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
            session.durationMinutes?.let {
                Text(stringResource(R.string.workouts_duration, it), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
        Spacer(Modifier.height(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            session.exercises.forEach { block ->
                val name = exerciseLabel(block.name)
                ExerciseBlock(block, name, onSetClick = { onEditSet(it, name) })
            }
        }
        Spacer(Modifier.height(16.dp))
        // A cardio-only or bodyweight-only workout has no volume to show.
        if (session.volumeKg > 0.0) {
            Text(
                stringResource(R.string.workouts_total_volume, formatInt(session.volumeKg)),
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        session.kcalBurned?.let { kcal ->
            Text(
                stringResource(R.string.workouts_kcal_burned, kcal),
                style = MaterialTheme.typography.bodyMedium,
                color = Amber,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
        Text(
            stringResource(R.string.workouts_tap_set),
            style = MaterialTheme.typography.bodySmall,
            color = TextTertiary,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            GhostButton(stringResource(R.string.workouts_add_exercises), onClick = onAdd, icon = R.drawable.ic_add, modifier = Modifier.weight(1f))
            SquareIconButton(
                icon = R.drawable.ic_delete,
                contentDescription = stringResource(R.string.action_delete),
                onClick = onDelete,
                containerColor = Danger,
                tint = TextPrimary,
                modifier = Modifier.size(56.dp),
            )
        }
    }
}

@Composable
private fun ExerciseBlock(block: ExerciseBlockUi, name: String, onSetClick: (SetUi) -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .border(1.dp, Outline, RoundedCornerShape(20.dp))
            .padding(16.dp),
    ) {
        Text(name, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = Outline)
        block.sets.forEach { set ->
            Row(
                Modifier.fillMaxWidth().clickable { onSetClick(set) }.padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(SurfaceHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(set.number.toString(), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                }
                Spacer(Modifier.width(14.dp))
                Text(
                    // Only bodyweight exercises are saved at 0 kg.
                    if (set.isCardio) cardioLabel(set.durationMin, set.distanceKm) else setLabel(set.weightKg, set.reps, bodyweight = true),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (set.isWarmup) TextSecondary else TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                if (set.isWarmup) {
                    Text(stringResource(R.string.workouts_warmup), style = MaterialTheme.typography.bodySmall, color = TextTertiary)
                }
                if (set.isRecord) {
                    Icon(painterResource(R.drawable.ic_trophy), contentDescription = stringResource(R.string.workouts_record), tint = Amber, modifier = Modifier.size(22.dp))
                }
            }
        }
        if (block.hasRecord) {
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(AmberContainer)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.End,
            ) {
                Icon(painterResource(R.drawable.ic_trophy), contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.workouts_pr), style = MaterialTheme.typography.titleSmall, color = Amber)
            }
        }
    }
}
