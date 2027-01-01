package com.howcks.peraattcam.ui.screens

import android.content.Intent
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.howcks.peraattcam.data.MediaItem
import com.howcks.peraattcam.data.MediaStoreRepo
import com.howcks.peraattcam.ui.theme.PlateDesign
import com.howcks.peraattcam.ui.theme.technicalStyle
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun GalleryScreen(
    items: List<MediaItem>,
    onBack: () -> Unit,
    onDelete: (MediaItem) -> Unit,
    onRefresh: () -> Unit
) {
    val context = LocalContext.current
    var selected by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<MediaItem?>(null) }

    if (selected != null) {
        val item = selected!!
        Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("BACK", style = technicalStyle(12.sp, color = PlateDesign.Amber),
                    modifier = Modifier.clickable { selected = null })
                Text(item.displayName.take(28), style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
            }
            Spacer(Modifier.height(18.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(PlateDesign.Surface),
                contentAlignment = Alignment.Center
            ) {
                val bmp by produceState<android.graphics.Bitmap?>(null, item.uri) {
                    value = if (!item.isVideo) {
                        runCatching {
                            context.contentResolver.openInputStream(item.uri)?.use {
                                BitmapFactory.decodeStream(it)
                            }
                        }.getOrNull()
                    } else null
                }
                if (bmp != null) {
                    Image(bmp!!.asImageBitmap(), contentDescription = item.displayName,
                        contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                } else if (item.isVideo) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("VIDEO", style = technicalStyle(18.sp, color = PlateDesign.TextPrimary))
                        Text("${item.widthLabel()} · ${formatSize(item.size)}",
                            style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
                        Spacer(Modifier.height(14.dp))
                        Text("OPEN IN PLAYER", style = technicalStyle(12.sp, color = PlateDesign.Amber),
                            modifier = Modifier.clickable {
                                val intent = Intent(Intent.ACTION_VIEW).apply {
                                    setDataAndType(item.uri, "video/mp4")
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                runCatching { context.startActivity(intent) }
                            })
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("DELETE", style = technicalStyle(12.sp, color = PlateDesign.Danger),
                    modifier = Modifier.clickable {
                        onDelete(item)
                        selected = null
                    })
                Text("SHARE", style = technicalStyle(12.sp, color = PlateDesign.Amber),
                    modifier = Modifier.clickable {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = if (item.isVideo) "video/mp4" else "image/jpeg"
                            putExtra(Intent.EXTRA_STREAM, item.uri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "Share capture")) }
                    })
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().background(Color.Black).statusBarsPadding().padding(16.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("BACK", style = technicalStyle(12.sp, color = PlateDesign.Amber),
                modifier = Modifier.clickable(onClick = onBack))
            Text("GALLERY", style = technicalStyle(13.sp, fontWeight = FontWeight.Normal))
            Text("REFRESH", style = technicalStyle(11.sp, color = PlateDesign.TextSecondary),
                modifier = Modifier.clickable(onClick = onRefresh))
        }
        Spacer(Modifier.height(6.dp))
        Text("Captures created by this app only", style = technicalStyle(10.sp, color = PlateDesign.TextSecondary))
        Spacer(Modifier.height(12.dp))

        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("NO MEDIA", style = technicalStyle(16.sp, color = PlateDesign.TextPrimary))
                    Spacer(Modifier.height(6.dp))
                    Text("Photos and videos you capture will appear here.",
                        style = technicalStyle(11.sp, color = PlateDesign.TextSecondary))
                }
            }
        } else {
            LazyVerticalGrid(columns = GridCells.Fixed(2), verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.uri.toString() }) { item ->
                    GalleryTile(item, onClick = { selected = item })
                }
            }
        }
    }
}

@Composable
private fun GalleryTile(item: MediaItem, onClick: () -> Unit) {
    val context = LocalContext.current
    val bmp by produceState<android.graphics.Bitmap?>(null, item.uri) {
        value = runCatching {
            context.contentResolver.openInputStream(item.uri)?.use { input ->
                val raw = BitmapFactory.decodeStream(input)
                val ratio = minOf(240f / raw.width, 240f / raw.height, 1f)
                android.graphics.Bitmap.createScaledBitmap(
                    raw, (raw.width * ratio).roundToInt().coerceAtLeast(1),
                    (raw.height * ratio).roundToInt().coerceAtLeast(1), true
                ).also { raw.recycle() }
            }
        }.getOrNull()
    }
    Box(
        modifier = Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(PlateDesign.Surface)
            .clickable(onClick = onClick)
    ) {
        if (bmp != null) {
            Image(bmp!!.asImageBitmap(), contentDescription = item.displayName,
                contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Text(
            if (item.isVideo) "VIDEO" else "PHOTO",
            style = technicalStyle(9.sp, color = PlateDesign.Readout),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .background(Color(0x99000000))
                .padding(horizontal = 6.dp, vertical = 3.dp)
        )
    }
}

private fun MediaItem.widthLabel(): String =
    SimpleDateFormat("dd MMM yyyy HH:mm", Locale.getDefault()).format(Date(dateAdded * 1000))

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000f)
    bytes >= 1_000 -> String.format(Locale.US, "%.0f KB", bytes / 1_000f)
    else -> "$bytes B"
}

