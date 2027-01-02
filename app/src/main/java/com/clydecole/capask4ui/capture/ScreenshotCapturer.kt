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
 * 縮小並以 JPEG 編碼、準備上傳的截圖。
 *
 * [jpeg] 就是放進 `image_url` 的原始位元組（在 `AiClient` 裡才做 base64 編碼）。
 * 保留原始 JPEG — 而不是 base64 字串 — 讓 UI 能顯示實際送出的同一張圖，
 * 也讓記憶體中的副本小約 33%。
 */
data class ScreenCapture(
    val jpeg: ByteArray,
    val width: Int,
    val height: Int,
) {
    val bytes: Int get() = jpeg.size
}

/** 使用者能據以處理的截圖失敗；訊息會顯示在錯誤通知中。 */
class ScreenCaptureException(message: String) : Exception(message)

/**
 * 透過無障礙服務抓取目前畫面 — 不需要 MediaProjection 同意對話框、不需要 root、不需要 adb。
 * 需要 API 30，且 `res/xml/accessibility_service_config.xml` 內要有
 * `android:canTakeScreenshot="true"`。
 *
 * 硬體緩衝區會先複製成軟體 bitmap，因為 `Bitmap.compress()` 無法讀取硬體 bitmap，
 * 接著再縮放到最長邊為 [MAX_LONG_EDGE] px。1240x2772 螢幕的全解析度 ARGB 副本約 13 MB，
 * 所以回傳前會回收該副本。
 */
object ScreenshotCapturer {
    /** 上傳圖片的最長邊。1280 讓文字保持清晰，同時讓上傳量維持精簡。 */
    private const val MAX_LONG_EDGE = 1280

    private const val JPEG_QUALITY = 80

    suspend fun capture(service: AccessibilityService): ScreenCapture {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            throw ScreenCaptureException(
                AppResources.string(R.string.capture_error_android_11)
            )
        }
        if (!canTakeScreenshots(service)) {
            // 這項能力來自 XML 設定，所以在該屬性加入前就啟用的服務，會一直維持舊的、
            // 沒有截圖能力的資訊，直到重新啟用服務為止。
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
                            // wrapHardwareBuffer() 會讓緩衝區保持存活；先複製出來，
                            // 再關閉緩衝區。複製出來的是一般軟體 bitmap。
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
                            // 系統截圖途中被取消：不要讓它洩漏。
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
