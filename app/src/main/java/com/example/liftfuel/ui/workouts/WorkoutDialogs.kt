package com.example.liftfuel.ui.workouts

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.Exercise
import com.example.liftfuel.domain.workout.WorkoutTextParser
import com.example.liftfuel.ui.common.parseDecimal
import com.example.liftfuel.ui.common.sanitizeDecimal
import com.example.liftfuel.ui.common.sanitizeInt
import com.example.liftfuel.ui.components.LfTextField
import com.example.liftfuel.ui.components.exerciseLabel
import com.example.liftfuel.ui.components.formatKg
import com.example.liftfuel.ui.components.formatNumber
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary

/** Change the weight and reps of one set, or delete it. */
@Composable
fun SetEditDialog(
    title: String,
    initialWeightKg: Double,
    initialReps: Int,
    onDismiss: () -> Unit,
    onSave: (weightKg: Double, reps: Int) -> Unit,
    onDelete: () -> Unit,
) {
    var weightText by rememberSaveable { mutableStateOf(if (initialWeightKg > 0.0) formatKg(initialWeightKg) else "") }
    var repsText by rememberSaveable { mutableStateOf(initialReps.toString()) }
    var showError by rememberSaveable { mutableStateOf(false) }

    val weight = if (weightText.isBlank()) 0.0 else parseDecimal(weightText)
    val reps = repsText.toIntOrNull()
    val valid = weight != null && weight in 0.0..WorkoutTextParser.MAX_WEIGHT_KG &&
        reps != null && reps in 1..WorkoutTextParser.MAX_REPS
    val submit: () -> Unit = {
        if (valid) {
            onSave(weight!!, reps!!)
        } else {
            showError = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(title, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LfTextField(
                        value = weightText,
                        onValueChange = {
                            weightText = sanitizeDecimal(it)
                            showError = false
                        },
                        label = stringResource(R.string.profile_weight),
                        suffix = stringResource(R.string.unit_kg),
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier.weight(1f),
                    )
                    LfTextField(
                        value = repsText,
                        onValueChange = {
                            repsText = sanitizeInt(it)
                            showError = false
                        },
                        label = stringResource(R.string.set_reps),
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Done,
                        onDone = submit,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (showError && !valid) {
                    Text(stringResource(R.string.set_error), style = MaterialTheme.typography.bodySmall, color = Danger)
                }
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.set_delete), color = Danger)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = submit) { Text(stringResource(R.string.action_save), color = Amber) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = TextPrimary) }
        },
    )
}

/** Cardio: minutes (required) and distance (optional), or delete the bout. */
@Composable
fun CardioEditDialog(
    title: String,
    initialMinutes: Double?,
    initialKm: Double?,
    onDismiss: () -> Unit,
    onSave: (minutes: Double, km: Double?) -> Unit,
    onDelete: () -> Unit,
) {
    var minutesText by rememberSaveable { mutableStateOf(initialMinutes?.let { formatNumber(it, 1) }.orEmpty()) }
    var kmText by rememberSaveable { mutableStateOf(initialKm?.let { formatNumber(it) }.orEmpty()) }
    var showError by rememberSaveable { mutableStateOf(false) }

    val minutes = parseDecimal(minutesText)
    val km = if (kmText.isBlank()) null else parseDecimal(kmText)
    val valid = minutes != null && minutes > 0.0 && minutes <= WorkoutTextParser.MAX_CARDIO_MINUTES &&
        (kmText.isBlank() || (km != null && km > 0.0 && km <= WorkoutTextParser.MAX_DISTANCE_KM))
    val submit: () -> Unit = {
        if (valid) {
            onSave(minutes!!, km)
        } else {
            showError = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(title, color = TextPrimary) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LfTextField(
                        value = minutesText,
                        onValueChange = {
                            minutesText = sanitizeDecimal(it)
                            showError = false
                        },
                        label = stringResource(R.string.cardio_time),
                        suffix = stringResource(R.string.unit_min),
                        keyboardType = KeyboardType.Decimal,
                        modifier = Modifier.weight(1f),
                    )
                    LfTextField(
                        value = kmText,
                        onValueChange = {
                            kmText = sanitizeDecimal(it)
                            showError = false
                        },
                        label = stringResource(R.string.cardio_distance),
                        suffix = stringResource(R.string.unit_km),
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                        onDone = submit,
                        modifier = Modifier.weight(1f),
                    )
                }
                if (showError && !valid) {
                    Text(stringResource(R.string.cardio_error), style = MaterialTheme.typography.bodySmall, color = Danger)
                }
                TextButton(onClick = onDelete) {
                    Text(stringResource(R.string.cardio_delete), color = Danger)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = submit) { Text(stringResource(R.string.action_save), color = Amber) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = TextPrimary) }
        },
    )
}

/** All exercises with a search box; names are shown in the app's language. */
@Composable
fun ExercisePickerDialog(
    exercises: List<Exercise>,
    onPick: (Exercise) -> Unit,
    onDismiss: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val labelled = exercises.map { it to exerciseLabel(it.name) }.sortedBy { it.second.lowercase() }
    val needle = query.trim().lowercase()
    val shown = if (needle.isEmpty()) {
        labelled
    } else {
        labelled.filter { (exercise, label) -> needle in label.lowercase() || needle in exercise.name.lowercase() }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(stringResource(R.string.picker_title), color = TextPrimary) },
        text = {
            Column {
                LfTextField(
                    value = query,
                    onValueChange = { query = it.take(40) },
                    label = stringResource(R.string.picker_search),
                    imeAction = ImeAction.Done,
                )
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    shown.forEachIndexed { index, (exercise, label) ->
                        if (index > 0) HorizontalDivider(color = Outline)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clickable { onPick(exercise) }
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(label, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                        }
                    }
                    if (shown.isEmpty()) {
                        Text(
                            stringResource(R.string.add_food_nothing_found),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(vertical = 12.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = TextPrimary) }
        },
    )
}
