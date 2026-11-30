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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.UserProfile
import com.example.liftfuel.ui.AppViewModelProvider
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.ScreenTitle
import com.example.liftfuel.ui.components.SectionLabel
import com.example.liftfuel.ui.components.StatTile
import com.example.liftfuel.ui.components.activityLabel
import com.example.liftfuel.ui.components.formatKg
import com.example.liftfuel.ui.components.goalLabel
import com.example.liftfuel.ui.components.sexLabel
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.CarbsColor
import com.example.liftfuel.ui.theme.FatColor
import com.example.liftfuel.ui.theme.OnAmber
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.ProteinColor
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary

@Composable
fun ProfileRoute(viewModel: ProfileViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    ProfileScreen(state = state, onRecalculate = viewModel::recalculateTargets)
}

@Composable
fun ProfileScreen(
    state: ProfileUiState,
    onRecalculate: () -> Unit,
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
        item { NameCard(profile) }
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
        item { SectionLabel(stringResource(R.string.profile_body)) }
        item {
            LfCard(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 4.dp)) {
                ParamRow(stringResource(R.string.profile_sex), sexLabel(profile.sex))
                RowDivider()
                ParamRow(stringResource(R.string.profile_age), state.ageYears?.toString() ?: "–")
                RowDivider()
                ParamRow(stringResource(R.string.profile_height), stringResource(R.string.value_cm, formatKg(profile.heightCm)))
                RowDivider()
                ParamRow(
                    stringResource(R.string.profile_weight),
                    state.latestWeightKg?.let { stringResource(R.string.value_kg, formatKg(it)) } ?: "–",
                    valueColor = Amber,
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
    }
}

@Composable
private fun NameCard(profile: UserProfile) {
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
                Text(goalLabel(profile.goal), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
    }
}

@Composable
private fun ParamRow(label: String, value: String, valueColor: Color = TextPrimary) {
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, color = TextSecondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall, color = valueColor)
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(color = Outline)
