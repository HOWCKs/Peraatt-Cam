package com.howcks.peraattcam.ui.screens

import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.howcks.peraattcam.AppRoute
import com.howcks.peraattcam.camera.CameraController
import com.howcks.peraattcam.data.AppSettings
import com.howcks.peraattcam.data.CaptureUiMode
import com.howcks.peraattcam.data.ExposureUiMode
import com.howcks.peraattcam.data.GridUi
import com.howcks.peraattcam.ui.actionplate.ActionPlate
import com.howcks.peraattcam.ui.actionplate.CameraFormatting
import com.howcks.peraattcam.ui.theme.PlateDesign
import com.howcks.peraattcam.ui.theme.technicalStyle
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

@Composable
fun CameraScreen(
    controller: CameraController,
    settings: AppSettings,
    telemetry: CameraController.Telemetry,
    capabilities: CameraController.Capabilities?,
    lenses: List<CameraController.LensInfo>,
    recording: Boolean,
    thumbnailUri: android.net.Uri?,
    activeLutTitle: String?,
    statusMessage: String?,
    onSettings: (AppSettings.() -> AppSettings) -> Unit,
    onOpenMenu: (OverlayMenu) -> Unit,
    onOpenScreen: (AppRoute) -> Unit,
    onCapture: () -> Unit,
    onToggleRecording: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var countdown by remember { mutableIntStateOf(0) }
    var timelapse by remember { mutableStateOf(false) }

    LaunchedEffect(recording) {
        if (!recording) {
            elapsedMs = 0L
            return@LaunchedEffect
        }
        val start = System.currentTimeMillis()
        while (true) {
            elapsedMs = System.currentTimeMillis() - start
            delay(200)
        }
    }

    LaunchedEffect(timelapse, settings.timelapseIntervalMs) {
        if (!timelapse) return@LaunchedEffect
        while (timelapse) {
            delay(settings.timelapseIntervalMs)
            onCapture()
        }
    }

    LaunchedEffect(lenses, settings.lensId) {
        val lensId = settings.lensId ?: lenses.firstOrNull { it.label == "WIDE" }?.id ?: lenses.firstOrNull()?.id
        if (lensId != null) controller.open(lensId, settings)
    }

    LaunchedEffect(settings) {
        controller.applySettings(settings)
    }

    Box(modifier = modifier.fillMaxSize().background(Color.Black)) {
        // Live Camera2 preview.
        AndroidView(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(settings.zoomRatio, capabilities) {
                    detectTransformGestures { _, _, zoom, _ ->
                        val range = capabilities?.zoomRange ?: return@detectTransformGestures
                        if (range.upper > 1f) {
                            val next = (settings.zoomRatio * zoom).coerceIn(range.lower, range.upper)
                            controller.setZoom(next)
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        controller.focusAt(
                            offset.x / size.width,
                            offset.y / size.height
                        )
                    }
                },
            factory = { ctx ->
                TextureView(ctx).apply {
                    surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                        override fun onSurfaceTextureAvailable(surface: android.graphics.SurfaceTexture, w: Int, h: Int) {
                            controller.attachSurface(surface, w, h)
                        }
                        override fun onSurfaceTextureSizeChanged(surface: android.graphics.SurfaceTexture, w: Int, h: Int) {
                            controller.attachSurface(surface, w, h)
                        }
                        override fun onSurfaceTextureDestroyed(surface: android.graphics.SurfaceTexture): Boolean = true
                        override fun onSurfaceTextureUpdated(surface: android.graphics.SurfaceTexture) = Unit
                    }
                }
            }
        )

        // Framing grid / composition guides.
        if (settings.grid != GridUi.OFF) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val color = Color(0x66FFFFFF)
                val stroke = 1.dp.toPx()
                when (settings.grid) {
                    GridUi.THIRDS -> {
                        for (i in 1..2) {
                            drawLine(color, Offset(w * i / 3f, 0f), Offset(w * i / 3f, h), stroke)
                            drawLine(color, Offset(0f, h * i / 3f), Offset(w, h * i / 3f), stroke)
                        }
                    }
                    GridUi.CROSSHAIR -> {
                        drawLine(color, Offset(w / 2, 0f), Offset(w / 2, h), stroke)
                        drawLine(color, Offset(0f, h / 2), Offset(w, h / 2), stroke)
                    }
                    GridUi.GOLDEN -> {
                        val g = 0.382f
                        listOf(g, 1f - g).forEach {
                            drawLine(color, Offset(w * it, 0f), Offset(w * it, h), stroke)
                            drawLine(color, Offset(0f, h * it), Offset(w, h * it), stroke)
                        }
                    }
                    GridUi.OFF -> Unit
                }
            }
        }

        // Minimal header HUD: real device readout + navigation.
        if (settings.showHud) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("PERAATT CAM", style = technicalStyle(11.sp, FontWeight.Normal, PlateDesign.Readout))
                    val lens = lenses.firstOrNull { it.id == settings.lensId }
                    Text(
                        listOfNotNull(
                            lens?.label,
                            if (settings.zoomRatio > 1.01f) "${String.format(java.util.Locale.US, "%.1f", settings.zoomRatio)}x" else null,
                            activeLutTitle?.take(18)
                        ).joinToString(" · "),
                        style = technicalStyle(9.sp, color = PlateDesign.ReadoutLabel)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    HudButton("LUT") { onOpenScreen(AppRoute.Luts) }
                    HudButton("GAL") { onOpenScreen(AppRoute.Gallery) }
                    HudButton("SET") { onOpenScreen(AppRoute.Settings) }
                }
            }
        }

        if (statusMessage != null) {
            Text(
                statusMessage,
                style = technicalStyle(11.sp, color = PlateDesign.Amber),
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xAA000000))
                    .padding(horizontal = 14.dp, vertical = 8.dp)
            )
        }

        if (countdown > 0) {
            Text(
                countdown.toString(),
                style = technicalStyle(64.sp, FontWeight.Light, PlateDesign.ShutterFill),
                modifier = Modifier.align(Alignment.Center)
            )
        }

        if (recording) {
            Row(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
                    .background(Color(0xCC220000))
                    .padding(horizontal = 12.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(Modifier.size(7.dp).background(PlateDesign.Danger, androidx.compose.foundation.shape.CircleShape))
                Text(CameraFormatting.elapsed(elapsedMs), style = technicalStyle(12.sp, color = PlateDesign.TextPrimary))
            }
        }

        // Action Plate — faithful recreation of the attached Concept 096 reference.
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (timelapse) {
                Text(
                    "TIME-LAPSE ACTIVE · TAP SHUTTER TO STOP",
                    style = technicalStyle(10.sp, color = PlateDesign.Amber),
                    modifier = Modifier
                        .clickable { timelapse = false }
                        .padding(bottom = 8.dp)
                )
            }
            ActionPlate(
                settings = settings,
                telemetry = telemetry,
                capabilities = capabilities,
                lenses = lenses,
                recording = recording,
                recordingElapsedMs = elapsedMs,
                thumbnailUri = thumbnailUri,
                onFlashClick = { onOpenMenu(OverlayMenu.FLASH) },
                onLookClick = { onOpenMenu(OverlayMenu.LOOK) },
                onEvSteps = { steps -> onSettings { copy(evSteps = steps) } },
                onShutter = {
                    if (settings.captureMode == CaptureUiMode.TIMELAPSE) {
                        timelapse = !timelapse
                    } else if (settings.timerSeconds > 0 && settings.captureMode == CaptureUiMode.PHOTO) {
                        countdown = settings.timerSeconds
                    } else {
                        onCapture()
                    }
                },
                onShutterLong = { onToggleRecording() },
                onModeClick = { onOpenMenu(OverlayMenu.MODE) },
                onExposureMode = { mode ->
                    onSettings { copy(exposureMode = mode) }
                    if (mode == ExposureUiMode.M && capabilities?.manualExposure == true) {
                        onOpenMenu(OverlayMenu.MANUAL)
                    }
                },
                onLensClick = { onOpenMenu(OverlayMenu.LENSES) },
                onThumbnailClick = { onOpenScreen(AppRoute.Gallery) }
            )
            Spacer(Modifier.height(2.dp))
            Text(
                "PERAATT STNDRD  ·  ${settings.flashMode.name}  ·  ${settings.exposureMode.name}" +
                    if (capabilities?.manualExposure == true && settings.exposureMode == ExposureUiMode.M)
                        "  ·  ISO ${settings.manualIso}  ·  " + CameraFormatting.shutter(settings.manualShutterNs)
                    else "",
                style = technicalStyle(9.sp, color = PlateDesign.ReadoutLabel)
            )
        }
    }

    // Countdown to real capture.
    LaunchedEffect(countdown) {
        if (countdown <= 0) return@LaunchedEffect
        delay(1000)
        countdown -= 1
        if (countdown == 0) onCapture()
    }
}

@Composable
private fun HudButton(label: String, onClick: () -> Unit) {
    Text(
        label,
        style = technicalStyle(11.sp, FontWeight.Medium, PlateDesign.Readout),
        modifier = Modifier
            .clickable(onClick = onClick)
            .background(Color(0x66000000))
            .padding(horizontal = 9.dp, vertical = 6.dp)
    )
}
