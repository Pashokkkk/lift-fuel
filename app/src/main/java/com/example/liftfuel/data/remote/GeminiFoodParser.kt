package com.example.liftfuel.data.remote

import com.example.liftfuel.data.local.entity.Food
import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.local.model.Nutrition
import com.example.liftfuel.domain.food.FoodAiParser
import com.example.liftfuel.domain.food.FoodEstimate
import com.example.liftfuel.domain.food.FoodNames
import com.example.liftfuel.domain.food.RecognisedFood
import com.example.liftfuel.domain.food.RecognisedMeal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * A meal note → foods and portions with Gemini, for any wording. The answer must pick foods from the app's
 * own food table (exact names in a JSON schema), so their calories come from the table; only dishes the
 * table doesn't have ("OTHER") get the AI's estimate, which the app marks as an estimate.
 */
class GeminiFoodParser(
    private val client: GeminiClient,
    /** "uk" or "en": the language for names of estimated dishes. */
    private val language: () -> String,
) : FoodAiParser {

    override suspend fun parse(text: String, foods: List<Food>): RecognisedMeal = withContext(Dispatchers.IO) {
        val lang = language()
        val answer = client.generate(
            body = GeminiFoodRequest.build(text, foods, lang).toByteArray(),
            plainBody = GeminiFoodRequest.build(text, foods, lang, quickThinking = false).toByteArray(),
        )
        GeminiFoodRequest.parseAnswer(GeminiResponseParser.answerText(answer.response), foods)
    }

    companion object {
        /** The note is short but the food list is long: a bit more time than for workouts. */
        const val READ_TIMEOUT_MS = 20_000
    }
}

object GeminiFoodRequest {

    const val OTHER = "OTHER"
    private const val NO_MEAL = "NONE"

    /** Keeps the request small even after many barcode scans: built-in foods first, then the rest. */
    private const val MAX_FOODS = 400

    fun prompt(language: String): String {
        val lang = if (language == "uk") "Ukrainian" else "English"
        return """
            You read what a person ate, typed or dictated in Ukrainian, English or a mix, in any style.
            Turn it into separate foods with portions, in the order they were mentioned.

            Rules:
            - For each food pick the catalog food with the same meaning and copy its name exactly into "food".
              Prefer the catalog even for a close match (e.g. "курятина" → chicken breast, "картопля пюре" → potatoes).
            - Only when no catalog food is close (a different dish), use "$OTHER": put a short name in $lang into "name"
              and estimate kcal, protein_g, carbs_g and fat_g for the whole portion from typical recipes.
            - "words" is how the person called the food, copied from the note.
            - "grams" is the portion in grams: use the amount that was said (ml count as grams for drinks);
              pieces, slices, cups and spoons use the catalog serving size; with no amount use one catalog serving
              or a typical home portion.
            - "meal" is BREAKFAST, LUNCH, DINNER or SNACK when the note says which meal it was, otherwise $NO_MEAL.
            - Never add foods that were not mentioned.
        """.trimIndent()
    }

    /** "- Buckwheat, cooked | Гречка, варена | 92 kcal/100 g | serving 150 g" */
    fun catalog(foods: List<Food>): String = foods.joinToString("\n") { food ->
        val uk = FoodNames.ukrainian(food.name)
        val serving = food.servingSizeG?.let { g ->
            " | serving ${g.roundToInt()} g" + (food.servingLabel?.let { " ($it)" } ?: "")
        }.orEmpty()
        "- ${food.name}" + (uk?.let { " | $it" } ?: "") + " | ${food.kcalPer100g.roundToInt()} kcal/100 g$serving"
    }

    /** Built-in foods in their usual order, then barcode and other foods, at most [MAX_FOODS]. */
    fun catalogFoods(foods: List<Food>): List<Food> =
        foods.sortedBy { FoodNames.rank(it.name) }.distinctBy { it.name.lowercase() }.take(MAX_FOODS)

    fun build(text: String, foods: List<Food>, language: String, quickThinking: Boolean = true): String {
        val catalogFoods = catalogFoods(foods)
        val number = { JSONObject().put("type", "NUMBER") }
        val item = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("food", JSONObject().put("type", "STRING").put("enum", JSONArray(catalogFoods.map { it.name } + OTHER)))
                    .put("words", JSONObject().put("type", "STRING"))
                    .put("grams", number())
                    .put("name", JSONObject().put("type", "STRING"))
                    .put("kcal", number())
                    .put("protein_g", number())
                    .put("carbs_g", number())
                    .put("fat_g", number()),
            )
            .put("required", JSONArray(listOf("food", "words", "grams")))
        val meals = JSONArray(MealType.entries.map { it.name } + NO_MEAL)
        val schema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("items", JSONObject().put("type", "ARRAY").put("items", item))
                    .put("meal", JSONObject().put("type", "STRING").put("enum", meals)),
            )
            .put("required", JSONArray(listOf("items", "meal")))

        val instructions = prompt(language) + "\n\nCatalog (name | Ukrainian name | calories | serving):\n" + catalog(catalogFoods)
        val parts = JSONArray()
            .put(JSONObject().put("text", instructions))
            .put(JSONObject().put("text", "What I ate:\n" + text.take(2_000)))
        val config = JSONObject().put("responseMimeType", "application/json").put("responseSchema", schema)
        if (quickThinking) config.put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))
        return JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", config)
            .toString()
    }

    /** The model's JSON → recognised foods. Impossible portions or estimates leave the item unrecognised. */
    fun parseAnswer(json: String, foods: List<Food>): RecognisedMeal {
        val byName = foods.associateBy { it.name.lowercase() }
        val root = JSONObject(json)
        val list = root.optJSONArray("items") ?: JSONArray()
        val items = (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val words = o.optString("words").trim()
            val grams = o.optDouble("grams").takeIf { it.isFinite() && it > 0 && it <= 3000 }?.let { (it * 10).roundToInt() / 10.0 }
            val food = byName[o.optString("food").trim().lowercase()]
            when {
                food != null -> RecognisedFood(words.ifEmpty { food.name }, food, grams ?: food.servingSizeG ?: 100.0)
                grams != null && o.optString("food").trim() == OTHER -> {
                    val estimate = estimate(o, grams)
                    RecognisedFood(words.ifEmpty { estimate?.name.orEmpty() }, null, grams, estimate)
                }
                words.isNotEmpty() -> RecognisedFood(words, null, grams)
                else -> null
            }
        }
        val meal = runCatching { MealType.valueOf(root.optString("meal").trim().uppercase()) }.getOrNull()
        return RecognisedMeal(items, meal)
    }

    private fun estimate(o: JSONObject, grams: Double): FoodEstimate? {
        val name = o.optString("name").trim().takeIf { it.isNotEmpty() } ?: return null
        val kcal = o.optDouble("kcal").takeIf { it.isFinite() && it >= 0 && it <= grams * 9.5 } ?: return null
        fun macro(key: String) = o.optDouble(key).takeIf { it.isFinite() && it >= 0 && it <= grams } ?: 0.0
        return FoodEstimate(
            name = name.take(60),
            nutrition = Nutrition(kcal = kcal, proteinG = macro("protein_g"), carbsG = macro("carbs_g"), fatG = macro("fat_g"), fiberG = 0.0),
        )
    }
}
