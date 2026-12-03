package com.example.liftfuel.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.auth.SessionRepository
import com.example.liftfuel.data.local.entity.EntrySource
import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.nutritionFor
import com.example.liftfuel.data.local.model.Nutrition
import com.example.liftfuel.data.remote.Barcodes
import com.example.liftfuel.data.repository.BarcodeResult
import com.example.liftfuel.data.repository.DiaryRepository
import com.example.liftfuel.ui.common.mealTypeFor
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime

/** Barcode lookup progress, shown above the search results. */
sealed interface BarcodeStatus {
    data object Idle : BarcodeStatus
    data class Searching(val code: String) : BarcodeStatus
    data class NotFound(val code: String) : BarcodeStatus
    data class Unavailable(val code: String) : BarcodeStatus
    /** The camera scanner couldn't start (no Google Play services, emulator without camera…). */
    data object ScannerFailed : BarcodeStatus
}

data class AddFoodUiState(
    val query: String = "",
    /** Recent foods while the query is empty, search results otherwise. */
    val results: List<Food> = emptyList(),
    val selected: Food? = null,
    val gramsText: String = "",
    val mealType: MealType = MealType.SNACK,
    val isSaving: Boolean = false,
    val barcode: BarcodeStatus = BarcodeStatus.Idle,
    /** The selected food came from a barcode (saved with source BARCODE). */
    val fromBarcode: Boolean = false,
) {
    /** Digits typed into search that look like a barcode: offer to look them up. */
    val typedBarcode: String? get() = Barcodes.normalize(query)

    val grams: Double? get() = gramsText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 5000 }
    val preview: Nutrition? get() = selected?.let { food -> grams?.let { food.nutritionFor(it) } }
    val canSave: Boolean get() = selected != null && grams != null && !isSaving
}

/** "Add food" sheet: search the food table, pick a portion and a meal, save. */
class AddFoodViewModel(
    private val session: SessionRepository,
    private val diary: DiaryRepository,
    private val clock: Clock,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val selected = MutableStateFlow<Food?>(null)
    private val gramsText = MutableStateFlow("")
    private val mealType = MutableStateFlow(mealTypeFor(LocalTime.now(clock)))
    private val isSaving = MutableStateFlow(false)
    private val barcode = MutableStateFlow<BarcodeStatus>(BarcodeStatus.Idle)
    private val fromBarcode = MutableStateFlow(false)

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val results = query.debounce(150).flatMapLatest { text ->
        if (text.isBlank()) {
            session.forCurrentUser(whenLoggedOut = emptyList()) { userId -> diary.observeRecentFoods(userId) }
        } else {
            diary.searchFoods(text)
        }
    }

    private val form = combine(selected, gramsText, mealType, isSaving) { food, grams, meal, saving ->
        AddFoodUiState(selected = food, gramsText = grams, mealType = meal, isSaving = saving)
    }.combine(combine(barcode, fromBarcode) { status, scanned -> status to scanned }) { form, (status, scanned) ->
        form.copy(barcode = status, fromBarcode = scanned)
    }

    val uiState: StateFlow<AddFoodUiState> = combine(query, results, form) { text, foods, form ->
        form.copy(query = text, results = foods)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AddFoodUiState())

    /** Called every time the sheet opens. */
    fun reset(mealType: MealType? = null) {
        query.value = ""
        selected.value = null
        gramsText.value = ""
        this.mealType.value = mealType ?: mealTypeFor(LocalTime.now(clock))
        barcode.value = BarcodeStatus.Idle
        fromBarcode.value = false
    }

    fun onQueryChange(text: String) {
        query.value = text
        // A new search replaces the last barcode message.
        if (barcode.value !is BarcodeStatus.Searching) barcode.value = BarcodeStatus.Idle
    }

    fun onSelect(food: Food) = select(food, scanned = false)

    private fun select(food: Food, scanned: Boolean) {
        selected.value = food
        fromBarcode.value = scanned
        gramsText.value = formatGrams(food.servingSizeG ?: 100.0)
    }

    /** From the camera scanner or digits typed into search. */
    fun lookupBarcode(raw: String) {
        val code = Barcodes.normalize(raw) ?: run {
            barcode.value = BarcodeStatus.NotFound(raw.trim())
            return
        }
        if (barcode.value == BarcodeStatus.Searching(code)) return
        barcode.value = BarcodeStatus.Searching(code)
        viewModelScope.launch {
            barcode.value = when (val result = diary.findByBarcode(code)) {
                is BarcodeResult.Found -> {
                    select(result.food, scanned = true)
                    BarcodeStatus.Idle
                }
                BarcodeResult.NotFound -> BarcodeStatus.NotFound(code)
                BarcodeResult.Unavailable -> BarcodeStatus.Unavailable(code)
            }
        }
    }

    fun onScannerFailed() {
        barcode.value = BarcodeStatus.ScannerFailed
    }

    fun onBackToSearch() {
        selected.value = null
    }

    fun onGramsChange(text: String) {
        gramsText.value = text.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
    }

    fun onMealTypeChange(type: MealType) {
        mealType.value = type
    }

    fun save(date: LocalDate, onSaved: () -> Unit) {
        val state = uiState.value
        val food = state.selected ?: return
        val grams = state.grams ?: return
        val userId = session.currentUserId.value ?: return
        viewModelScope.launch {
            isSaving.value = true
            try {
                diary.addFood(userId, food, grams, state.mealType, date, if (state.fromBarcode) EntrySource.BARCODE else EntrySource.SEARCH)
                onSaved()
            } finally {
                isSaving.value = false
            }
        }
    }

    private fun formatGrams(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
}
