package com.promptshield.llm

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class OllamaGenerateRequest(
    val model: String,
    val prompt: String,
    val stream: Boolean = false,
)

@Serializable
private data class OllamaGenerateResponse(
    val response: String,
)

/** Minimal client for Ollama's /api/generate endpoint. */
class OllamaClient(
    private val baseUrl: String,
    private val model: String,
) {
    private val http = HttpClient(CIO) {
        install(ContentNegotiation) {
            json(Json {
                ignoreUnknownKeys = true
                // Send "stream": false even though it is the default value,
                // otherwise Ollama streams the answer as many JSON lines.
                encodeDefaults = true
            })
        }
        install(HttpTimeout) {
            // Local models on a laptop CPU can be slow to answer.
            requestTimeoutMillis = 120_000
        }
    }

    suspend fun generate(prompt: String): String {
        val result: OllamaGenerateResponse = http.post("$baseUrl/api/generate") {
            contentType(ContentType.Application.Json)
            setBody(OllamaGenerateRequest(model = model, prompt = prompt))
        }.body()
        return result.response
    }

    fun close() = http.close()
}
