package com.example.liftfuel.data.remote

import com.example.liftfuel.data.local.entity.Equipment
import com.example.liftfuel.data.local.entity.Exercise
import com.example.liftfuel.data.local.entity.isCardio
import com.example.liftfuel.domain.workout.ExerciseNames
import com.example.liftfuel.domain.workout.ParsedEntry
import com.example.liftfuel.domain.workout.ParsedSet
import com.example.liftfuel.domain.workout.WorkoutAiParser
import com.example.liftfuel.domain.workout.WorkoutTextParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Gym notes → exercises and sets with Gemini, for any writing style ("pull ups w/ 15-20-25kg 10/8/6",
 * typos, mixed languages). The answer must follow a JSON schema whose exercise names come from the app's own
 * catalog, so every result maps to a real exercise (or "UNKNOWN", which the user then picks by hand).
 * Uses a fast Flash-Lite model first; the text is short, so an answer takes a second or two.
 */
class GeminiWorkoutParser(private val client: GeminiClient) : WorkoutAiParser {

    override suspend fun parse(text: String, exercises: List<Exercise>): List<ParsedEntry> = withContext(Dispatchers.IO) {
        val answer = client.generate(
            body = GeminiWorkoutRequest.build(text, exercises).toByteArray(),
            plainBody = GeminiWorkoutRequest.build(text, exercises, quickThinking = false).toByteArray(),
        )
        GeminiWorkoutRequest.parseAnswer(GeminiResponseParser.answerText(answer.response), exercises)
    }

    companion object {
        /** Text is easy: the fastest model first, then the photo models. */
        val MODELS = listOf("gemini-3.1-flash-lite", "gemini-3.5-flash", "gemini-flash-latest")
        const val READ_TIMEOUT_MS = 15_000
    }
}

object GeminiWorkoutRequest {

    const val UNKNOWN = "UNKNOWN"

    fun prompt(): String = """
        You read short gym notes written or dictated by people new to strength training, in Ukrainian,
        English or a mix, with typos, slang and any format. Turn the note into exercises and sets.

        Rules:
        - Use exactly one exercise name from the catalog below for each exercise. If nothing fits, use "$UNKNOWN".
          "words" is how the user called the exercise, copied from the note.
        - One entry per exercise, in the order of the note; sets in the order they were done.
        - "3x10", "3 по 10", "3 sets of 10", "3 by 10" mean 3 sets of 10 reps. "80x5" with a weight-like first
          number means 80 kg for 5 reps. "5x5 100" means 5 sets of 5 reps at 100 kg.
        - Lists are paired in order: "15, 20, 25 kg for 10, 8, 6" is 15x10, 20x8, 25x6.
          One weight with several reps values applies to all of them, and the other way round.
        - Weights are in kg; convert pounds (lb, lbs) with 0.4536 and round to 0.5 kg.
        - Bodyweight exercises: weight_kg is only the extra weight (belt, vest, dumbbell), 0 when there is none.
        - If the weight of a weighted exercise isn't given, use 0 (the app asks the user).
        - Cardio exercises (marked "cardio" in the catalog: running, walking, bike, rowing…): no sets. Put the total
          time in "minutes" (hours × 60, "25:30" = 25.5) and the distance in "distance_km" (metres ÷ 1000,
          miles × 1.609), only when the note gives them. "Treadmill" without walking means running.
        - Never invent sets or numbers that are not in the note. Ignore comments about feelings or rest.
    """.trimIndent()

    /** "- Back squat | Присідання зі штангою | barbell" — so the model knows Ukrainian names and bodyweight moves. */
    fun catalog(exercises: List<Exercise>): String = exercises.joinToString("\n") { exercise ->
        val uk = ExerciseNames.ukrainian(exercise.name)
        val equipment = if (exercise.isCardio) "cardio" else exercise.equipment.name.lowercase()
        "- ${exercise.name}" + (uk?.let { " | $it" } ?: "") + " | $equipment"
    }

    fun build(text: String, exercises: List<Exercise>, quickThinking: Boolean = true): String {
        val names = JSONArray(exercises.map { it.name } + UNKNOWN)
        val set = JSONObject()
            .put("type", "OBJECT")
            .put("properties", JSONObject().put("weight_kg", JSONObject().put("type", "NUMBER")).put("reps", JSONObject().put("type", "INTEGER")))
            .put("required", JSONArray(listOf("weight_kg", "reps")))
        val entry = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("exercise", JSONObject().put("type", "STRING").put("enum", names))
                    .put("words", JSONObject().put("type", "STRING"))
                    .put("sets", JSONObject().put("type", "ARRAY").put("items", set))
                    .put("minutes", JSONObject().put("type", "NUMBER"))
                    .put("distance_km", JSONObject().put("type", "NUMBER")),
            )
            .put("required", JSONArray(listOf("exercise", "words", "sets")))
        val schema = JSONObject()
            .put("type", "OBJECT")
            .put("properties", JSONObject().put("entries", JSONObject().put("type", "ARRAY").put("items", entry)))
            .put("required", JSONArray(listOf("entries")))

        val instructions = prompt() + "\n\nCatalog (name | Ukrainian name | equipment):\n" + catalog(exercises)
        val parts = JSONArray()
            .put(JSONObject().put("text", instructions))
            .put(JSONObject().put("text", "Gym note:\n" + text.take(2_000)))
        val config = JSONObject()
            .put("responseMimeType", "application/json")
            .put("responseSchema", schema)
        if (quickThinking) config.put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))
        return JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", config)
            .toString()
    }

    /** The model's JSON → entries; sets outside sane limits are dropped, unknown names become "pick an exercise". */
    fun parseAnswer(json: String, exercises: List<Exercise>): List<ParsedEntry> {
        val byName = exercises.associateBy { it.name.lowercase() }
        val list = JSONObject(json).optJSONArray("entries") ?: return emptyList()
        return (0 until list.length()).mapNotNull { i ->
            val o = list.optJSONObject(i) ?: return@mapNotNull null
            val exercise = byName[o.optString("exercise").trim().lowercase()]
            val words = o.optString("words").trim().ifEmpty { exercise?.name.orEmpty() }
            val minutes = o.optDouble("minutes").takeIf { it.isFinite() && it > 0.0 && it <= WorkoutTextParser.MAX_CARDIO_MINUTES }
            val km = o.optDouble("distance_km").takeIf { it.isFinite() && it > 0.0 && it <= WorkoutTextParser.MAX_DISTANCE_KM }
            if (exercise?.isCardio == true || (exercise == null && (minutes != null || km != null))) {
                val bout = if (minutes != null || km != null) {
                    listOf(ParsedSet.cardio(minutes?.let { (it * 10).roundToInt() / 10.0 }, km?.let { (it * 100).roundToInt() / 100.0 }))
                } else {
                    emptyList()
                }
                return@mapNotNull ParsedEntry(words = words, exercise = exercise, sets = bout)
            }
            val setsJson = o.optJSONArray("sets") ?: JSONArray()
            val sets = (0 until setsJson.length()).mapNotNull { j ->
                val s = setsJson.optJSONObject(j) ?: return@mapNotNull null
                val weight = s.optDouble("weight_kg").let { if (it.isFinite()) (it * 4).roundToInt() / 4.0 else 0.0 }
                val reps = s.optDouble("reps").let { if (it.isFinite()) it.roundToInt() else 0 }
                ParsedSet(weight, reps).takeIf {
                    it.reps in 1..WorkoutTextParser.MAX_REPS && it.weightKg in 0.0..WorkoutTextParser.MAX_WEIGHT_KG
                }
            }.take(WorkoutTextParser.MAX_SETS)
            if (exercise == null && sets.isEmpty()) return@mapNotNull null
            ParsedEntry(
                words = words,
                exercise = exercise,
                sets = sets,
                weightMissing = exercise != null && exercise.equipment != Equipment.BODYWEIGHT && sets.any { it.weightKg == 0.0 },
            )
        }
    }
}
