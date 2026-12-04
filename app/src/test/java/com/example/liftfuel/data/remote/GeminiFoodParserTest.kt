package com.example.liftfuel.data.remote

import com.example.liftfuel.data.local.entity.MealType
import com.example.liftfuel.data.seed.FoodSeed
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class GeminiFoodParserTest {

    private val foods = FoodSeed.foods(Instant.EPOCH)

    private val answer = """
        {"items":[
          {"food":"Buckwheat, cooked","words":"тарілка гречки","grams":250},
          {"food":"OTHER","words":"дві котлети по-київськи","grams":200,"name":"Котлета по-київськи","kcal":500,"protein_g":30,"carbs_g":20,"fat_g":34},
          {"food":"Kefir 2.5%","words":"кефір"},
          {"food":"OTHER","words":"щось дивне","grams":100,"name":"Дивне","kcal":5000},
          {"food":"OTHER","words":"","grams":0}
        ],"meal":"DINNER"}
    """.trimIndent()

    @Test
    fun `request offers the food table with Ukrainian names, calories and servings`() {
        val request = JSONObject(GeminiFoodRequest.build("гречка з котлетою", foods, "uk"))
        val parts = request.optJSONArray("contents")!!.optJSONObject(0)!!.optJSONArray("parts")!!
        val instructions = parts.optJSONObject(0)!!.optString("text")
        assertTrue(instructions.contains("- Buckwheat, cooked | Гречка, варена | 92 kcal/100 g | serving 150 g"))
        assertTrue(instructions.contains("- Egg, whole, boiled | Яйце варене | 155 kcal/100 g | serving 50 g (1 large egg)"))
        assertTrue(instructions.contains("in Ukrainian"))
        assertTrue(parts.optJSONObject(1)!!.optString("text").endsWith("гречка з котлетою"))
        val props = request.optJSONObject("generationConfig")!!.optJSONObject("responseSchema")!!.optJSONObject("properties")!!
        val names = props.optJSONObject("items")!!.optJSONObject("items")!!.optJSONObject("properties")!!.optJSONObject("food")!!.optJSONArray("enum")!!
        assertEquals(foods.size + 1, names.length())
        assertEquals("Chicken breast, cooked", names.optString(0)) // built-in order, everyday foods first
        assertEquals(GeminiFoodRequest.OTHER, names.optString(names.length() - 1))
    }

    @Test
    fun `answer keeps catalog foods, estimates other dishes and drops impossible ones`() {
        val meal = GeminiFoodRequest.parseAnswer(answer, foods)
        assertEquals(MealType.DINNER, meal.mealType)
        assertEquals(4, meal.items.size) // the empty last item is dropped

        assertEquals("Buckwheat, cooked", meal.items[0].food?.name)
        assertEquals(250.0, meal.items[0].grams!!, 0.0)

        val kyiv = meal.items[1]
        assertNull(kyiv.food)
        assertEquals("Котлета по-київськи", kyiv.estimate?.name)
        assertEquals(500.0, kyiv.estimate!!.nutrition.kcal, 0.0)

        // No grams from the AI: one serving of the catalog food.
        assertEquals(250.0, meal.items[2].grams!!, 0.0)

        // 5000 kcal in 100 g is impossible: kept as "not recognised" so the user sees it.
        assertNull(meal.items[3].food)
        assertNull(meal.items[3].estimate)
    }

    private fun geminiAnswer(json: String): String = JSONObject()
        .put(
            "candidates",
            JSONArray().put(JSONObject().put("content", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", json))))),
        )
        .toString()

    @Test
    fun `whole call through a local fake Gemini`() = runBlocking<Unit> {
        FakeGemini { model, body ->
            if (model == "fast-model" && body.contains("What I ate")) Reply(200, geminiAnswer(answer)) else null
        }.use { server ->
            val parser = GeminiFoodParser(GeminiClient("test", "fast-model", emptyList(), server.baseUrl), language = { "uk" })
            val meal = parser.parse("тарілка гречки і дві котлети по-київськи, кефір", foods)
            assertEquals("Buckwheat, cooked", meal.items.first().food?.name)
            assertEquals(MealType.DINNER, meal.mealType)
        }
    }
}
