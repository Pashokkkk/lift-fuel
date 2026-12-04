package com.example.liftfuel.ui.today

import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.seed.FoodSeed
import com.example.liftfuel.domain.food.FoodMatcher
import com.example.liftfuel.domain.food.FoodEstimate
import com.example.liftfuel.domain.food.FoodPhraseParser
import com.example.liftfuel.domain.food.RecognisedFood
import com.example.liftfuel.domain.food.RecognisedMeal
import com.example.liftfuel.domain.food.toRecognisedMeal
import com.example.liftfuel.data.local.model.Nutrition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class LogFoodUiStateTest {

    private val parser = FoodPhraseParser(FoodMatcher(FoodSeed.foods(Instant.EPOCH)))
    private val day = LocalDate.of(2026, 12, 4)

    private fun state(
        text: String,
        edits: Map<String, FoodItemEdit> = emptyMap(),
        chosen: MealType? = null,
        loaded: Boolean = true,
    ) = buildLogFoodUiState(
        date = day,
        text = text,
        recognised = if (loaded) parser.parse(text).toRecognisedMeal() else null,
        edits = edits,
        chosenMealType = chosen,
        defaultMealType = MealType.DINNER,
        isSaving = false,
    )

    @Test
    fun `recognised foods, totals and the meal named in the text`() {
        val s = state("200 г курячої грудки і 150 г рису на обід")
        assertEquals(2, s.readyItems.size)
        assertEquals(MealType.LUNCH, s.mealType)
        assertTrue(s.mealFromText)
        // 200 g chicken (165 kcal/100 g) + 150 g rice (130 kcal/100 g).
        assertEquals(330.0 + 195.0, s.totals.kcal, 0.5)
        assertTrue(s.canSave)
    }

    @Test
    fun `edits change the portion or remove a food, and the user's meal choice wins`() {
        val first = state("200 г курячої грудки і 150 г рису")
        val chickenKey = first.items[0].key
        val riceKey = first.items[1].key
        val edited = state("200 г курячої грудки і 150 г рису", edits = mapOf(chickenKey to FoodItemEdit(grams = 100.0), riceKey to FoodItemEdit(removed = true)), chosen = MealType.SNACK)
        assertEquals(1, edited.items.size)
        assertEquals(100.0, edited.items.single().grams!!, 0.0)
        assertEquals(165.0, edited.totals.kcal, 0.5)
        assertEquals(MealType.SNACK, edited.mealType)
        assertFalse(edited.mealFromText)
    }

    @Test
    fun `unknown words can't be saved and nothing typed means nothing to save`() {
        val s = state("щось незрозуміле")
        assertEquals(1, s.unmatchedCount)
        assertFalse(s.canSave)
        assertEquals(MealType.DINNER, s.mealType)
        assertFalse(state("").canSave)
        assertTrue(state("банан", loaded = false).isLoading)
    }

    @Test
    fun `AI result with a catalog food and an estimated dish`() {
        val foods = FoodSeed.foods(Instant.EPOCH)
        val buckwheat = foods.first { it.name == "Buckwheat, cooked" }
        val meal = RecognisedMeal(
            items = listOf(
                RecognisedFood("тарілка гречки", buckwheat, 250.0),
                RecognisedFood("дві котлети по-київськи", null, 200.0, FoodEstimate("Котлета по-київськи", Nutrition(500.0, 30.0, 20.0, 34.0, 0.0))),
                RecognisedFood("щось", null, null),
            ),
            mealType = MealType.DINNER,
        )
        fun build(edits: Map<String, FoodItemEdit> = emptyMap()) = buildLogFoodUiState(
            date = day, text = "тарілка гречки і дві котлети по-київськи", recognised = meal, edits = edits,
            chosenMealType = null, defaultMealType = MealType.LUNCH, isSaving = false,
            byAi = true, aiAvailable = true,
        )
        val s = build()
        assertEquals(FoodRecognisedBy.AI, s.recognisedBy)
        assertFalse(s.canAskAi) // already recognised by the AI
        assertEquals(2, s.readyItems.size)
        assertTrue(s.items[1].isEstimate)
        assertEquals(1, s.unmatchedCount)
        assertEquals(MealType.DINNER, s.mealType)
        assertEquals(92 * 2.5 + 500.0, s.totals.kcal, 0.5)
        // A smaller portion of the estimated dish scales its calories.
        val half = build(mapOf(s.items[1].key to FoodItemEdit(grams = 100.0)))
        assertEquals(250.0, half.items[1].nutrition!!.kcal, 0.01)
    }

    @Test
    fun `offline result offers the AI and says when the AI failed`() {
        val offline = buildLogFoodUiState(
            date = day, text = "гречка", recognised = parser.parse("гречка").toRecognisedMeal(), edits = emptyMap(),
            chosenMealType = null, defaultMealType = MealType.LUNCH, isSaving = false, aiAvailable = true,
        )
        assertEquals(FoodRecognisedBy.OFFLINE, offline.recognisedBy)
        assertTrue(offline.canAskAi)
        val failed = buildLogFoodUiState(
            date = day, text = "гречка", recognised = parser.parse("гречка").toRecognisedMeal(), edits = emptyMap(),
            chosenMealType = null, defaultMealType = MealType.LUNCH, isSaving = false, aiAvailable = true, aiFailed = true,
        )
        assertEquals(FoodRecognisedBy.OFFLINE_AI_FAILED, failed.recognisedBy)
        val busy = failed.copy(isRecognising = true)
        assertFalse(busy.canSave)
        assertFalse(busy.canAskAi)
    }
}
