package com.oralenglish.app

import com.oralenglish.app.data.WavPcm16
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Guards the demo-clip reader against header-layout mistakes. A wrong byte offset here compiles,
 * passes every other test, and only shows up as "no demo audio" on a device.
 */
class WavPcm16Test {

    private val samples = shortArrayOf(0, 1, -1, 32767, -32768, 100, -100, 1234)

    @Test
    fun readsMonoPcm16Clip() {
        val clip = WavPcm16.parse(WavPcm16.encode(16000, samples))!!
        assertEquals(16000, clip.sampleRate)
        assertArrayEquals(samples, clip.samples)
    }

    @Test
    fun readsFieldOffsetsFromAHandBuiltHeader() {
        // Built byte by byte from the specification, independent of the encoder under test.
        val data = ByteArray(44 + samples.size * 2)
        "RIFF".toByteArray().copyInto(data, 0)
        "WAVE".toByteArray().copyInto(data, 8)
        "fmt ".toByteArray().copyInto(data, 12)
        "data".toByteArray().copyInto(data, 36)
        fun u32(o: Int, v: Int) { for (i in 0 until 4) data[o + i] = (v ushr (8 * i)).toByte() }
        fun u16(o: Int, v: Int) { data[o] = v.toByte(); data[o + 1] = (v shr 8).toByte() }
        u32(4, data.size - 8); u32(16, 16); u16(20, 1); u16(22, 1)
        u32(24, 16000); u32(28, 32000); u16(32, 2); u16(34, 16); u32(40, samples.size * 2)
        samples.forEachIndexed { i, s -> data[44 + 2 * i] = s.toByte(); data[45 + 2 * i] = (s.toInt() shr 8).toByte() }

        val clip = WavPcm16.parse(data)!!
        assertEquals(16000, clip.sampleRate)
        assertArrayEquals(samples, clip.samples)
    }

    @Test
    fun skipsExtraChunksBeforeData() {
        val list = listOf("LIST" to ByteArray(5) { 65 }, "junk" to ByteArray(3))
        val clip = WavPcm16.parse(WavPcm16.encode(8000, samples, extraChunks = list))!!
        assertEquals(8000, clip.sampleRate)
        assertArrayEquals(samples, clip.samples)
    }

    @Test
    fun rejectsStereoAndOtherDepths() {
        val stereo = WavPcm16.encode(16000, samples).also { it[23] = 2 }
        assertNull(WavPcm16.parse(stereo))
        val eightBit = WavPcm16.encode(16000, samples).also { it[35] = 8 }
        assertNull(WavPcm16.parse(eightBit))
    }

    @Test
    fun rejectsTruncatedAndForeignFiles() {
        assertNull(WavPcm16.parse(ByteArray(10)))
        assertNull(WavPcm16.parse("not a wav file at all".toByteArray()))
        val truncated = WavPcm16.encode(16000, samples).copyOf(50)
        assertNull(WavPcm16.parse(truncated))
    }

    @Test
    fun everyBundledDemoClipInV1IsReadable() {
        withZip { zip ->
            val dir = "assets/content/audio/1.0"
            val manifest = zip.getInputStream(zip.getEntry("$dir/audio_manifest.json")).readBytes().toString(Charsets.UTF_8)
            val ids = Regex("\"asset_id\"\\s*:\\s*\"([^\"]+)\"").findAll(manifest).map { it.groupValues[1] }.toList()
            assertEquals(168, ids.size)
            for (id in ids) {
                val bytes = zip.getInputStream(zip.getEntry("$dir/${id.removePrefix("aud_")}.wav")).readBytes()
                val clip = WavPcm16.parse(bytes)
                assertTrue("clip $id is not mono PCM16", clip != null && clip.sampleRate == 16000 && clip.samples.size > 1600)
            }
        }
    }

    private fun <T> withZip(block: (java.util.zip.ZipFile) -> T): T {
        val apk = listOf(File("build/outputs/apk/debug/app-debug.apk"), File("app/build/outputs/apk/debug/app-debug.apk"))
            .firstOrNull { it.isFile }
        org.junit.Assume.assumeTrue("APK not built yet; run assembleDebug first", apk != null)
        return java.util.zip.ZipFile(apk!!).use(block)
    }
}

private typealias File = java.io.File
