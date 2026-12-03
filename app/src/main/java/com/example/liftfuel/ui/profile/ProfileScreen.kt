package com.example.liftfuel.ui.profile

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.ui.AppViewModelProvider
import com.example.liftfuel.ui.common.parseWeightKg
import com.example.liftfuel.ui.common.sanitizeDecimal
import com.example.liftfuel.ui.components.GhostButton
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.LfTextField
import com.example.liftfuel.ui.components.ScreenTitle
import com.example.liftfuel.ui.components.SectionLabel
import com.example.liftfuel.ui.components.StatTile
import com.example.liftfuel.ui.components.activityLabel
import com.example.liftfuel.ui.components.dayMonth
import com.example.liftfuel.ui.components.formatKg
import com.example.liftfuel.ui.components.goalLabel
import com.example.liftfuel.ui.components.sexLabel
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.CarbsColor
import com.example.liftfuel.ui.theme.FatColor
import com.example.liftfuel.ui.theme.OnAmber
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.ProteinColor
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary

@Composable
fun ProfileRoute(
    showMessage: (String) -> Unit,
    viewModel: ProfileViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var weightDialogOpen by rememberSaveable { mutableStateOf(false) }
    val savedMessage = stringResource(R.string.weight_saved)

    ProfileScreen(
        state = state,
        onRecalculate = viewModel::recalculateTargets,
        onLogWeight = { weightDialogOpen = true },
        onLogout = viewModel::logout,
    )

    if (weightDialogOpen) {
        WeightDialog(
            initialKg = state.latestWeightKg,
            onDismiss = { weightDialogOpen = false },
            onSave = { text ->
                val saved = viewModel.logWeight(text)
                if (saved) {
                    weightDialogOpen = false
                    showMessage(savedMessage)
                }
                saved
            },
        )
    }
}

/** Today's weigh-in. [onSave] returns false when the value isn't a realistic weight. */
@Composable
private fun WeightDialog(
    initialKg: Double?,
    onDismiss: () -> Unit,
    onSave: (String) -> Boolean,
) {
    var text by rememberSaveable { mutableStateOf(initialKg?.let { formatKg(it) } ?: "") }
    var showError by rememberSaveable { mutableStateOf(false) }
    val submit = { showError = !onSave(text) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = { Text(stringResource(R.string.weight_dialog_title), color = TextPrimary) },
        text = {
            Column {
                Text(stringResource(R.string.weight_dialog_body), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                Spacer(Modifier.height(12.dp))
                LfTextField(
                    value = text,
                    onValueChange = {
                        text = sanitizeDecimal(it)
                        showError = false
                    },
                    label = stringResource(R.string.profile_weight),
                    suffix = stringResource(R.string.unit_kg),
                    keyboardType = KeyboardType.Decimal,
                    imeAction = ImeAction.Done,
                    onDone = submit,
                    error = if (showError && parseWeightKg(text) == null) stringResource(R.string.onboarding_error_weight) else null,
                )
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

@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onRecalculate: () -> Unit,
    onLogWeight: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { ScreenTitle(stringResource(R.string.profile_title)) }
        val profile = state.profile
        if (profile == null) {
            if (!state.isLoading) {
                item {
                    LfCard {
                        Text(stringResource(R.string.profile_missing_title), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                        Spacer(Modifier.height(6.dp))
                        Text(stringResource(R.string.profile_missing_body), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    }
                }
            }
            return@LazyColumn
        }
        item { NameCard(profile, state.login) }
        item {
            SectionLabel(
                text = stringResource(R.string.profile_goals),
                trailing = {
                    Row(
                        Modifier.clickable(enabled = !state.isRecalculating, onClick = onRecalculate),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(R.drawable.ic_sparkle), contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.profile_recalculate), style = MaterialTheme.typography.titleSmall, color = Amber)
                    }
                },
            )
        }
        item {
            val targets = state.targets
            LfCard {
                if (targets != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        StatTile(targets.kcal.toString(), stringResource(R.string.unit_kcal), Modifier.weight(1f))
                        StatTile(targets.proteinG.toString(), stringResource(R.string.macro_protein), Modifier.weight(1f), ProteinColor)
                        StatTile(targets.fatG.toString(), stringResource(R.string.macro_fat), Modifier.weight(1f), FatColor)
                        StatTile(targets.carbsG.toString(), stringResource(R.string.macro_carbs_short), Modifier.weight(1f), CarbsColor)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (profile.calorieAdjustment != 0) {
                        stringResource(R.string.profile_adjustment_note, profile.calorieAdjustment)
                    } else {
                        stringResource(R.string.profile_formula_note)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }
        item {
            SectionLabel(
                text = stringResource(R.string.profile_body),
                trailing = {
                    Row(Modifier.clickable(onClick = onLogWeight), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_add), contentDescription = null, tint = Amber, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.profile_log_weight), style = MaterialTheme.typography.titleSmall, color = Amber)
                    }
                },
            )
        }
        item {
            LfCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
                ParamRow(stringResource(R.string.profile_sex), sexLabel(profile.sex))
                RowDivider()
                ParamRow(stringResource(R.string.profile_age), state.ageYears?.toString() ?: "–")
                RowDivider()
                ParamRow(stringResource(R.string.profile_height), stringResource(R.string.value_cm, formatKg(profile.heightCm)))
                RowDivider()
                val weightKg = state.latestWeightKg
                val weightDate = state.latestWeightDate
                ParamRow(
                    label = stringResource(R.string.profile_weight),
                    value = if (weightKg != null) stringResource(R.string.value_kg, formatKg(weightKg)) else "–",
                    valueColor = Amber,
                    hint = if (weightDate != null) stringResource(R.string.profile_weighed_on, weightDate.dayMonth()) else null,
                    onClick = onLogWeight,
                )
                RowDivider()
                ParamRow(stringResource(R.string.profile_activity), activityLabel(profile.activityLevel))
                RowDivider()
                ParamRow(stringResource(R.string.profile_goal), goalLabel(profile.goal))
                profile.targetWeightKg?.let {
                    RowDivider()
                    ParamRow(stringResource(R.string.profile_target_weight), stringResource(R.string.value_kg, formatKg(it)))
                }
            }
        }
        item { SectionLabel(stringResource(R.string.profile_account)) }
        item {
            LfCard {
                Text(
                    stringResource(R.string.profile_account_note),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
                Spacer(Modifier.height(14.dp))
                GhostButton(
                    text = stringResource(R.string.profile_logout),
                    onClick = onLogout,
                    icon = R.drawable.ic_logout,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun NameCard(profile: UserProfile, login: String?) {
    LfCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(Amber),
                contentAlignment = Alignment.Center,
            ) {
                Text(profile.name.take(1).uppercase(), style = MaterialTheme.typography.headlineLarge, color = OnAmber)
            }
            Spacer(Modifier.width(18.dp))
            Column {
                Text(profile.name, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
                Text(
                    if (login != null) "@$login · ${goalLabel(profile.goal)}" else goalLabel(profile.goal),
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                )
            }
        }
    }
}

@Composable
private fun ParamRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    hint: String? = null,
    onClick: (() -> Unit)? = null,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, modifier = Modifier.weight(1f))
        Column(horizontalAlignment = Alignment.End) {
            Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor)
            if (hint != null) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(color = Outline)
