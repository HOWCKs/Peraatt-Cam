package com.howcks.peraattcam.lut

import android.graphics.Bitmap
import kotlin.math.max
import kotlin.math.min

/**
 * Real 3D `.cube` LUT parser and CPU trilinear evaluator.
 * Supports LUT_3D_SIZE, DOMAIN_MIN / DOMAIN_MAX, TITLE and arbitrary grid sizes (2..65).
 */
data class CubeLut(
    val title: String?,
    val size: Int,
    val domainMin: FloatArray,
    val domainMax: FloatArray,
    /** Flat RGB triplets in blue-fastest order: index = (ri * size + gi) * size + bi. */
    val values: FloatArray
) {
    init {
        require(size in 2..65) { "Unsupported LUT_3D_SIZE: $size" }
        require(domainMin.size == 3 && domainMax.size == 3) { "Domain must have 3 components" }
        require(values.size == size * size * size * 3) {
            "Expected ${size * size * size} RGB triplets, got ${values.size / 3}"
        }
    }

    fun apply(bitmap: Bitmap): Bitmap {
        val width = bitmap.width
        val height = bitmap.height
        val pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
        applyToArgb(pixels)
        val out = bitmap.copy(bitmap.config ?: Bitmap.Config.ARGB_8888, false)
        out.setPixels(pixels, 0, width, 0, 0, width, height)
        return out
    }

    /** Maps every pixel through the LUT, preserving the alpha channel. */
    fun applyToArgb(pixels: IntArray) {
        val n = size - 1
        val spanR = max(domainMax[0] - domainMin[0], 1e-6f)
        val spanG = max(domainMax[1] - domainMin[1], 1e-6f)
        val spanB = max(domainMax[2] - domainMin[2], 1e-6f)
        for (i in pixels.indices) {
            val argb = pixels[i]
            val r = ((argb ushr 16) and 0xFF) / 255f
            val g = ((argb ushr 8) and 0xFF) / 255f
            val b = (argb and 0xFF) / 255f

            val fr = clamp01((r - domainMin[0]) / spanR) * n
            val fg = clamp01((g - domainMin[1]) / spanG) * n
            val fb = clamp01((b - domainMin[2]) / spanB) * n
            val r0 = fr.toInt().coerceAtMost(n - 1)
            val g0 = fg.toInt().coerceAtMost(n - 1)
            val b0 = fb.toInt().coerceAtMost(n - 1)
            val dr = fr - r0
            val dg = fg - g0
            val db = fb - b0

            val c000 = triplet(r0, g0, b0)
            val c100 = triplet(r0 + 1, g0, b0)
            val c010 = triplet(r0, g0 + 1, b0)
            val c110 = triplet(r0 + 1, g0 + 1, b0)
            val c001 = triplet(r0, g0, b0 + 1)
            val c101 = triplet(r0 + 1, g0, b0 + 1)
            val c011 = triplet(r0, g0 + 1, b0 + 1)
            val c111 = triplet(r0 + 1, g0 + 1, b0 + 1)

            val outR = lerp8(c000[0], c100[0], c010[0], c110[0], c001[0], c101[0], c011[0], c111[0], dr, dg, db)
            val outG = lerp8(c000[1], c100[1], c010[1], c110[1], c001[1], c101[1], c011[1], c111[1], dr, dg, db)
            val outB = lerp8(c000[2], c100[2], c010[2], c110[2], c001[2], c101[2], c011[2], c111[2], dr, dg, db)

            pixels[i] = (argb and 0xFF000000.toInt()) or (outR shl 16) or (outG shl 8) or outB
        }
    }

    private fun triplet(ri: Int, gi: Int, bi: Int): FloatArray {
        val idx = ((ri * size + gi) * size + bi) * 3
        return floatArrayOf(values[idx], values[idx + 1], values[idx + 2])
    }

    companion object {
        fun parse(text: String): CubeLut {
            var title: String? = null
            var size: Int? = null
            var domainMin = floatArrayOf(0f, 0f, 0f)
            var domainMax = floatArrayOf(1f, 1f, 1f)
            val triples = ArrayList<Float>(4096)

            text.lineSequence().forEach raw@{ raw ->
                val line = raw.substringBefore('#').trim()
                if (line.isEmpty()) return@raw
                val parts = line.split(Regex("\\s+"))
                when (parts[0].uppercase()) {
                    "TITLE" -> title = line.substringAfter(parts[0]).trim().trim('"')
                    "LUT_3D_SIZE" -> {
                        require(parts.size >= 2) { "LUT_3D_SIZE missing value" }
                        size = parts[1].toIntOrNull()?.takeIf { it in 2..65 }
                            ?: throw IllegalArgumentException("Invalid LUT_3D_SIZE: ${parts[1]}")
                    }
                    "DOMAIN_MIN" -> domainMin = parseTriple(parts, "DOMAIN_MIN")
                    "DOMAIN_MAX" -> domainMax = parseTriple(parts, "DOMAIN_MAX")
                    "LUT_1D_SIZE", "LUT_1D_INPUT_RANGE" ->
                        throw IllegalArgumentException("Only 3D .cube LUTs are supported")
                    else -> {
                        if (parts.size >= 3) {
                            val r = parts[0].toFloatOrNull()
                            val g = parts[1].toFloatOrNull()
                            val b = parts[2].toFloatOrNull()
                            if (r != null && g != null && b != null) {
                                triples.add(r); triples.add(g); triples.add(b)
                            }
                        }
                    }
                }
            }
            val s = size ?: throw IllegalArgumentException("Missing LUT_3D_SIZE")
            val expected = s * s * s * 3
            require(triples.size == expected) {
                "Expected $expected LUT values for size $s, found ${triples.size}"
            }
            return CubeLut(title, s, domainMin, domainMax, triples.toFloatArray())
        }

        private fun parseTriple(parts: List<String>, name: String): FloatArray {
            require(parts.size >= 4) { "$name requires 3 values" }
            return floatArrayOf(
                parts[1].toFloatOrNull() ?: throw IllegalArgumentException("Invalid $name"),
                parts[2].toFloatOrNull() ?: throw IllegalArgumentException("Invalid $name"),
                parts[3].toFloatOrNull() ?: throw IllegalArgumentException("Invalid $name")
            )
        }

        private fun clamp01(v: Float): Float = max(0f, min(1f, v))

        private fun lerp8(
            c000: Float, c100: Float, c010: Float, c110: Float,
            c001: Float, c101: Float, c011: Float, c111: Float,
            dr: Float, dg: Float, db: Float
        ): Int {
            val x00 = c000 + (c100 - c000) * dr
            val x10 = c010 + (c110 - c010) * dr
            val x01 = c001 + (c101 - c001) * dr
            val x11 = c011 + (c111 - c011) * dr
            val y0 = x00 + (x10 - x00) * dg
            val y1 = x01 + (x11 - x01) * dg
            val v = y0 + (y1 - y0) * db
            return max(0, min(255, (clamp01(v) * 255f + 0.5f).toInt()))
        }
    }
}
