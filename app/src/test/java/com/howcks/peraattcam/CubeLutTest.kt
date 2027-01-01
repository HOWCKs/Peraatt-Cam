package com.howcks.peraattcam

import com.howcks.peraattcam.lut.CubeLut
import com.howcks.peraattcam.ui.actionplate.CameraFormatting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CubeLutTest {

    private fun identityCube(size: Int): String = buildString {
        appendLine("TITLE \"Identity\"")
        appendLine("LUT_3D_SIZE $size")
        appendLine("DOMAIN_MIN 0.0 0.0 0.0")
        appendLine("DOMAIN_MAX 1.0 1.0 1.0")
        for (r in 0 until size) for (g in 0 until size) for (b in 0 until size) {
            appendLine("${r / (size - 1).toFloat()} ${g / (size - 1).toFloat()} ${b / (size - 1).toFloat()}")
        }
    }

    @Test
    fun parsesIdentityLutAndPreservesPixels() {
        val lut = CubeLut.parse(identityCube(2))
        assertEquals("Identity", lut.title)
        assertEquals(2, lut.size)
        val pixels = intArrayOf(0xFF000000.toInt(), 0xFF336699.toInt(), 0xFFFFFFFF.toInt())
        val original = pixels.copyOf()
        lut.applyToArgb(pixels)
        assertPixelsEqual(original, pixels)
    }

    @Test
    fun rejectsMalformedCube() {
        assertThrows(IllegalArgumentException::class.java) { CubeLut.parse("LUT_3D_SIZE 2\n0 0 0\n") }
        assertThrows(IllegalArgumentException::class.java) { CubeLut.parse("TITLE \"No size\"\n0 0 0\n") }
        assertThrows(IllegalArgumentException::class.java) { CubeLut.parse("LUT_3D_SIZE 1\n0 0 0\n") }
    }

    @Test
    fun domainAndBrightnessTransformAreApplied() {
        val lut = CubeLut.parse(buildString {
            appendLine("LUT_3D_SIZE 2")
            appendLine("DOMAIN_MIN 0.0 0.0 0.0")
            appendLine("DOMAIN_MAX 1.0 1.0 1.0")
            for (r in 0 until 2) for (g in 0 until 2) for (b in 0 until 2) {
                // Halve every channel.
                appendLine("${r * 0.5f} ${g * 0.5f} ${b * 0.5f}")
            }
        })
        val pixels = intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt())
        lut.applyToArgb(pixels)
        assertEquals(0xFF000000.toInt(), pixels[0])
        assertEquals(0xFF808080.toInt(), pixels[1])
    }

    private fun assertPixelsEqual(expected: IntArray, actual: IntArray) {
        assertEquals(expected.size, actual.size)
        expected.forEachIndexed { i, v -> assertEquals("pixel $i", v, actual[i]) }
    }

    @Test
    fun formatsRealTelemetry() {
        assertEquals("1/125", CameraFormatting.shutter(8_000_000L))
        assertEquals("1/12k", CameraFormatting.shutter(83_333_333L))
        assertEquals("2.0s", CameraFormatting.shutter(2_000_000_000L))
        assertEquals("--", CameraFormatting.shutter(0L))
        assertEquals("0.0", CameraFormatting.ev(0f))
        assertEquals("-1.3", CameraFormatting.ev(-1.333f))
        assertEquals("2.4K", CameraFormatting.iso(2400))
        assertEquals("800", CameraFormatting.iso(800))
        assertEquals("01:05", CameraFormatting.elapsed(65_000L))
    }
}
