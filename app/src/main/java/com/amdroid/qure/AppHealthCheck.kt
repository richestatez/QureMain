package com.amdroid.qure

import android.content.Context
import java.io.File
import java.io.IOException

data class AppHealthReport(
    val checks: List<String>
) {
    val hasIssues: Boolean
        get() = checks.any { it.startsWith("Needs attention:") }
}

object AppHealthCheck {
    fun inspect(context: Context): AppHealthReport = AppHealthReport(
        listOf(
            checkDirectory("App storage", context.filesDir),
            checkDirectory("Encrypted audit storage", context.noBackupFilesDir),
            checkDirectory("Temporary storage", context.cacheDir)
        )
    )

    @Throws(IOException::class, SecurityException::class)
    fun clearTemporaryFiles(context: Context): String {
        val cacheDirectory = context.cacheDir
        val children = cacheDirectory.listFiles()
            ?: throw IOException("Could not inspect Qure's temporary app files.")

        children.forEach { child ->
            if (child.exists() && !child.deleteRecursively()) {
                throw IOException("Could not clear all temporary app files.")
            }
        }

        if (!isWritable(cacheDirectory)) {
            throw IOException("Temporary storage is still unavailable after cleanup.")
        }
        return "Temporary app files were cleared. Your settings, sign-in, and audit history were not changed."
    }

    private fun checkDirectory(label: String, directory: File): String =
        if (isWritable(directory)) {
            "$label: available."
        } else {
            "Needs attention: $label is not writable."
        }

    private fun isWritable(directory: File): Boolean {
        return try {
            if (!directory.isDirectory && !directory.mkdirs()) return false
            val probe = File.createTempFile("qure-health-", ".tmp", directory)
            probe.delete()
        } catch (_: IOException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }
}
