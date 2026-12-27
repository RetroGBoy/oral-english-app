package com.oralenglish.app

import com.oralenglish.app.data.WavPcm16
import com.oralenglish.app.engine.AudioHandle
import com.oralenglish.app.engine.EvalOutcome
import com.oralenglish.app.engine.HybridEval
import com.oralenglish.app.engine.PronunciationScorer
import com.oralenglish.app.engine.WordListener
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipFile

/**
 * End-to-end scoring check over real audio and real content bundled in the debug APK.
 * The recognizer is injected as a deterministic listener so the JVM test can verify the entire
 * HybridEval path (PCM -> features -> acoustic comparison -> word alignment -> verdict/corrections)
 * without native libraries or a device.
 */
class ScoringEndToEndTest {

    private fun apk(): File? = listOf(
        File("build/outputs/apk/debug/app-debug.apk"),
        File("app/build/outputs/apk/debug/app-debug.apk")
    ).firstOrNull { it.isFile }

    private data class Fixture(val target: String, val assetId: String, val samples: ShortArray)

    private fun fixture(zip: ZipFile): Fixture? {
        val lexicon = zip.getInputStream(zip.getEntry("assets/content/lexicon/chunk_seed_v1.0.json"))
            .readBytes().toString(Charsets.UTF_8)
        // org.json is stubbed on the JVM; extract the first item with a bundled audio asset textually.
        val blocks = lexicon.split(Regex("\\{\\s*\"id\""))
        for (block in blocks) {
            val en = Regex("\"en\"\\s*:\\s*\"([^\"]+)\"").find(block)?.groupValues?.get(1) ?: continue
            val asset = Regex("\"audio_asset_id\"\\s*:\\s*\"([^\"]+)\"").find(block)?.groupValues?.get(1)
                ?: continue
            val wav = "assets/content/audio/1.0/${asset.removePrefix("aud_")}.wav"
            val entry = zip.getEntry(wav) ?: continue
            val clip = WavPcm16.parse(zip.getInputStream(entry).readBytes()) ?: continue
            if (clip.samples.size >= HybridEval.MIN_SAMPLES) return Fixture(en, asset, clip.samples)
        }
        return null
    }

    private fun handleOf(samples: ShortArray): AudioHandle {
        val ctor = AudioHandle::class.java.getDeclaredConstructor(ShortArray::class.java)
        ctor.isAccessible = true
        return ctor.newInstance(samples)
    }

    @Test
    fun referenceClipThroughFullPipelineScoresAccurateWithAllWordsOk() = runBlocking {
        val file = apk()
        assumeTrue("APK not built yet; run assembleDebug first", file != null)
        val f = ZipFile(file!!).use { fixture(it) }
        assumeTrue("no usable bundled audio fixture", f != null)
        val eval = HybridEval(
            referenceProvider = { id -> if (id == f!!.assetId) f.samples else null },
            asr = object : WordListener {
                override fun ensureLoaded() = true
                override fun transcribe(samples: ShortArray) = f!!.target
            }
        )
        val result = eval.evaluate("e2e_ok", f!!.target, f.assetId, handleOf(f.samples))
        assertEquals(EvalOutcome.EVAL_OK, result.outcome)
        assertTrue("accuracy was ${result.accuracy}", result.accuracy != null && result.accuracy >= 90)
        assertEquals("accurate", result.verdict)
        assertTrue("expected all target words OK", result.wordVerdicts.all { it.status == PronunciationScorer.WordStatus.OK })
        assertTrue("similarity was ${result.similarity}", result.similarity != null && result.similarity >= 90)
        assertTrue(result.corrections.isEmpty())
    }

    @Test
    fun wrongWordThroughFullPipelineDropsAccuracyAndPointsAtTheWord() = runBlocking {
        val file = apk()
        assumeTrue("APK not built yet; run assembleDebug first", file != null)
        val f = ZipFile(file!!).use { fixture(it) }
        assumeTrue("no usable bundled audio fixture", f != null)
        val words = PronunciationScorer.words(f!!.target)
        assumeTrue("fixture too short", words.size >= 2)
        val heard = words.toMutableList().also { it[it.lastIndex] = "banana" }.joinToString(" ")
        val eval = HybridEval(
            referenceProvider = { id -> if (id == f.assetId) f.samples else null },
            asr = object : WordListener {
                override fun ensureLoaded() = true
                override fun transcribe(samples: ShortArray) = heard
            }
        )
        val good = HybridEval(
            referenceProvider = { id -> if (id == f.assetId) f.samples else null },
            asr = object : WordListener {
                override fun ensureLoaded() = true
                override fun transcribe(samples: ShortArray) = f.target
            }
        ).evaluate("e2e_ref", f.target, f.assetId, handleOf(f.samples))
        val bad = eval.evaluate("e2e_bad", f.target, f.assetId, handleOf(f.samples))
        assertTrue("good=${good.accuracy} bad=${bad.accuracy}", good.accuracy!! > bad.accuracy!!)
        assertTrue(bad.wordVerdicts.any { it.status == PronunciationScorer.WordStatus.MISSED && it.word == words.last() })
        assertTrue(bad.corrections.any { it.contains(words.last()) })
        assertTrue(bad.hintText.isNotBlank())
    }

    @Test
    fun noWordListenerNeverFabricatesPerWordVerdicts() = runBlocking {
        val file = apk()
        assumeTrue("APK not built yet; run assembleDebug first", file != null)
        val f = ZipFile(file!!).use { fixture(it) }
        assumeTrue("no usable bundled audio fixture", f != null)
        val eval = HybridEval(
            referenceProvider = { id -> if (id == f!!.assetId) f.samples else null },
            asr = null
        )
        val result = eval.evaluate("e2e_noasr", f!!.target, f.assetId, handleOf(f.samples))
        assertEquals(EvalOutcome.EVAL_OK, result.outcome)
        assertTrue(result.wordVerdicts.isEmpty())
        assertTrue(result.hintText.contains("示范音"))
        assertTrue(result.accuracy != null)
    }
}
