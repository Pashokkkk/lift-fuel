package com.example.liftfuel.domain.food

import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.model.Nutrition

/** A dish that isn't in the food table, with the AI's estimate for the whole portion. */
data class FoodEstimate(val name: String, val nutrition: Nutrition)

/**
 * One food recognised from a meal note, by the offline parser or the AI: a catalog [food] with a portion,
 * or an AI [estimate] for something the catalog doesn't have, or neither (not recognised).
 */
data class RecognisedFood(
    val words: String,
    val food: Food?,
    val grams: Double?,
    val estimate: FoodEstimate? = null,
)

data class RecognisedMeal(val items: List<RecognisedFood>, val mealType: MealType?)

/**
 * Understands a meal note with an AI model, for any wording ("тарілка гречки і пару котлет"), and estimates
 * dishes the food table doesn't have. May throw when the model can't be reached; the app then uses
 * the offline [FoodPhraseParser].
 */
interface FoodAiParser {
    suspend fun parse(text: String, foods: List<Food>): RecognisedMeal
}

/** The offline parser's result in the same shape as the AI's. */
fun FoodParseResult.toRecognisedMeal(): RecognisedMeal =
    RecognisedMeal(items.map { RecognisedFood(it.words, it.food, it.grams) }, mealType)
