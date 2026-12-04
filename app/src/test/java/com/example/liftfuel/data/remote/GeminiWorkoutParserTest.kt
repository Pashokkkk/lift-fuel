package com.example.liftfuel.data.remote

import com.example.liftfuel.data.seed.TestCatalog
import com.example.liftfuel.domain.photo.AnalyzerUnavailableException
import com.example.liftfuel.domain.workout.ParsedSet
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class GeminiWorkoutParserTest {

    private val exercises = TestCatalog.exercises

    private fun geminiAnswer(json: String): String {
        val parts = JSONArray()
            .put(JSONObject().put("text", "Thinking about sets…").put("thought", true))
            .put(JSONObject().put("text", json))
        return JSONObject()
            .put("candidates", JSONArray().put(JSONObject().put("content", JSONObject().put("role", "model").put("parts", parts))))
            .put("modelVersion", "gemini-3.1-flash-lite")
            .toString()
    }

    private val pullUpsAnswer = """
        {"entries":[
          {"exercise":"Pull-up","words":"pull ups with weight","sets":[
            {"weight_kg":15,"reps":10},{"weight_kg":20,"reps":8},{"weight_kg":25,"reps":6}]},
          {"exercise":"UNKNOWN","words":"farmer walk","sets":[{"weight_kg":30,"reps":1}]},
          {"exercise":"barbell bench press","words":"жим","sets":[{"weight_kg":0,"reps":8},{"weight_kg":60,"reps":0},{"weight_kg":900,"reps":5}]},
          {"exercise":"UNKNOWN","words":"stretching","sets":[]}
        ]}
    """.trimIndent()

    @Test
    fun `request lists the catalog as the only allowed names and sends the note`() {
        val request = JSONObject(GeminiWorkoutRequest.build("підтягування 3 по 10", exercises))
        val parts = request.optJSONArray("contents")!!.optJSONObject(0)!!.optJSONArray("parts")!!
        val instructions = parts.optJSONObject(0)!!.optString("text")
        assertTrue(instructions.contains("- Pull-up | Підтягування | bodyweight"))
        assertTrue(parts.optJSONObject(1)!!.optString("text").endsWith("підтягування 3 по 10"))
        val config = request.optJSONObject("generationConfig")!!
        assertEquals("application/json", config.optString("responseMimeType"))
        assertEquals("low", config.optJSONObject("thinkingConfig")!!.optString("thinkingLevel"))
        val names = config.optJSONObject("responseSchema")!!.optJSONObject("properties")!!.optJSONObject("entries")!!
            .optJSONObject("items")!!.optJSONObject("properties")!!.optJSONObject("exercise")!!.optJSONArray("enum")!!
        assertEquals(exercises.size + 1, names.length())
        assertEquals(GeminiWorkoutRequest.UNKNOWN, names.optString(names.length() - 1))
        assertNull(JSONObject(GeminiWorkoutRequest.build("x", exercises, quickThinking = false)).optJSONObject("generationConfig")!!.optJSONObject("thinkingConfig"))
    }

    @Test
    fun `answer maps to catalog exercises and drops impossible sets`() {
        val entries = GeminiWorkoutRequest.parseAnswer(pullUpsAnswer, exercises)
        assertEquals(3, entries.size) // "stretching" had no exercise and no sets

        val pullUps = entries[0]
        assertEquals("Pull-up", pullUps.exercise?.name)
        assertEquals(listOf(ParsedSet(15.0, 10), ParsedSet(20.0, 8), ParsedSet(25.0, 6)), pullUps.sets)
        assertFalse(pullUps.weightMissing)

        val unknown = entries[1]
        assertNull(unknown.exercise)
        assertEquals("farmer walk", unknown.words)

        val bench = entries[2] // name matched without case; 0 reps and 900 kg dropped
        assertEquals("Barbell bench press", bench.exercise?.name)
        assertEquals(listOf(ParsedSet(0.0, 8)), bench.sets)
        assertTrue(bench.weightMissing)
    }

    @Test
    fun `whole call through a local fake Gemini`() = runBlocking<Unit> {
        FakeGemini { model, body ->
            if (model == "fast-model" && body.contains("Gym note")) Reply(200, geminiAnswer(pullUpsAnswer)) else null
        }.use { server ->
            val parser = GeminiWorkoutParser(GeminiClient("test", "fast-model", emptyList(), server.baseUrl))
            val entries = parser.parse("pull ups with weight 3 sets by 15,20,25 kg 10,8,6 reps", exercises)
            assertEquals("Pull-up", entries.first().exercise?.name)
            assertEquals(3, entries.first().sets.size)
        }
    }

    @Test
    fun `no server means an error the app answers with the offline parser`() = runBlocking<Unit> {
        val parser = GeminiWorkoutParser(GeminiClient("test", "fast-model", emptyList(), "http://127.0.0.1:1/v1beta"))
        try {
            parser.parse("присід 80 на 5", exercises)
            fail("expected AnalyzerUnavailableException")
        } catch (e: AnalyzerUnavailableException) {
            assertEquals("no internet connection (ConnectException)", e.message)
        }
    }

    @Test
    fun `cardio comes back as minutes and distance`() {
        val instructions = JSONObject(GeminiWorkoutRequest.build("40 minutes running", exercises))
            .optJSONArray("contents")!!.optJSONObject(0)!!.optJSONArray("parts")!!.optJSONObject(0)!!.optString("text")
        assertTrue(instructions.contains("- Running | Біг | cardio"))
        val answer = """
            {"entries":[
              {"exercise":"Running","words":"40 minutes running","sets":[],"minutes":40},
              {"exercise":"Rowing machine","words":"гребля","sets":[{"weight_kg":0,"reps":10}],"minutes":9.54,"distance_km":2},
              {"exercise":"UNKNOWN","words":"йога","sets":[],"minutes":30},
              {"exercise":"Swimming","words":"плавання","sets":[],"minutes":-5},
              {"exercise":"Back squat","words":"присід","sets":[{"weight_kg":80,"reps":5}],"minutes":3}
            ]}
        """.trimIndent()
        val entries = GeminiWorkoutRequest.parseAnswer(answer, exercises)
        assertEquals(listOf("Running", "Rowing machine", null, "Swimming", "Back squat"), entries.map { it.exercise?.name })
        assertEquals(listOf(ParsedSet.cardio(40.0, null)), entries[0].sets)
        assertEquals(listOf(ParsedSet.cardio(9.5, 2.0)), entries[1].sets) // sets of a cardio exercise are ignored
        assertEquals(listOf(ParsedSet.cardio(30.0, null)), entries[2].sets)
        assertTrue(entries[3].sets.isEmpty()) // impossible time dropped: the card asks for it
        assertEquals(listOf(ParsedSet(80.0, 5)), entries[4].sets) // minutes on a strength exercise are ignored
        assertFalse(entries.any { it.weightMissing })
    }
}
