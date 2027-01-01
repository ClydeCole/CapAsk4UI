package com.clydecole.capask4ui.capture

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import androidx.annotation.RequiresApi
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppResources
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * A screenshot shrunk and JPEG-encoded for upload.
 *
 * [jpeg] is the exact bytes that go into `image_url` (after base64 encoding in `AiClient`).
 * Keeping the raw JPEG — not the base64 string — lets the UI show the same image that was sent
 * and keeps the in-memory copy ~33% smaller.
 */
data class ScreenCapture(
    val jpeg: ByteArray,
    val width: Int,
    val height: Int,
) {
    val bytes: Int get() = jpeg.size
}

/** A screenshot failure the user can act on; the message is shown in an error notification. */
class ScreenCaptureException(message: String) : Exception(message)

/**
 * Grabs the current screen through the accessibility service — no MediaProjection consent
 * dialog, no root, no adb. Requires API 30 and `android:canTakeScreenshot="true"` in
 * `res/xml/accessibility_service_config.xml`.
 *
 * The hardware buffer is copied into a software bitmap because `Bitmap.compress()` cannot read
 * a hardware bitmap, then scaled so the longest edge is [MAX_LONG_EDGE] px. A full-resolution
 * ARGB copy of a 1240x2772 screen is ~13 MB, so the copy is recycled before returning.
 */
object ScreenshotCapturer {
    /** Longest edge of the uploaded image. 1280 keeps text readable and the upload small. */
    private const val MAX_LONG_EDGE = 1280

    private const val JPEG_QUALITY = 80

    suspend fun capture(service: AccessibilityService): ScreenCapture {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            throw ScreenCaptureException(
                AppResources.string(R.string.capture_error_android_11)
            )
        }
        if (!canTakeScreenshots(service)) {
            // The capability comes from the XML config, so a service enabled before that
            // attribute was added keeps the old, screenshot-less info until it is re-enabled.
            throw ScreenCaptureException(
                AppResources.string(R.string.capture_error_no_permission)
            )
        }

        val bitmap = grab(service)
        return withContext(Dispatchers.Default) { encode(bitmap) }
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun canTakeScreenshots(service: AccessibilityService): Boolean {
        val info = service.serviceInfo ?: return false
        return info.capabilities and
            AccessibilityServiceInfo.CAPABILITY_CAN_TAKE_SCREENSHOT != 0
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private suspend fun grab(service: AccessibilityService): Bitmap =
        suspendCancellableCoroutine { continuation ->
            service.takeScreenshot(
                Display.DEFAULT_DISPLAY,
                service.mainExecutor,
                object : AccessibilityService.TakeScreenshotCallback {
                    override fun onSuccess(result: AccessibilityService.ScreenshotResult) {
                        val buffer = result.hardwareBuffer
                        val bitmap = try {
                            // wrapHardwareBuffer() keeps the buffer alive; copy it out first,
                            // then close the buffer. The copy is a normal software bitmap.
                            Bitmap.wrapHardwareBuffer(buffer, result.colorSpace)
                                ?.copy(Bitmap.Config.ARGB_8888, false)
                        } finally {
                            buffer.close()
                        }

                        if (bitmap == null) {
                            continuation.resumeWithException(
                                ScreenCaptureException(
                                    AppResources.string(R.string.capture_error_decode)
                                )
                            )
                        } else if (!continuation.isActive) {
                            // Cancelled while the system was taking the shot: do not leak it.
                            bitmap.recycle()
                        } else {
                            continuation.resume(bitmap)
                        }
                    }

                    override fun onFailure(errorCode: Int) {
                        continuation.resumeWithException(
                            ScreenCaptureException(describe(errorCode))
                        )
                    }
                },
            )
        }

    private fun encode(source: Bitmap): ScreenCapture {
        val longEdge = max(source.width, source.height)
        val scaled = if (longEdge <= MAX_LONG_EDGE) {
            source
        } else {
            val ratio = MAX_LONG_EDGE.toFloat() / longEdge
            Bitmap.createScaledBitmap(
                source,
                (source.width * ratio).roundToInt().coerceAtLeast(1),
                (source.height * ratio).roundToInt().coerceAtLeast(1),
                true,
            )
        }

        val jpeg = ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }

        val width = scaled.width
        val height = scaled.height
        if (scaled !== source) scaled.recycle()
        source.recycle()

        return ScreenCapture(
            jpeg = jpeg,
            width = width,
            height = height,
        )
    }

    private fun describe(errorCode: Int): String {
        val res = when (errorCode) {
            AccessibilityService.ERROR_TAKE_SCREENSHOT_NO_ACCESSIBILITY_ACCESS ->
                R.string.capture_error_no_permission
            AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT ->
                R.string.capture_error_too_frequent
            AccessibilityService.ERROR_TAKE_SCREENSHOT_INVALID_DISPLAY ->
                R.string.capture_error_no_display
            AccessibilityService.ERROR_TAKE_SCREENSHOT_SECURE_WINDOW ->
                R.string.capture_error_secure
            AccessibilityService.ERROR_TAKE_SCREENSHOT_INTERNAL_ERROR ->
                R.string.capture_error_internal
            else -> return AppResources.string(R.string.capture_error_code, errorCode)
        }
        return AppResources.string(res)
    }
}
