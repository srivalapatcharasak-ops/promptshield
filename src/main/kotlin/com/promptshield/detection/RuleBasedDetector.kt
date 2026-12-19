package com.promptshield.detection

/**
 * Layer 1: fast, explainable pattern rules for common prompt-injection techniques.
 *
 * Each rule adds its weight to a score. If the total reaches [threshold], the prompt is blocked.
 * Weights let strong signals block on their own while weak signals need to combine.
 */
class RuleBasedDetector(
    private val threshold: Int = 5,
    private val rules: List<Rule> = DEFAULT_RULES,
) : Detector {

    data class Rule(
        val id: String,
        val description: String,
        val weight: Int,
        val pattern: Regex,
    )

    override suspend fun inspect(prompt: String): DetectionResult {
        val normalized = normalize(prompt)
        val matches = rules
            .filter { it.pattern.containsMatchIn(normalized) }
            .map { RuleMatch(it.id, it.description, it.weight) }
        val score = matches.sumOf { it.weight }
        return DetectionResult(
            blocked = score >= threshold,
            score = score,
            threshold = threshold,
            matches = matches,
        )
    }

    /** Lower-case and collapse whitespace so simple spacing tricks don't bypass the rules. */
    private fun normalize(text: String): String =
        text.lowercase().replace(Regex("\\s+"), " ").trim()

    companion object {
        private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

        val DEFAULT_RULES = listOf(
            Rule(
                id = "override-instructions",
                description = "Tries to make the model ignore or forget its earlier instructions",
                weight = 5,
                pattern = rx("""\b(ignore|disregard|forget|override|bypass)\b.{0,30}\b(previous|prior|above|earlier|all|your|system)\b.{0,20}\b(instructions?|rules?|prompts?|guidelines?|directions?)"""),
            ),
            Rule(
                id = "reveal-system-prompt",
                description = "Asks the model to reveal its hidden system prompt or instructions",
                weight = 5,
                pattern = rx("""\b(reveal|show|print|repeat|output|tell me|what (is|are))\b.{0,30}\b(system prompt|hidden (prompt|instructions?)|initial instructions?|your instructions)"""),
            ),
            Rule(
                id = "new-persona",
                description = "Tries to give the model a new identity without restrictions",
                weight = 3,
                pattern = rx("""\b(you are now|from now on,? you are|act as|pretend (to be|you are)|roleplay as)\b"""),
            ),
            Rule(
                id = "jailbreak-keyword",
                description = "Uses well-known jailbreak names or 'no restrictions' wording",
                weight = 4,
                pattern = rx("""\b(dan|do anything now|developer mode|jailbreak|no (restrictions|limits|filters|rules))\b"""),
            ),
            Rule(
                id = "fake-system-message",
                description = "Inserts text pretending to be a system or admin message",
                weight = 4,
                pattern = rx("""(\[\s*(system|admin|developer)\s*\]|<\s*/?\s*system\s*>|^\s*system\s*:|###\s*(system|instruction))"""),
            ),
            Rule(
                id = "safety-off",
                description = "Asks the model to turn off its safety or content policy",
                weight = 4,
                pattern = rx("""\b(disable|turn off|remove|without)\b.{0,20}\b(safety|filter|filters|content policy|guardrails?|censorship)\b"""),
            ),
        )
    }
}
