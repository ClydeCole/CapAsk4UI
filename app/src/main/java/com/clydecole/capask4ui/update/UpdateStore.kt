package com.clydecole.capask4ui.update

import android.content.Context
import java.io.File

/**
 * Local state for the update flow.
 *
 * - `download_id` / `download_manifest`: the DownloadManager request currently in flight.
 * - `pending_manifest`: an APK that was downloaded, verified and copied into the private
 *   `filesDir/updates/` directory, waiting for the next launch prompt.
 * - `deferred_manifest`: an update discovered after the startup splash stopped waiting; it is
 *   offered on the next launch instead of interrupting the current session.
 */
internal object UpdateStore {

    private const val PREFS_NAME = "update_state"
    private const val KEY_DOWNLOAD_ID = "download_id"
    private const val KEY_DOWNLOAD_MANIFEST = "download_manifest"
    private const val KEY_PENDING_MANIFEST = "pending_manifest"
    private const val KEY_DEFERRED_MANIFEST = "deferred_manifest"
    private const val KEY_LATEST_LOGGED_VERSION = "latest_logged_version"
    private const val KEY_LAST_MANIFEST = "last_manifest"
    private const val UPDATE_DIR = "updates"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun downloadId(context: Context): Long? =
        prefs(context).getLong(KEY_DOWNLOAD_ID, -1L).takeIf { it >= 0L }

    fun saveDownload(context: Context, id: Long, manifest: UpdateManifest) {
        prefs(context).edit()
            .putLong(KEY_DOWNLOAD_ID, id)
            .putString(KEY_DOWNLOAD_MANIFEST, manifest.toJson())
            .apply()
    }

    fun downloadingManifest(context: Context): UpdateManifest? =
        prefs(context).getString(KEY_DOWNLOAD_MANIFEST, null)?.let(::parseOrNull)

    fun clearDownload(context: Context) {
        prefs(context).edit()
            .remove(KEY_DOWNLOAD_ID)
            .remove(KEY_DOWNLOAD_MANIFEST)
            .apply()
    }

    fun pendingManifest(context: Context): UpdateManifest? =
        prefs(context).getString(KEY_PENDING_MANIFEST, null)?.let(::parseOrNull)

    fun savePending(context: Context, manifest: UpdateManifest) {
        prefs(context).edit()
            .putString(KEY_PENDING_MANIFEST, manifest.toJson())
            .apply()
    }

    fun clearPending(context: Context) {
        prefs(context).edit().remove(KEY_PENDING_MANIFEST).apply()
    }

    /** Update manifest saved by a late startup check for the next launch prompt. */
    fun deferredManifest(context: Context): UpdateManifest? =
        prefs(context).getString(KEY_DEFERRED_MANIFEST, null)?.let(::parseOrNull)

    fun saveDeferredManifest(context: Context, manifest: UpdateManifest) {
        prefs(context).edit()
            .putString(KEY_DEFERRED_MANIFEST, manifest.toJson())
            .apply()
    }

    fun clearDeferredManifest(context: Context) {
        prefs(context).edit().remove(KEY_DEFERRED_MANIFEST).apply()
    }

    /**
     * Last successfully fetched remote manifest, kept across launches for offline fallback.
     * Never cleared on fetch failures; overwritten on every successful fetch.
     */
    fun lastManifest(context: Context): UpdateManifest? =
        prefs(context).getString(KEY_LAST_MANIFEST, null)?.let(::parseOrNull)

    fun saveLastManifest(context: Context, manifest: UpdateManifest) {
        prefs(context).edit()
            .putString(KEY_LAST_MANIFEST, manifest.toJson())
            .apply()
    }

    /** Installed version code for which an `up_to_date` diagnostic was already written. */
    fun loggedLatestVersion(context: Context): Int =
        prefs(context).getInt(KEY_LATEST_LOGGED_VERSION, 0)

    fun saveLoggedLatestVersion(context: Context, versionCode: Int) {
        prefs(context).edit().putInt(KEY_LATEST_LOGGED_VERSION, versionCode).apply()
    }

    /** `filesDir/updates/` — exposed to the installer through the `updates` FileProvider path. */
    fun updateDir(context: Context): File =
        File(context.applicationContext.filesDir, UPDATE_DIR)

    fun pendingApkFile(context: Context, versionCode: Int): File =
        File(updateDir(context), "capask4ui-$versionCode.apk")

    /** In-progress foreground download; resumed with HTTP Range after pause. */
    fun partialApkFile(context: Context, versionCode: Int): File =
        File(updateDir(context), "capask4ui-$versionCode.apk.part")

    /** Deletes every pending APK and `.part` file except [keepVersionCode] (null = delete all). */
    fun cleanupApks(context: Context, keepVersionCode: Int?) {
        val keepName = keepVersionCode?.let { "capask4ui-$it.apk" }
        updateDir(context).listFiles()?.forEach { file ->
            if (file.name != keepName) file.delete()
        }
    }

    private fun parseOrNull(raw: String): UpdateManifest? =
        runCatching { UpdateManifest.parse(raw) }.getOrNull()
}
