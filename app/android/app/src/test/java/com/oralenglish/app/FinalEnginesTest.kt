package com.oralenglish.app

import com.oralenglish.app.data.PairItem
import com.oralenglish.app.data.SyncSnapshotBuilder
import com.oralenglish.app.engine.InterleavingScheduler
import com.oralenglish.app.engine.MinimalPairEvaluator
import com.oralenglish.app.engine.SignalFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FinalEnginesTest {
    private fun tone(vararg freq: Int, durationSec: Double = 1.2): ShortArray {
        val sr = 16000
        val n = (sr * durationSec).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / sr
            val v = freq.sumOf { kotlin.math.sin(2.0 * Math.PI * it * t) } / maxOf(1, freq.size)
            (v * 11000).toInt().toShort()
        }
    }

    @Test
    fun w3FeaturesIncludeMfccAndProsodyAndSeparateSignals() {
        val a = SignalFeatures.extract(tone(440, 880))
        val b = SignalFeatures.extract(tone(440, 880))
        val c = SignalFeatures.extract(tone(180, 240))
        assertEquals(8, a.mfcc.size)
        assertTrue(a.durationSec > 1.0)
        assertTrue(a.voicedRatio > 0.5)
        assertTrue(a.breakdownTo(b).overall < 0.01)
        assertTrue(a.breakdownTo(c).overall > a.breakdownTo(b).overall)
        assertTrue(a.pauseRatio in 0.0..1.0)
        assertTrue(a.rhythmVariance >= 0.0)
    }

    @Test
    fun w3MinimalPairJudgeIsDeterministic() {
        val pair = PairItem("mp1_001", "ship", "sheep", "/ɪ/ vs /iː/", "A1")
        val evaluator = MinimalPairEvaluator(Random(42))
        val q = evaluator.nextQuestion(pair)
        assertTrue(q.word == "ship" || q.word == "sheep")
        val right = evaluator.judge(q, q.expectedSide)
        val wrong = evaluator.judge(q, if (q.expectedSide == "a") "b" else "a")
        assertTrue(right.correct)
        assertFalse(wrong.correct)
        assertTrue(right.nextStep.isNotBlank() && wrong.nextStep.isNotBlank())
        assertEquals(q.evidenceId, right.evidenceId)
    }

    @Test
    fun w4InterleavingAlternatesDomains() {
        val ids = listOf("a1", "a2", "a3", "b1", "b2", "b3", "c1", "c2")
        val schedule = InterleavingScheduler.schedule(
            dueIds = listOf("a1", "a2", "a3"),
            candidateIds = ids,
            domainOf = { it.take(1) },
            cefrOf = { "A1" },
            targetCount = 8
        )
        assertEquals(8, schedule.size)
        assertEquals(ids.toSet(), schedule.toSet())
        for (i in 1 until schedule.size) {
            assertFalse("adjacent items must not share a domain", schedule[i].take(1) == schedule[i - 1].take(1))
        }
    }

    @Test
    fun w5HourBucketAndBandMappingConformToSchema() {
        // Fixed epoch obtained from `date -u -d 2026-12-26T10:00:00Z +%s` (never hand-computed).
        assertEquals("2026-12-26T10:00:00Z", SyncSnapshotBuilder.hourBucket(1798279200000L))
        // Independent derivation: minutes and seconds must be truncated, never rounded, in UTC.
        val cal = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"))
        cal.clear()
        cal.set(2026, java.util.Calendar.DECEMBER, 26, 23, 47, 59)
        val derived = String.format(java.util.Locale.US, "%04d-%02d-%02dT%02d:00:00Z",
            cal.get(java.util.Calendar.YEAR), cal.get(java.util.Calendar.MONTH) + 1,
            cal.get(java.util.Calendar.DAY_OF_MONTH), cal.get(java.util.Calendar.HOUR_OF_DAY))
        assertEquals(derived, SyncSnapshotBuilder.hourBucket(cal.timeInMillis))
        assertEquals("A1", SyncSnapshotBuilder.allowedBand("A1"))
        // A composite band is reported at its lower bound: never overstate a level.
        assertEquals("B1", SyncSnapshotBuilder.allowedBand("B1–B2"))
        assertEquals("data_accumulating", SyncSnapshotBuilder.allowedBand("data_accumulating"))
        assertEquals(null, SyncSnapshotBuilder.allowedBand("C2"))
    }
}
