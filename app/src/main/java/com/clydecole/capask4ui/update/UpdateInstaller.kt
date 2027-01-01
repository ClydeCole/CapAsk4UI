package com.clydecole.capask4ui.update

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import com.clydecole.capask4ui.BuildConfig
import com.clydecole.capask4ui.logging.Diagnostics
import java.io.File

internal sealed interface UpdateInstallResult {
    data object Started : UpdateInstallResult
    data object NeedsInstallPermission : UpdateInstallResult
    data object ApkMissing : UpdateInstallResult
    data object Failed : UpdateInstallResult
}

/** Hands the verified APK to the system package installer. */
internal object UpdateInstaller {

    fun install(context: Context, apkFile: File): UpdateInstallResult {
        if (!apkFile.isFile) {
            Diagnostics.warn("update_install_failed", "reason" to "missing_apk")
            return UpdateInstallResult.ApkMissing
        }
        if (!context.packageManager.canRequestPackageInstalls()) {
            Diagnostics.event("update_install_permission_needed")
            return UpdateInstallResult.NeedsInstallPermission
        }

        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile,
            )
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, UpdateDownloader.APK_MIME)
                clipData = ClipData.newRawUri("apk", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            start(context, intent)
            Diagnostics.event("update_install_started", "from" to BuildConfig.VERSION_CODE)
            UpdateInstallResult.Started
        } catch (_: Exception) {
            Diagnostics.warn("update_install_failed", "reason" to "intent")
            UpdateInstallResult.Failed
        }
    }

    fun openInstallPermissionSettings(context: Context): Boolean = try {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        )
        start(context, intent)
        true
    } catch (_: Exception) {
        Diagnostics.warn("update_install_failed", "reason" to "permission_settings")
        false
    }

    private fun start(context: Context, intent: Intent) {
        if (context !is Activity) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }
}
