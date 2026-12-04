package com.example.liftfuel.data.remote

import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.concurrent.thread

internal class Reply(val code: Int, val body: String, val delayMs: Long = 0)

/** A tiny local HTTP server that answers like Gemini; a null reply means 404 (no such model). */
internal class FakeGemini(private val answer: (model: String, body: String) -> Reply?) : AutoCloseable {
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
