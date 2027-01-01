package com.howcks.peraattcam

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.howcks.peraattcam.camera.CameraController
import com.howcks.peraattcam.data.AppSettings
import com.howcks.peraattcam.data.CaptureUiMode
import com.howcks.peraattcam.data.MediaItem
import com.howcks.peraattcam.data.MediaStoreRepo
import com.howcks.peraattcam.data.SettingsStore
import com.howcks.peraattcam.ui.screens.CameraScreen
import com.howcks.peraattcam.ui.screens.GalleryScreen
import com.howcks.peraattcam.ui.screens.LutScreen
import com.howcks.peraattcam.ui.screens.OverlayMenu
import com.howcks.peraattcam.ui.screens.PlateMenuOverlay
import com.howcks.peraattcam.ui.screens.SettingsScreen
import com.howcks.peraattcam.ui.screens.describeLut
import com.howcks.peraattcam.ui.theme.PlateDesign
import com.howcks.peraattcam.ui.theme.technicalStyle
import kotlinx.coroutines.delay

sealed class AppRoute {
    object Camera : AppRoute()
    object Gallery : AppRoute()
    object Settings : AppRoute()
    object Luts : AppRoute()
}

@Composable
fun PeraattCamApp(
    store: SettingsStore,
    controller: CameraController,
    mediaRepo: MediaStoreRepo,
    permissionsGranted: Boolean,
    onRequestPermissions: () -> Unit
) {
    val context = LocalContext.current
    val settings by store.settings.collectAsState()
    var route by remember { mutableStateOf<AppRoute>(AppRoute.Camera) }
    var menu by remember { mutableStateOf(OverlayMenu.NONE) }
    var telemetry by remember { mutableStateOf(CameraController.Telemetry()) }
    var lenses by remember { mutableStateOf(emptyList<CameraController.LensInfo>()) }
    var capabilities by remember { mutableStateOf<CameraController.Capabilities?>(null) }
    var media by remember { mutableStateOf(emptyList<MediaItem>()) }
    var recording by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf<String?>(null) }

    fun refreshMedia() {
        media = mediaRepo.listMedia()
    }

    DisposableEffect(controller) {
        lenses = controller.lenses()
        refreshMedia()
        controller.onTelemetry = { telemetry = it }
        controller.onError = { msg -> status = msg }
        controller.onRecordingState = { recording = it }
        controller.onPhotoSaved = { uri ->
            refreshMedia()
            status = if (uri != null) "Saved to device" else "Could not save capture"
        }
        onDispose {
            controller.onTelemetry = null
            controller.onError = null
            controller.onRecordingState = null
            controller.onPhotoSaved = null
            controller.release()
        }
    }

    LaunchedEffect(status) {
        if (status != null) {
            delay(2600)
            status = null
        }
    }

    LaunchedEffect(settings.lensId, lenses) {
        val id = settings.lensId ?: lenses.firstOrNull { it.label == "WIDE" }?.id ?: lenses.firstOrNull()?.id
        capabilities = id?.let { controller.capabilities(it) }
    }

    val updateSettings: (AppSettings.() -> AppSettings) -> Unit = { transform -> store.update(transform) }
    val activeLutTitle = remember(settings.lutUri) {
        settings.lutUri?.let { describeLut(context, it)?.title }
    }

    val capture: () -> Unit = {
        if (settings.captureMode == CaptureUiMode.VIDEO) {
            if (recording) {
                controller.stopRecording()
            } else {
                val profile = capabilities?.videoProfiles?.getOrNull(settings.videoProfileIndex)
                    ?: capabilities?.videoProfiles?.firstOrNull()
                if (profile != null) controller.startRecording(profile, 90)
                else status = "No supported video profile on this camera"
            }
        } else {
            controller.takePhoto(settings)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        if (!permissionsGranted) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("CAMERA PERMISSION REQUIRED",
                        style = technicalStyle(14.sp, color = PlateDesign.TextPrimary))
                    Spacer(Modifier.height(14.dp))
                    Text("GRANT ACCESS", style = technicalStyle(12.sp, color = PlateDesign.Amber),
                        modifier = Modifier.clickable(onClick = onRequestPermissions))
                }
            }
        } else {
            when (route) {
                AppRoute.Camera -> CameraScreen(
                    controller = controller,
                    settings = settings,
                    telemetry = telemetry,
                    capabilities = capabilities,
                    lenses = lenses,
                    recording = recording,
                    thumbnailUri = media.firstOrNull { !it.isVideo }?.uri,
                    activeLutTitle = activeLutTitle,
                    statusMessage = status,
                    onSettings = updateSettings,
                    onOpenMenu = { menu = it },
                    onOpenScreen = { route = it },
                    onCapture = capture,
                    onToggleRecording = {
                        if (recording) {
                            controller.stopRecording()
                        } else {
                            val profile = capabilities?.videoProfiles?.getOrNull(settings.videoProfileIndex)
                                ?: capabilities?.videoProfiles?.firstOrNull()
                            if (profile != null) controller.startRecording(profile, 90)
                            else status = "No supported video profile on this camera"
                        }
                    }
                )

                AppRoute.Gallery -> GalleryScreen(
                    items = media,
                    onBack = { route = AppRoute.Camera },
                    onDelete = { item ->
                        mediaRepo.delete(item)
                        refreshMedia()
                    },
                    onRefresh = { refreshMedia() }
                )

                AppRoute.Settings -> SettingsScreen(
                    settings = settings,
                    capabilities = capabilities,
                    lenses = lenses,
                    activeLutTitle = activeLutTitle,
                    onBack = { route = AppRoute.Camera },
                    onSettings = updateSettings,
                    onOpenLuts = { route = AppRoute.Luts }
                )

                AppRoute.Luts -> LutScreen(
                    settings = settings,
                    onBack = { route = AppRoute.Camera },
                    onSettings = updateSettings
                )
            }
        }

        PlateMenuOverlay(
            menu = menu,
            settings = settings,
            capabilities = capabilities,
            lenses = lenses,
            activeLutTitle = activeLutTitle,
            onDismiss = { menu = OverlayMenu.NONE },
            onSettings = updateSettings,
            onOpenLuts = { route = AppRoute.Luts },
            onSelectLens = { id -> updateSettings { copy(lensId = id) } }
        )
    }
}
