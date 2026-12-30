package com.example.engine

import com.example.data.db.WakePhraseEntity
import kotlin.math.abs
import kotlin.math.min

data class WakeMatchResult(
    val matched: Boolean,
    val matchedPhrase: String? = null,
    val strippedCommand: String = ""
)

/**
 * Matches flexible wake triggers ("Hey", "Hello", "Hi", "Ok" with or without "Emini")
 * as well as user-defined custom wake phrases with lightweight fuzzy tolerance
 * for offline on-device speech recognition.
 */
object WakePhraseMatcher {
    private val defaultGreetings = listOf("hey", "hello", "hi", "ok", "okay", "yo")
    private val assistantNames = listOf("emini", "amini", "emmy", "mini", "e mini")

    fun defaultEntities(): List<WakePhraseEntity> = listOf(
        WakePhraseEntity(phrase = "hey emini", requireEminiName = false, enabled = true, isBuiltIn = true),
        WakePhraseEntity(phrase = "hello emini", requireEminiName = false, enabled = true, isBuiltIn = true),
        WakePhraseEntity(phrase = "hi emini", requireEminiName = false, enabled = true, isBuiltIn = true),
        WakePhraseEntity(phrase = "ok emini", requireEminiName = false, enabled = true, isBuiltIn = true),
        WakePhraseEntity(phrase = "hey", requireEminiName = false, enabled = true, isBuiltIn = true),
        WakePhraseEntity(phrase = "hello", requireEminiName = false, enabled = true, isBuiltIn = true),
        WakePhraseEntity(phrase = "hi", requireEminiName = false, enabled = true, isBuiltIn = true),
        WakePhraseEntity(phrase = "ok", requireEminiName = false, enabled = true, isBuiltIn = true)
    )

    fun match(
        transcript: String,
        customPhrases: List<WakePhraseEntity>,
        allowWithoutEminiWord: Boolean
    ): WakeMatchResult {
        val clean = transcript.trim().lowercase()
            .replace(Regex("[^a-z0-9\\s]"), " ")
            .replace(Regex("\\s+"), " ")
        if (clean.isBlank()) return WakeMatchResult(false)

        val tokens = clean.split(" ")

        // 1. Check enabled custom user phrases first (exact prefix, then fuzzy single-word tolerance)
        val enabledCustom = customPhrases
            .filter { it.enabled && !it.isBuiltIn }
            .sortedByDescending { it.phrase.length }
        for (entry in enabledCustom) {
            val needle = entry.phrase.trim().lowercase()
            if (needle.isBlank()) continue
            if (clean == needle || clean.startsWith("$needle ")) {
                val remainder = clean.removePrefix(needle).trim()
                return WakeMatchResult(true, entry.phrase, remainder)
            }
            val needleTokens = needle.split(" ")
            if (tokens.size >= needleTokens.size && isFuzzyPrefix(tokens, needleTokens)) {
                val remainder = tokens.drop(needleTokens.size).joinToString(" ")
                return WakeMatchResult(true, entry.phrase, remainder)
            }
        }

        // 2. Check greeting + assistant name (e.g., "hey emini open youtube")
        for (greet in defaultGreetings) {
            for (name in assistantNames) {
                val combo = "$greet $name"
                if (clean == combo || clean.startsWith("$combo ")) {
                    return WakeMatchResult(true, combo, clean.removePrefix(combo).trim())
                }
            }
        }

        // 3. Check assistant name alone (exact or edit distance <= 1 for offline STT)
        for (name in assistantNames) {
            if (clean == name || clean.startsWith("$name ")) {
                return WakeMatchResult(true, name, clean.removePrefix(name).trim())
            }
            if (name.length >= 4 && tokens.firstOrNull()?.let { editDistance(it, name) <= 1 } == true) {
                return WakeMatchResult(true, name, tokens.drop(1).joinToString(" "))
            }
        }

        // 4. Optional greeting-only wake without "Emini" word
        if (allowWithoutEminiWord) {
            val enabledBuiltIns = customPhrases
                .filter { it.enabled && it.isBuiltIn }
                .map { it.phrase.lowercase() }
                .toSet()
            for (greet in defaultGreetings) {
                val allowed = enabledBuiltIns.isEmpty() ||
                    greet in enabledBuiltIns ||
                    (greet == "okay" && "ok" in enabledBuiltIns)
                if (allowed && (clean == greet || clean.startsWith("$greet "))) {
                    return WakeMatchResult(true, greet, clean.removePrefix(greet).trim())
                }
            }
        }

        return WakeMatchResult(false)
    }

    private fun isFuzzyPrefix(tokens: List<String>, needleTokens: List<String>): Boolean {
        return needleTokens.indices.all { i ->
            val a = tokens[i]
            val b = needleTokens[i]
            val maxDist = when {
                b.length <= 3 -> 0
                b.length <= 6 -> 1
                else -> 2
            }
            editDistance(a, b) <= maxDist
        }
    }

    private fun editDistance(a: String, b: String): Int {
        if (a == b) return 0
        if (abs(a.length - b.length) > 2) return 99
        val dp = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) dp[i][0] = i
        for (j in 0..b.length) dp[0][j] = j
        for (i in 1..a.length) {
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                dp[i][j] = min(
                    min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                    dp[i - 1][j - 1] + cost
                )
            }
        }
        return dp[a.length][b.length]
    }
}
