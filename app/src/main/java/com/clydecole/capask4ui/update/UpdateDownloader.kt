package com.clydecole.capask4ui.update

import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Environment
import java.io.File

/**
 * System DownloadManager wrappers for the APK download. The download keeps going even if the
 * App process is killed; [UpdateManager] verifies it and copies it into private storage.
 */
internal object UpdateDownloader {

    const val APK_MIME = "application/vnd.android.package-archive"
    private const val SUBDIR = "updates"
    private val DOWNLOAD_DIR_TYPE = Environment.DIRECTORY_DOWNLOADS

    data class Snapshot(
        val status: Int,
        val downloadedBytes: Long,
        val totalBytes: Long,
        val reason: Int,
    )

    fun externalApkFile(context: Context, manifest: UpdateManifest): File {
        val base = context.getExternalFilesDir(DOWNLOAD_DIR_TYPE) ?: context.cacheDir
        return File(File(base, SUBDIR), "capask4ui-${manifest.versionCode}.apk")
    }

    fun enqueue(context: Context, manifest: UpdateManifest): Long {
        val base = context.getExternalFilesDir(DOWNLOAD_DIR_TYPE)
            ?: error("external_storage_unavailable")
        val dir = File(base, SUBDIR).apply { mkdirs() }
        val fileName = "capask4ui-${manifest.versionCode}.apk"
        val target = File(dir, fileName)
        if (target.exists()) target.delete()
        dir.listFiles()?.forEach { file -> if (file.name != fileName) file.delete() }

        val manager = downloadManager(context)
        val request = DownloadManager.Request(Uri.parse(manifest.apkUrl))
            .setMimeType(APK_MIME)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_HIDDEN)
            .setAllowedNetworkTypes(
                DownloadManager.Request.NETWORK_WIFI or DownloadManager.Request.NETWORK_MOBILE
            )
            .setAllowedOverMetered(true)
            .setAllowedOverRoaming(false)
            .setDestinationInExternalFilesDir(context, DOWNLOAD_DIR_TYPE, "$SUBDIR/$fileName")

        val id = manager.enqueue(request)
        if (id == -1L) error("enqueue_failed")
        return id
    }

    fun query(context: Context, id: Long): Snapshot? {
        return try {
            downloadManager(context)
                .query(DownloadManager.Query().setFilterById(id))
                .use { cursor ->
                    if (!cursor.moveToFirst()) return null
                    Snapshot(
                        status = cursor.getInt(
                            cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS)
                        ),
                        downloadedBytes = cursor.getLong(
                            cursor.getColumnIndexOrThrow(
                                DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR
                            )
                        ).coerceAtLeast(0L),
                        totalBytes = cursor.getLong(
                            cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                        ),
                        reason = cursor.getInt(
                            cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_REASON)
                        ),
                    )
                }
        } catch (_: Exception) {
            null
        }
    }

    fun remove(context: Context, id: Long) {
        runCatching { downloadManager(context).remove(id) }
    }

    private fun downloadManager(context: Context): DownloadManager =
        context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
}
