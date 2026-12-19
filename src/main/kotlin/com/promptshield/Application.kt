package com.promptshield

import com.promptshield.detection.DetectionResult
import com.promptshield.detection.Detector
import com.promptshield.detection.LayeredDetector
import com.promptshield.detection.LlmJudgeDetector
import com.promptshield.detection.RuleBasedDetector
import com.promptshield.llm.OllamaClient
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.Application
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.routing
import kotlinx.serialization.Serializable

@Serializable
data class ChatRequest(val prompt: String)

@Serializable
data class ChatResponse(
    val blocked: Boolean,
    val response: String? = null,
    val detection: DetectionResult,
)

@Serializable
data class ErrorResponse(val error: String)

fun main() {
    val port = System.getenv("PORT")?.toIntOrNull() ?: 8080
    embeddedServer(Netty, port = port) {
        val ollama = OllamaClient(
            baseUrl = System.getenv("OLLAMA_URL") ?: "http://localhost:11434",
            model = System.getenv("OLLAMA_MODEL") ?: "llama3.2:3b",
        )
        promptShield(
            detector = LayeredDetector(
                first = RuleBasedDetector(),
                second = LlmJudgeDetector(llm = { prompt -> ollama.generate(prompt) }),
            ),
        ) { prompt -> ollama.generate(prompt) }
    }.start(wait = true)
}

/**
 * Wires the gateway. The LLM call is passed in as a function so tests can run without Ollama.
 */
fun Application.promptShield(
    detector: Detector,
    llm: suspend (String) -> String,
) {
    install(ContentNegotiation) { json() }
    install(StatusPages) {
        exception<Throwable> { call, cause ->
            call.application.environment.log.error("Request failed", cause)
            call.respond(HttpStatusCode.BadGateway, ErrorResponse("Upstream LLM error: ${cause.message}"))
        }
    }

    routing {
        get("/health") {
            call.respond(mapOf("status" to "ok"))
        }

        // Only inspect a prompt, without calling the model.
        post("/v1/inspect") {
            val request = call.receive<ChatRequest>()
            call.respond(detector.inspect(request.prompt))
        }

        // Inspect a prompt and, if it is safe, forward it to the model.
        post("/v1/chat") {
            val request = call.receive<ChatRequest>()
            val detection = detector.inspect(request.prompt)
            if (detection.blocked) {
                call.application.environment.log.warn(
                    "Blocked prompt (score ${detection.score}): ${detection.matches.map { it.ruleId }}"
                )
                call.respond(HttpStatusCode.Forbidden, ChatResponse(blocked = true, detection = detection))
            } else {
                val answer = llm(request.prompt)
                call.respond(ChatResponse(blocked = false, response = answer, detection = detection))
            }
        }
    }
}
