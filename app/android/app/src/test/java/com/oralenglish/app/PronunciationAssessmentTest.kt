package com.oralenglish.app

import com.oralenglish.app.data.ImportedSentenceParser
import com.oralenglish.app.data.ImportedVoiceSynthesizer
import com.oralenglish.app.engine.PronunciationAssessment
import com.oralenglish.app.engine.PronunciationScorer
import com.oralenglish.app.engine.SignalFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 2.0 pronunciation feedback contract: per-word verdicts, accuracy and imported-text splitting. */
class PronunciationAssessmentTest {

    private fun features(durationSec: Double = 2.0, pauseRatio: Double = 0.18): SignalFeatures =
        SignalFeatures(durationSec, 1.0 - pauseRatio, FloatArray(10) { 0.5f }, 0.1, 0.01, 0.3,
            pauseRatio = pauseRatio, rhythmVariance = 0.05, speechRate = 4.0)

    @Test
    fun exactRepeatProducesAllOkVerdictsAndHighAccuracy() {
        val text = "Could I have the bill please"
        val report = PronunciationScorer.align(text, text)
        val bd = PronunciationAssessment.assess(report, features(), SignalFeatures.Breakdown(
            0.05, 0.05, 0.05, 0.05, 0.05, 0.05))
        assertEquals(report.targetWords.size, report.verdicts.size)
        assertTrue(bd.accuracy >= 95)
        assertEquals(PronunciationAssessment.Verdict.ACCURATE, bd.verdict)
        assertTrue(report.verdicts.all { it.status == PronunciationScorer.WordStatus.OK })
        assertTrue(bd.corrections.isEmpty())
        assertEquals(4, PronunciationAssessment.accuracyToBand(bd.accuracy))
    }

    @Test
    fun minimalPairMixUpIsMarkedAsPolishWithStandInWord() {
        val report = PronunciationScorer.align("ship", "sheep")
        assertEquals(1, report.verdicts.size)
        assertEquals(PronunciationScorer.WordStatus.NEEDS_WORK, report.verdicts[0].status)
        assertEquals("sheep", report.verdicts[0].heard)
        val bd = PronunciationAssessment.assess(report, features(), null)
        assertTrue(bd.accuracy < 90)
        assertEquals(1, bd.corrections.size)
        assertTrue(bd.corrections[0].contains("ship") && bd.corrections[0].contains("sheep"))
    }

    @Test
    fun missingWordIsMarkedAndAccuracyDrops() {
        val perfect = PronunciationScorer.align("I would like a cup of tea", "I would like a cup of tea")
        val broken = PronunciationScorer.align("I would like a cup of tea", "I would like a cup of")
        val a = PronunciationAssessment.assess(perfect, features(), null)
        val b = PronunciationAssessment.assess(broken, features(), null)
        assertTrue(a.accuracy > b.accuracy)
        assertEquals(PronunciationScorer.WordStatus.MISSED, broken.verdicts.last().status)
        assertTrue(b.corrections.any { it.contains("tea") })
        assertTrue(b.completeness < a.completeness)
    }

    @Test
    fun verdictThresholdsAreOrdered() {
        assertEquals(PronunciationAssessment.Verdict.ACCURATE, PronunciationAssessment.verdictOf(90))
        assertEquals(PronunciationAssessment.Verdict.ALMOST, PronunciationAssessment.verdictOf(75))
        assertEquals(PronunciationAssessment.Verdict.NEEDS_PRACTICE, PronunciationAssessment.verdictOf(60))
        assertEquals(PronunciationAssessment.Verdict.START_WITH_LISTENING, PronunciationAssessment.verdictOf(59))
    }

    @Test
    fun withoutWordListenerItNeverFabricatesPerWordVerdicts() {
        val bd = PronunciationAssessment.assess(null, features(), SignalFeatures.Breakdown(
            0.1, 0.1, 0.1, 0.1, 0.1, 0.1))
        assertTrue(bd.corrections.isEmpty())
        assertTrue(bd.nextStep.contains("示范音"))
        assertTrue(bd.accuracy in 0..100)
    }

    @Test
    fun importedTextSplitsIntoCleanUniqueSentences() {
        val raw = "Good morning. Good morning!\nCould you say that again, please?\n!!!\n" +
            "This is a very long sentence with far more than thirty words in total so it should be trimmed " +
            "to the maximum allowed length for a single repeat practice item."
        val parsed = ImportedSentenceParser.parse(raw)
        assertEquals(3, parsed.size)
        assertEquals("Good morning.", parsed[0].text)
        assertTrue(parsed[0].id.startsWith("imp_"))
        assertEquals(parsed[0].id, ImportedSentenceParser.parse("Good morning.").first().id)
        assertTrue(ImportedSentenceParser.words(parsed[2].text).size <= ImportedSentenceParser.MAX_WORDS)
        assertFalse(parsed.any { it.text.contains("!!!") })
    }

    @Test
    fun importedTextRespectsCaps() {
        val many = (1..60).joinToString("\n") { "Sentence number $it is ready to practice." }
        assertEquals(ImportedSentenceParser.MAX_SENTENCES, ImportedSentenceParser.parse(many).size)
        val huge = "Hello there. ".repeat(2000)
        assertTrue(ImportedSentenceParser.parse(huge).isNotEmpty())
    }

    @Test
    fun resampleTo16kKeepsDurationAndIsIdentityAtTargetRate() {
        val src = ShortArray(2400) { (it * 37 % 10000).toShort() }
        assertEquals(src, ImportedVoiceSynthesizer.resampleTo16k(src, 16000))
        val converted = ImportedVoiceSynthesizer.resampleTo16k(src, 24000)
        assertEquals(1600, converted.size)
        assertTrue(converted.any { it != 0.toShort() })
    }
}
