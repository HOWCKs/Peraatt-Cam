package com.howcks.peraattcam.camera

import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraConstrainedHighSpeedCaptureSession
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.TotalCaptureResult
import android.hardware.camera2.params.MeteringRectangle
import android.hardware.camera2.params.StreamConfigurationMap
import android.media.CamcorderProfile
import android.media.ImageReader
import android.media.MediaRecorder
import android.net.Uri
import android.os.Handler
import android.os.HandlerThread
import android.util.Range
import android.util.Size
import android.view.Surface
import com.howcks.peraattcam.data.AppSettings
import com.howcks.peraattcam.data.FlashUiMode
import com.howcks.peraattcam.data.ExposureUiMode
import com.howcks.peraattcam.data.MediaStoreRepo
import java.io.File
import kotlin.math.roundToInt

/**
 * Camera2 engine: lens discovery, preview, exposure/zoom/focus/WB/flash control,
 * JPEG capture and MP4 recording. All hardware parameters come from the device's
 * CameraCharacteristics and CaptureResult — nothing is simulated.
 */
class CameraController(private val context: Context) {
    data class LensInfo(
        val id: String,
        val label: String,
        val facing: Int,
        val focalLengthMm: Float
    )

    data class VideoProfile(
        val label: String,
        val width: Int,
        val height: Int,
        val fps: Int,
        val quality: Int
    )

    data class Capabilities(
        val manualExposure: Boolean,
        val flashAvailable: Boolean,
        val zoomRange: Range<Float>,
        val evRange: IntRange,
        val evStep: Float,
        val photoSizes: List<Size>,
        val videoProfiles: List<VideoProfile>,
        val availableAwModes: IntArray,
        val sensorName: String,
        val hardwareLevel: Int
    )

    data class Telemetry(
        val iso: Int = 0,
        val exposureNs: Long = 0L,
        val ev: Float = 0f,
        val zoom: Float = 1f
    )

    var onPhotoSaved: ((Uri?) -> Unit)? = null
    var onTelemetry: ((Telemetry) -> Unit)? = null
    var onError: ((String) -> Unit)? = null
    var onRecordingState: ((Boolean) -> Unit)? = null

    private val manager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
    private val mediaRepo = MediaStoreRepo(context)
    private val thread = HandlerThread("peraatt-camera").apply { start() }
    private val handler = Handler(thread.looper)

    private var previewTexture: SurfaceTexture? = null
    private var previewSurface: Surface? = null
    private var imageReader: ImageReader? = null
    private var camera: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var sessionBuilder: CaptureRequest.Builder? = null
    private var recorder: MediaRecorder? = null
    private var currentLensId: String? = null
    private var appSettings: AppSettings = AppSettings()
    private var lastTelemetryAt = 0L
    private var recording = false
    private var closed = false

    fun lenses(): List<LensInfo> {
        val backFocals = manager.cameraIdList.mapNotNull { id ->
            val c = characteristics(id) ?: return@mapNotNull null
            if (c.get(CameraCharacteristics.LENS_FACING) != CameraCharacteristics.LENS_FACING_BACK) null
            else c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull()
        }
        val wideFocal = backFocals.minOrNull() ?: 1f
        return manager.cameraIdList.mapNotNull { id ->
            val c = characteristics(id) ?: return@mapNotNull null
            val facing = c.get(CameraCharacteristics.LENS_FACING) ?: return@mapNotNull null
            val focal = c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_FOCAL_LENGTHS)?.firstOrNull() ?: wideFocal
            val label = when (facing) {
                CameraCharacteristics.LENS_FACING_FRONT -> "FRONT"
                else -> when {
                    focal <= wideFocal * 0.85f -> "ULTRA"
                    focal >= wideFocal * 1.6f -> "TELE"
                    else -> "WIDE"
                }
            }
            LensInfo(id, label, facing, focal)
        }.sortedBy { it.label }
    }

    fun defaultLensId(): String? = lenses().firstOrNull { it.label == "WIDE" }?.id ?: lenses().firstOrNull()?.id

    fun capabilities(lensId: String): Capabilities? {
        val c = characteristics(lensId) ?: return null
        val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)?.toList()?.sortedByDescending { it.width * it.height }
            ?: emptyList()
        val evRange = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE) ?: Range(0, 0)
        val evStep = c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP)?.toFloat() ?: 1f
        val zoomRange = c.get(CameraCharacteristics.CONTROL_ZOOM_RATIO_RANGE) ?: Range(1f, 1f)
        val aeModes = c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES) ?: intArrayOf()
        val awbModes = c.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES) ?: intArrayOf()
        val flashAvailable = c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true

        val videoQualities = listOf(
            CamcorderProfile.QUALITY_2160P to "4K",
            CamcorderProfile.QUALITY_1080P to "1080P",
            CamcorderProfile.QUALITY_720P to "720P",
            CamcorderProfile.QUALITY_480P to "480P",
            CamcorderProfile.QUALITY_LOW to "LOW"
        )
        val videoProfiles = videoQualities.mapNotNull { (q, label) ->
            if (!CamcorderProfile.hasProfile(lensId.toIntOrNull() ?: 0, q)) return@mapNotNull null
            val p = runCatching { CamcorderProfile.get(lensId.toIntOrNull() ?: 0, q) }.getOrNull() ?: return@mapNotNull null
            val size = Size(p.videoWidth, p.videoHeight)
            val supported = map?.getOutputSizes(SurfaceTexture::class.java)?.any { it.width >= size.width && it.height >= size.height } ?: true
            if (!supported) return@mapNotNull null
            VideoProfile("$label ${p.videoFrameRate}", p.videoWidth, p.videoHeight, p.videoFrameRate, q)
        }.distinctBy { "${it.width}x${it.height}@${it.fps}" }

        return Capabilities(
            manualExposure = aeModes.contains(CaptureRequest.CONTROL_AE_MODE_OFF),
            flashAvailable = flashAvailable,
            zoomRange = zoomRange,
            evRange = evRange.lower..evRange.upper,
            evStep = evStep,
            photoSizes = jpegSizes,
            videoProfiles = videoProfiles,
            availableAwModes = awbModes,
            sensorName = c.get(CameraCharacteristics.INFO_VERSION) ?: "Camera2",
            hardwareLevel = c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL) ?: -1
        )
    }

    private fun characteristics(id: String): CameraCharacteristics? =
        runCatching { manager.getCameraCharacteristics(id) }.getOrNull()

    fun attachSurface(texture: SurfaceTexture, width: Int, height: Int) {
        handler.post {
            previewTexture?.setOnFrameAvailableListener(null)
            previewTexture = texture
            previewSurface?.release()
            previewSurface = Surface(texture)
            texture.setDefaultBufferSize(width, height)
            if (currentLensId != null) openInternal(currentLensId!!, appSettings)
        }
    }

    fun open(lensId: String, settings: AppSettings) {
        appSettings = settings
        currentLensId = lensId
        handler.post { openInternal(lensId, settings) }
    }

    private fun openInternal(lensId: String, settings: AppSettings) {
        if (closed) return
        val surface = previewSurface ?: return
        closeCameraOnly()
        val c = characteristics(lensId) ?: run {
            onError?.invoke("Camera $lensId is not available on this device")
            return
        }
        val map = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
        val jpegSizes = map?.getOutputSizes(ImageFormat.JPEG)
        val photoSize = selectPhotoSize(jpegSizes, settings.photoSizeIndex)
        val reader = ImageReader.newInstance(photoSize.width, photoSize.height, ImageFormat.JPEG, 2)
        reader.setOnImageAvailableListener({ r ->
            val image = r.acquireLatestImage() ?: return@setOnImageAvailableListener
            val buffer = image.planes[0].buffer
            val bytes = ByteArray(buffer.remaining()).also { buffer.get(it) }
            image.close()
            val uri = mediaRepo.saveJpeg(bytes, settings.filePrefix, loadActiveLut())
            onPhotoSaved?.invoke(uri)
        }, handler)
        imageReader = reader

        try {
            manager.openCamera(lensId, object : CameraDevice.StateCallback() {
                override fun onOpened(device: CameraDevice) {
                    if (closed) { device.close(); return }
                    camera = device
                    createSession(device, surface, reader.surface, c, settings)
                }

                override fun onDisconnected(device: CameraDevice) {
                    device.close()
                    camera = null
                    onError?.invoke("Camera disconnected")
                }

                override fun onError(device: CameraDevice, error: Int) {
                    device.close()
                    camera = null
                    onError?.invoke("Camera open error: $error")
                }
            }, handler)
        } catch (e: SecurityException) {
            onError?.invoke("Camera permission denied")
        } catch (e: Exception) {
            onError?.invoke("Could not open camera: ${e.message}")
        }
    }

    private fun selectPhotoSize(sizes: Array<Size>?, index: Int): Size {
        if (sizes.isNullOrEmpty()) return Size(1920, 1080)
        val sorted = sizes.sortedByDescending { it.width * it.height }
        return sorted.getOrNull(index.coerceIn(0, sorted.lastIndex)) ?: sorted.first()
    }

    private fun createSession(
        device: CameraDevice,
        preview: Surface,
        still: Surface,
        c: CameraCharacteristics,
        settings: AppSettings
    ) {
        try {
            device.createCaptureSession(listOf(preview, still), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (closed) { s.close(); return }
                    session = s
                    val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                        addTarget(preview)
                    }
                    sessionBuilder = builder
                    applySettings(settings)
                    builder.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
                    s.setRepeatingRequest(builder.build(), telemetryListener, handler)
                }

                override fun onConfigureFailed(s: CameraCaptureSession) {
                    onError?.invoke("Could not configure camera session")
                }
            }, handler)
        } catch (e: Exception) {
            onError?.invoke("Session error: ${e.message}")
        }
    }

    private val telemetryListener = object : CameraCaptureSession.CaptureCallback() {
        override fun onCaptureCompleted(
            session: CameraCaptureSession,
            request: CaptureRequest,
            result: TotalCaptureResult
        ) {
            val now = System.currentTimeMillis()
            if (now - lastTelemetryAt < 180) return
            lastTelemetryAt = now
            val iso = result.get(CaptureResult.SENSOR_SENSITIVITY) ?: 0
            val expNs = result.get(CaptureResult.SENSOR_EXPOSURE_TIME) ?: 0L
            val evSteps = result.get(CaptureResult.CONTROL_AE_EXPOSURE_COMPENSATION) ?: 0
            val step = capabilities(currentLensId ?: return)?.evStep ?: 1f
            val zoom = result.get(CaptureResult.CONTROL_ZOOM_RATIO) ?: 1f
            onTelemetry?.invoke(Telemetry(iso, expNs, evSteps * step, zoom))
        }
    }

    fun applySettings(settings: AppSettings) {
        appSettings = settings
        handler.post {
            val builder = sessionBuilder ?: return@post
            val c = characteristics(currentLensId ?: return@post) ?: return@post
            val caps = capabilities(currentLensId!!) ?: return@post
            val evIndex = settings.evSteps.coerceIn(caps.evRange.first, caps.evRange.last)

            builder.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION, evIndex)
            builder.set(CaptureRequest.CONTROL_AWB_MODE,
                if (caps.availableAwModes.contains(settings.wbToCamera2())) settings.wbToCamera2()
                else CaptureRequest.CONTROL_AWB_MODE_AUTO)

            when (settings.exposureMode) {
                ExposureUiMode.S -> {
                    val ae = when (settings.flashMode) {
                        FlashUiMode.ON -> CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH
                        FlashUiMode.AUTO -> CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH
                        else -> CaptureRequest.CONTROL_AE_MODE_ON
                    }
                    builder.set(CaptureRequest.CONTROL_AE_MODE,
                        if (c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES)?.contains(ae) == true) ae
                        else CaptureRequest.CONTROL_AE_MODE_ON)
                    builder.set(CaptureRequest.CONTROL_AE_LOCK, false)
                    builder.set(CaptureRequest.CONTROL_AFLASH_MODE,
                        if (settings.flashMode == FlashUiMode.TORCH) CaptureRequest.FLASH_MODE_TORCH
                        else CaptureRequest.FLASH_MODE_OFF)
                }
                ExposureUiMode.M -> {
                    if (caps.manualExposure) {
                        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                        builder.set(CaptureRequest.SENSOR_SENSITIVITY, settings.manualIso)
                        builder.set(CaptureRequest.SENSOR_EXPOSURE_TIME, settings.manualShutterNs)
                        builder.set(CaptureRequest.SENSOR_FRAME_DURATION, 33_333_333L)
                        builder.set(CaptureRequest.CONTROL_AFLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                    } else {
                        builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    }
                }
                ExposureUiMode.I -> {
                    // Locks the metered exposure/ISO at its current value (AE + AWB lock).
                    builder.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                    builder.set(CaptureRequest.CONTROL_AE_LOCK, true)
                    builder.set(CaptureRequest.CONTROL_AWB_LOCK, true)
                    builder.set(CaptureRequest.CONTROL_AFLASH_MODE, CaptureRequest.FLASH_MODE_OFF)
                }
            }

            val zoom = settings.zoomRatio.coerceIn(caps.zoomRange.lower, caps.zoomRange.upper)
            if (caps.zoomRange.upper > 1f) {
                builder.set(CaptureRequest.CONTROL_ZOOM_RATIO, zoom)
            }
            session?.setRepeatingRequest(builder.build(), telemetryListener, handler)
        }
    }

    fun setZoom(ratio: Float) {
        appSettings = appSettings.copy(zoomRatio = ratio)
        applySettings(appSettings)
    }

    fun focusAt(normX: Float, normY: Float) {
        handler.post {
            val builder = sessionBuilder ?: return@post
            val c = characteristics(currentLensId ?: return@post) ?: return@post
            val active = c.get(CameraCharacteristics.SCALER_ACTIVE_ARRAY_SIZE) ?: return@post
            val x = (active.left + normX * active.width()).roundToInt()
            val y = (active.top + normY * active.height()).roundToInt()
            val half = (minOf(active.width(), active.height()) * 0.08f).roundToInt().coerceAtLeast(1)
            val rect = MeteringRectangle(
                (x - half).coerceIn(active.left, active.right - 1),
                (y - half).coerceIn(active.top, active.bottom - 1),
                half * 2, half * 2, MeteringRectangle.METERING_WEIGHT_MAX
            )
            builder.set(CaptureRequest.CONTROL_AF_REGIONS, arrayOf(rect))
            builder.set(CaptureRequest.CONTROL_AE_REGIONS, arrayOf(rect))
            builder.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_START)
            session?.setRepeatingRequest(builder.build(), telemetryListener, handler)
            handler.postDelayed({
                sessionBuilder?.let { b ->
                    b.set(CaptureRequest.CONTROL_AF_TRIGGER, CaptureRequest.CONTROL_AF_TRIGGER_IDLE)
                    session?.setRepeatingRequest(b.build(), telemetryListener, handler)
                }
            }, 1200)
        }
    }

    fun takePhoto(settings: AppSettings) {
        appSettings = settings
        handler.post {
            val device = camera ?: run { onError?.invoke("Camera is not open"); return@post }
            val reader = imageReader ?: run { onError?.invoke("Photo reader unavailable"); return@post }
            val builder = device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                addTarget(reader.surface)
                val caps = capabilities(currentLensId ?: return@apply) ?: return@apply
                set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,
                    settings.evSteps.coerceIn(caps.evRange.first, caps.evRange.last))
                if (caps.availableAwModes.contains(settings.wbToCamera2())) {
                    set(CaptureRequest.CONTROL_AWB_MODE, settings.wbToCamera2())
                }
                if (settings.exposureMode == ExposureUiMode.M && caps.manualExposure) {
                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_OFF)
                    set(CaptureRequest.SENSOR_SENSITIVITY, settings.manualIso)
                    set(CaptureRequest.SENSOR_EXPOSURE_TIME, settings.manualShutterNs)
                } else {
                    set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON)
                }
                val flash = if (settings.flashMode == FlashUiMode.ON ||
                    (settings.flashMode == FlashUiMode.AUTO && capabilities(currentLensId ?: "")?.flashAvailable == true))
                    CaptureRequest.FLASH_MODE_SINGLE else CaptureRequest.FLASH_MODE_OFF
                set(CaptureRequest.CONTROL_AFLASH_MODE, flash)
                if (caps.zoomRange.upper > 1f) {
                    set(CaptureRequest.CONTROL_ZOOM_RATIO,
                        settings.zoomRatio.coerceIn(caps.zoomRange.lower, caps.zoomRange.upper))
                }
            }
            session?.capture(builder.build(), object : CameraCaptureSession.CaptureCallback() {
                override fun onCaptureFailed(
                    session: CameraCaptureSession,
                    request: CaptureRequest,
                    failure: CaptureFailure
                ) {
                    onError?.invoke("Photo capture failed (${failure.reason})")
                }
            }, handler)
        }
    }

    fun startRecording(profile: VideoProfile, rotationDegrees: Int): Boolean {
        if (recording) return false
        val surface = previewSurface ?: return false
        val device = camera ?: return false
        return try {
            val cacheFile = File(context.cacheDir, "peraatt-recording.mp4")
            if (cacheFile.exists()) cacheFile.delete()
            val rec = MediaRecorder(context).apply {
                setAudioSource(MediaRecorder.AudioSource.MIC)
                setVideoSource(MediaRecorder.VideoSource.SURFACE)
                setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                setVideoEncoder(MediaRecorder.VideoEncoder.H264)
                setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                setVideoSize(profile.width, profile.height)
                setVideoFrameRate(profile.fps)
                setVideoEncodingBitRate((profile.width.toLong() * profile.height * profile.fps * 0.12).toInt().coerceIn(2_000_000, 24_000_000))
                setAudioEncodingBitRate(128_000)
                setOrientationHint(rotationDegrees)
                setInputSurface(surface)
                setOutputFile(cacheFile.absolutePath)
                prepare()
                start()
            }
            recorder = rec
            recording = true
            // Some devices require an AE refresh when MediaRecorder attaches to the surface.
            device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD).apply {
                addTarget(surface)
                session?.setRepeatingRequest(build(), telemetryListener, handler)
            }
            onRecordingState?.invoke(true)
            true
        } catch (e: Exception) {
            onError?.invoke("Could not start recording: ${e.message}")
            runCatching { recorder?.release() }
            recorder = null
            recording = false
            false
        }
    }

    fun stopRecording() {
        if (!recording) return
        handler.post {
            recording = false
            val rec = recorder
            recorder = null
            val file = File(context.cacheDir, "peraatt-recording.mp4")
            runCatching {
                rec?.stop()
            }.onFailure { onError?.invoke("Stopping recording failed: ${it.message}") }
            runCatching { rec?.release() }
            val uri = if (file.exists() && file.length() > 0) mediaRepo.saveVideoFromCache(file, appSettings.filePrefix) else null
            onRecordingState?.invoke(false)
            onPhotoSaved?.invoke(uri)
            // Restore preview repeating request.
            sessionBuilder?.let { b -> runCatching { session?.setRepeatingRequest(b.build(), telemetryListener, handler) } }
        }
    }

    private fun loadActiveLut() = runCatching {
        val uriString = appSettings.lutUri ?: return@runCatching null
        val uri = Uri.parse(uriString)
        context.contentResolver.openInputStream(uri)?.use { input ->
            com.howcks.peraattcam.lut.CubeLut.parse(input.bufferedReader().readText())
        }
    }.getOrNull()

    private fun closeCameraOnly() {
        runCatching { session?.close() }
        session = null
        sessionBuilder = null
        runCatching { camera?.close() }
        camera = null
        runCatching { imageReader?.close() }
        imageReader = null
    }

    fun release() {
        closed = true
        handler.post {
            if (recording) {
                recording = false
                runCatching { recorder?.stop() }
                runCatching { recorder?.release() }
                recorder = null
            }
            closeCameraOnly()
            previewSurface?.release()
            previewSurface = null
            previewTexture = null
            thread.quitSafely()
        }
    }
}
