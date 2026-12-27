package com.oralenglish.app.engine

import com.oralenglish.app.data.DsrRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExperimentAssignerTest {

    private val user = "lu_0123456789abcdef0123456789abcdef"

    @Test
    fun assignmentIsStableForTheSameLearner() {
        val a = ExperimentAssigner.assignAll(user)
        val b = ExperimentAssigner.assignAll(user)
        assertEquals(a, b)
        assertEquals(ExperimentAssigner.EXPERIMENTS.toSet(), a.keys)
        assertTrue(a.values.all { it == "A" || it == "B" })
    }

    @Test
    fun optingOutPutsEveryExperimentOnTheDefaultSide() {
        val m = ExperimentAssigner.assignAll(user, optedOut = true)
        assertTrue(m.values.all { it == "A" })
    }

    @Test
    fun minorsNeverEnterTheTwoPraiseLayerExperiments() {
        val m = ExperimentAssigner.assignAll(user, minorMode = true)
        assertEquals("A", m["AB-05"])
        assertEquals("A", m["AB-06"])
    }

    @Test
    fun differentLearnersDoNotAllLandInTheSameGroup() {
        val groupB = (0 until 400).count { ExperimentAssigner.assign("AB-01", "lu_$it") == "B" }
        // With 400 learners a fair split lands close to 200; anything extreme means the hash is broken.
        assertTrue("expected a rough half, got $groupB of 400", groupB in 140..260)
    }

    @Test
    fun theSameLearnerIsNotPutOnOneSideForEveryExperiment() {
        val sides = (0 until 60).flatMap { i ->
            val id = "lu_" + "x".repeat(8) + i
            ExperimentAssigner.assignAll(id).values
        }.toSet()
        // Across many learners both sides must appear for every experiment id.
        assertEquals(setOf("A", "B"), sides)
    }

    @Test
    fun aRateWithNoDenominatorIsReportedAsNoDataNotZeroPercent() {
        val arms = ExperimentAssigner.summarize("AB-03") { v, t ->
            if (v == "A" && t == "session_complete") ExperimentAssigner.Figures(4) else ExperimentAssigner.Figures()
        }
        val a = arms.first { it.variant == "A" }
        val retry = a.metrics.first { it.label == "修复重试率" }
        // 0 retries out of 4 is a real 0% ...
        assertEquals(0.0, retry.rate!!, 0.0)
        val b = arms.first { it.variant == "B" }
        // ... but no completed rounds at all is "no data", never 0%.
        assertNull(b.metrics.first { it.label == "修复重试率" }.rate)
        assertEquals(0, b.completes)
    }

    @Test
    fun meansAverageTheStoredValues() {
        val arms = ExperimentAssigner.summarize("AB-02") { v, t ->
            if (v == "A" && t == "first_attempt") ExperimentAssigner.Figures(2, 6.0) else ExperimentAssigner.Figures()
        }
        assertEquals(3.0, arms[0].metrics.first { it.label == "首次尝试平均分档" }.mean!!, 0.0)
        assertNull(arms[1].metrics.first { it.label == "首次尝试平均分档" }.mean)
    }

    @Test
    fun everyExperimentHasAtLeastOneMetric() {
        ExperimentAssigner.EXPERIMENTS.forEach { id ->
            val arms = ExperimentAssigner.summarize(id) { _, _ -> ExperimentAssigner.Figures(1, 1.0) }
            assertTrue(id, arms.all { it.metrics.isNotEmpty() })
        }
    }
}

class SchedulingVariantTest {

    private fun row(q: Int) = DsrRow("ck1_001", 0.5, 4.0, 0.9, 0L, 3, 0)

    @Test
    fun theShorterIntervalGroupIsScheduledSoonerButNotAbsurdlySo() {
        val now = 1_000_000L
        val standard = DsrScheduler.update(row(4), 4, now, intervalScale = 1.0)
        val short = DsrScheduler.update(row(4), 4, now, intervalScale = 0.6)
        assertTrue(short.dueAt < standard.dueAt)
        assertEquals(0.6, (short.dueAt - now).toDouble() / (standard.dueAt - now), 0.001)
        // Growth of stability itself is identical in both groups; only the calendar differs.
        assertEquals(standard.stability, short.stability, 0.0)
    }

    @Test
    fun anExtremeScaleIsKeptWithinSanityBounds() {
        val now = 0L
        val tiny = DsrScheduler.update(row(4), 4, now, intervalScale = 0.001)
        val huge = DsrScheduler.update(row(4), 4, now, intervalScale = 50.0)
        assertTrue(tiny.dueAt > 0)
        assertTrue(huge.dueAt <= now + 120L * 2 * 24 * 3600 * 1000)
    }

    @Test
    fun blockedOrderingKeepsOneTopicTogetherWhileInterleavingSplits() {
        val ids = listOf("a1", "a2", "b1", "b2", "c1", "c2")
        val domain = { id: String -> id.substring(0, 1) }
        val cefr = { _: String -> "A1" }
        val blocked = InterleavingScheduler.schedule(emptyList(), ids, domain, cefr, targetCount = 6, interleave = false)
        assertEquals(ids, blocked)
        assertEquals(listOf("a", "a", "b", "b", "c", "c"), blocked.map(domain))
        val mixed = InterleavingScheduler.schedule(emptyList(), ids, domain, cefr, targetCount = 6, interleave = true)
        assertEquals(6, mixed.size)
        assertEquals(6, mixed.toSet().size)
        assertTrue(mixed.zipWithNext().any { (x, y) -> domain(x) != domain(y) })
        assertNotNull(mixed.first())
    }
}
