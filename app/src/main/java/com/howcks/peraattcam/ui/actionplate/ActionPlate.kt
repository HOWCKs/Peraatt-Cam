package com.howcks.peraattcam.ui.actionplate

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.howcks.peraattcam.camera.CameraController
import com.howcks.peraattcam.data.AccentUi
import com.howcks.peraattcam.data.AppSettings
import com.howcks.peraattcam.data.ExposureUiMode
import com.howcks.peraattcam.ui.theme.PlateDesign
import com.howcks.peraattcam.ui.theme.technicalStyle
import kotlin.math.roundToInt

/**
 * Faithful reconstruction of the "Moment Pro Camera — Action Plate / Concept 096"
 * control surface. Every control drives a real Camera2 parameter or navigator action.
 */
@Composable
fun ActionPlate(
    settings: AppSettings,
    telemetry: CameraController.Telemetry,
    capabilities: CameraController.Capabilities?,
    lenses: List<CameraController.LensInfo>,
    recording: Boolean,
    recordingElapsedMs: Long,
    thumbnailUri: Uri?,
    onFlashClick: () -> Unit,
    onLookClick: () -> Unit,
    onEvSteps: (Int) -> Unit,
    onShutter: () -> Unit,
    onShutterLong: () -> Unit,
    onModeClick: () -> Unit,
    onExposureMode: (ExposureUiMode) -> Unit,
    onLensClick: () -> Unit,
    onThumbnailClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val scale = with(density) { 1.dp.toPx() }

    BoxWithConstraints(modifier = modifier) {
        val w = maxWidth - 20.dp
        val h = w / 2.44f
        val s = w.value / 360f // scales every text size to the reference proportions
        val evRange = capabilities?.evRange ?: (-6..6)
        val acc = when (settings.accent) {
            AccentUi.AMBER -> PlateDesign.Amber
            AccentUi.RED -> PlateDesign.Orange
            AccentUi.SILVER -> PlateDesign.AccentSilver
        }

        val thumbnailBitmap by produceState<android.graphics.Bitmap?>(null, thumbnailUri) {
            value = thumbnailUri?.let { uri ->
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        val raw = BitmapFactory.decodeStream(input)
                        val max = 160
                        val ratio = minOf(max.toFloat() / raw.width, max.toFloat() / raw.height, 1f)
                        android.graphics.Bitmap.createScaledBitmap(
                            raw, (raw.width * ratio).roundToInt().coerceAtLeast(1),
                            (raw.height * ratio).roundToInt().coerceAtLeast(1), true
                        ).also { raw.recycle() }
                    }
                }.getOrNull()
            }
        }

        Box(
            modifier = Modifier
                .size(w, h)
                .clip(RoundedCornerShape((w.value * 0.036f).dp))
                .background(PlateDesign.BandTop)
        ) {
            // Decorative geometry: bands, notch, arcs, ruler, dividers.
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cw = size.width
                val ch = size.height
                val outer = Path().apply {
                    val r = cw * 0.036f
                    addRoundRect(RoundRect(0f, 0f, cw, ch, CornerRadius(r), CornerRadius(r), CornerRadius(r), CornerRadius(r)))
                }
                clipPath(outer) {
                    drawRect(PlateDesign.BandTop, size = Size(cw, ch))

                    val lowerBrush = Brush.horizontalGradient(
                        0f to PlateDesign.BandLowerWarm,
                        0.55f to Color(0xFF2A1E1A),
                        1f to PlateDesign.BandLowerCharcoal
                    )
                    val topY = ch * 0.44f
                    val innerR = cw * 0.04f

                    // Left lower terrace with rounded top corners.
                    Path().apply {
                        moveTo(0f, ch)
                        lineTo(0f, topY + innerR)
                        quadraticTo(0f, topY, innerR, topY)
                        lineTo(cw * 0.36f - innerR, topY)
                        quadraticTo(cw * 0.36f, topY, cw * 0.36f, topY + innerR)
                        lineTo(cw * 0.36f, ch)
                        close()
                    }.let { drawPath(it, lowerBrush) }

                    // Right lower terrace with rounded top corners.
                    Path().apply {
                        moveTo(cw * 0.62f, ch)
                        lineTo(cw * 0.62f, topY + innerR)
                        quadraticTo(cw * 0.62f, topY, cw * 0.62f + innerR, topY)
                        lineTo(cw - innerR, topY)
                        quadraticTo(cw, topY, cw, topY + innerR)
                        lineTo(cw, ch)
                        close()
                    }.let { drawPath(it, lowerBrush) }

                    // Concave black surround for the overlapping shutter button.
                    drawCircle(
                        Color.Black,
                        radius = cw * 0.099f,
                        center = Offset(cw * 0.5f, ch * 0.38f)
                    )

                    // Vertical hairline next to the FVL dial.
                    drawLine(
                        Color(0x66FFFFFF),
                        start = Offset(cw * 0.176f, ch * 0.13f),
                        end = Offset(cw * 0.176f, ch * 0.31f),
                        strokeWidth = 1.dp.toPx()
                    )

                    // FVL amber arc.
                    val dial = cw * 0.095f
                    val fvlCx = cw * 0.09f
                    val fvlCy = ch * 0.22f
                    drawArc(
                        brush = Brush.linearGradient(
                            listOf(Color(0xFFF3632B), Color(0xFFFFB85C), Color(0xFFF3632B)),
                            start = Offset(fvlCx - dial / 2, fvlCy - dial / 2),
                            end = Offset(fvlCx + dial / 2, fvlCy + dial / 2)
                        ),
                        startAngle = 135f,
                        sweepAngle = 270f,
                        useCenter = false,
                        topLeft = Offset(fvlCx - dial / 2, fvlCy - dial / 2),
                        size = Size(dial, dial),
                        style = Stroke(width = cw * 0.0045f)
                    )

                    // Multicolor creative dial arc.
                    val crCx = cw * 0.285f
                    val crCy = ch * 0.22f
                    val crTop = Offset(crCx - dial / 2, crCy - dial / 2)
                    PlateDesign.ArcSegments.forEachIndexed { i, color ->
                        drawArc(
                            color = color,
                            startAngle = -90f + i * 72f + 4f,
                            sweepAngle = 64f,
                            useCenter = false,
                            topLeft = crTop,
                            size = Size(dial, dial),
                            style = Stroke(width = cw * 0.0042f)
                        )
                    }
                    drawCircle(Color(0xFFB9C7D6), radius = cw * 0.0035f,
                        center = Offset(crCx - dial / 2, crCy))
                    drawCircle(Color(0xFFFFFFFF), radius = cw * 0.0035f,
                        center = Offset(crCx + dial / 2, crCy))

                    // EV compensation ruler: 25 fine ticks, center highlight.
                    val tickCount = 25
                    val startX = cw * 0.40f
                    val endX = cw * 0.585f
                    val rulerY = ch * 0.22f
                    val centerIdx = 12
                    for (i in 0 until tickCount) {
                        val x = startX + (endX - startX) * i / (tickCount - 1)
                        val major = i % 4 == 0
                        val tickH = ch * (if (major) 0.075f else 0.045f)
                        val active = i == (centerIdx + settings.evSteps).coerceIn(0, tickCount - 1)
                        val isCenter = i == centerIdx
                        drawLine(
                            color = if (isCenter || active) PlateDesign.TickCenter else PlateDesign.Tick,
                            start = Offset(x, rulerY - tickH / 2),
                            end = Offset(x, rulerY + tickH / 2),
                            strokeWidth = cw * (if (isCenter || active) 0.0022f else 0.0012f)
                        )
                    }

                    // Hairline above the ISO readout.
                    drawLine(
                        Color(0x55FFFFFF),
                        start = Offset(cw * 0.855f, ch * 0.165f),
                        end = Offset(cw * 0.935f, ch * 0.165f),
                        strokeWidth = cw * 0.0012f
                    )

                    // Shutter button: black outer ring + pale disc + red recording arc.
                    val shCx = cw * 0.5f
                    val shCy = ch * 0.38f
                    val shR = cw * 0.09f
                    drawCircle(PlateDesign.ShutterRing, radius = shR + cw * 0.005f,
                        center = Offset(shCx, shCy))
                    drawCircle(PlateDesign.ShutterFill, radius = shR, center = Offset(shCx, shCy))
                    if (recording) {
                        drawCircle(
                            PlateDesign.Danger,
                            radius = shR - cw * 0.008f,
                            center = Offset(shCx, shCy),
                            style = Stroke(width = cw * 0.006f)
                        )
                    }
                }
                // Outer crisp border.
                drawPath(
                    outer,
                    color = PlateDesign.PlateBorder,
                    style = Stroke(width = with(density) { 1.5.dp.toPx() })
                )
            }

            // --- FVL dial overlay ---
            Box(
                modifier = Modifier
                    .size(w * 0.095f)
                    .offset(x = w * 0.09f - w * 0.0475f, y = h * 0.22f - w * 0.0475f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF24130E))
                    .clickable(onClick = onFlashClick),
                contentAlignment = Alignment.Center
            ) {
                Text("FVL", style = technicalStyle((13f * s).sp, FontWeight.Light, PlateDesign.Readout))
            }

            // --- Creative / Look dial overlay ---
            Box(
                modifier = Modifier
                    .size(w * 0.095f)
                    .offset(x = w * 0.285f - w * 0.0475f, y = h * 0.22f - w * 0.0475f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF0A0A0A))
                    .clickable(onClick = onLookClick),
                contentAlignment = Alignment.Center
            ) {
                VectorLightGlyph(size = w * 0.036f, color = PlateDesign.Readout)
            }

            // --- EV ruler drag target ---
            Box(
                modifier = Modifier
                    .size(w * 0.20f, h * 0.18f)
                    .offset(x = w * 0.39f, y = h * 0.13f)
                    .pointerInput(evRange) {
                        var carry = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { carry = 0f },
                            onHorizontalDrag = { _, amount ->
                                carry += amount
                                val stepPx = 10f
                                while (carry >= stepPx) {
                                    carry -= stepPx
                                    onEvSteps((settings.evSteps - 1).coerceIn(evRange.first, evRange.last))
                                }
                                while (carry <= -stepPx) {
                                    carry += stepPx
                                    onEvSteps((settings.evSteps + 1).coerceIn(evRange.first, evRange.last))
                                }
                            }
                        )
                    }
            )

            // --- Technical readouts: SS / EV / ISO (real CaptureResult telemetry) ---
            Readout(
                value = CameraFormatting.shutter(telemetry.exposureNs),
                label = "SS",
                x = w * 0.625f, y = h * 0.13f, width = w * 0.105f,
                size = w, height = h, scale = s
            )
            Readout(
                value = CameraFormatting.ev(if (settings.exposureMode == ExposureUiMode.S) telemetry.ev else 0f),
                label = "EV",
                x = w * 0.74f, y = h * 0.13f, width = w * 0.095f,
                size = w, height = h, scale = s
            )
            Readout(
                value = CameraFormatting.iso(
                    if (settings.exposureMode == ExposureUiMode.M) settings.manualIso else telemetry.iso
                ),
                label = "ISO",
                x = w * 0.845f, y = h * 0.175f, width = w * 0.10f,
                size = w, height = h, scale = s
            )

            // --- Shutter ---
            Box(
                modifier = Modifier
                    .size(w * 0.18f)
                    .offset(x = w * 0.41f, y = h * 0.38f - w * 0.09f)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onTap = { onShutter() },
                            onLongPress = { onShutterLong() }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                if (recording) {
                    Text(
                        CameraFormatting.elapsed(recordingElapsedMs),
                        style = technicalStyle((13f * s).sp, FontWeight.Medium, PlateDesign.Danger)
                    )
                }
            }

            // --- Last capture thumbnail ---
            Box(
                modifier = Modifier
                    .size(w * 0.098f)
                    .offset(x = w * 0.037f, y = h * 0.49f)
                    .clip(RoundedCornerShape((w.value * 0.022f).dp))
                    .background(Color(0xFF262322))
                    .clickable(onClick = onThumbnailClick),
                contentAlignment = Alignment.Center
            ) {
                val bmp = thumbnailBitmap
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Last capture",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    VectorFrameGlyph(size = w * 0.04f, color = PlateDesign.TextSecondary)
                }
            }

            // --- SK capture-mode badge ---
            Box(
                modifier = Modifier
                    .size(w * 0.14f, h * 0.22f)
                    .offset(x = w * 0.197f, y = h * 0.525f)
                    .clip(RoundedCornerShape((w.value * 0.022f).dp))
                    .background(Color(0xFF070707))
                    .clickable(onClick = onModeClick),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    "SK",
                    style = technicalStyle((24f * s).sp, FontWeight.Bold, PlateDesign.SkOrange)
                )
                Image(
                    bitmap = rememberSkCameraGlyph().asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .size(w * 0.032f)
                        .offset(x = w * 0.043f, y = -h * 0.003f)
                )
            }

            // --- M / S / I exposure selector ---
            Box(
                modifier = Modifier
                    .size(w * 0.152f, h * 0.22f)
                    .offset(x = w * 0.624f, y = h * 0.525f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF111010)),
                contentAlignment = Alignment.Center
            ) {
                val modes = listOf(ExposureUiMode.M, ExposureUiMode.S, ExposureUiMode.I)
                modes.forEachIndexed { idx, mode ->
                    val selected = settings.exposureMode == mode
                    val disabled = mode == ExposureUiMode.M && capabilities?.manualExposure == false
                    val labelX = (w * 0.044f) * (idx - 1)
                    Box(
                        modifier = Modifier
                            .size(w * 0.044f)
                            .offset(x = labelX)
                            .clip(RoundedCornerShape(50))
                            .background(if (selected) Color(0xFF343232) else Color.Transparent)
                            .clickable(enabled = !disabled) { onExposureMode(mode) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            mode.name,
                            color = when {
                                disabled -> Color(0xFF4A4745)
                                selected -> PlateDesign.Readout
                                else -> PlateDesign.ReadoutLabel
                            },
                            style = technicalStyle((12f * s).sp, if (selected) FontWeight.Normal else FontWeight.Light)
                        )
                    }
                }
            }

            // --- Lens / secondary round button ---
            val activeLens = lenses.firstOrNull { it.id == settings.lensId }
            Box(
                modifier = Modifier
                    .size(w * 0.098f)
                    .offset(x = w * 0.85f, y = h * 0.525f)
                    .clip(RoundedCornerShape(50))
                    .background(Color(0xFF171616))
                    .clickable(onClick = onLensClick),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    activeLens?.label?.take(3) ?: "LNS",
                    style = technicalStyle((9f * s).sp, FontWeight.Medium, acc)
                )
            }
        }
    }
}

@Composable
private fun Readout(
    value: String,
    label: String,
    x: Dp,
    y: Dp,
    width: Dp,
    size: Dp,
    height: Dp,
    scale: Float
) {
    Box(
        modifier = Modifier
            .size(width, height * 0.20f)
            .offset(x = x, y = y),
        contentAlignment = Alignment.TopCenter
    ) {
        androidx.compose.foundation.layout.Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = technicalStyle((19f * scale).sp, FontWeight.Light))
            Text(label, style = technicalStyle((10f * scale).sp, FontWeight.Light, PlateDesign.ReadoutLabel))
        }
    }
}

@Composable
private fun VectorLightGlyph(size: Dp, color: Color) {
    androidx.compose.foundation.Canvas(modifier = Modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawArc(
            color = color, startAngle = 180f, sweepAngle = 180f, useCenter = false,
            topLeft = Offset(center.x - r, center.y - r * 0.85f),
            size = Size(r * 2, r * 1.7f),
            style = Stroke(width = r * 0.22f)
        )
        drawLine(
            color = color,
            start = Offset(center.x, center.y - r * 0.15f),
            end = Offset(center.x, center.y + r * 0.8f),
            strokeWidth = r * 0.16f
        )
    }
}

@Composable
private fun VectorFrameGlyph(size: Dp, color: Color) {
    androidx.compose.foundation.Canvas(modifier = Modifier.size(size)) {
        val s = this.size.minDimension
        drawRoundRect(
            color = color,
            topLeft = Offset(0f, 0f),
            size = Size(s, s),
            cornerRadius = CornerRadius(s * 0.16f),
            style = Stroke(width = s * 0.08f)
        )
        drawCircle(color = color, radius = s * 0.12f, center = center)
    }
}

@Composable
private fun rememberSkCameraGlyph(): android.graphics.Bitmap = remember {
    android.graphics.Bitmap.createBitmap(48, 48, android.graphics.Bitmap.Config.ARGB_8888).apply {
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#FF4A2A")
            style = android.graphics.Paint.Style.STROKE
            strokeWidth = 3.2f
        }
        val canvas = android.graphics.Canvas(this)
        canvas.drawRoundRect(6f, 13f, 36f, 26f, 4f, 4f, paint)
        canvas.drawRoundRect(17f, 9f, 14f, 6f, 2f, 2f, paint)
        canvas.drawCircle(24f, 26f, 6.5f, paint)
    }
}
