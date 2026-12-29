package com.oralenglish.app.data

import android.util.LruCache

/**
 * Stores user-imported sentences locally and produces in-memory demo audio for them.
 * Uses the same [ImportedSentenceParser] rules and the same evaluation pipeline as bundled items.
 */
class ImportedContentStore(
    private val db: LocalDb,
    private val synthesizer: ImportedVoiceSynthesizer
) {
    private val pcmCache = LruCache<String, ShortArray>(12)

    fun import(raw: String, sourceName: String? = null): List<ImportedItem> {
        val parsed = ImportedSentenceParser.parse(raw)
        val now = System.currentTimeMillis()
        for (p in parsed) db.insertImportedItem(p.id, p.text, sourceName, now + p.index)
        return parsed.map { ImportedItem(it.id, it.text, sourceName, now + it.index) }
    }

    fun items(): List<ImportedItem> = db.importedItems()

    fun delete(itemId: String) {
        db.deleteImportedItem(itemId)
        pcmCache.remove(itemId)
    }

    /** Returns 16 kHz mono PCM16 for an imported sentence, or null if no voice is available. */
    fun referenceSamples(itemId: String): ShortArray? {
        pcmCache.get(itemId)?.let { return it }
        val text = db.importedItems().firstOrNull { it.itemId == itemId }?.text ?: return null
        val pcm = synthesizer.synthesize(text) ?: return null
        if (pcm.isNotEmpty()) pcmCache.put(itemId, pcm)
        return pcm
    }

    /**
     * Produces an in-memory reference clip for a corpus sentence or word that ships without audio.
     * Nothing is written to disk; the cache is a small bounded LRU shared with the scoring path.
     */
    fun syntheticReference(text: String): String? {
        val id = "imp_syn_" + (text.hashCode().toLong() and 0xffffffffL).toString(36)
        if (pcmCache.get(id) != null) return id
        val pcm = synthesizer.synthesize(text) ?: return null
        if (pcm.isEmpty()) return null
        pcmCache.put(id, pcm)
        return id
    }

    /** True when a demo clip can be produced on this device without an extra long wait. */
    fun hasDemo(itemId: String): Boolean = pcmCache.get(itemId) != null || synthesizer.isAvailable

    fun release() = synthesizer.release()
}
