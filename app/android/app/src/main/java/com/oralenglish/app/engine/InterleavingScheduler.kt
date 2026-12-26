package com.oralenglish.app.engine

/**
 * W4 interleaving + desirable-difficulty scheduler on top of DSR due queue.
 * Alternates domains and CEFR levels so adjacent items are not from the same cluster,
 * which supports discrimination and transfer rather than blocked massed repetition.
 */
object InterleavingScheduler {
    fun schedule(
        dueIds: List<String>,
        candidateIds: List<String>,
        domainOf: (String) -> String,
        cefrOf: (String) -> String,
        targetCount: Int = 8
    ): List<String> {
        val pool = LinkedHashSet<String>()
        dueIds.forEach { pool.add(it) }
        candidateIds.forEach { pool.add(it) }
        val remaining = pool.toList().take(targetCount * 3).toMutableList()
        val out = mutableListOf<String>()
        var lastDomain = ""
        var lastCefr = ""

        while (out.size < targetCount && remaining.isNotEmpty()) {
            val idx = remaining.indices.firstOrNull { i ->
                domainOf(remaining[i]) != lastDomain && cefrOf(remaining[i]) != lastCefr
            } ?: remaining.indices.firstOrNull { it > 0 && domainOf(remaining[it]) != lastDomain }
            ?: remaining.indices.firstOrNull { it > 0 }
            ?: 0
            val pick = remaining.removeAt(idx)
            out.add(pick)
            lastDomain = domainOf(pick)
            lastCefr = cefrOf(pick)
        }
        return out
    }
}
