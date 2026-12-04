package com.example.liftfuel.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.ActivityLevel
import com.example.liftfuel.data.local.entity.Goal
import com.example.liftfuel.data.local.entity.Sex
import com.example.liftfuel.ui.AppViewModelProvider
import com.example.liftfuel.ui.components.AmberButton
import com.example.liftfuel.ui.components.ChoicePill
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.LfTextField
import com.example.liftfuel.ui.components.OptionRow
import com.example.liftfuel.ui.components.ScreenTitle
import com.example.liftfuel.ui.components.SectionLabel
import com.example.liftfuel.ui.components.StatTile
import com.example.liftfuel.ui.components.activityLabel
import com.example.liftfuel.ui.components.goalLabel
import com.example.liftfuel.ui.components.sexLabel
import com.example.liftfuel.ui.theme.Background
import com.example.liftfuel.ui.theme.CarbsColor
import com.example.liftfuel.ui.theme.FatColor
import com.example.liftfuel.ui.theme.ProteinColor
import com.example.liftfuel.ui.theme.TextSecondary

@Composable
fun OnboardingRoute(
    userId: Long,
    displayName: String,
    viewModel: OnboardingViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    LaunchedEffect(userId) { viewModel.start(userId, displayName) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    OnboardingScreen(
        state = state,
        onNameChange = viewModel::onNameChange,
        onSexChange = viewModel::onSexChange,
        onAgeChange = viewModel::onAgeChange,
        onHeightChange = viewModel::onHeightChange,
        onWeightChange = viewModel::onWeightChange,
        onActivityChange = viewModel::onActivityChange,
        onGoalChange = viewModel::onGoalChange,
        onTargetWeightChange = viewModel::onTargetWeightChange,
        onSave = viewModel::save,
    )
}

/** "Tell us about you": body data, activity and goal, with the daily targets calculated live. */
@Composable
fun OnboardingScreen(
    state: OnboardingUiState,
    onNameChange: (String) -> Unit,
    onSexChange: (Sex) -> Unit,
    onAgeChange: (String) -> Unit,
    onHeightChange: (String) -> Unit,
    onWeightChange: (String) -> Unit,
    onActivityChange: (ActivityLevel) -> Unit,
    onGoalChange: (Goal) -> Unit,
    onTargetWeightChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val form = state.form
    val errors = state.errors

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(Background)
            .systemBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ScreenTitle(
            title = stringResource(R.string.onboarding_title),
            overline = stringResource(R.string.onboarding_overline),
        )
        Text(stringResource(R.string.onboarding_intro), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)

        SectionLabel(stringResource(R.string.onboarding_about_you))
        LfCard(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            LfTextField(
                value = form.name,
                onValueChange = onNameChange,
                label = stringResource(R.string.onboarding_name),
                capitalization = KeyboardCapitalization.Words,
                error = if (OnboardingField.NAME in errors) stringResource(R.string.onboarding_error_name) else null,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Sex.entries.forEach { sex ->
                    ChoicePill(
                        text = sexLabel(sex),
                        selected = form.sex == sex,
                        onClick = { onSexChange(sex) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            LfTextField(
                value = form.ageText,
                onValueChange = onAgeChange,
                label = stringResource(R.string.profile_age),
                keyboardType = KeyboardType.Number,
                error = if (OnboardingField.AGE in errors) stringResource(R.string.onboarding_error_age) else null,
            )
            LfTextField(
                value = form.heightText,
                onValueChange = onHeightChange,
                label = stringResource(R.string.profile_height),
                suffix = stringResource(R.string.unit_cm),
                keyboardType = KeyboardType.Decimal,
                error = if (OnboardingField.HEIGHT in errors) stringResource(R.string.onboarding_error_height) else null,
            )
            LfTextField(
                value = form.weightText,
                onValueChange = onWeightChange,
                label = stringResource(R.string.onboarding_current_weight),
                suffix = stringResource(R.string.unit_kg),
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
                error = if (OnboardingField.WEIGHT in errors) stringResource(R.string.onboarding_error_weight) else null,
            )
        }

        SectionLabel(stringResource(R.string.profile_activity))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ActivityLevel.entries.forEach { level ->
                OptionRow(
                    title = activityLabel(level),
                    subtitle = activityDescription(level),
                    selected = form.activityLevel == level,
                    onClick = { onActivityChange(level) },
                )
            }
        }

        SectionLabel(stringResource(R.string.profile_goal))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Goal.entries.forEach { goal ->
                OptionRow(
                    title = goalLabel(goal),
                    subtitle = goalDescription(goal),
                    selected = form.goal == goal,
                    onClick = { onGoalChange(goal) },
                )
            }
        }
        if (state.showsTargetWeight) {
            LfTextField(
                value = form.targetWeightText,
                onValueChange = onTargetWeightChange,
                label = stringResource(R.string.onboarding_target_weight_optional),
                suffix = stringResource(R.string.unit_kg),
                keyboardType = KeyboardType.Decimal,
                imeAction = ImeAction.Done,
                error = if (OnboardingField.TARGET_WEIGHT in errors) {
                    stringResource(
                        if (form.goal == Goal.LOSE_WEIGHT) R.string.onboarding_error_target_lose else R.string.onboarding_error_target_gain,
                    )
                } else {
                    null
                },
            )
        }

        SectionLabel(stringResource(R.string.onboarding_targets))
        LfCard {
            val preview = state.preview
            if (preview != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(preview.calories.toString(), stringResource(R.string.unit_kcal), Modifier.weight(1f))
                    StatTile(preview.proteinG.toString(), stringResource(R.string.macro_protein), Modifier.weight(1f), ProteinColor)
                    StatTile(preview.fatG.toString(), stringResource(R.string.macro_fat), Modifier.weight(1f), FatColor)
                    StatTile(preview.carbsG.toString(), stringResource(R.string.macro_carbs_short), Modifier.weight(1f), CarbsColor)
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.profile_formula_note), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            } else {
                Text(stringResource(R.string.onboarding_targets_hint), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }

        AmberButton(
            text = stringResource(if (state.isSaving) R.string.auth_wait else R.string.onboarding_start),
            onClick = onSave,
            enabled = !state.isSaving,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun activityDescription(level: ActivityLevel): String = stringResource(
    when (level) {
        ActivityLevel.SEDENTARY -> R.string.activity_sedentary_hint
        ActivityLevel.LIGHT -> R.string.activity_light_hint
        ActivityLevel.MODERATE -> R.string.activity_moderate_hint
        ActivityLevel.ACTIVE -> R.string.activity_active_hint
        ActivityLevel.VERY_ACTIVE -> R.string.activity_very_active_hint
    },
)

@Composable
private fun goalDescription(goal: Goal): String = stringResource(
    when (goal) {
        Goal.LOSE_WEIGHT -> R.string.goal_lose_hint
        Goal.GAIN_MUSCLE -> R.string.goal_gain_hint
        Goal.MAINTAIN -> R.string.goal_maintain_hint
    },
)
