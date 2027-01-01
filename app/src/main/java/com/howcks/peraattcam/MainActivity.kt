package com.howcks.peraattcam

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.howcks.peraattcam.camera.CameraController
import com.howcks.peraattcam.data.MediaStoreRepo
import com.howcks.peraattcam.data.SettingsStore

class MainActivity : ComponentActivity() {

    private lateinit var settingsStore: SettingsStore
    private lateinit var mediaRepo: MediaStoreRepo
    private lateinit var cameraController: CameraController

    private val requiredPermissions = arrayOf(
        Manifest.permission.CAMERA,
        Manifest.permission.RECORD_AUDIO,
        Manifest.permission.POST_NOTIFICATIONS
    )

    private var permissionsGranted by mutableStateOf(false)

    private val permissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            permissionsGranted = hasPermissions()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsStore = SettingsStore(this)
        mediaRepo = MediaStoreRepo(this)
        cameraController = CameraController(this)
        permissionsGranted = hasPermissions()

        setContent {
            LaunchedEffect(Unit) {
                if (!permissionsGranted) permissionLauncher.launch(requiredPermissions)
            }
            LaunchedEffect(permissionsGranted) {
                if (permissionsGranted && settingsStore.settings.value.keepScreenAwake) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }
            PeraattCamApp(
                store = settingsStore,
                controller = cameraController,
                mediaRepo = mediaRepo,
                permissionsGranted = permissionsGranted,
                onRequestPermissions = { permissionLauncher.launch(requiredPermissions) }
            )
        }
    }

    private fun hasPermissions(): Boolean = requiredPermissions.all {
        ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED
    }
}
