package com.example.liftfuel.ui.workouts

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.Exercise
import com.example.liftfuel.data.local.entity.isBodyweight
import com.example.liftfuel.ui.components.AmberButton
import com.example.liftfuel.ui.components.ChoicePill
import com.example.liftfuel.ui.components.GhostButton
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.cardioLabel
import com.example.liftfuel.ui.components.dayMonth
import com.example.liftfuel.ui.components.exerciseLabel
import com.example.liftfuel.ui.components.lfFieldColors
import com.example.liftfuel.ui.components.quantityString
import com.example.liftfuel.ui.components.setLabel
import com.example.liftfuel.ui.components.setsSummary
import com.example.liftfuel.ui.components.workoutKindLabel
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.AmberContainer
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.SurfaceHigh
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary

/** Which set of which card is being edited. */
private data class SetRef(val key: Int, val index: Int)

/**
 * Bottom sheet for logging a workout from text or speech:
 * step 1 — type ("Присід 80 на 5, 5, 4"), step 2 — check the recognised cards and save.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogWorkoutSheet(
    state: LogWorkoutUiState,
    onTextChange: (String) -> Unit,
    onAddLine: (String) -> Unit,
    onRecognise: () -> Unit,
    onBackToText: () -> Unit,
    onChooseExercise: (key: Int, exercise: Exercise) -> Unit,
    onRemoveEntry: (key: Int) -> Unit,
    onAddSet: (key: Int) -> Unit,
    onUpdateSet: (key: Int, index: Int, weightKg: Double, reps: Int) -> Unit,
    onRemoveSet: (key: Int, index: Int) -> Unit,
    onUpdateCardio: (key: Int, minutes: Double, km: Double?) -> Unit,
    onSave: (newWorkoutName: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var pickingFor by remember { mutableStateOf<Int?>(null) }
    var editing by remember { mutableStateOf<SetRef?>(null) }
    var editingCardio by remember { mutableStateOf<Int?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .imePadding()
                .padding(horizontal = 20.dp),
        ) {
            Text(stringResource(R.string.log_title), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            val day = if (state.isToday) stringResource(R.string.today_label) else state.date.dayMonth()
            val target = state.appendTo?.let { stringResource(R.string.log_adding_to, it) } ?: stringResource(R.string.log_new_workout)
            Text("$day · $target", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Spacer(Modifier.height(16.dp))

            when (state.step) {
                LogStep.TYPE -> TypeStep(state, onTextChange, onAddLine, onRecognise, Modifier.weight(1f))
                LogStep.REVIEW -> {
                    val newName = workoutKindLabel(state.kind)
                    ReviewStep(
                        state = state,
                        onChoose = { pickingFor = it },
                        onRemoveEntry = onRemoveEntry,
                        onAddSet = onAddSet,
                        onEditSet = { key, index -> editing = SetRef(key, index) },
                        onEditCardio = { editingCardio = it },
                        onBackToText = onBackToText,
                        onSave = { onSave(newName) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }

    val picking = pickingFor
    if (picking != null) {
        ExercisePickerDialog(
            exercises = state.exercises,
            onPick = {
                onChooseExercise(picking, it)
                pickingFor = null
            },
            onDismiss = { pickingFor = null },
        )
    }

    val cardioKey = editingCardio
    val cardioDraft = cardioKey?.let { k -> state.entries.firstOrNull { it.entry.key == k }?.entry }
    if (cardioKey != null && cardioDraft != null) {
        val bout = cardioDraft.sets.firstOrNull()
        CardioEditDialog(
            title = cardioDraft.exercise?.let { exerciseLabel(it.name) } ?: cardioDraft.words,
            initialMinutes = bout?.durationMin,
            initialKm = bout?.distanceKm,
            onDismiss = { editingCardio = null },
            onSave = { minutes, km ->
                onUpdateCardio(cardioKey, minutes, km)
                editingCardio = null
            },
            onDelete = {
                onRemoveEntry(cardioKey)
                editingCardio = null
            },
        )
    }

    val ref = editing
    val draft = ref?.let { r -> state.entries.firstOrNull { it.entry.key == r.key }?.entry }
    val set = ref?.let { r -> draft?.sets?.getOrNull(r.index) }
    if (ref != null && draft != null && set != null) {
        SetEditDialog(
            title = draft.exercise?.let { exerciseLabel(it.name) } ?: draft.words,
            initialWeightKg = set.weightKg,
            initialReps = set.reps,
            onDismiss = { editing = null },
            onSave = { weight, reps ->
                onUpdateSet(ref.key, ref.index, weight, reps)
                editing = null
            },
            onDelete = {
                onRemoveSet(ref.key, ref.index)
                editing = null
            },
        )
    }
}

@Composable
private fun TypeStep(
    state: LogWorkoutUiState,
    onTextChange: (String) -> Unit,
    onAddLine: (String) -> Unit,
    onRecognise: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val examples = listOf(
        stringResource(R.string.log_example_1),
        stringResource(R.string.log_example_2),
        stringResource(R.string.log_example_3),
        stringResource(R.string.log_example_4),
    )
    Column(modifier) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            OutlinedTextField(
                value = state.text,
                onValueChange = onTextChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.log_placeholder)) },
                minLines = 4,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(16.dp),
                colors = lfFieldColors(),
            )
            Spacer(Modifier.height(10.dp))
            Text(stringResource(R.string.log_hint), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(Modifier.height(14.dp))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                examples.forEach { example ->
                    ChoicePill(text = example, selected = false, onClick = { onAddLine(example) })
                }
            }
            if (state.nothingRecognised) {
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.log_nothing, examples[0]),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Danger,
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        AmberButton(
            text = stringResource(if (state.isRecognising) R.string.log_recognising else R.string.log_recognise),
            onClick = onRecognise,
            icon = R.drawable.ic_sparkle,
            enabled = state.text.isNotBlank() && !state.isRecognising,
            badge = if (state.aiAvailable) stringResource(R.string.log_ai_badge) else null,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun ReviewStep(
    state: LogWorkoutUiState,
    onChoose: (key: Int) -> Unit,
    onRemoveEntry: (key: Int) -> Unit,
    onAddSet: (key: Int) -> Unit,
    onEditSet: (key: Int, index: Int) -> Unit,
    onEditCardio: (key: Int) -> Unit,
    onBackToText: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        when (state.recognisedBy) {
            RecognisedBy.AI -> R.string.log_by_ai
            RecognisedBy.OFFLINE_AI_FAILED -> R.string.log_offline_ai_failed
            RecognisedBy.OFFLINE, null -> null
        }?.let { note ->
            Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Spacer(Modifier.height(10.dp))
        }
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(state.entries, key = { it.entry.key }) { ui ->
                DraftCard(
                    ui = ui,
                    onChoose = { onChoose(ui.entry.key) },
                    onRemove = { onRemoveEntry(ui.entry.key) },
                    onAddSet = { onAddSet(ui.entry.key) },
                    onEditSet = { index -> onEditSet(ui.entry.key, index) },
                    onEditCardio = { onEditCardio(ui.entry.key) },
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(
                text = stringResource(R.string.log_edit_text),
                onClick = onBackToText,
                icon = R.drawable.ic_keyboard,
                modifier = Modifier.weight(1f),
            )
            AmberButton(
                text = if (state.cardioCount > 0) stringResource(R.string.log_save_workout) else quantityString(R.plurals.log_save_sets, state.setCount),
                onClick = onSave,
                enabled = state.canSave,
                modifier = Modifier.weight(1.3f),
            )
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DraftCard(
    ui: DraftEntryUi,
    onChoose: () -> Unit,
    onRemove: () -> Unit,
    onAddSet: () -> Unit,
    onEditSet: (index: Int) -> Unit,
    onEditCardio: () -> Unit,
) {
    val entry = ui.entry
    val exercise = entry.exercise
    val bodyweight = exercise?.isBodyweight == true
    LfCard(contentPadding = PaddingValues(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                if (exercise != null) {
                    Text(exerciseLabel(exercise.name), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                } else {
                    Text(stringResource(R.string.log_unknown, entry.words), style = MaterialTheme.typography.titleMedium, color = Danger)
                }
            }
            TextButton(onClick = onChoose) {
                Text(stringResource(if (exercise == null) R.string.log_choose else R.string.log_change), color = Amber)
            }
            IconButton(onClick = onRemove) {
                Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.cd_remove_exercise), tint = TextSecondary)
            }
        }
        if (ui.lastTime.isNotEmpty()) {
            Text(
                stringResource(R.string.log_last_time, setsSummary(ui.lastTime, bodyweight)),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        if (ui.isRecord) {
            Spacer(Modifier.height(8.dp))
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).background(AmberContainer).padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(painterResource(R.drawable.ic_trophy), contentDescription = null, tint = Amber, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.log_new_record), style = MaterialTheme.typography.labelMedium, color = Amber)
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(color = Outline)
        if (entry.isCardio) {
            CardioRow(entry, onEditCardio)
            return@LfCard
        }
        if (entry.sets.isEmpty()) {
            Text(
                stringResource(R.string.log_no_sets),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(vertical = 10.dp),
            )
        }
        entry.sets.forEachIndexed { index, set ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { onEditSet(index) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)).background(SurfaceHigh),
                    contentAlignment = Alignment.Center,
                ) {
                    Text((index + 1).toString(), style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                }
                Spacer(Modifier.width(14.dp))
                val missing = !bodyweight && set.weightKg <= 0.0
                Text(
                    setLabel(set.weightKg, set.reps, bodyweight),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (missing) Danger else TextPrimary,
                    modifier = Modifier.weight(1f),
                )
                Icon(painterResource(R.drawable.ic_edit), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
            }
        }
        if (entry.needsWeight && exercise != null) {
            Text(stringResource(R.string.log_needs_weight), style = MaterialTheme.typography.bodySmall, color = Danger)
        }
        Spacer(Modifier.height(4.dp))
        Row(
            Modifier.clip(CircleShape).clickable(onClick = onAddSet).padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(R.string.log_add_set), style = MaterialTheme.typography.titleSmall, color = Amber)
        }
    }
}

/** Cardio is one row, "40 min · 6 km"; tapping it edits the time and distance. */
@Composable
private fun CardioRow(entry: DraftEntry, onEdit: () -> Unit) {
    val bout = entry.sets.firstOrNull()
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onEdit)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_timer), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(14.dp))
        Text(
            cardioLabel(bout?.durationMin, bout?.distanceKm),
            style = MaterialTheme.typography.titleSmall,
            color = if (entry.needsTime) Danger else TextPrimary,
            modifier = Modifier.weight(1f),
        )
        Icon(painterResource(R.drawable.ic_edit), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
    }
    if (entry.needsTime) {
        Text(stringResource(R.string.cardio_needs_time), style = MaterialTheme.typography.bodySmall, color = Danger)
    }
}
