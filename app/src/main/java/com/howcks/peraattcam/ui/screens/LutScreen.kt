package com.howcks.peraattcam.ui.screens

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.howcks.peraattcam.data.AppSettings
import com.howcks.peraattcam.lut.CubeLut
import com.howcks.peraattcam.ui.theme.PlateDesign
import com.howcks.peraattcam.ui.theme.technicalStyle

private const val LUT_LIST_KEY = "imported_lut_uris"

fun loadImportedLuts(context: Context): List<String> =
    context.getSharedPreferences("peraatt_cam_settings", Context.MODE_PRIVATE)
        .getStringSet(LUT_LIST_KEY, emptySet())?.toList().orEmpty()

private fun saveImportedLuts(context: Context, uris: List<String>) {
    context.getSharedPreferences("peraatt_cam_settings", Context.MODE_PRIVATE)
        .edit().putStringSet(LUT_LIST_KEY, uris.toSet()).apply()
}

data class LutEntry(val uri: String, val title: String, val size: Int)

fun describeLut(context: Context, uriString: String): LutEntry? = runCatching {
    val uri = android.net.Uri.parse(uriString)
    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        ?: return@runCatching null
    val lut = CubeLut.parse(text)
    val displayName = runCatching {
        val cursor = context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
        cursor?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()
    LutEntry(uriString, lut.title ?: displayName ?: "Untitled LUT", lut.size)
}.getOrNull()

@Composable
fun LutScreen(
    settings: AppSettings,
    onBack: () -> Unit,
    onSettings: (AppSettings.() -> AppSettings) -> Unit
) {
    val context = LocalContext.current
    val uris = remember { mutableStateListOf<String>().apply { addAll(loadImportedLuts(context)) } }
    var error by remember { mutableStateOf<String?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        error = null
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
        val string = uri.toString()
        try {
            describeLut(context, string)
                ?: throw IllegalArgumentException("Not a valid 3D .cube LUT")
        } catch (e: Exception) {
            error = e.message ?: "Invalid .cube LUT file"
            return@rememberLauncherForActivityResult
        }
        if (string !in uris) {
            uris.add(0, string)
            saveImportedLuts(context, uris)
        }
        onSettings { copy(lutUri = string) }
    }

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("BACK", style = technicalStyle(12.sp, color = PlateDesign.Amber),
                modifier = Modifier.clickable(onClick = onBack))
            Text("3D LUT LIBRARY", style = technicalStyle(13.sp, fontWeight = FontWeight.Normal))
            Spacer(Modifier)
        }
        Spacer(Modifier.height(14.dp))
        Text("IMPORT .CUBE", style = technicalStyle(12.sp, color = PlateDesign.Amber),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(PlateDesign.SurfaceElevated)
                .clickable { picker.launch(arrayOf("*/*")) }
                .padding(horizontal = 14.dp, vertical = 10.dp))
        Spacer(Modifier.height(6.dp))
        Text("Imports standard 3D .cube files; parsed and applied to JPEG captures on-device.",
            style = technicalStyle(10.sp, color = PlateDesign.TextSecondary))
        Spacer(Modifier.height(12.dp))

        if (error != null) {
            Text(error!!, style = technicalStyle(11.sp, color = PlateDesign.Danger))
            Spacer(Modifier.height(8.dp))
        }

        Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState())) {
            Row(Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(if (settings.lutUri == null) PlateDesign.SurfaceElevated else PlateDesign.Surface)
                .clickable { onSettings { copy(lutUri = null) } }
                .padding(horizontal = 12.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text("NO LUT", style = technicalStyle(12.sp,
                    color = if (settings.lutUri == null) PlateDesign.Amber else PlateDesign.TextPrimary))
                if (settings.lutUri == null) Text("ACTIVE", style = technicalStyle(9.sp, color = PlateDesign.Amber))
            }
            Spacer(Modifier.height(6.dp))
            val entries = remember(uris.toList()) { uris.associateWith { describeLut(context, it) } }
            uris.forEach { uriString ->
                val entry = entries[uriString]
                if (entry == null) return@forEach
                val active = settings.lutUri == uriString
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (active) PlateDesign.SurfaceElevated else PlateDesign.Surface)
                        .clickable { onSettings { copy(lutUri = uriString) } }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(entry.title.take(40), style = technicalStyle(12.sp,
                            color = if (active) PlateDesign.Amber else PlateDesign.TextPrimary))
                        Text("${entry.size}x${entry.size}x${entry.size}",
                            style = technicalStyle(9.sp, color = PlateDesign.TextSecondary))
                    }
                    Text("REMOVE", style = technicalStyle(9.sp, color = PlateDesign.Danger),
                        modifier = Modifier.clickable {
                            uris.remove(uriString)
                            saveImportedLuts(context, uris)
                            if (settings.lutUri == uriString) onSettings { copy(lutUri = null) }
                        })
                }
            }
            if (uris.isEmpty()) {
                Spacer(Modifier.height(20.dp))
                Text("No LUT imported yet.", style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
            }
        }
    }
}
