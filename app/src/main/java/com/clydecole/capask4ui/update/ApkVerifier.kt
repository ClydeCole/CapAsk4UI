package com.clydecole.capask4ui.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

/** Integrity checks for a downloaded update APK. */
internal object ApkVerifier {

    /** Lowercase hex SHA-256 of [file], or null if it cannot be read. */
    fun sha256(file: File): String? = try {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        digest.digest().joinToString("") { byte ->
            (byte.toInt() and 0xff).toString(16).padStart(2, '0')
        }
    } catch (_: Exception) {
        null
    }

    /** True when the APK's package name and signer match the currently installed app. */
    fun matchesInstalledApp(context: Context, apkFile: File): Boolean {
        if (!apkFile.isFile) return false
        val pm = context.packageManager
        val archiveInfo = try {
            archivePackageInfo(pm, apkFile.absolutePath)
        } catch (_: Exception) {
            null
        } ?: return false
        if (archiveInfo.packageName != context.packageName) return false

        val archiveDigest = signerDigest(archiveInfo) ?: return false
        val ownInfo = try {
            ownPackageInfo(pm, context.packageName)
        } catch (_: Exception) {
            null
        } ?: return false
        val ownDigest = signerDigest(ownInfo) ?: return false
        return archiveDigest.contentEquals(ownDigest)
    }

    /** Version code inside the APK archive, or null if it cannot be read. */
    fun versionCode(context: Context, apkFile: File): Long? {
        if (!apkFile.isFile) return null
        val pm = context.packageManager
        val info = try {
            archivePackageInfo(pm, apkFile.absolutePath)
        } catch (_: Exception) {
            null
        } ?: return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
    }

    private fun archivePackageInfo(pm: PackageManager, path: String): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, PackageManager.GET_SIGNATURES)
        }

    private fun ownPackageInfo(pm: PackageManager, packageName: String): PackageInfo? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(packageName, PackageManager.GET_SIGNATURES)
        }

    private fun signerDigest(info: PackageInfo): ByteArray? {
        val cert = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signing = info.signingInfo ?: return null
            if (signing.hasMultipleSigners()) {
                signing.apkContentsSigners?.firstOrNull()
            } else {
                signing.signingCertificateHistory?.lastOrNull()
            }
        } else {
            @Suppress("DEPRECATION")
            info.signatures?.firstOrNull()
        } ?: return null
        return MessageDigest.getInstance("SHA-256").digest(cert.toByteArray())
    }
}
