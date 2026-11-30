package com.example.liftfuel.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.nutritionFor
import com.example.liftfuel.data.local.model.Nutrition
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

data class AddFoodUiState(
    val query: String = "",
    /** Recent foods while the query is empty, search results otherwise. */
    val results: List<Food> = emptyList(),
    val selected: Food? = null,
    val gramsText: String = "",
    val mealType: MealType = MealType.SNACK,
    val isSaving: Boolean = false,
) {
    val grams: Double? get() = gramsText.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= 5000 }
    val preview: Nutrition? get() = selected?.let { food -> grams?.let { food.nutritionFor(it) } }
    val canSave: Boolean get() = selected != null && grams != null && !isSaving
}

/** "Add food" sheet: search the food table, pick a portion and a meal, save. */
class AddFoodViewModel(
    private val diary: DiaryRepository,
    private val clock: Clock,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val selected = MutableStateFlow<Food?>(null)
    private val gramsText = MutableStateFlow("")
    private val mealType = MutableStateFlow(mealTypeFor(LocalTime.now(clock)))
    private val isSaving = MutableStateFlow(false)

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    private val results = query.debounce(150).flatMapLatest { text ->
        if (text.isBlank()) diary.observeRecentFoods() else diary.searchFoods(text)
    }

    private val form = combine(selected, gramsText, mealType, isSaving) { food, grams, meal, saving ->
        AddFoodUiState(selected = food, gramsText = grams, mealType = meal, isSaving = saving)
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
    }

    fun onQueryChange(text: String) {
        query.value = text
    }

    fun onSelect(food: Food) {
        selected.value = food
        gramsText.value = formatGrams(food.servingSizeG ?: 100.0)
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
        viewModelScope.launch {
            isSaving.value = true
            try {
                diary.addFood(food, grams, state.mealType, date)
                onSaved()
            } finally {
                isSaving.value = false
            }
        }
    }

    private fun formatGrams(value: Double): String =
        if (value % 1.0 == 0.0) value.toInt().toString() else value.toString()
}
