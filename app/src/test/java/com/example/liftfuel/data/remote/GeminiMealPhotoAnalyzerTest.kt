package com.example.liftfuel.data.remote

import com.example.liftfuel.data.local.entity.Confidence
import com.example.liftfuel.domain.photo.AnalyzerRejectedException
import com.example.liftfuel.domain.photo.AnalyzerUnavailableException
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/** Request and response in the shape of Gemini REST `generateContent`. */
class GeminiMealPhotoAnalyzerTest {

    private fun answer(text: String, withThought: Boolean = false): String {
        val parts = JSONArray()
        if (withThought) parts.put(JSONObject().put("text", "Let me look at the plate…").put("thought", true))
        parts.put(JSONObject().put("text", text))
        val candidate = JSONObject()
            .put("content", JSONObject().put("role", "model").put("parts", parts))
            .put("finishReason", "STOP")
        return JSONObject()
            .put("candidates", JSONArray().put(candidate))
            .put("modelVersion", "gemini-3.8-flash")
            .toString()
    }

    private val plate = """
        {"items":[
          {"name":"Куряча грудка","grams":150,"kcal":248,"protein_g":46.5,"carbs_g":0,"fat_g":5.4,"confidence":"HIGH"},
          {"name":"Рис","grams":"180","kcal":234,"protein_g":4.9,"carbs_g":50.4,"fat_g":0.5,"confidence":"medium"}
        ],
        "overall_confidence":"MEDIUM",
        "notes":"Олії не видно — калорій може бути більше."}
    """.trimIndent()

    @Test
    fun requestSendsThePhotoAndAskForJson() {
        val request = JSONObject(GeminiRequest.build("AAAA", "uk"))
        val parts = request.optJSONArray("contents")!!.optJSONObject(0)!!.optJSONArray("parts")!!
        assertTrue(parts.optJSONObject(0)!!.optString("text").contains("Ukrainian"))
        val image = parts.optJSONObject(1)!!.optJSONObject("inline_data")!!
        assertEquals("image/jpeg", image.optString("mime_type"))
        assertEquals("AAAA", image.optString("data"))
        val config = request.optJSONObject("generationConfig")!!
        assertEquals("application/json", config.optString("responseMimeType"))
        assertEquals("low", config.optJSONObject("thinkingConfig")!!.optString("thinkingLevel"))
        val plain = JSONObject(GeminiRequest.build("AAAA", "uk", quickThinking = false)).optJSONObject("generationConfig")!!
        assertNull(plain.optJSONObject("thinkingConfig"))
        val itemSchema = config.optJSONObject("responseSchema")!!.optJSONObject("properties")!!
            .optJSONObject("items")!!.optJSONObject("items")!!
        assertEquals(7, itemSchema.optJSONArray("required")!!.length())
        assertTrue(GeminiRequest.prompt("en").contains("English"))
    }

    @Test
    fun readsTheFoods() {
        val result = GeminiResponseParser.parse(answer(plate), fallbackModel = "gemini-flash-latest")
        assertEquals(listOf("Куряча грудка", "Рис"), result.items.map { it.name })
        assertEquals(180.0, result.items[1].grams, 0.0)
        assertEquals(Confidence.HIGH, result.items[0].confidence)
        assertEquals(Confidence.MEDIUM, result.items[1].confidence)
        assertEquals(Confidence.MEDIUM, result.overallConfidence)
        assertTrue(result.notes!!.startsWith("Олії"))
        assertEquals("gemini-3.8-flash", result.modelName)
    }

    @Test
    fun skipsThoughtsFencesAndImpossibleItems() {
        val fenced = "```json\n" + plate.replace(
            """{"name":"Рис"""",
            """{"name":"","grams":10,"kcal":1,"protein_g":0,"carbs_g":0,"fat_g":0,"confidence":"LOW"},
               {"name":"Камінь","grams":100,"kcal":5000,"protein_g":0,"carbs_g":0,"fat_g":0,"confidence":"LOW"},
               {"name":"Рис"""",
        ) + "\n```"
        val result = GeminiResponseParser.parse(answer(fenced, withThought = true), fallbackModel = "m")
        assertEquals(listOf("Куряча грудка", "Рис"), result.items.map { it.name })
    }

    @Test
    fun emptyPlateAndErrors() {
        val empty = GeminiResponseParser.parse(answer("""{"items":[],"overall_confidence":"LOW","notes":"На фото немає їжі."}"""), "m")
        assertTrue(empty.items.isEmpty())
        assertEquals("m", GeminiResponseParser.parse("""{"candidates":[{"content":{"parts":[{"text":"{\"items\":[],\"overall_confidence\":\"LOW\"}"}]}}]}""", "m").modelName)

        try {
            GeminiResponseParser.parse("""{"promptFeedback":{"blockReason":"SAFETY"}}""", "m")
            fail("expected rejection")
        } catch (e: AnalyzerRejectedException) {
            assertTrue(e.message!!.contains("SAFETY"))
        }
        assertEquals(
            "API key not valid. Please pass a valid API key.",
            GeminiResponseParser.errorMessage("""{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}"""),
        )
        assertNull(GeminiResponseParser.errorMessage("not json"))
    }

    @Test
    fun `network problems get a readable reason`() {
        assertEquals(
            "no internet connection (UnknownHostException)",
            networkErrorMessage(UnknownHostException("Unable to resolve host generativelanguage.googleapis.com")),
        )
        assertEquals("connection timed out (SocketTimeoutException)", networkErrorMessage(SocketTimeoutException("timeout")))
        assertEquals("IOException: broken pipe", networkErrorMessage(IOException("broken pipe")))
    }

    @Test
    fun `quota and server errors keep the reason from Gemini`() {
        assertEquals(
            "Gemini HTTP 429: You exceeded your current quota.",
            httpErrorMessage(429, """{"error":{"code":429,"message":"You exceeded your current quota.\nFor more information see the docs.","status":"RESOURCE_EXHAUSTED"}}"""),
        )
        assertEquals("Gemini HTTP 503", httpErrorMessage(503, "<html>busy</html>"))
    }

    @Test
    fun `no server means the photo waits instead of failing`() = runBlocking<Unit> {
        val analyzer = GeminiMealPhotoAnalyzer(apiKey = "test", model = "test-model", baseUrl = "http://127.0.0.1:1/v1beta")
        try {
            analyzer.analyze(byteArrayOf(1, 2, 3), "en")
            fail("expected AnalyzerUnavailableException")
        } catch (e: AnalyzerUnavailableException) {
            assertEquals("no internet connection (ConnectException)", e.message)
        }
    }

    private val busy = """{"error":{"code":503,"message":"This model is currently experiencing high demand.","status":"UNAVAILABLE"}}"""

    @Test
    fun `an overloaded model falls back to the next one`() = runBlocking<Unit> {
        FakeGemini { model, _ ->
            when (model) {
                "main-model" -> Reply(503, busy)
                "backup-model" -> Reply(200, answer(plate))
                else -> null
            }
        }.use { server ->
            val analyzer = GeminiMealPhotoAnalyzer("test", "main-model", listOf("backup-model", "spare-model"), server.baseUrl)
            val result = analyzer.analyze(byteArrayOf(1, 2, 3), "uk")
            assertEquals(2, result.items.size)
            assertEquals(listOf("main-model", "backup-model"), server.requestedModels)
        }
    }

    @Test
    fun `a model that is too slow falls back to the next one`() = runBlocking<Unit> {
        FakeGemini { model, _ ->
            when (model) {
                "main-model" -> Reply(200, answer(plate), delayMs = 2_000)
                "backup-model" -> Reply(200, answer(plate))
                else -> null
            }
        }.use { server ->
            val analyzer = GeminiMealPhotoAnalyzer(
                "test", "main-model", listOf("backup-model"), server.baseUrl, readTimeoutMs = 300,
            )
            assertEquals(2, analyzer.analyze(byteArrayOf(1, 2, 3), "uk").items.size)
            assertEquals(listOf("main-model", "backup-model"), server.requestedModels)
        }
    }

    @Test
    fun `when every model is busy the photo waits with the first reason`() = runBlocking<Unit> {
        FakeGemini { model, _ ->
            when (model) {
                "main-model" -> Reply(503, busy)
                "backup-model" -> Reply(429, """{"error":{"code":429,"message":"Quota exceeded.","status":"RESOURCE_EXHAUSTED"}}""")
                else -> null
            }
        }.use { server ->
            val analyzer = GeminiMealPhotoAnalyzer("test", "main-model", listOf("backup-model", "missing-model"), server.baseUrl)
            try {
                analyzer.analyze(byteArrayOf(1, 2, 3), "en")
                fail("expected AnalyzerUnavailableException")
            } catch (e: AnalyzerUnavailableException) {
                assertEquals(
                    "Gemini HTTP 503: This model is currently experiencing high demand. (also tried backup-model, missing-model)",
                    e.message,
                )
            }
            assertEquals(listOf("main-model", "backup-model", "missing-model"), server.requestedModels)
        }
    }

    @Test
    fun `a model without thinking levels is asked again without them`() = runBlocking<Unit> {
        FakeGemini { _, body ->
            if (body.contains("thinkingConfig")) {
                Reply(400, """{"error":{"code":400,"message":"Thinking level is not supported for this model.","status":"INVALID_ARGUMENT"}}""")
            } else {
                Reply(200, answer(plate))
            }
        }.use { server ->
            val analyzer = GeminiMealPhotoAnalyzer("test", "old-model", emptyList(), server.baseUrl)
            assertEquals(2, analyzer.analyze(byteArrayOf(1, 2, 3), "en").items.size)
            assertEquals(listOf("old-model", "old-model"), server.requestedModels)
        }
    }

    @Test
    fun `a bad key is not retried on other models`() = runBlocking<Unit> {
        FakeGemini { _, _ ->
            Reply(400, """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}""")
        }.use { server ->
            val analyzer = GeminiMealPhotoAnalyzer("test", "main-model", listOf("backup-model"), server.baseUrl)
            try {
                analyzer.analyze(byteArrayOf(1, 2, 3), "en")
                fail("expected AnalyzerRejectedException")
            } catch (e: AnalyzerRejectedException) {
                assertEquals("API key not valid. Please pass a valid API key.", e.message)
            }
            assertEquals(listOf("main-model"), server.requestedModels)
        }
    }

    private class Reply(val code: Int, val body: String, val delayMs: Long = 0)

    /** A tiny local HTTP server that answers like Gemini; a null reply means 404 (no such model). */
    private class FakeGemini(private val answer: (model: String, body: String) -> Reply?) : AutoCloseable {
        private val socket = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
        val requestedModels = CopyOnWriteArrayList<String>()
        val baseUrl = "http://127.0.0.1:${socket.localPort}/v1beta"

        init {
            thread(isDaemon = true) {
                while (!socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (e: IOException) {
                        break
                    }
                    // One thread per request, so a slow answer doesn't hold up the next model.
                    thread(isDaemon = true) {
                        try {
                            client.use { reply(it) }
                        } catch (e: IOException) {
                            // the app gave up waiting (timeout test)
                        }
                    }
                }
            }
        }

        private fun reply(client: Socket) {
            val input = client.getInputStream()
            val requestLine = readLine(input)
            var length = 0
            while (true) {
                val header = readLine(input)
                if (header.isEmpty()) break
                if (header.lowercase().startsWith("content-length:")) length = header.substringAfter(':').trim().toInt()
            }
            val body = String(input.readNBytes(length))
            val model = requestLine.substringAfter("/models/").substringBefore(':')
            requestedModels += model
            val reply = answer(model, body)
                ?: Reply(404, """{"error":{"code":404,"message":"models/$model is not found."}}""")
            if (reply.delayMs > 0) Thread.sleep(reply.delayMs)
            val bytes = reply.body.toByteArray()
            val out = client.getOutputStream()
            out.write("HTTP/1.1 ${reply.code} Test\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray())
            out.write(bytes)
            out.flush()
        }

        private fun readLine(input: InputStream): String {
            val line = StringBuilder()
            while (true) {
                val c = input.read()
                if (c == -1 || c == '\n'.code) break
                if (c != '\r'.code) line.append(c.toChar())
            }
            return line.toString()
        }

        override fun close() = socket.close()
    }
}
