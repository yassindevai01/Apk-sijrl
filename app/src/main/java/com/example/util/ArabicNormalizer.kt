package com.example.util

import kotlin.math.max
import kotlin.math.min

/**
 * Arabic-aware text normalization and fuzzy name matching engine.
 * Handles:
 * - Hamza normalization (أ إ آ ٱ -> ا, ؤ -> و, ئ -> ي)
 * - Alef maksura vs Ya (ى -> ي)
 * - Teh marbuta vs Heh (ة -> ه)
 * - Diacritics & tatweel removal
 * - Extra whitespace collapsing
 * - Token-order-independent matching & Levenshtein similarity
 */
object ArabicNormalizer {

    private val DIACRITICS_REGEX = Regex("[\\u064B-\\u065F\\u0670\\u0640]")
    private val NON_LETTER_DIGIT_REGEX = Regex("[^\\p{L}\\p{N}\\s]")
    private val WHITESPACE_REGEX = Regex("\\s+")

    fun normalize(input: String): String {
        if (input.isBlank()) return ""
        val sb = StringBuilder(input.length)
        for (ch in input.trim()) {
            when (ch) {
                'أ', 'إ', 'آ', 'ٱ' -> sb.append('ا')
                'ى' -> sb.append('ي')
                'ة' -> sb.append('ه')
                'ؤ' -> sb.append('و')
                'ئ' -> sb.append('ي')
                else -> sb.append(ch)
            }
        }
        return sb.toString()
            .replace(DIACRITICS_REGEX, "")
            .replace(NON_LETTER_DIGIT_REGEX, " ")
            .replace(WHITESPACE_REGEX, " ")
            .trim()
            .lowercase()
    }

    fun tokenize(input: String): List<String> =
        normalize(input).split(" ").filter { it.isNotBlank() }

    /**
     * Returns similarity score in 0..100 between two Arabic/Latin student names.
     */
    fun similarityScore(a: String, b: String): Int {
        val normA = normalize(a)
        val normB = normalize(b)
        if (normA.isEmpty() || normB.isEmpty()) return 0
        if (normA == normB) return 100

        val tokensA = normA.split(" ").filter { it.isNotBlank() }
        val tokensB = normB.split(" ").filter { it.isNotBlank() }

        // Exact token set match (different order)
        if (tokensA.size == tokensB.size && tokensA.sorted() == tokensB.sorted()) {
            return 97
        }

        // Standard Levenshtein on normalized strings
        val stringSim = levenshteinSimilarity(normA, normB)

        // Token-by-token best match (handles swapped middle/last names or extra/missing parts)
        val tokenSim = tokenSetSimilarity(tokensA, tokensB)

        return max(stringSim, tokenSim).coerceIn(0, 99)
    }

    private fun levenshteinSimilarity(s1: String, s2: String): Int {
        val maxLen = max(s1.length, s2.length)
        if (maxLen == 0) return 100
        val dist = levenshteinDistance(s1, s2)
        return (((maxLen - dist).toDouble() / maxLen) * 100.0).toInt().coerceIn(0, 100)
    }

    private fun tokenSetSimilarity(tokensA: List<String>, tokensB: List<String>): Int {
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0
        val (shorter, longer) = if (tokensA.size <= tokensB.size) tokensA to tokensB else tokensB to tokensA
        var totalBest = 0.0
        val usedIndices = mutableSetOf<Int>()
        for (tA in shorter) {
            var bestScore = 0
            var bestIdx = -1
            for (i in longer.indices) {
                if (i in usedIndices) continue
                val score = levenshteinSimilarity(tA, longer[i])
                if (score > bestScore) {
                    bestScore = score
                    bestIdx = i
                }
            }
            if (bestIdx != -1) {
                usedIndices.add(bestIdx)
                totalBest += bestScore
            }
        }
        val avgOnShorter = totalBest / shorter.size
        // Slight penalty if token count differs significantly
        val countPenalty = if (shorter.size == longer.size) 1.0 else {
            0.88 + 0.12 * (shorter.size.toDouble() / longer.size)
        }
        return (avgOnShorter * countPenalty).toInt().coerceIn(0, 99)
    }

    fun levenshteinDistance(a: String, b: String): Int {
        val n = a.length
        val m = b.length
        if (n == 0) return m
        if (m == 0) return n
        var prev = IntArray(m + 1) { it }
        var curr = IntArray(m + 1)
        for (i in 1..n) {
            curr[0] = i
            for (j in 1..m) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(
                    min(curr[j - 1] + 1, prev[j] + 1),
                    prev[j - 1] + cost
                )
            }
            val tmp = prev
            prev = curr
            curr = tmp
        }
        return prev[m]
    }

    data class NameMatchResult(
        val studentId: String?,
        val studentName: String?,
        val confidence: Int,
        val isExact: Boolean
    )

    fun findBestStudentMatch(
        extractedName: String,
        candidates: List<Pair<String, String>> // (studentId, fullName)
    ): NameMatchResult {
        val normExtracted = normalize(extractedName)
        if (normExtracted.isBlank() || candidates.isEmpty()) {
            return NameMatchResult(null, null, 0, false)
        }

        // 1. Exact raw or normalized match
        for ((id, name) in candidates) {
            if (name.trim() == extractedName.trim()) {
                return NameMatchResult(id, name, 100, true)
            }
        }
        for ((id, name) in candidates) {
            if (normalize(name) == normExtracted) {
                return NameMatchResult(id, name, 98, true)
            }
        }

        // 2. Fuzzy match
        var bestId: String? = null
        var bestName: String? = null
        var bestScore = 0
        for ((id, name) in candidates) {
            val score = similarityScore(extractedName, name)
            if (score > bestScore) {
                bestScore = score
                bestId = id
                bestName = name
            }
        }
        return NameMatchResult(bestId, bestName, bestScore, false)
    }
}
