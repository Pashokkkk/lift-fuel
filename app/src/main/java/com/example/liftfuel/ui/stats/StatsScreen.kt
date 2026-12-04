package com.example.liftfuel.ui.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.R
import com.example.liftfuel.ui.AppViewModelProvider
import com.example.liftfuel.ui.components.BadgePill
import com.example.liftfuel.ui.components.BarChart
import com.example.liftfuel.ui.components.ChartCard
import com.example.liftfuel.ui.components.ChartHint
import com.example.liftfuel.ui.components.ChartLabels
import com.example.liftfuel.ui.components.LegendDot
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.ScreenTitle
import com.example.liftfuel.ui.components.SegmentedTabs
import com.example.liftfuel.ui.components.StackedBarChart
import com.example.liftfuel.ui.components.StatTile
import com.example.liftfuel.ui.components.WeightChart
import com.example.liftfuel.ui.components.cardioLabel
import com.example.liftfuel.ui.components.formatKg
import kotlin.math.roundToInt
import com.example.liftfuel.ui.components.formatInt
import com.example.liftfuel.ui.components.formatSignedKg
import com.example.liftfuel.ui.components.quantityString
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.CarbsColor
import com.example.liftfuel.ui.theme.FatColor
import com.example.liftfuel.ui.theme.FiberColor
import com.example.liftfuel.ui.theme.ProteinColor
import com.example.liftfuel.ui.theme.SuccessContainer
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary

@Composable
fun StatsRoute(viewModel: StatsViewModel = viewModel(factory = AppViewModelProvider.Factory)) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    StatsScreen(state = state, onSelectPeriod = viewModel::selectPeriod)
}

@Composable
fun StatsScreen(
    state: StatsUiState,
    onSelectPeriod: (StatsPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dayLabels = state.days.map { it.dayOfMonth.toString() }
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { ScreenTitle(title = stringResource(R.string.stats_title), overline = stringResource(R.string.stats_overline)) }
        item {
            SegmentedTabs(
                options = StatsPeriod.entries.map { quantityString(R.plurals.period_days, it.days) },
                selectedIndex = state.period.ordinal,
                onSelect = { onSelectPeriod(StatsPeriod.entries[it]) },
            )
        }
        item { AverageCard(state) }
        item {
            ChartCard(
                title = stringResource(R.string.stats_calories),
                trailing = if (state.targets != null) { { TargetText(state.targets.kcal.toString()) } } else null,
            ) {
                BarChart(values = state.kcal, color = Amber, target = state.targets?.kcal?.toDouble())
                Spacer(Modifier.height(8.dp))
                ChartLabels(dayLabels)
            }
        }
        item {
            ChartCard(
                title = stringResource(R.string.stats_macros),
                trailing = {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        LegendDot(ProteinColor, stringResource(R.string.macro_protein_letter))
                        LegendDot(FatColor, stringResource(R.string.macro_fat_letter))
                        LegendDot(CarbsColor, stringResource(R.string.macro_carbs_letter))
                    }
                },
            ) {
                StackedBarChart(series = listOf(state.protein, state.fat, state.carbs), colors = listOf(ProteinColor, FatColor, CarbsColor))
                Spacer(Modifier.height(8.dp))
                ChartLabels(dayLabels)
            }
        }
        item {
            ChartCard(
                title = stringResource(R.string.stats_fiber),
                trailing = if (state.targets != null) { { TargetText(stringResource(R.string.value_g, state.targets.fiberG.toString())) } } else null,
            ) {
                BarChart(values = state.fiber, color = FiberColor, target = state.targets?.fiberG?.toDouble())
                Spacer(Modifier.height(8.dp))
                ChartLabels(dayLabels)
            }
        }
        item { TrainingCard(state, dayLabels) }
        item {
            ChartCard(
                title = stringResource(R.string.stats_weight),
                trailing = if (state.weightChangeKg != null) {
                    { Text(stringResource(R.string.value_kg, formatSignedKg(state.weightChangeKg)), style = MaterialTheme.typography.titleSmall, color = Amber) }
                } else {
                    null
                },
            ) {
                if (state.weights.all { it == null }) {
                    ChartHint(stringResource(R.string.stats_no_weight))
                } else {
                    WeightChart(weights = state.weights, trend = state.weightTrend)
                    Spacer(Modifier.height(8.dp))
                    ChartLabels(dayLabels)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LegendDot(TextSecondary, stringResource(R.string.stats_weigh_ins))
                        LegendDot(Amber, stringResource(R.string.stats_seven_day_average))
                    }
                }
            }
        }
    }
}

/** Workouts in the period and the calories they burned (an estimate, see WorkoutCalories). */
@Composable
private fun TrainingCard(state: StatsUiState, dayLabels: List<String>) {
    val perWorkout = state.burnedPerWorkoutKcal
    ChartCard(
        title = stringResource(R.string.stats_training),
        trailing = if (perWorkout != null) { { TargetText(stringResource(R.string.stats_kcal_per_workout, perWorkout)) } } else null,
    ) {
        if (state.workoutCount == 0) {
            ChartHint(stringResource(R.string.stats_no_workouts))
            return@ChartCard
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(state.workoutCount.toString(), quantityString(R.plurals.workouts_label, state.workoutCount), Modifier.weight(1f))
            StatTile(state.workoutSets.toString(), stringResource(R.string.stats_sets), Modifier.weight(1f))
            StatTile(formatKg((state.workoutVolumeKg / 100.0).roundToInt() / 10.0), stringResource(R.string.stats_volume_t), Modifier.weight(1f))
            StatTile("≈ " + state.burnedTotalKcal, stringResource(R.string.unit_kcal), Modifier.weight(1f), Amber)
        }
        if (state.cardioMinutes > 0.0) {
            Spacer(Modifier.height(10.dp))
            Text(
                stringResource(R.string.stats_cardio, cardioLabel(state.cardioMinutes, state.cardioKm.takeIf { it > 0.0 })),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
            )
        }
        if (state.burnedTotalKcal > 0) {
            Spacer(Modifier.height(16.dp))
            BarChart(values = state.burnedKcal, color = Amber)
            Spacer(Modifier.height(8.dp))
            ChartLabels(dayLabels)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(if (state.workoutsWithoutEstimate > 0) R.string.stats_burned_need_weight else R.string.stats_burned_note),
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
    }
}

@Composable
private fun TargetText(value: String) {
    Text(stringResource(R.string.stats_target, value), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
}

@Composable
private fun AverageCard(state: StatsUiState) {
    LfCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                quantityString(R.plurals.average_over_days, state.period.days).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
                modifier = Modifier.weight(1f),
            )
            if (state.targets != null && state.loggedDays > 0) {
                BadgePill(stringResource(R.string.stats_in_target, state.inTargetPercent), FiberColor, SuccessContainer)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(formatInt(state.average.kcal), style = MaterialTheme.typography.displaySmall, color = TextPrimary)
            Text(
                stringResource(R.string.stats_kcal_per_day),
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                modifier = Modifier.padding(start = 8.dp, bottom = 6.dp),
            )
        }
        if (state.loggedDays == 0) {
            Text(stringResource(R.string.stats_no_entries), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        Spacer(Modifier.height(16.dp))
        val g = stringResource(R.string.unit_g)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(formatInt(state.average.proteinG), stringResource(R.string.macro_protein), Modifier.weight(1f), ProteinColor, g)
            StatTile(formatInt(state.average.fatG), stringResource(R.string.macro_fat), Modifier.weight(1f), FatColor, g)
            StatTile(formatInt(state.average.carbsG), stringResource(R.string.macro_carbs_short), Modifier.weight(1f), CarbsColor, g)
            StatTile(formatInt(state.average.fiberG), stringResource(R.string.macro_fiber_short), Modifier.weight(1f), FiberColor, g)
        }
    }
}
