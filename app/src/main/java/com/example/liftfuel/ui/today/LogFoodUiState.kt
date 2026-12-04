package com.example.liftfuel.ui.today

import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.entity.nutritionFor
import com.example.liftfuel.data.local.model.Nutrition
import com.example.liftfuel.domain.food.RecognisedMeal
import java.time.LocalDate

/** A change the user made to one recognised food: another portion, or removed. */
data class FoodItemEdit(val grams: Double? = null, val removed: Boolean = false)

/** Who turned the note into foods; shown under the list so the user knows how much to double-check. */
enum class FoodRecognisedBy { AI, OFFLINE, OFFLINE_AI_FAILED }

/**
 * One recognised food: a catalog [food], or a dish the AI estimated ([estimateName]),
 * or neither when the words didn't match anything.
 */
data class LogFoodItemUi(
    /** Stable while the text doesn't change ("ai:2:банан"), so edits stay on the right food. */
    val key: String,
    val words: String,
    val food: Food?,
    val grams: Double?,
    val nutrition: Nutrition?,
    val estimateName: String? = null,
) {
    val isEstimate: Boolean get() = estimateName != null
    val ready: Boolean get() = (food != null || estimateName != null) && grams != null && grams > 0 && nutrition != null
}

/** "Log food by voice" sheet: what was said or typed, and the foods recognised from it. */
data class LogFoodUiState(
    val date: LocalDate,
    val text: String = "",
    val items: List<LogFoodItemUi> = emptyList(),
    val mealType: MealType = MealType.LUNCH,
    /** The meal was named in the text ("на сніданок"); the pills still let the user change it. */
    val mealFromText: Boolean = false,
    /** The food list is still loading (first second after opening). */
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    /** A Gemini key is set: the note can be recognised by the AI. */
    val aiAvailable: Boolean = false,
    /** Waiting for the AI (a few seconds); the offline result is shown meanwhile. */
    val isRecognising: Boolean = false,
    val recognisedBy: FoodRecognisedBy? = null,
) {
    val readyItems: List<LogFoodItemUi> get() = items.filter { it.ready }
    val unmatchedCount: Int get() = items.count { it.food == null && it.estimateName == null }
    val totals: Nutrition get() = readyItems.mapNotNull { it.nutrition }.fold(Nutrition(0.0, 0.0, 0.0, 0.0, 0.0)) { a, b -> a + b }
    val canSave: Boolean get() = readyItems.isNotEmpty() && !isSaving && !isRecognising

    /** "Recognise with AI" makes sense: there is text the AI hasn't seen yet. */
    val canAskAi: Boolean get() = aiAvailable && text.isNotBlank() && !isRecognising && recognisedBy != FoodRecognisedBy.AI
}

/**
 * [recognised] is the AI's result for exactly this [text] when [byAi], otherwise the offline parser's;
 * null while the food list is loading. [aiFailed]: the AI was asked about this text and didn't answer.
 */
fun buildLogFoodUiState(
    date: LocalDate,
    text: String,
    recognised: RecognisedMeal?,
    edits: Map<String, FoodItemEdit>,
    chosenMealType: MealType?,
    defaultMealType: MealType,
    isSaving: Boolean,
    byAi: Boolean = false,
    aiFailed: Boolean = false,
    aiAvailable: Boolean = false,
    isRecognising: Boolean = false,
): LogFoodUiState {
    val prefix = if (byAi) "ai" else "local"
    val items = recognised?.items.orEmpty().mapIndexedNotNull { index, item ->
        val key = "$prefix:$index:${item.words}"
        val edit = edits[key]
        if (edit?.removed == true) return@mapIndexedNotNull null
        val grams = edit?.grams ?: item.grams
        val estimate = item.estimate
        val nutrition = when {
            grams == null -> null
            item.food != null -> item.food.nutritionFor(grams)
            // An estimate is for the AI's portion; a new portion scales it.
            estimate != null && item.grams != null && item.grams > 0 -> estimate.nutrition.scaled(grams / item.grams)
            else -> null
        }
        LogFoodItemUi(
            key = key,
            words = item.words,
            food = item.food,
            grams = grams,
            nutrition = nutrition,
            estimateName = estimate?.name,
        )
    }
    return LogFoodUiState(
        date = date,
        text = text,
        items = items,
        mealType = chosenMealType ?: recognised?.mealType ?: defaultMealType,
        mealFromText = chosenMealType == null && recognised?.mealType != null,
        isLoading = recognised == null && text.isNotBlank(),
        isSaving = isSaving,
        aiAvailable = aiAvailable,
        isRecognising = isRecognising,
        recognisedBy = when {
            text.isBlank() || recognised == null -> null
            byAi -> FoodRecognisedBy.AI
            aiFailed -> FoodRecognisedBy.OFFLINE_AI_FAILED
            else -> FoodRecognisedBy.OFFLINE
        },
    )
}

private fun Nutrition.scaled(factor: Double) =
    Nutrition(kcal * factor, proteinG * factor, carbsG * factor, fatG * factor, fiberG * factor)
