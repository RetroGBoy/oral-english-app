package com.oralenglish.app

import com.oralenglish.app.engine.DictationEvaluator
import com.oralenglish.app.engine.PronunciationScorer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationEvaluatorTest {
    private val target = "This textbook is written in simple English."

    @Test
    fun exactAnswerScoresHundred() {
        val r = DictationEvaluator.evaluate(target, "This textbook is written in simple English")
        assertEquals(100, r.accuracy)
        assertEquals(4, r.quality)
        assertTrue(r.passed)
        assertTrue(r.wrongWords.isEmpty())
        assertEquals(com.oralenglish.app.engine.PronunciationScorer.words(target).size, r.verdicts.size)
    }

    @Test
    fun caseAndPunctuationAreIgnored() {
        val r = DictationEvaluator.evaluate(target, "this, textbook is written IN simple english!")
        assertEquals(100, r.accuracy)
        assertTrue(r.passed)
    }

    @Test
    fun spellingSlipIsNeedsWorkNotLostWord() {
        val r = DictationEvaluator.evaluate(target, "This textbook is writen in simple English")
        assertEquals(1, r.needsWorkCount)
        assertEquals(0, r.missedCount)
        assertEquals(listOf("written"), r.wrongWords)
        assertTrue(r.accuracy in 90..99)
        assertTrue(r.hint.contains("written"))
    }

    @Test
    fun droppedWordsLowerAccuracyAndQuality() {
        val r = DictationEvaluator.evaluate(target, "This textbook is in English")
        assertTrue(r.missedCount >= 2)
        assertFalse(r.passed)
        assertTrue(r.accuracy < 80)
        assertTrue(r.quality <= 2)
        assertTrue(r.wrongWords.contains("simple"))
    }

    @Test
    fun emptyAnswerDoesNotCrash() {
        val r = DictationEvaluator.evaluate(target, "")
        assertEquals(0, r.accuracy)
        assertEquals(0, r.quality)
        assertFalse(r.passed)
        assertEquals(com.oralenglish.app.engine.PronunciationScorer.words(target).size, r.missedCount)
    }

    @Test
    fun extraWordsArePenalised() {
        val exact = DictationEvaluator.evaluate(target, "This textbook is written in simple English")
        val extra = DictationEvaluator.evaluate(target, "This textbook is written in very simple English")
        assertTrue(extra.accuracy < exact.accuracy)
        assertEquals(1, extra.extraCount)
    }

    @Test
    fun verdictStatusesMatchUnderlyingAligner() {
        val r = DictationEvaluator.evaluate(target, "This textbook is written in simple English")
        assertTrue(r.verdicts.all { it.status == PronunciationScorer.WordStatus.OK })
    }
}
