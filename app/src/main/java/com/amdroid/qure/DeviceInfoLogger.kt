package com.amdroid.qure

import android.content.Context
import android.os.Build
import java.io.File
import java.time.Instant

/**
 * Writes basic device identification metadata to app-private internal storage.
 * The log is not exposed in the UI and is not transmitted off-device.
 */
object DeviceInfoLogger {
    private const val LOG_FILE = "sentinel_internal.log"

    fun recordDeviceInfo(context: Context) {
        runCatching {
            val log = File(context.filesDir, LOG_FILE)
            val line = buildString {
                append("timestamp=").append(Instant.now()).append('\n')
                append("event=device_info_detected").append('\n')
                append("manufacturer=").append(safe(Build.MANUFACTURER)).append('\n')
                append("model=").append(safe(Build.MODEL)).append('\n')
                append("brand=").append(safe(Build.BRAND)).append('\n')
                append("device=").append(safe(Build.DEVICE)).append('\n')
                append("android_release=").append(safe(Build.VERSION.RELEASE)).append('\n')
                append("api_level=").append(Build.VERSION.SDK_INT).append('\n')
                append("security_patch=").append(safe(Build.VERSION.SECURITY_PATCH ?: "unavailable")).append('\n')
                append("---").append('\n')
            }
            log.appendText(line)
        }
    }

    private fun safe(value: String): String =
        value.replace('\n', ' ').replace('\r', ' ').take(200)
}
