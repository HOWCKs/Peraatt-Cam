package com.howcks.peraattcam.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.howcks.peraattcam.BuildConfig
import com.howcks.peraattcam.camera.CameraController
import com.howcks.peraattcam.data.AccentUi
import com.howcks.peraattcam.data.AppSettings
import com.howcks.peraattcam.data.AspectUi
import com.howcks.peraattcam.data.ExposureUiMode
import com.howcks.peraattcam.data.GridUi
import com.howcks.peraattcam.ui.theme.PlateDesign
import com.howcks.peraattcam.ui.theme.technicalStyle

private enum class SettingsTab { CAMERA, VIDEO, INTERFACE, STORAGE, ABOUT }

@Composable
fun SettingsScreen(
    settings: AppSettings,
    capabilities: CameraController.Capabilities?,
    lenses: List<CameraController.LensInfo>,
    activeLutTitle: String?,
    onBack: () -> Unit,
    onSettings: (AppSettings.() -> AppSettings) -> Unit,
    onOpenLuts: () -> Unit
) {
    var tab by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(SettingsTab.CAMERA) }
    val context = LocalContext.current

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("BACK", style = technicalStyle(12.sp, color = PlateDesign.Amber),
                modifier = Modifier.clickable(onClick = onBack))
            Text("SETTINGS", style = technicalStyle(13.sp, fontWeight = FontWeight.Normal))
            Spacer(Modifier)
        }
        Spacer(Modifier.height(14.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SettingsTab.entries.forEach { t ->
                Text(
                    t.name,
                    style = technicalStyle(9.sp, color = if (tab == t) PlateDesign.Amber else PlateDesign.TextSecondary),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (tab == t) PlateDesign.SurfaceElevated else PlateDesign.Surface)
                        .clickable { tab = t }
                        .padding(horizontal = 8.dp, vertical = 7.dp)
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            when (tab) {
                SettingsTab.CAMERA -> {
                    Section("LENS") {
                        lenses.forEach { lens ->
                            OptionRow("${lens.label}  ·  ${String.format(java.util.Locale.US, "%.1f", lens.focalLengthMm)}mm",
                                selected = lens.id == settings.lensId) {
                                onSettings { copy(lensId = lens.id) }
                            }
                        }
                    }
                    Section("GRID AND FRAME") {
                        GridUi.entries.forEach { g ->
                            OptionRow(g.name, selected = settings.grid == g) { onSettings { copy(grid = g) } }
                        }
                        Text("ASPECT RATIO", style = technicalStyle(10.sp, color = PlateDesign.TextSecondary))
                        AspectUi.entries.forEach { a ->
                            OptionRow(a.name, selected = settings.aspect == a) { onSettings { copy(aspect = a) } }
                        }
                    }
                    Section("PHOTO RESOLUTION") {
                        val sizes = capabilities?.photoSizes.orEmpty().take(8)
                        sizes.forEachIndexed { index, size ->
                            OptionRow("${size.width}x${size.height}", selected = settings.photoSizeIndex == index) {
                                onSettings { copy(photoSizeIndex = index) }
                            }
                        }
                    }
                    Section("TIMER") {
                        listOf(0, 3, 5, 10).forEach { sec ->
                            OptionRow(if (sec == 0) "OFF" else "${sec}s", selected = settings.timerSeconds == sec) {
                                onSettings { copy(timerSeconds = sec) }
                            }
                        }
                    }
                    Section("EXPOSURE") {
                        val ev = capabilities?.evRange ?: (-6..6)
                        Text("EV COMPENSATION: ${settings.evSteps} (range ${ev.first}..${ev.last}, step ${capabilities?.evStep ?: 1f})",
                            style = technicalStyle(11.sp, color = PlateDesign.TextPrimary))
                        Stepper(
                            value = settings.evSteps,
                            range = ev,
                            onChange = { onSettings { copy(evSteps = it) } }
                        )
                        Spacer(Modifier.height(8.dp))
                        ToggleRow("Manual sensor exposure", capabilities?.manualExposure == true,
                            if (capabilities?.manualExposure == true) settings.exposureMode == ExposureUiMode.M else false) {
                            if (capabilities?.manualExposure == true) {
                                onSettings {
                                    copy(exposureMode = if (exposureMode == ExposureUiMode.M) ExposureUiMode.S else ExposureUiMode.M)
                                }
                            }
                        }
                    }
                }

                SettingsTab.VIDEO -> {
                    Section("VIDEO PROFILE") {
                        val profiles = capabilities?.videoProfiles.orEmpty()
                        if (profiles.isEmpty()) {
                            Text("No CamcorderProfile available for this camera.",
                                style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
                        }
                        profiles.forEachIndexed { index, p ->
                            OptionRow("${p.label}  ·  ${p.width}x${p.height} @ ${p.fps}fps",
                                selected = settings.videoProfileIndex == index) {
                                onSettings { copy(videoProfileIndex = index) }
                            }
                        }
                    }
                    Section("TIME-LAPSE INTERVAL") {
                        listOf(250L, 500L, 1000L, 2000L, 5000L).forEach { ms ->
                            OptionRow("${ms} ms", selected = settings.timelapseIntervalMs == ms) {
                                onSettings { copy(timelapseIntervalMs = ms) }
                            }
                        }
                    }
                }

                SettingsTab.INTERFACE -> {
                    Section("ACTION PLATE") {
                        Text("OPACITY: ${(settings.plateOpacity * 100).toInt()}%",
                            style = technicalStyle(11.sp))
                        Stepper(value = (settings.plateOpacity * 10).toInt(), range = 4..10,
                            onChange = { onSettings { copy(plateOpacity = it / 10f) } })
                        Spacer(Modifier.height(8.dp))
                        Text("ACCENT", style = technicalStyle(10.sp, color = PlateDesign.TextSecondary))
                        AccentUi.entries.forEach { accent ->
                            OptionRow(accent.name, selected = settings.accent == accent) {
                                onSettings { copy(accent = accent) }
                            }
                        }
                    }
                    Section("DISPLAY") {
                        ToggleRow("Top status HUD", true, settings.showHud) { onSettings { copy(showHud = !showHud) } }
                        ToggleRow("Keep screen awake while camera is open", true, settings.keepScreenAwake) {
                            onSettings { copy(keepScreenAwake = !keepScreenAwake) }
                        }
                    }
                    Section("FILE NAMES") {
                        Text("PREFIX: ${settings.filePrefix}", style = technicalStyle(11.sp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                            listOf("PCAM", "RAW", "CLIP", "FRAME").forEach { p ->
                                Text(p, style = technicalStyle(10.sp,
                                    color = if (settings.filePrefix == p) PlateDesign.Amber else PlateDesign.TextPrimary),
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(PlateDesign.Surface)
                                        .clickable { onSettings { copy(filePrefix = p) } }
                                        .padding(horizontal = 9.dp, vertical = 6.dp))
                            }
                        }
                    }
                }

                SettingsTab.STORAGE -> {
                    Section("3D LUT LIBRARY") {
                        Text(activeLutTitle ?: "No .cube LUT active", style = technicalStyle(11.sp))
                        Spacer(Modifier.height(8.dp))
                        Text("MANAGE LUTS", style = technicalStyle(12.sp, color = PlateDesign.Amber),
                            modifier = Modifier.clickable(onClick = onOpenLuts))
                        Text("LUTs are applied to JPEG captures on the device; video is recorded clean.",
                            style = technicalStyle(10.sp, color = PlateDesign.TextSecondary))
                    }
                    Section("LOCATION") {
                        Text("Pictures/PeraattCam", style = technicalStyle(11.sp))
                        Text("Movies/PeraattCam", style = technicalStyle(11.sp))
                    }
                }

                SettingsTab.ABOUT -> {
                    Section("BUILD") {
                        InfoRow("Version", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                        InfoRow("Package", BuildConfig.APPLICATION_ID)
                        InfoRow("Device", "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
                        InfoRow("Android", "API ${android.os.Build.VERSION.SDK_INT}")
                    }
                    Section("CAMERA HARDWARE (REPORTED)") {
                        InfoRow("Cameras", "${lenses.size}")
                        InfoRow("Manual exposure", if (capabilities?.manualExposure == true) "supported" else "not supported")
                        InfoRow("Flash", if (capabilities?.flashAvailable == true) "available" else "unavailable")
                        InfoRow("EV range", "${capabilities?.evRange?.first}..${capabilities?.evRange?.last} step ${capabilities?.evStep}")
                        InfoRow("Zoom", "${String.format(java.util.Locale.US, "%.2f", capabilities?.zoomRange?.lower ?: 1f)}x .. " +
                            "${String.format(java.util.Locale.US, "%.2f", capabilities?.zoomRange?.upper ?: 1f)}x")
                        InfoRow("Hardware level", "${capabilities?.hardwareLevel}")
                    }
                    Section("SOURCE") {
                        Text("OPEN PROJECT ON GITHUB", style = technicalStyle(11.sp, color = PlateDesign.Amber),
                            modifier = Modifier.clickable {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/HOWCKs/Peraatt-Cam")))
                                }
                            })
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        Text(title, style = technicalStyle(10.sp, color = PlateDesign.TextSecondary))
        Spacer(Modifier.height(6.dp))
        Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
    }
}

@Composable
private fun OptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) PlateDesign.SurfaceElevated else PlateDesign.Surface)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = technicalStyle(12.sp,
            color = if (selected) PlateDesign.Amber else PlateDesign.TextPrimary))
        if (selected) Text("SELECTED", style = technicalStyle(9.sp, color = PlateDesign.Amber))
    }
}

@Composable
private fun ToggleRow(label: String, enabled: Boolean, checked: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(PlateDesign.Surface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = technicalStyle(12.sp,
            color = if (enabled) PlateDesign.TextPrimary else PlateDesign.TextSecondary))
        Text(if (checked) "ON" else "OFF", style = technicalStyle(11.sp,
            color = if (checked) PlateDesign.Amber else PlateDesign.TextSecondary))
    }
}

@Composable
private fun Stepper(value: Int, range: IntRange, onChange: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("-", style = technicalStyle(18.sp, color = PlateDesign.Amber),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(PlateDesign.Surface)
                .clickable { onChange((value - 1).coerceIn(range)) }
                .padding(horizontal = 14.dp, vertical = 4.dp))
        Text("$value", style = technicalStyle(14.sp))
        Text("+", style = technicalStyle(18.sp, color = PlateDesign.Amber),
            modifier = Modifier
                .clip(RoundedCornerShape(6.dp))
                .background(PlateDesign.Surface)
                .clickable { onChange((value + 1).coerceIn(range)) }
                .padding(horizontal = 14.dp, vertical = 4.dp))
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
        Text(value, style = technicalStyle(11.sp, color = PlateDesign.TextPrimary))
    }
}
