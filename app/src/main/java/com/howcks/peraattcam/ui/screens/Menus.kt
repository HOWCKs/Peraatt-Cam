package com.howcks.peraattcam.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.howcks.peraattcam.camera.CameraController
import com.howcks.peraattcam.data.AppSettings
import com.howcks.peraattcam.data.CaptureUiMode
import com.howcks.peraattcam.data.FlashUiMode
import com.howcks.peraattcam.data.WhiteBalanceUiMode
import com.howcks.peraattcam.ui.theme.PlateDesign
import com.howcks.peraattcam.ui.theme.technicalStyle

enum class OverlayMenu { FLASH, LOOK, MODE, MANUAL, LENSES, NONE }

@Composable
fun PlateMenuOverlay(
    menu: OverlayMenu,
    settings: AppSettings,
    capabilities: CameraController.Capabilities?,
    lenses: List<CameraController.LensInfo>,
    activeLutTitle: String?,
    onDismiss: () -> Unit,
    onSettings: (AppSettings.() -> AppSettings) -> Unit,
    onOpenLuts: () -> Unit,
    onSelectLens: (String) -> Unit
) {
    if (menu == OverlayMenu.NONE) return
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x99000000))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 16.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(PlateDesign.Surface)
                .clickable(enabled = false) {}
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    when (menu) {
                        OverlayMenu.FLASH -> "FLASH / LIGHT"
                        OverlayMenu.LOOK -> "COLOR AND LOOK"
                        OverlayMenu.MODE -> "CAPTURE MODE"
                        OverlayMenu.MANUAL -> "MANUAL EXPOSURE"
                        OverlayMenu.LENSES -> "LENS"
                        OverlayMenu.NONE -> ""
                    },
                    style = technicalStyle(13.sp, FontWeight.Normal, PlateDesign.TextSecondary)
                )
                Text("CLOSE", style = technicalStyle(12.sp, FontWeight.Normal, PlateDesign.Amber),
                    modifier = Modifier.clickable(onClick = onDismiss))
            }
            Spacer(Modifier.height(2.dp))

            when (menu) {
                OverlayMenu.FLASH -> {
                    val modes = listOf(
                        FlashUiMode.OFF to "OFF",
                        FlashUiMode.ON to "ON",
                        FlashUiMode.AUTO to "AUTO",
                        FlashUiMode.TORCH to "TORCH"
                    )
                    modes.forEach { (mode, label) ->
                        val disabled = mode != FlashUiMode.OFF && capabilities?.flashAvailable == false
                        MenuRow(label, selected = settings.flashMode == mode, disabled = disabled) {
                            onSettings { copy(flashMode = mode) }
                            onDismiss()
                        }
                    }
                    if (capabilities?.flashAvailable == false) {
                        Text("This camera has no flash hardware.", style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
                    }
                }

                OverlayMenu.LOOK -> {
                    Text("WHITE BALANCE", style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
                    WhiteBalanceUiMode.entries.forEach { wb ->
                        val supported = capabilities?.availableAwModes?.contains(wb.wbCode()) == true
                        MenuRow(wb.name, selected = settings.whiteBalance == wb, disabled = !supported) {
                            onSettings { copy(whiteBalance = wb) }
                            onDismiss()
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("3D LUT (.cube)", style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
                    MenuRow(activeLutTitle ?: "NONE", selected = settings.lutUri == null) {
                        onDismiss()
                        onOpenLuts()
                    }
                }

                OverlayMenu.MODE -> {
                    CaptureUiMode.entries.forEach { mode ->
                        MenuRow(mode.name, selected = settings.captureMode == mode) {
                            onSettings { copy(captureMode = mode) }
                            onDismiss()
                        }
                    }
                    MenuRow("TIMER: ${settings.timerSeconds}s", selected = settings.timerSeconds > 0) {
                        val next = when (settings.timerSeconds) { 0 -> 3; 3 -> 5; 5 -> 10; else -> 0 }
                        onSettings { copy(timerSeconds = next) }
                    }
                }

                OverlayMenu.MANUAL -> {
                    if (capabilities?.manualExposure == false) {
                        Text("Manual sensor exposure is not supported by this camera.",
                            style = technicalStyle(12.sp, color = PlateDesign.TextSecondary))
                    } else {
                        Text("ISO", style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppSettings.ISO_STEPS.forEach { iso ->
                                SmallChip("$iso", selected = settings.manualIso == iso) {
                                    onSettings { copy(manualIso = iso) }
                                }
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text("SHUTTER", style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            AppSettings.SHUTTER_STEPS.forEach { ns ->
                                SmallChip(
                                    com.howcks.peraattcam.ui.actionplate.CameraFormatting.shutter(ns),
                                    selected = settings.manualShutterNs == ns
                                ) { onSettings { copy(manualShutterNs = ns) } }
                            }
                        }
                    }
                }

                OverlayMenu.LENSES -> {
                    lenses.forEach { lens ->
                        MenuRow("${lens.label}  ·  ${String.format(java.util.Locale.US, "%.1f", lens.focalLengthMm)}mm",
                            selected = lens.id == settings.lensId) {
                            onSelectLens(lens.id)
                            onDismiss()
                        }
                    }
                }

                OverlayMenu.NONE -> Unit
            }
        }
    }
}

@Composable
private fun MenuRow(label: String, selected: Boolean, disabled: Boolean = false, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) PlateDesign.SurfaceElevated else Color.Transparent)
            .clickable(enabled = !disabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = technicalStyle(14.sp,
            color = if (disabled) Color(0xFF555150) else if (selected) PlateDesign.Amber else PlateDesign.TextPrimary))
        if (selected) Text("ACTIVE", style = technicalStyle(10.sp, color = PlateDesign.Amber))
    }
}

@Composable
private fun SmallChip(label: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        style = technicalStyle(11.sp, color = if (selected) PlateDesign.Amber else PlateDesign.TextPrimary),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) PlateDesign.SurfaceElevated else PlateDesign.Divider)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 7.dp)
    )
}

private fun WhiteBalanceUiMode.wbCode(): Int = when (this) {
    WhiteBalanceUiMode.AUTO -> android.hardware.camera2.CameraCharacteristics.CONTROL_AWB_MODE_AUTO
    WhiteBalanceUiMode.DAYLIGHT -> android.hardware.camera2.CameraCharacteristics.CONTROL_AWB_MODE_DAYLIGHT
    WhiteBalanceUiMode.CLOUDY -> android.hardware.camera2.CameraCharacteristics.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
    WhiteBalanceUiMode.INCANDESCENT -> android.hardware.camera2.CameraCharacteristics.CONTROL_AWB_MODE_INCANDESCENT
    WhiteBalanceUiMode.FLUORESCENT -> android.hardware.camera2.CameraCharacteristics.CONTROL_AWB_MODE_FLUORESCENT
    WhiteBalanceUiMode.SHADE -> android.hardware.camera2.CameraCharacteristics.CONTROL_AWB_MODE_SHADE
}
