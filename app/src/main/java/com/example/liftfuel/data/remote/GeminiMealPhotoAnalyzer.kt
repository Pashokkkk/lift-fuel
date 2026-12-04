package com.example.liftfuel.data.remote

import com.example.liftfuel.data.local.entity.Confidence
import com.example.liftfuel.domain.photo.AnalyzerRejectedException
import com.example.liftfuel.domain.photo.AnalyzerUnavailableException
import com.example.liftfuel.domain.photo.DetectedFood
import com.example.liftfuel.domain.photo.MealPhotoAnalyzer
import com.example.liftfuel.domain.photo.PhotoResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URI
import java.net.UnknownHostException
import java.util.Base64

/**
 * Meal photo → foods with Gemini (REST `generateContent`, the photo sent inline, the answer
 * forced into a JSON schema). The key comes from local.properties (GEMINI_API_KEY), which is
 * not committed to git. For a published app the key would go behind Firebase AI Logic +
 * App Check instead of living in the APK.
 */
class GeminiMealPhotoAnalyzer(
    private val apiKey: String,
    /** Main model, from GEMINI_MODEL in local.properties (default gemini-3.5-flash). */
    private val model: String,
    /** Tried in order when the main model is overloaded (503), out of quota (429) or not found (404). */
    private val fallbackModels: List<String> = FALLBACK_MODELS,
    private val baseUrl: String = "https://generativelanguage.googleapis.com/v1beta",
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
) : MealPhotoAnalyzer {

    override suspend fun analyze(jpeg: ByteArray, language: String): PhotoResult = withContext(Dispatchers.IO) {
        val image = Base64.getEncoder().encodeToString(jpeg)
        val body = GeminiRequest.build(image, language).toByteArray()
        val plainBody = GeminiRequest.build(image, language, quickThinking = false).toByteArray()
        val models = (listOf(model) + fallbackModels).distinct()
        var firstProblem: String? = null
        for (candidate in models) {
            try {
                return@withContext request(candidate, body, plainBody)
            } catch (e: ModelUnavailableException) {
                if (firstProblem == null) firstProblem = e.message
            }
        }
        val alsoTried = models.drop(1)
        throw AnalyzerUnavailableException(
            if (alsoTried.isEmpty()) firstProblem.orEmpty() else "$firstProblem (also tried ${alsoTried.joinToString()})",
        )
    }

    /**
     * One model, one attempt. No connection at all → AnalyzerUnavailableException (other models won't help);
     * busy, slow, out of quota or unknown model → ModelUnavailableException (the next model may answer).
     */
    private fun request(model: String, body: ByteArray, plainBody: ByteArray?): PhotoResult {
        val connection = try {
            URI("$baseUrl/models/$model:generateContent").toURL().openConnection() as HttpURLConnection
        } catch (e: IOException) {
            throw AnalyzerUnavailableException(networkErrorMessage(e), e)
        }
        try {
            connection.requestMethod = "POST"
            connection.doOutput = true
            connection.connectTimeout = CONNECT_TIMEOUT_MS
            connection.readTimeout = readTimeoutMs
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("x-goog-api-key", apiKey)
            connection.connect()
            val (code, text) = try {
                connection.outputStream.use { it.write(body) }
                val code = connection.responseCode
                val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                    ?.bufferedReader()?.use { it.readText() }.orEmpty()
                code to text
            } catch (e: SocketTimeoutException) {
                // Connected, but the model is too slow right now.
                throw ModelUnavailableException("Gemini did not answer in time")
            }
            val reason = GeminiResponseParser.errorMessage(text)
            return when {
                code in 200..299 -> GeminiResponseParser.parse(text, fallbackModel = model)
                // A model that doesn't know thinkingLevel: ask again without it.
                code == 400 && plainBody != null && reason?.contains("thinking", ignoreCase = true) == true ->
                    request(model, plainBody, null)
                // Busy, out of quota or no such model: the next model may still answer.
                code == 429 || code == 404 || code >= 500 -> throw ModelUnavailableException(httpErrorMessage(code, text))
                // Bad key, blocked region, bad request: the same for every model.
                else -> throw AnalyzerRejectedException(reason ?: "Gemini HTTP $code")
            }
        } catch (e: IOException) {
            if (e is AnalyzerUnavailableException) throw e
            throw AnalyzerUnavailableException(networkErrorMessage(e), e)
        } finally {
            connection.disconnect()
        }
    }

    private class ModelUnavailableException(message: String) : Exception(message)

    companion object {
        /**
         * Tried after the main model (default gemini-3.5-flash, set in app/build.gradle.kts):
         * a free-tier Flash-Lite, then whatever the newest Flash is.
         */
        val FALLBACK_MODELS = listOf("gemini-3.5-flash", "gemini-3.1-flash-lite", "gemini-flash-latest")
        const val CONNECT_TIMEOUT_MS = 15_000
        /** Per model; with quick thinking a plate usually takes a few seconds. */
        const val READ_TIMEOUT_MS = 40_000
    }
}

/** What went wrong, shown under "Details" in the photo sheet (technical, so in English). */
fun networkErrorMessage(e: IOException): String = when (e) {
    is UnknownHostException, is ConnectException, is NoRouteToHostException ->
        "no internet connection (${e.javaClass.simpleName})"
    is SocketTimeoutException -> "connection timed out (SocketTimeoutException)"
    else -> "${e.javaClass.simpleName}: ${e.message ?: "network error"}"
}

/** 429 = free quota used up or too many requests; 5xx = Gemini is busy. */
fun httpErrorMessage(code: Int, response: String): String {
    val reason = GeminiResponseParser.errorMessage(response)?.lineSequence()?.first()?.take(200)
    return if (reason != null) "Gemini HTTP $code: $reason" else "Gemini HTTP $code"
}

/** The request body: instructions, the photo and the JSON schema the answer must follow. */
object GeminiRequest {

    fun prompt(language: String): String {
        val names = if (language == "uk") "Ukrainian" else "English"
        return """
            You are a nutrition assistant in a calorie-tracking app for people new to the gym.
            Look at the meal photo and list every separate food you can see.
            For each food: a short common name in $names, the estimated weight of this portion in grams,
            and calories, protein, carbohydrates and fat for that whole portion.
            Use typical home portions and standard nutrition tables; count visible oil, sauce and dressing.
            Confidence is HIGH when the food and portion are clear, MEDIUM when the portion is a guess,
            LOW when you are unsure what the food is.
            In "notes" (in $names, one sentence) mention anything that could change the numbers, like hidden oil.
            If the photo shows no food, return an empty list and say so in "notes".
        """.trimIndent()
    }

    /** [quickThinking]: ask Gemini 3 to think briefly ("low"), which makes the answer come much faster. */
    fun build(imageBase64: String, language: String, quickThinking: Boolean = true): String {
        val confidence = JSONObject().put("type", "STRING").put("enum", JSONArray(listOf("LOW", "MEDIUM", "HIGH")))
        val number = { JSONObject().put("type", "NUMBER") }
        val item = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("name", JSONObject().put("type", "STRING"))
                    .put("grams", number())
                    .put("kcal", number())
                    .put("protein_g", number())
                    .put("carbs_g", number())
                    .put("fat_g", number())
                    .put("confidence", confidence),
            )
            .put("required", JSONArray(listOf("name", "grams", "kcal", "protein_g", "carbs_g", "fat_g", "confidence")))
        val schema = JSONObject()
            .put("type", "OBJECT")
            .put(
                "properties",
                JSONObject()
                    .put("items", JSONObject().put("type", "ARRAY").put("items", item))
                    .put("overall_confidence", confidence)
                    .put("notes", JSONObject().put("type", "STRING")),
            )
            .put("required", JSONArray(listOf("items", "overall_confidence")))
        val parts = JSONArray()
            .put(JSONObject().put("text", prompt(language)))
            .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", imageBase64)))
        val config = JSONObject().put("responseMimeType", "application/json").put("responseSchema", schema)
        if (quickThinking) config.put("thinkingConfig", JSONObject().put("thinkingLevel", "low"))
        return JSONObject()
            .put("contents", JSONArray().put(JSONObject().put("role", "user").put("parts", parts)))
            .put("generationConfig", config)
            .toString()
    }
}

/** Reads Gemini's answer; tolerant of a ```json fence and of numbers sent as strings. */
object GeminiResponseParser {

    fun parse(response: String, fallbackModel: String): PhotoResult {
        val root = JSONObject(response)
        val candidate = root.optJSONArray("candidates")?.optJSONObject(0)
            ?: throw AnalyzerRejectedException(blockedReason(root) ?: "Gemini gave no answer")
        val parts = candidate.optJSONObject("content")?.optJSONArray("parts")
            ?: throw AnalyzerRejectedException("Gemini answer has no content (${candidate.optString("finishReason")})")
        val text = (0 until parts.length())
            .mapNotNull { parts.optJSONObject(it) }
            .filterNot { it.optBoolean("thought", false) }
            .map { it.optString("text") }
            .firstOrNull { it.isNotBlank() }
            ?: throw AnalyzerRejectedException("Gemini answer has no text")
        val json = JSONObject(stripFence(text))
        val list = json.optJSONArray("items") ?: JSONArray()
        val items = (0 until list.length()).mapNotNull { list.optJSONObject(it)?.let(::item) }
        return PhotoResult(
            items = items,
            overallConfidence = confidence(json.optString("overall_confidence")),
            notes = json.optString("notes").trim().takeIf { it.isNotEmpty() && !json.isNull("notes") },
            modelName = root.optString("modelVersion").takeIf { it.isNotBlank() } ?: fallbackModel,
        )
    }

    /** Error text from a non-2xx answer, e.g. "API key not valid. Please pass a valid API key." */
    fun errorMessage(response: String): String? = runCatching {
        JSONObject(response).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
    }.getOrNull()

    private fun item(o: JSONObject): DetectedFood? {
        val name = o.optString("name").trim().takeIf { it.isNotEmpty() } ?: return null
        val grams = o.optDouble("grams").takeIf { it.isFinite() && it > 0 && it <= 3000 } ?: return null
        val kcal = o.optDouble("kcal").takeIf { it.isFinite() && it >= 0 && it <= grams * 9.5 } ?: return null
        fun macro(key: String) = o.optDouble(key).takeIf { it.isFinite() && it >= 0 && it <= grams } ?: 0.0
        return DetectedFood(
            name = name.take(60),
            grams = grams,
            kcal = kcal,
            proteinG = macro("protein_g"),
            carbsG = macro("carbs_g"),
            fatG = macro("fat_g"),
            confidence = confidence(o.optString("confidence")),
        )
    }

    private fun confidence(value: String): Confidence =
        runCatching { Confidence.valueOf(value.trim().uppercase()) }.getOrDefault(Confidence.MEDIUM)

    private fun stripFence(text: String): String =
        text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()

    private fun blockedReason(root: JSONObject): String? =
        root.optJSONObject("promptFeedback")?.optString("blockReason")?.takeIf { it.isNotBlank() }?.let { "Gemini blocked the photo: $it" }
}
