package com.promptshield.detection

/**
 * Runs the fast rule-based layer first, and only asks the slower LLM judge
 * when the rules did not already block the prompt.
 */
class LayeredDetector(
    private val first: Detector,
    private val second: Detector,
) : Detector {

    override suspend fun inspect(prompt: String): DetectionResult {
        val firstResult = first.inspect(prompt)
        if (firstResult.blocked){
            return firstResult
        }
        val secondResult = second.inspect(prompt)
        return secondResult
    }
}