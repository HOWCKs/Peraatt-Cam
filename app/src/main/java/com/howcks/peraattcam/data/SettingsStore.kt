package com.howcks.peraattcam.data

import android.content.Context
import android.hardware.camera2.CameraCharacteristics
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class FlashUiMode { OFF, ON, AUTO, TORCH }
enum class ExposureUiMode { S, M, I }
enum class WhiteBalanceUiMode { AUTO, DAYLIGHT, CLOUDY, INCANDESCENT, FLUORESCENT, SHADE }
enum class GridUi { OFF, THIRDS, CROSSHAIR, GOLDEN }
enum class AspectUi { FULL, FOUR_THREE, SIXTEEN_NINE, ONE_ONE }
enum class CaptureUiMode { PHOTO, VIDEO, TIMELAPSE }
enum class AccentUi { AMBER, RED, SILVER }

data class AppSettings(
    val lensId: String? = null,
    val flashMode: FlashUiMode = FlashUiMode.AUTO,
    val exposureMode: ExposureUiMode = ExposureUiMode.S,
    val evSteps: Int = 0,
    val manualIso: Int = 200,
    val manualShutterNs: Long = 8_000_000L,
    val whiteBalance: WhiteBalanceUiMode = WhiteBalanceUiMode.AUTO,
    val grid: GridUi = GridUi.OFF,
    val aspect: AspectUi = AspectUi.FULL,
    val timerSeconds: Int = 0,
    val captureMode: CaptureUiMode = CaptureUiMode.PHOTO,
    val videoProfileIndex: Int = 0,
    val photoSizeIndex: Int = 0,
    val timelapseIntervalMs: Long = 1_000L,
    val lutUri: String? = null,
    val filePrefix: String = "PCAM",
    val plateOpacity: Float = 1f,
    val accent: AccentUi = AccentUi.AMBER,
    val showHud: Boolean = true,
    val shutterSound: Boolean = false,
    val keepScreenAwake: Boolean = true,
    val zoomRatio: Float = 1f
) {
    companion object {
        val SHUTTER_STEPS = listOf(
            1_000_000_000L, 500_000_000L, 250_000_000L, 125_000_000L,
            60_000_000L, 30_000_000L, 15_000_000L, 8_000_000L, 4_000_000L,
            2_000_000L, 1_000_000L, 500_000L
        )
        val ISO_STEPS = listOf(50, 100, 160, 200, 320, 400, 640, 800, 1250, 1600, 2500, 3200, 6400)
    }

    fun wbToCamera2(): Int = when (whiteBalance) {
        WhiteBalanceUiMode.AUTO -> CameraCharacteristics.CONTROL_AWB_MODE_AUTO
        WhiteBalanceUiMode.DAYLIGHT -> CameraCharacteristics.CONTROL_AWB_MODE_DAYLIGHT
        WhiteBalanceUiMode.CLOUDY -> CameraCharacteristics.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT
        WhiteBalanceUiMode.INCANDESCENT -> CameraCharacteristics.CONTROL_AWB_MODE_INCANDESCENT
        WhiteBalanceUiMode.FLUORESCENT -> CameraCharacteristics.CONTROL_AWB_MODE_FLUORESCENT
        WhiteBalanceUiMode.SHADE -> CameraCharacteristics.CONTROL_AWB_MODE_SHADE
    }
}

/** SharedPreferences-backed settings; every mutation is persisted immediately. */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("peraatt_cam_settings", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings = AppSettings(
        lensId = prefs.getString("lens_id", null),
        flashMode = enumValue("flash_mode", FlashUiMode.AUTO),
        exposureMode = enumValue("exposure_mode", ExposureUiMode.S),
        evSteps = prefs.getInt("ev_steps", 0),
        manualIso = prefs.getInt("manual_iso", 200),
        manualShutterNs = prefs.getLong("manual_shutter_ns", 8_000_000L),
        whiteBalance = enumValue("white_balance", WhiteBalanceUiMode.AUTO),
        grid = enumValue("grid", GridUi.OFF),
        aspect = enumValue("aspect", AspectUi.FULL),
        timerSeconds = prefs.getInt("timer_seconds", 0),
        captureMode = enumValue("capture_mode", CaptureUiMode.PHOTO),
        videoProfileIndex = prefs.getInt("video_profile_index", 0),
        photoSizeIndex = prefs.getInt("photo_size_index", 0),
        timelapseIntervalMs = prefs.getLong("timelapse_interval_ms", 1_000L),
        lutUri = prefs.getString("lut_uri", null),
        filePrefix = prefs.getString("file_prefix", "PCAM") ?: "PCAM",
        plateOpacity = prefs.getFloat("plate_opacity", 1f),
        accent = enumValue("accent", AccentUi.AMBER),
        showHud = prefs.getBoolean("show_hud", true),
        shutterSound = prefs.getBoolean("shutter_sound", false),
        keepScreenAwake = prefs.getBoolean("keep_screen_awake", true)
    )

    private inline fun <reified T : Enum<T>> enumValue(key: String, default: T): T =
        prefs.getString(key, null)?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString("lens_id", next.lensId)
            .putString("flash_mode", next.flashMode.name)
            .putString("exposure_mode", next.exposureMode.name)
            .putInt("ev_steps", next.evSteps)
            .putInt("manual_iso", next.manualIso)
            .putLong("manual_shutter_ns", next.manualShutterNs)
            .putString("white_balance", next.whiteBalance.name)
            .putString("grid", next.grid.name)
            .putString("aspect", next.aspect.name)
            .putInt("timer_seconds", next.timerSeconds)
            .putString("capture_mode", next.captureMode.name)
            .putInt("video_profile_index", next.videoProfileIndex)
            .putInt("photo_size_index", next.photoSizeIndex)
            .putLong("timelapse_interval_ms", next.timelapseIntervalMs)
            .putString("lut_uri", next.lutUri)
            .putString("file_prefix", next.filePrefix)
            .putFloat("plate_opacity", next.plateOpacity)
            .putString("accent", next.accent.name)
            .putBoolean("show_hud", next.showHud)
            .putBoolean("shutter_sound", next.shutterSound)
            .putBoolean("keep_screen_awake", next.keepScreenAwake)
            .apply()
    }
}
