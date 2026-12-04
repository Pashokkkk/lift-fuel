package com.example.liftfuel.ui.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.liftfuel.R
import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.FoodSource
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.Recommendation
import com.example.liftfuel.ui.components.foodLabel
import com.example.liftfuel.ui.components.AmberButton
import com.example.liftfuel.ui.components.ChoicePill
import com.example.liftfuel.ui.components.GhostButton
import com.example.liftfuel.ui.components.LfCard
import com.example.liftfuel.ui.components.StatTile
import com.example.liftfuel.ui.components.dayMonth
import com.example.liftfuel.ui.components.formatInt
import com.example.liftfuel.ui.components.formatKg
import com.example.liftfuel.ui.components.mealTypeLabel
import com.example.liftfuel.ui.theme.Amber
import com.example.liftfuel.ui.theme.AmberContainer
import com.example.liftfuel.ui.theme.AmberOutline
import com.example.liftfuel.ui.theme.CarbsColor
import com.example.liftfuel.ui.theme.Danger
import com.example.liftfuel.ui.theme.FatColor
import com.example.liftfuel.ui.theme.Outline
import com.example.liftfuel.ui.theme.ProteinColor
import com.example.liftfuel.ui.theme.Surface
import com.example.liftfuel.ui.theme.SurfaceHigh
import com.example.liftfuel.ui.theme.TextPrimary
import com.example.liftfuel.ui.theme.TextSecondary
import java.time.LocalDate

@Composable
private fun lfTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Amber,
    unfocusedBorderColor = Outline,
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    cursorColor = Amber,
    focusedContainerColor = SurfaceHigh,
    unfocusedContainerColor = SurfaceHigh,
    focusedPlaceholderColor = TextSecondary,
    unfocusedPlaceholderColor = TextSecondary,
)

/** Bottom sheet: search → pick a food → grams + meal → add. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFoodSheet(
    state: AddFoodUiState,
    date: LocalDate,
    onQueryChange: (String) -> Unit,
    onSelect: (Food) -> Unit,
    onScan: () -> Unit,
    onLookupBarcode: (String) -> Unit,
    onBack: () -> Unit,
    onGramsChange: (String) -> Unit,
    onMealTypeChange: (MealType) -> Unit,
    onSave: () -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.88f)
                .padding(horizontal = 20.dp),
        ) {
            Text(stringResource(R.string.add_food_title), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            Text(date.dayMonth(), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            Spacer(Modifier.height(16.dp))
            val selected = state.selected
            if (selected == null) {
                FoodSearch(state, onQueryChange, onSelect, onScan, onLookupBarcode, Modifier.weight(1f))
            } else {
                PortionForm(state, selected, onBack, onGramsChange, onMealTypeChange, onSave, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun FoodSearch(
    state: AddFoodUiState,
    onQueryChange: (String) -> Unit,
    onSelect: (Food) -> Unit,
    onScan: () -> Unit,
    onLookupBarcode: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        OutlinedTextField(
            value = state.query,
            onValueChange = onQueryChange,
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text(stringResource(R.string.add_food_search_hint)) },
            leadingIcon = { Icon(painterResource(R.drawable.ic_search), contentDescription = null, tint = TextSecondary) },
            trailingIcon = {
                IconButton(onClick = onScan) {
                    Icon(painterResource(R.drawable.ic_barcode), contentDescription = stringResource(R.string.add_food_scan), tint = Amber)
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = lfTextFieldColors(),
        )
        BarcodeArea(state, onLookupBarcode)
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(if (state.query.isBlank()) R.string.add_food_recent else R.string.add_food_results).uppercase(),
            style = MaterialTheme.typography.labelLarge,
            color = TextSecondary,
        )
        Spacer(Modifier.height(4.dp))
        if (state.results.isEmpty()) {
            Text(
                stringResource(if (state.query.isBlank()) R.string.add_food_no_recent else R.string.add_food_nothing_found),
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(vertical = 16.dp),
            )
        }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(state.results, key = { it.id }) { food ->
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(food) }
                        .padding(vertical = 12.dp),
                ) {
                    Text(foodLabel(food.name), style = MaterialTheme.typography.bodyLarge, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        stringResource(
                            R.string.add_food_per_100g,
                            formatInt(food.kcalPer100g),
                            formatKg(food.proteinPer100g),
                            formatKg(food.fatPer100g),
                            formatKg(food.carbsPer100g),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                HorizontalDivider(color = Outline)
            }
        }
    }
}

/** "Look up barcode …" for typed digits, and the result of the last barcode lookup. */
@Composable
private fun BarcodeArea(state: AddFoodUiState, onLookupBarcode: (String) -> Unit) {
    val status = state.barcode
    val typed = state.typedBarcode
    if (typed != null && status !is BarcodeStatus.Searching) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { onLookupBarcode(typed) }
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(R.drawable.ic_barcode), contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.add_food_lookup_barcode, typed), style = MaterialTheme.typography.titleSmall, color = Amber)
        }
    }
    when (status) {
        BarcodeStatus.Idle -> Unit
        is BarcodeStatus.Searching -> Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(color = Amber, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(10.dp))
            Text(stringResource(R.string.barcode_searching, status.code), style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        is BarcodeStatus.NotFound -> BarcodeMessage(stringResource(R.string.barcode_not_found, status.code))
        is BarcodeStatus.Unavailable -> Column {
            BarcodeMessage(stringResource(R.string.barcode_unavailable))
            TextButton(onClick = { onLookupBarcode(status.code) }) {
                Text(stringResource(R.string.barcode_retry), color = Amber)
            }
        }
        BarcodeStatus.ScannerFailed -> BarcodeMessage(stringResource(R.string.barcode_scanner_failed))
    }
}

@Composable
private fun BarcodeMessage(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Danger, modifier = Modifier.padding(top = 10.dp))
}

@Composable
private fun PortionForm(
    state: AddFoodUiState,
    food: Food,
    onBack: () -> Unit,
    onGramsChange: (String) -> Unit,
    onMealTypeChange: (MealType) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.verticalScroll(rememberScrollState())) {
        Text(
            stringResource(R.string.add_food_other_food),
            style = MaterialTheme.typography.labelMedium,
            color = Amber,
            modifier = Modifier.clickable(onClick = onBack).padding(vertical = 6.dp),
        )
        Text(foodLabel(food.name), style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        val brand = food.brand
        if (brand != null) {
            Text(brand, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        }
        if (food.source == FoodSource.OPEN_FOOD_FACTS) {
            // Open Food Facts data is under the ODbL licence, which asks for attribution.
            Text(stringResource(R.string.off_attribution), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = state.gramsText,
            onValueChange = onGramsChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.add_food_portion)) },
            suffix = { Text(stringResource(R.string.unit_g)) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            shape = RoundedCornerShape(16.dp),
            colors = lfTextFieldColors(),
        )
        val serving = food.servingSizeG
        if (serving != null) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChoicePill(
                    text = (food.servingLabel?.let { "$it · " } ?: "") + formatKg(serving) + " " + stringResource(R.string.unit_g),
                    selected = state.grams == serving,
                    onClick = { onGramsChange(formatKg(serving)) },
                )
                ChoicePill(text = "100 " + stringResource(R.string.unit_g), selected = state.grams == 100.0, onClick = { onGramsChange("100") })
            }
        }
        Spacer(Modifier.height(20.dp))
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
        Spacer(Modifier.height(20.dp))
        val preview = state.preview
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile(preview?.let { formatInt(it.kcal) } ?: "–", stringResource(R.string.unit_kcal), Modifier.weight(1f))
            StatTile(preview?.let { formatInt(it.proteinG) } ?: "–", stringResource(R.string.macro_protein), Modifier.weight(1f), ProteinColor)
            StatTile(preview?.let { formatInt(it.fatG) } ?: "–", stringResource(R.string.macro_fat), Modifier.weight(1f), FatColor)
            StatTile(preview?.let { formatInt(it.carbsG) } ?: "–", stringResource(R.string.macro_carbs_short), Modifier.weight(1f), CarbsColor)
        }
        Spacer(Modifier.height(24.dp))
        AmberButton(
            text = stringResource(R.string.add_food_save),
            onClick = onSave,
            enabled = state.canSave,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** Every tip shows what to do and *why* (the reason with the user's own numbers). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TipsSheet(
    tips: List<Recommendation>,
    onApply: (Long) -> Unit,
    onDismissTip: (Long) -> Unit,
    onClose: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Surface,
    ) {
        LazyColumn(
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(stringResource(R.string.tips_title), style = MaterialTheme.typography.titleLarge, color = TextPrimary)
            }
            items(tips, key = { it.id }) { tip ->
                LfCard(containerColor = AmberContainer, borderColor = AmberOutline) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_sparkle), contentDescription = null, tint = Amber, modifier = Modifier.size(20.dp))
                        Text(tip.title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.padding(start = 10.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(tip.message, style = MaterialTheme.typography.bodyLarge, color = TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.tips_why, tip.reason),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton(stringResource(R.string.tips_hide), onClick = { onDismissTip(tip.id) }, modifier = Modifier.weight(1f))
                        AmberButton(stringResource(R.string.tips_apply), onClick = { onApply(tip.id) }, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
