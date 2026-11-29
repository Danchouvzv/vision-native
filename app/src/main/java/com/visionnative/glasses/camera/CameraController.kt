package com.visionnative.glasses.camera

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.hardware.camera2.*
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import com.visionnative.glasses.util.Diagnostics
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** One controller per camera screen. All device callbacks share one dedicated handler. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class CameraController(context: Context, private val fatal: (String) -> Unit) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val thread = HandlerThread("VisionNativeCamera").apply { start() }
    private val handler = Handler(thread.looper)
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    @Volatile private var closed = false
    private var capturing = false
    private var orientation = 0

    fun capabilities(): String = manager.cameraIdList.joinToString("\n") { id ->
        val c = manager.getCameraCharacteristics(id)
        val sizes = c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.JPEG)?.joinToString { "${it.width}x${it.height}" }
        "camera=$id facing=${c.get(CameraCharacteristics.LENS_FACING)} level=${c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL)} JPEG=$sizes"
    }

    @SuppressLint("MissingPermission")
    suspend fun open(preview: Surface?, displayDegrees: Int): String = withTimeout(12_000) {
        check(!closed)
        Diagnostics.event("VN_CAMERA_OPEN_START")
        val ids = manager.cameraIdList
        val id = ids.firstOrNull { manager.getCameraCharacteristics(it).get(CameraCharacteristics.LENS_FACING) == CameraCharacteristics.LENS_FACING_BACK }
            ?: ids.firstOrNull() ?: error("No Camera2 camera is exposed")
        val characteristics = manager.getCameraCharacteristics(id)
        val sizes = characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)?.getOutputSizes(ImageFormat.JPEG)?.toList().orEmpty()
        require(sizes.isNotEmpty()) { "Camera exposes no JPEG output" }
        val size = sizes.filter { it.width.toLong() * it.height <= 2_000_000 }.maxByOrNull { it.width.toLong() * it.height }
            ?: sizes.minByOrNull { it.width.toLong() * it.height }!!
        orientation = ((characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION) ?: 0) - displayDegrees + 360) % 360
        reader = ImageReader.newInstance(size.width, size.height, ImageFormat.JPEG, 2)
        device = suspendCancellableCoroutine { continuation ->
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    if (closed || !continuation.isActive) camera.close()
                    else continuation.resume(camera) { camera.close() }
                }
                override fun onDisconnected(camera: CameraDevice) {
                    camera.close()
                    if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Camera disconnected"))
                    else if (!closed) fatal("Camera disconnected")
                }
                override fun onError(camera: CameraDevice, error: Int) {
                    camera.close()
                    if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Camera error $error"))
                    else if (!closed) fatal("Camera error $error")
                }
            }, handler)
        }
        val surfaces = listOfNotNull(reader!!.surface, preview)
        session = suspendCancellableCoroutine { continuation ->
            @Suppress("DEPRECATION")
            device!!.createCaptureSession(surfaces, object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(s: CameraCaptureSession) {
                    if (closed || !continuation.isActive) s.close() else continuation.resume(s) { s.close() }
                }
                override fun onConfigureFailed(s: CameraCaptureSession) {
                    s.close()
                    if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Camera output configuration rejected"))
                }
            }, handler)
        }
        if (preview != null) {
            val request = device!!.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(preview)
                set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
            }
            session!!.setRepeatingRequest(request.build(), null, handler)
        }
        Diagnostics.event("VN_CAMERA_OPEN_SUCCESS", "camera=$id jpeg=${size.width}x${size.height} preview=${preview != null}")
        Diagnostics.event("CAMERA_OPENED", "camera=$id")
        "${size.width} × ${size.height}" + if (preview == null) " — NO PREVIEW: AIM GLASSES" else " — LIVE PREVIEW"
    }

    suspend fun capture(): ByteArray = withTimeout(12_000) {
        check(!closed && !capturing) { "Camera busy or closed" }
        capturing = true
        Diagnostics.event("VN_CAPTURE_START")
        Diagnostics.event("CAPTURE_STARTED")
        try {
            suspendCancellableCoroutine { continuation ->
                var bytes: ByteArray? = null
                var completed = false
                fun deliver() { if (completed && bytes != null && continuation.isActive) continuation.resume(bytes!!) }
                val imageReader = reader ?: error("Camera reader missing")
                imageReader.setOnImageAvailableListener({ r ->
                    try {
                        r.acquireNextImage()?.use { image ->
                            val buffer = image.planes[0].buffer
                            val jpeg = ByteArray(buffer.remaining()).also { buffer.get(it) }
                            Diagnostics.event("VN_CAPTURE_JPEG_RECEIVED", "bytes=${jpeg.size}")
                            bytes = jpeg
                        }
                        deliver()
                    } catch (e: Exception) { if (continuation.isActive) continuation.resumeWithException(e) }
                }, handler)
                continuation.invokeOnCancellation { runCatching { imageReader.setOnImageAvailableListener(null, null) } }
                try {
                    val request = device!!.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE).apply {
                        addTarget(imageReader.surface)
                        set(CaptureRequest.CONTROL_MODE, CaptureRequest.CONTROL_MODE_AUTO)
                        set(CaptureRequest.JPEG_ORIENTATION, orientation)
                        set(CaptureRequest.JPEG_QUALITY, 90.toByte())
                    }
                    session!!.capture(request.build(), object : CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(s: CameraCaptureSession, request: CaptureRequest, result: TotalCaptureResult) { completed = true; deliver() }
                        override fun onCaptureFailed(s: CameraCaptureSession, request: CaptureRequest, failure: CaptureFailure) {
                            if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Capture failed reason=${failure.reason}"))
                        }
                        override fun onCaptureSequenceAborted(s: CameraCaptureSession, sequenceId: Int) {
                            if (continuation.isActive) continuation.resumeWithException(IllegalStateException("Capture aborted"))
                        }
                    }, handler)
                } catch (e: Exception) { if (continuation.isActive) continuation.resumeWithException(e) }
            }
        } finally { runCatching { reader?.setOnImageAvailableListener(null, null) }; capturing = false }
    }

    fun close() {
        if (closed) return
        closed = true
        runCatching { session?.stopRepeating() }
        runCatching { session?.abortCaptures() }
        runCatching { session?.close() }; session = null
        runCatching { device?.close() }; device = null
        runCatching { reader?.setOnImageAvailableListener(null, null) }
        runCatching { reader?.close() }; reader = null
        thread.quitSafely()
    }
}
