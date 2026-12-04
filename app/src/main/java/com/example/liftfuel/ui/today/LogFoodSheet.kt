package com.example.liftfuel.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.ui.common.parseDecimal
import com.example.liftfuel.ui.common.sanitizeDecimal
import com.example.liftfuel.ui.components.AmberButton
import com.example.liftfuel.ui.components.ChoicePill
import com.example.liftfuel.ui.components.GhostButton
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.LfTextField
import com.example.liftfuel.ui.components.StatTile
import com.example.liftfuel.ui.components.foodLabel
import com.example.liftfuel.ui.components.formatInt
import com.example.liftfuel.ui.components.formatKg
import com.example.liftfuel.ui.components.lfFieldColors
import com.example.liftfuel.ui.components.mealTypeLabel
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.CarbsColor
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.FatColor
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.ProteinColor
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary

/** Say or type a meal → the recognised foods appear below as you go → add them all to the diary. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogFoodSheet(
    state: LogFoodUiState,
    onTextChange: (String) -> Unit,
    onDictate: () -> Unit,
    onAskAi: () -> Unit,
    onMealTypeChange: (MealType) -> Unit,
    onSetGrams: (key: String, grams: Double) -> Unit,
    onRemove: (key: String) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    var editing by remember { mutableStateOf<LogFoodItemUi?>(null) }
    val examples = listOf(stringResource(R.string.food_voice_example_1), stringResource(R.string.food_voice_example_2))

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .imePadding()
                .padding(horizontal = 20.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(stringResource(R.string.food_voice_title), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = state.text,
                onValueChange = onTextChange,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.food_voice_placeholder)) },
                minLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                shape = RoundedCornerShape(16.dp),
                colors = lfFieldColors(),
                trailingIcon = {
                    IconButton(onClick = onDictate) {
                        Icon(painterResource(R.drawable.ic_mic), contentDescription = stringResource(R.string.food_voice_dictate), tint = Amber)
                    }
                },
            )
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.food_voice_hint), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            if (state.isRecognising) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(color = Amber, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(stringResource(R.string.food_voice_ai_working), style = MaterialTheme.typography.bodyMedium, color = TextPrimary)
                }
            } else if (state.canAskAi) {
                Spacer(Modifier.height(12.dp))
                GhostButton(
                    text = stringResource(R.string.food_voice_ask_ai),
                    onClick = onAskAi,
                    icon = R.drawable.ic_sparkle,
                    contentColor = Amber,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (state.text.isBlank()) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    examples.forEach { example -> ChoicePill(text = example, selected = false, onClick = { onTextChange(example) }) }
                }
            }

            if (state.isLoading) {
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator(color = Amber, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            }
            if (state.items.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                LfCard {
                    state.items.forEachIndexed { index, item ->
                        if (index > 0) HorizontalDivider(color = Outline)
                        FoodItemRow(item, onClick = { editing = item })
                    }
                }
                when (state.recognisedBy) {
                    FoodRecognisedBy.AI -> R.string.food_voice_by_ai
                    FoodRecognisedBy.OFFLINE_AI_FAILED -> R.string.food_voice_ai_failed
                    FoodRecognisedBy.OFFLINE, null -> null
                }?.let { note ->
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                if (state.unmatchedCount > 0) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.food_voice_unmatched_hint), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StatTile(formatInt(state.totals.kcal), stringResource(R.string.unit_kcal), Modifier.weight(1f))
                    StatTile(formatInt(state.totals.proteinG), stringResource(R.string.macro_protein), Modifier.weight(1f), ProteinColor)
                    StatTile(formatInt(state.totals.fatG), stringResource(R.string.macro_fat), Modifier.weight(1f), FatColor)
                    StatTile(formatInt(state.totals.carbsG), stringResource(R.string.macro_carbs_short), Modifier.weight(1f), CarbsColor)
                }
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.add_food_meal).uppercase(), style = MaterialTheme.typography.labelLarge, color = TextSecondary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MealType.entries.forEach { type ->
                        ChoicePill(
                            text = mealTypeLabel(type),
                            selected = state.mealType == type,
                            onClick = { onMealTypeChange(type) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            AmberButton(
                text = stringResource(R.string.food_voice_save, state.readyItems.size),
                onClick = onSave,
                enabled = state.canSave,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    editing?.let { item ->
        FoodItemDialog(
            item = item,
            onDismiss = { editing = null },
            onSave = { grams ->
                onSetGrams(item.key, grams)
                editing = null
            },
            onRemove = {
                onRemove(item.key)
                editing = null
            },
        )
    }
}

@Composable
private fun FoodItemRow(item: LogFoodItemUi, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            val food = item.food
            val estimateName = item.estimateName
            if (food != null || estimateName != null) {
                Text(
                    if (food != null) foodLabel(food.name) else estimateName.orEmpty(),
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                )
                if (item.isEstimate) {
                    Text(stringResource(R.string.food_voice_estimate), style = MaterialTheme.typography.labelSmall, color = Amber)
                }
                val nutrition = item.nutrition
                Text(
                    if (item.grams != null && nutrition != null) {
                        stringResource(
                            R.string.photo_item_line,
                            formatKg(item.grams),
                            formatInt(nutrition.proteinG),
                            formatInt(nutrition.fatG),
                            formatInt(nutrition.carbsG),
                        )
                    } else {
                        item.words
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            } else {
                Text(stringResource(R.string.food_voice_not_found, item.words), style = MaterialTheme.typography.titleSmall, color = Danger)
                Text(stringResource(R.string.food_voice_not_found_hint), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
        item.nutrition?.let {
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.photo_item_kcal, formatInt(it.kcal)), style = MaterialTheme.typography.titleSmall, color = TextPrimary)
        }
    }
}

/** Change the portion of one recognised food, or take it out. */
@Composable
private fun FoodItemDialog(
    item: LogFoodItemUi,
    onDismiss: () -> Unit,
    onSave: (Double) -> Unit,
    onRemove: () -> Unit,
) {
    var gramsText by rememberSaveable(item.key) { mutableStateOf(item.grams?.let { formatKg(it) }.orEmpty()) }
    val grams = parseDecimal(gramsText)?.takeIf { it > 0 && it <= 3000 }
    val food = item.food
    val known = food != null || item.isEstimate
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Surface,
        title = {
            Text(
                when {
                    food != null -> foodLabel(food.name)
                    item.estimateName != null -> item.estimateName
                    else -> stringResource(R.string.food_voice_not_found, item.words)
                },
                color = TextPrimary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (known) {
                    LfTextField(
                        value = gramsText,
                        onValueChange = { gramsText = sanitizeDecimal(it) },
                        label = stringResource(R.string.add_food_portion),
                        suffix = stringResource(R.string.unit_g),
                        keyboardType = KeyboardType.Decimal,
                        imeAction = ImeAction.Done,
                        onDone = { grams?.let(onSave) },
                        error = if (gramsText.isNotBlank() && grams == null) stringResource(R.string.photo_edit_grams_error) else null,
                    )
                    food?.servingSizeG?.let { serving ->
                        Text(
                            stringResource(R.string.food_voice_serving, formatKg(serving)),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                } else {
                    Text(stringResource(R.string.food_voice_not_found_hint), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                }
                Box(Modifier.fillMaxWidth()) {
                    TextButton(onClick = onRemove) { Text(stringResource(R.string.photo_remove_item), color = Danger) }
                }
            }
        },
        confirmButton = {
            if (known) {
                TextButton(onClick = { grams?.let(onSave) }, enabled = grams != null) {
                    Text(stringResource(R.string.action_save), color = Amber)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel), color = TextPrimary) }
        },
    )
}
