package com.promptshield.detection

import kotlinx.serialization.Serializable

/** One rule that matched the prompt. */
@Serializable
data class RuleMatch(
    val ruleId: String,
    val description: String,
    val weight: Int,
)

/** The verdict for a single prompt. */
@Serializable
data class DetectionResult(
    val blocked: Boolean,
    val score: Int,
    val threshold: Int,
    val matches: List<RuleMatch>,
)

/** Anything that can judge whether a prompt is an injection attempt. */
interface Detector {
    suspend fun inspect(prompt: String): DetectionResult
}
