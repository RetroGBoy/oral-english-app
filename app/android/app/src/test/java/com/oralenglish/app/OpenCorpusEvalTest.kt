package com.oralenglish.app

import com.oralenglish.app.engine.AudioHandle
import com.oralenglish.app.engine.HybridEval
import com.oralenglish.app.engine.WordListener
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

/** Open-corpus phoneme cues must reach the learner only for the word that was mispronounced. */
class OpenCorpusEvalTest {

    private fun sample(): ShortArray = ShortArray(16000 * 2) { i ->
        (sin(i * 2.0 * Math.PI * 180.0 / 16000.0) * 9000).toInt().toShort()
    }

    private fun handleOf(samples: ShortArray): AudioHandle {
        val ctor = AudioHandle::class.java.getDeclaredConstructor(ShortArray::class.java)
        ctor.isAccessible = true
        return ctor.newInstance(samples)
    }

    private val listener = object : WordListener {
        override fun ensureLoaded(): Boolean = true
        override fun transcribe(samples: ShortArray): String = "I sink"
    }

    @Test
    fun mispronouncedWordUsesPhonemeCueFromOpenLexicon() = runBlocking {
        val audio = sample()
        val eval = HybridEval(
            referenceProvider = { audio },
            asr = listener,
            wordCuesProvider = { mapOf("think" to "咬舌清音 /θ/：舌尖轻放在上下齿之间送气") }
        )
        val result = eval.evaluate("t1", "I think", "aud_tat_0001", handleOf(audio.copyOf()))
        assertTrue(result.wordVerdicts.isNotEmpty())
        assertTrue(result.corrections.any { it.contains("think") && it.contains("咬舌清音") })
        assertTrue(result.corrections.size <= 3)
    }

    @Test
    fun unrelatedWordCueIsNeverShown() = runBlocking {
        val audio = sample()
        val eval = HybridEval(
            referenceProvider = { audio },
            asr = listener,
            wordCuesProvider = { mapOf("station" to "咬舌清音 /θ/：不应出现在这里") }
        )
        val result = eval.evaluate("t2", "I think", "aud_tat_0001", handleOf(audio.copyOf()))
        assertTrue(result.corrections.none { it.contains("不应出现在这里") })
    }
}
