package com.howcks.peraattcam.ui.actionplate

import java.util.Locale
import kotlin.math.roundToInt

object CameraFormatting {
    /** Real shutter-speed label from SENSOR_EXPOSURE_TIME in nanoseconds. */
    fun shutter(exposureNs: Long): String {
        if (exposureNs <= 0L) return "--"
        val seconds = exposureNs / 1_000_000_000.0
        return when {
            seconds >= 1.0 -> String.format(Locale.US, "%.1fs", seconds)
            else -> {
                val denom = (1_000_000_000.0 / seconds).roundToInt()
                if (denom >= 1000) "1/${(denom / 1000.0).roundToInt()}k"
                else "1/$denom"
            }
        }
    }

    fun ev(value: Float): String = String.format(Locale.US, "%.1f", value)

    fun iso(value: Int): String = when {
        value <= 0 -> "--"
        value >= 1000 -> String.format(Locale.US, "%.1fK", value / 1000f)
        else -> value.toString()
    }

    fun elapsed(ms: Long): String {
        val total = (ms / 1000).coerceAtLeast(0)
        return "%02d:%02d".format(Locale.US, total / 60, total % 60)
    }
}
