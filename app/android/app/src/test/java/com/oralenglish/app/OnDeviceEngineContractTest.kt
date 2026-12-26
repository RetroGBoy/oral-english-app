package com.oralenglish.app

import com.oralenglish.app.data.DsrRow
import com.oralenglish.app.engine.AbilityEstimator
import com.oralenglish.app.engine.AudioHandle
import com.oralenglish.app.engine.DsrScheduler
import com.oralenglish.app.engine.SignalFeatures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.Serializable

class OnDeviceEngineContractTest {
    private fun tone(vararg freq: Int, durationSec: Double = 1.0): ShortArray {
        val sr = 16000
        val n = (sr * durationSec).toInt()
        return ShortArray(n) { i ->
            val t = i.toDouble() / sr
            val v = freq.sumOf { kotlin.math.sin(2.0 * Math.PI * it * t) } / maxOf(1, freq.size)
            (v * 12000).toInt().toShort()
        }
    }

    @Test
    fun audioHandleIsNotSerializableAndReleases() {
        assertFalse(Serializable::class.java.isAssignableFrom(AudioHandle::class.java))
        val ctor = AudioHandle::class.java.getDeclaredConstructor(ShortArray::class.java)
        ctor.isAccessible = true
        val handle = ctor.newInstance(ShortArray(1600))
        handle.release()
        assertTrue(handle.isReleased())
    }

    @Test
    fun signalFeaturesAreDeterministicAndDistinguishSignals() {
        val a = SignalFeatures.extract(tone(440, 880))
        val b = SignalFeatures.extract(tone(440, 880))
        val c = SignalFeatures.extract(tone(180, 240))
        assertEquals(a.durationSec, b.durationSec, 1e-9)
        assertEquals(a.spectralCentroid, b.spectralCentroid, 1e-9)
        assertTrue(a.distanceTo(b) < 0.01)
        assertTrue(a.distanceTo(c) > a.distanceTo(b))
        assertTrue(a.voicedRatio > 0.5)
    }

    @Test
    fun dsrSchedulerMonotonicity() {
        val first = DsrScheduler.update(null, 3, 1_000_000L)
        val better = DsrScheduler.update(first, 4, 2_000_000L)
        val lapse = DsrScheduler.update(better, 0, 3_000_000L)
        assertTrue(better.stability > first.stability)
        assertEquals(1, first.reps)
        assertEquals(2, better.reps)
        assertEquals(1, lapse.lapses)
        assertTrue(lapse.stability < better.stability)
        assertTrue(better.dueAt > first.dueAt)
    }

    @Test
    fun abilityEstimatorRespectsMinSampleAndThetaDirection() {
        val insufficient = AbilityEstimator.estimate(9, listOf(4, 4, 4), emptyMap(), 0)
        assertEquals("data_accumulating", insufficient.levelBand)
        val sufficient = AbilityEstimator.estimate(12, listOf(3, 4, 3, 4), mapOf("active_review" to 12), 4)
        assertTrue(sufficient.levelBand != "data_accumulating")
        assertTrue(AbilityEstimator.updateTheta(0.0, 0.5, 1.0) > 0.0)
        assertTrue(AbilityEstimator.updateTheta(0.0, 0.5, 0.0) < 0.0)
    }
}
