package com.oralenglish.app.engine

/**
 * Word-level comparison between the target phrase and what the on-device recognizer heard.
 * Pure Kotlin so the scoring rule is unit-tested on the JVM without audio.
 *
 * Only the comparison outcome leaves this class (matched / missing target words and the words that
 * were heard in their place). The caller discards the raw recognized text right afterwards.
 */
object PronunciationScorer {

    data class Confusion(val target: String, val heard: String)

    enum class WordStatus { OK, NEEDS_WORK, MISSED }

    /** Per-target-word verdict; never carries the full recognized sentence. */
    data class WordVerdict(
        val word: String,
        val status: WordStatus,
        /** At most one stand-in word heard at this position, for confusions and near misses. */
        val heard: String? = null
    )

    data class Report(
        val targetWords: List<String>,
        val matchedWords: List<String>,
        val missingWords: List<String>,
        /** Target words that were replaced by a different word at the same position. */
        val confusions: List<Confusion>,
        /** Recognized words that are neither a match nor a stand-in for a missing target word. */
        val extraCount: Int,
        /** matched / target, 0..1 */
        val coverage: Double,
        /** One verdict per target word in original sentence order. */
        val verdicts: List<WordVerdict> = emptyList()
    ) {
        val fullyMatched: Boolean get() = missingWords.isEmpty()
        val okCount: Int get() = verdicts.count { it.status == WordStatus.OK }
        val needsWorkCount: Int get() = verdicts.count { it.status == WordStatus.NEEDS_WORK }
        val missedCount: Int get() = verdicts.count { it.status == WordStatus.MISSED }
    }

    fun words(text: String): List<String> =
        text.lowercase().split(Regex("[^a-z']+")).filter { it.isNotBlank() && it != "'" }

    /** Normalised edit similarity of two single words, 0..1. */
    fun wordSimilarity(a: String, b: String): Double {
        if (a == b) return 1.0
        val n = a.length
        val m = b.length
        if (n == 0 || m == 0) return 0.0
        var prev = IntArray(m + 1) { it }
        var cur = IntArray(m + 1)
        for (i in 1..n) {
            cur[0] = i
            for (j in 1..m) {
                cur[j] = minOf(
                    prev[j] + 1,
                    cur[j - 1] + 1,
                    prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1
                )
            }
            val tmp = prev; prev = cur; cur = tmp
        }
        return 1.0 - prev[m].toDouble() / maxOf(n, m)
    }

    /** Levenshtein alignment of the heard words onto the target words. */
    fun align(targetText: String, heardText: String): Report {
        val target = words(targetText)
        val heard = words(heardText)
        val n = target.size
        val m = heard.size
        if (n == 0) return Report(emptyList(), emptyList(), emptyList(), emptyList(), m, if (m == 0) 1.0 else 0.0)

        // Step 1: longest common subsequence of words (case and punctuation already normalised).
        // dp[i][j] = length of the LCS of target[0,i) and heard[0,j)
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in 1..n) for (j in 1..m) {
            dp[i][j] = if (target[i - 1] == heard[j - 1]) dp[i - 1][j - 1] + 1
            else maxOf(dp[i - 1][j], dp[i][j - 1])
        }
        val pairs = mutableListOf<Pair<Int, Int>>() // matched (target index, heard index), ascending
        var i = n
        var j = m
        while (i > 0 && j > 0) {
            when {
                target[i - 1] == heard[j - 1] -> { pairs.add(i - 1 to j - 1); i--; j-- }
                dp[i - 1][j] >= dp[i][j - 1] -> i--
                else -> j--
            }
        }
        pairs.reverse()

        // Step 2: every stretch between matched words is compared in order. Equal-length stretches
        // are word-for-word stand-ins (ship -> sheep); leftover target words are missing and
        // leftover heard words are extra. Unmatched leading words are left to the final stretch.
        val matched = mutableListOf<String>()
        val missing = mutableListOf<String>()
        val confusions = mutableListOf<Confusion>()
        val extra = mutableListOf<String>()
        val verdicts = MutableList(n) { WordVerdict(target[it], WordStatus.MISSED) }
        var ti = 0
        var hi = 0
        fun closeGap(ti1: Int, hi1: Int) {
            val t = target.subList(ti, ti1)
            val h = heard.subList(hi, hi1)
            val paired = minOf(t.size, h.size)
            for (k in 0 until paired) {
                missing.add(t[k])
                confusions.add(Confusion(t[k], h[k]))
                // A close near-miss ("ship" / "sheep") is a pronunciation to polish, not a lost word.
                val status = if (t[k].length >= 3 && h[k].length >= 3 && wordSimilarity(t[k], h[k]) >= 0.6)
                    WordStatus.NEEDS_WORK else WordStatus.MISSED
                verdicts[ti + k] = WordVerdict(t[k], status, h[k])
            }
            for (k in paired until t.size) verdicts[ti + k] = WordVerdict(t[k], WordStatus.MISSED)
            missing.addAll(t.drop(paired))
            extra.addAll(h.drop(paired))
        }
        for ((a, b) in pairs) {
            closeGap(a, b)
            matched.add(target[a])
            verdicts[a] = WordVerdict(target[a], WordStatus.OK)
            ti = a + 1
            hi = b + 1
        }
        closeGap(n, m)
        return Report(
            targetWords = target,
            matchedWords = matched,
            missingWords = missing,
            confusions = confusions,
            extraCount = extra.size,
            coverage = matched.size.toDouble() / n,
            verdicts = verdicts
        )
    }
}
