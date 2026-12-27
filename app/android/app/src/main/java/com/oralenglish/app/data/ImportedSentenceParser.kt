package com.oralenglish.app.data

import java.security.MessageDigest

data class ParsedSentence(val id: String, val text: String, val index: Int)

/**
 * Turns pasted or .txt English text into short, practiceable sentences.
 * Pure Kotlin so the splitting rules are unit-tested on the JVM without Android.
 */
object ImportedSentenceParser {
    const val MAX_CHARS = 8000
    const val MAX_SENTENCES = 40
    const val MAX_WORDS = 30
    const val MIN_WORDS = 2

    fun words(text: String): List<String> =
        text.lowercase().split(Regex("[^a-z']+")).filter { it.isNotBlank() && it != "'" }

    fun parse(raw: String): List<ParsedSentence> {
        val limited = raw.take(MAX_CHARS).replace('\r', '\n')
        val rough = limited.split(Regex("(?<=[.!?])\\s+|\\n+|;+"))
        val seen = HashSet<String>()
        val out = mutableListOf<ParsedSentence>()
        for (piece in rough) {
            if (out.size >= MAX_SENTENCES) break
            val cleaned = clean(piece)
            val w = words(cleaned)
            if (w.size < MIN_WORDS) continue
            val final = if (w.size > MAX_WORDS) {
                w.take(MAX_WORDS).joinToString(" ") + "."
            } else cleaned
            // Keep digits in the de-duplication key so numbered lines stay distinct.
            val key = final.lowercase().replace(Regex("[^a-z0-9']+"), " ").trim()
            if (!seen.add(key)) continue
            val hash = sha(key).take(16)
            out.add(ParsedSentence("imp_$hash", final, out.size + 1))
        }
        return out
    }

    /** Keeps letters, digits, apostrophes and light punctuation; drops markup and stray symbols. */
    private fun clean(s: String): String = s
        .replace(Regex("<[^>]*>"), " ")
        .trim()
        .replace(Regex("\\s+"), " ")
        .trim(' ', ',', ':', '"', '\'', '(', ')', '-', '—', '“', '”')
        .let { if (it.isNotEmpty() && it.last() !in ".!?") "$it." else it }

    private fun sha(s: String): String {
        val d = MessageDigest.getInstance("SHA-256").digest(s.toByteArray(Charsets.UTF_8))
        return d.joinToString("") { "%02x".format(it) }
    }
}
