package com.oralenglish.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Scoring rules that sit between the on-device recognizer and the feedback shown to the learner. */
class PronunciationScoringTest {

    @Test
    fun exactSentenceMatchesWordForWord() {
        val r = PronunciationScorer.align("Excuse me, where is the nearest station?", "Excuse me, where is the nearest station?")
        assertTrue(r.fullyMatched)
        assertEquals(1.0, r.coverage, 0.0)
        assertEquals(0, r.extraCount)
    }

    @Test
    fun punctuationAndCaseAreIgnored() {
        val r = PronunciationScorer.align("Could I have the bill, please?", "could i have the bill please")
        assertTrue(r.fullyMatched)
    }

    @Test
    fun skippedWordsAreReportedAsMissing() {
        val r = PronunciationScorer.align("Excuse me, where is the nearest station?", "excuse me where the station")
        assertEquals(listOf("is", "nearest"), r.missingWords)
        assertTrue(r.confusions.isEmpty())
        assertEquals(5.0 / 7.0, r.coverage, 1e-9)
    }

    @Test
    fun aMinimalPairMixUpBecomesASingleConfusion() {
        val r = PronunciationScorer.align("ship", "sheep")
        assertEquals(1, r.confusions.size)
        assertEquals("ship", r.confusions[0].target)
        assertEquals("sheep", r.confusions[0].heard)
        assertEquals(0, r.extraCount)
        assertEquals(0.0, r.coverage, 0.0)
    }

    @Test
    fun extraWordsAreCountedButTargetStillMatches() {
        val r = PronunciationScorer.align("Where is the station?", "where is the train station today")
        assertTrue(r.fullyMatched)
        assertEquals(2, r.extraCount)
    }

    @Test
    fun aWrongWordPlusASkippedWordReportsBoth() {
        val r = PronunciationScorer.align("I ship it", "I sheep")
        assertEquals(listOf("ship", "it"), r.missingWords)
        assertEquals("sheep", r.confusions[0].heard)
        assertEquals(0, r.extraCount)
    }

    @Test
    fun emptyHeardTextMeansNothingMatched() {
        val r = PronunciationScorer.align("Good morning", "")
        assertFalse(r.fullyMatched)
        assertEquals(2, r.missingWords.size)
    }

    @Test
    fun reportNeverCarriesTheHeardSentence() {
        val r = PronunciationScorer.align("a cup of tea", "a cup of coffee please")
        // Only the stand-in word for a missing target word may appear; "please" must not.
        assertNull(r.confusions.firstOrNull { it.heard == "please" })
        assertEquals("coffee", r.confusions[0].heard)
        assertEquals(1, r.extraCount)
        assertTrue(r.missingWords.contains("tea"))
    }

    @Test
    fun coverageBandsFollowTheDocumentedThresholds() {
        assertEquals(4, HybridEval.coverageBand(1.0))
        assertEquals(4, HybridEval.coverageBand(0.9))
        assertEquals(3, HybridEval.coverageBand(0.7))
        assertEquals(2, HybridEval.coverageBand(0.5))
        assertEquals(1, HybridEval.coverageBand(0.25))
        assertEquals(0, HybridEval.coverageBand(0.1))
    }

    @Test
    fun soundListenerCanMoveTheBandByOnlyOneStep() {
        // Right words, very uneven delivery: one step down, not more.
        assertEquals(3, HybridEval.combine(4, 1))
        // Words mostly missed but close to the demo in sound: one step up, not more.
        assertEquals(1, HybridEval.combine(0, 4))
        // Small disagreement: the word listener decides.
        assertEquals(3, HybridEval.combine(3, 2))
        assertEquals(3, HybridEval.combine(3, 4))
        assertEquals(2, HybridEval.combine(2, 3))
        // Without one listener the other stands alone.
        assertEquals(4, HybridEval.combine(4, null))
        assertEquals(2, HybridEval.combine(null, 2))
    }

    @Test
    fun openAnswersAreGradedByUnderstandableWordsAndPausing() {
        assertEquals(0, HybridEval.openBand(0, 0.2))
        assertEquals(1, HybridEval.openBand(2, 0.2))
        assertEquals(2, HybridEval.openBand(6, 0.2))
        assertEquals(3, HybridEval.openBand(10, 0.2))
        assertEquals(4, HybridEval.openBand(16, 0.3))
        // Long pauses cost one step once something was said.
        assertEquals(1, HybridEval.openBand(6, 0.7))
        assertEquals(2, HybridEval.openBand(16, 0.6))
        // Nothing understandable stays at zero whatever the pausing.
        assertEquals(0, HybridEval.openBand(0, 0.9))
    }
}
