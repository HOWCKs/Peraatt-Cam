package com.howcks.peraattcam.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Material tokens measured from the "Action Plate / Concept 096" reference. */
object PlateDesign {
    val Background = Color(0xFF000000)
    val PlateBorder = Color(0xFF161210)
    val BandTop = Color(0xFF000000)
    val BandLowerWarm = Color(0xFF3A231C)
    val BandLowerCharcoal = Color(0xFF1B1A1A)
    val ShutterFill = Color(0xFFD1D1CF)
    val ShutterRing = Color(0xFF050505)
    val Amber = Color(0xFFFFA24A)
    val Orange = Color(0xFFF15A2B)
    val SkOrange = Color(0xFFFF4A2A)
    val Readout = Color(0xFFECEAE7)
    val ReadoutLabel = Color(0xFF8A8683)
    val Tick = Color(0xFF9C9793)
    val TickCenter = Color(0xFFFF5B36)
    val Surface = Color(0xFF141313)
    val SurfaceElevated = Color(0xFF1D1C1B)
    val TextPrimary = Color(0xFFF2EFEA)
    val TextSecondary = Color(0xFFA7A19B)
    val Divider = Color(0xFF2B2724)
    val Danger = Color(0xFFFF4A2A)

    val ArcSegments = listOf(
        Color(0xFF3B8BFF),
        Color(0xFF44D6E8),
        Color(0xFFF04DB8),
        Color(0xFFFF8A3D),
        Color(0xFF5FD98A)
    )
    val AccentAmber = Color(0xFFFFA24A)
    val AccentRed = Color(0xFFFF4A2A)
    val AccentSilver = Color(0xFFD8D6D2)
}

fun technicalStyle(size: TextUnit, fontWeight: FontWeight = FontWeight.Light, color: Color = PlateDesign.Readout): TextStyle =
    TextStyle(
        color = color,
        fontSize = size,
        fontWeight = fontWeight,
        letterSpacing = (size.value * 0.02f).sp,
        lineHeight = size * 1.1f,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None
        )
    )
