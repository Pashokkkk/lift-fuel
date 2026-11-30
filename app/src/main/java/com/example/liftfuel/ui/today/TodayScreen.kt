package com.example.liftfuel.ui.today

import androidx.annotation.DrawableRes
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.MealEntry
import com.example.liftfuel.ui.AppViewModelProvider
import com.example.liftfuel.ui.components.AmberButton
import com.example.liftfuel.ui.components.CalorieRing
import com.example.liftfuel.ui.components.GhostButton
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.MacroBar
import com.example.liftfuel.ui.components.SectionLabel
import com.example.liftfuel.ui.components.SquareIconButton
import com.example.liftfuel.ui.components.TipBanner
import com.example.liftfuel.ui.components.dayMonth
import com.example.liftfuel.ui.components.formatInt
import com.example.liftfuel.ui.components.formatKg
import com.example.liftfuel.ui.components.mealTypeLabel
import com.example.liftfuel.ui.components.weekdayName
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.AmberContainer
import com.example.liftfuel.ui.theme.CarbsColor
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.FatColor
import com.example.liftfuel.ui.theme.FiberColor
import com.example.liftfuel.ui.theme.OnAmber
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.ProteinColor
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary
import com.example.liftfuel.ui.theme.TextTertiary

/** Connects the Today screen to its ViewModels; the screen itself only gets state and callbacks. */
@Composable
fun TodayRoute(
    showMessage: (String) -> Unit,
    viewModel: TodayViewModel = viewModel(factory = AppViewModelProvider.Factory),
    addFoodViewModel: AddFoodViewModel = viewModel(factory = AppViewModelProvider.Factory),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val addFoodState by addFoodViewModel.uiState.collectAsStateWithLifecycle()
    var showAddFood by rememberSaveable { mutableStateOf(false) }
    var showTips by rememberSaveable { mutableStateOf(false) }

    val openAddFood = {
        addFoodViewModel.reset()
        showAddFood = true
    }
    val photoSoon = stringResource(R.string.soon_photo)
    val voiceSoon = stringResource(R.string.soon_voice)
    val barcodeSoon = stringResource(R.string.soon_barcode)

    TodayScreen(
        state = state,
        onPreviousDay = viewModel::previousDay,
        onNextDay = viewModel::nextDay,
        onToday = viewModel::goToToday,
        onAddFood = openAddFood,
        onPhoto = { showMessage(photoSoon) },
        onVoice = { showMessage(voiceSoon) },
        onBarcode = { showMessage(barcodeSoon) },
        onDeleteEntry = viewModel::deleteEntry,
        onOpenTips = { showTips = true },
    )

    if (showAddFood) {
        AddFoodSheet(
            state = addFoodState,
            date = state.date,
            onQueryChange = addFoodViewModel::onQueryChange,
            onSelect = addFoodViewModel::onSelect,
            onBack = addFoodViewModel::onBackToSearch,
            onGramsChange = addFoodViewModel::onGramsChange,
            onMealTypeChange = addFoodViewModel::onMealTypeChange,
            onSave = { addFoodViewModel.save(state.date) { showAddFood = false } },
            onDismiss = { showAddFood = false },
        )
    }
    if (showTips && state.tips.isNotEmpty()) {
        TipsSheet(
            tips = state.tips,
            onApply = viewModel::applyTip,
            onDismissTip = viewModel::dismissTip,
            onClose = { showTips = false },
        )
    }
}

@Composable
fun TodayScreen(
    state: TodayUiState,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onToday: () -> Unit,
    onAddFood: () -> Unit,
    onPhoto: () -> Unit,
    onVoice: () -> Unit,
    onBarcode: () -> Unit,
    onDeleteEntry: (Long) -> Unit,
    onOpenTips: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { DayHeader(state, onPreviousDay, onNextDay, onToday) }
        item { SummaryCard(state) }
        item {
            val firstTip = state.tips.firstOrNull()
            val remaining = state.remainingKcal
            when {
                firstTip != null -> TipBanner(text = firstTip.title, onClick = onOpenTips)
                remaining != null && remaining >= 0 -> TipBanner(text = stringResource(R.string.today_kcal_left_banner, remaining))
                remaining != null -> TipBanner(text = stringResource(R.string.today_kcal_over_banner, -remaining))
            }
        }
        item { SectionLabel(stringResource(R.string.today_quick_add)) }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickAddTile(R.drawable.ic_camera, stringResource(R.string.quick_photo), onPhoto, Modifier.weight(1f), highlighted = true, ai = true)
                QuickAddTile(R.drawable.ic_mic, stringResource(R.string.quick_voice), onVoice, Modifier.weight(1f), ai = true)
                QuickAddTile(R.drawable.ic_barcode, stringResource(R.string.quick_barcode), onBarcode, Modifier.weight(1f))
                QuickAddTile(R.drawable.ic_keyboard, stringResource(R.string.quick_manual), onAddFood, Modifier.weight(1f))
                QuickAddTile(R.drawable.ic_history, stringResource(R.string.quick_recent), onAddFood, Modifier.weight(1f))
            }
        }
        item { SectionLabel(stringResource(R.string.today_meals_count, state.entryCount)) }
        if (state.meals.isEmpty()) {
            item { EmptyMealsCard(onAddFood) }
        } else {
            items(state.meals, key = { it.mealType.name }) { group ->
                MealGroupCard(group, onDeleteEntry)
            }
            item {
                GhostButton(
                    text = stringResource(R.string.today_add_food),
                    onClick = onAddFood,
                    icon = R.drawable.ic_add,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun DayHeader(state: TodayUiState, onPrevious: () -> Unit, onNext: () -> Unit, onToday: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onPrevious) {
            Icon(painterResource(R.drawable.ic_chevron_left), contentDescription = stringResource(R.string.cd_previous_day), tint = TextPrimary)
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(enabled = !state.isToday, onClick = onToday),
        ) {
            Text(
                text = ((if (state.isToday) stringResource(R.string.today_label) + " · " else "") + state.date.weekdayName()).uppercase(),
                style = MaterialTheme.typography.labelLarge,
                color = TextSecondary,
            )
            Text(state.date.dayMonth().uppercaseFirst(), style = MaterialTheme.typography.headlineLarge, color = TextPrimary)
        }
        SquareIconButton(
            icon = R.drawable.ic_chevron_right,
            contentDescription = stringResource(R.string.cd_next_day),
            onClick = onNext,
            enabled = !state.isToday,
        )
    }
}

private fun String.uppercaseFirst(): String = replaceFirstChar { it.titlecase() }

@Composable
private fun SummaryCard(state: TodayUiState) {
    val targets = state.targets
    val remaining = state.remainingKcal
    LfCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CalorieRing(eatenKcal = state.eaten.kcal, targetKcal = targets?.kcal, diameter = 150.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(formatInt(state.eaten.kcal), style = MaterialTheme.typography.displaySmall, color = TextPrimary)
                    Text(stringResource(R.string.today_kcal_eaten), style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    if (remaining != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = if (remaining >= 0) stringResource(R.string.today_kcal_left, remaining) else stringResource(R.string.today_kcal_over, -remaining),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (remaining >= 0) Amber else Danger,
                        )
                    }
                }
            }
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                val g = stringResource(R.string.unit_g)
                MacroBar(stringResource(R.string.macro_protein), state.eaten.proteinG, targets?.proteinG, ProteinColor, g)
                MacroBar(stringResource(R.string.macro_fat), state.eaten.fatG, targets?.fatG, FatColor, g)
                MacroBar(stringResource(R.string.macro_carbs_short), state.eaten.carbsG, targets?.carbsG, CarbsColor, g)
                MacroBar(stringResource(R.string.macro_fiber_short), state.eaten.fiberG, targets?.fiberG, FiberColor, g)
            }
        }
    }
}

@Composable
private fun QuickAddTile(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    ai: Boolean = false,
) {
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(if (highlighted) Amber else Surface)
            .border(1.dp, if (highlighted) Amber else Outline, shape)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
    ) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(painterResource(icon), contentDescription = null, tint = if (highlighted) OnAmber else TextPrimary, modifier = Modifier.size(26.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                label,
                style = MaterialTheme.typography.labelMedium,
                color = if (highlighted) OnAmber else TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (ai) {
            Text(
                "AI",
                style = MaterialTheme.typography.labelSmall,
                color = if (highlighted) OnAmber else Amber,
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 0.dp, end = 8.dp),
            )
        }
    }
}

@Composable
private fun EmptyMealsCard(onAddFood: () -> Unit) {
    LfCard(borderColor = Amber.copy(alpha = 0.35f)) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(60.dp).clip(CircleShape).background(AmberContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_sparkle), contentDescription = null, tint = Amber, modifier = Modifier.size(28.dp))
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.today_empty_title), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.today_empty_body),
                style = MaterialTheme.typography.bodyLarge,
                color = TextSecondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(20.dp))
            AmberButton(text = stringResource(R.string.today_empty_button), onClick = onAddFood, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MealGroupCard(group: MealGroupUi, onDeleteEntry: (Long) -> Unit) {
    LfCard(contentPadding = PaddingValues(start = 20.dp, end = 8.dp, top = 16.dp, bottom = 8.dp)) {
        Row(Modifier.fillMaxWidth().padding(end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(mealTypeLabel(group.mealType), style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.value_kcal, formatInt(group.kcal)), style = MaterialTheme.typography.titleSmall, color = Amber)
        }
        Spacer(Modifier.height(4.dp))
        group.entries.forEachIndexed { index, entry ->
            if (index > 0) HorizontalDivider(color = Outline, modifier = Modifier.padding(end = 12.dp))
            MealEntryRow(entry, onDelete = { onDeleteEntry(entry.id) })
        }
    }
}

@Composable
private fun MealEntryRow(entry: MealEntry, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(entry.foodName, style = MaterialTheme.typography.bodyLarge, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = stringResource(
                    R.string.today_entry_details,
                    formatKg(entry.grams),
                    formatInt(entry.kcal),
                    formatInt(entry.proteinG),
                    formatInt(entry.fatG),
                    formatInt(entry.carbsG),
                ) + if (entry.isEstimate) " · " + stringResource(R.string.today_estimate) else "",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(painterResource(R.drawable.ic_close), contentDescription = stringResource(R.string.cd_delete_entry), tint = TextTertiary, modifier = Modifier.size(18.dp))
        }
    }
}
