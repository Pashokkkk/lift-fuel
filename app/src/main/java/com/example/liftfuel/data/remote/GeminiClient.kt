package com.example.liftfuel.data.remote

import com.example.liftfuel.domain.photo.AnalyzerRejectedException
import com.example.liftfuel.domain.photo.AnalyzerUnavailableException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URI

/**
 * One Gemini `generateContent` call with model fallback, shared by meal photos and workout text.
 *
 * Tries [model], then [fallbackModels]: a model that is overloaded (503), out of quota (429), unknown (404)
 * or silent for [readTimeoutMs] hands over to the next one. No connection at all →
 * [AnalyzerUnavailableException] (other models won't help); a bad key or request → [AnalyzerRejectedException].
 * Blocking: call it from Dispatchers.IO.
 */
class GeminiClient(
    private val apiKey: String,
    private val model: String,
    private val fallbackModels: List<String>,
    private val baseUrl: String = DEFAULT_BASE_URL,
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
) {
    /** The raw JSON answer and the model that gave it. */
    data class Answer(val response: String, val model: String)

    /** [body] asks for quick thinking; [plainBody] is the same request without it, for models that don't know thinkingLevel. */
    fun generate(body: ByteArray, plainBody: ByteArray): Answer {
        val models = (listOf(model) + fallbackModels).distinct()
        var firstProblem: String? = null
        for (candidate in models) {
            try {
                return request(candidate, body, plainBody)
            } catch (e: ModelUnavailableException) {
                if (firstProblem == null) firstProblem = e.message
            }
        }
        val alsoTried = models.drop(1)
        throw AnalyzerUnavailableException(
            if (alsoTried.isEmpty()) firstProblem.orEmpty() else "$firstProblem (also tried ${alsoTried.joinToString()})",
        )
    }

    private fun request(model: String, body: ByteArray, plainBody: ByteArray?): Answer {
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
                code in 200..299 -> Answer(text, model)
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
        const val DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
        const val CONNECT_TIMEOUT_MS = 15_000
        /** Per model; with quick thinking an answer usually takes a few seconds. */
        const val READ_TIMEOUT_MS = 40_000
    }
}
