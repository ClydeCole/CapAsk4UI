package com.clydecole.capask4ui.update

import android.content.Context
import java.io.File

/**
 * 更新流程的本機狀態。
 *
 * - `download_id` / `download_manifest`：目前進行中的 DownloadManager 請求。
 * - `pending_manifest`：已下載、驗證並複製到私有 `filesDir/updates/` 目錄的 APK，
 *   等待下次啟動提示。
 * - `deferred_manifest`：在啟動閃屏停止等待之後才發現的更新；會在下次啟動提供，
 *   而不是打斷目前的 session。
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

    /** 晚到的啟動檢查所儲存、供下次啟動提示使用的更新 manifest。 */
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
     * 最後一次成功抓取的遠端 manifest，跨啟動保留供離線回退使用。
     * 抓取失敗時絕不清除；每次成功抓取都會覆寫。
     */
    fun lastManifest(context: Context): UpdateManifest? =
        prefs(context).getString(KEY_LAST_MANIFEST, null)?.let(::parseOrNull)

    fun saveLastManifest(context: Context, manifest: UpdateManifest) {
        prefs(context).edit()
            .putString(KEY_LAST_MANIFEST, manifest.toJson())
            .apply()
    }

    /** 已經寫過 `up_to_date` 診斷的已安裝 versionCode。 */
    fun loggedLatestVersion(context: Context): Int =
        prefs(context).getInt(KEY_LATEST_LOGGED_VERSION, 0)

    fun saveLoggedLatestVersion(context: Context, versionCode: Int) {
        prefs(context).edit().putInt(KEY_LATEST_LOGGED_VERSION, versionCode).apply()
    }

    /** `filesDir/updates/` — 透過 `updates` FileProvider 路徑提供給安裝器。 */
    fun updateDir(context: Context): File =
        File(context.applicationContext.filesDir, UPDATE_DIR)

    fun pendingApkFile(context: Context, versionCode: Int): File =
        File(updateDir(context), "capask4ui-$versionCode.apk")

    /** 進行中的前景下載；暫停後以 HTTP Range 續傳。 */
    fun partialApkFile(context: Context, versionCode: Int): File =
        File(updateDir(context), "capask4ui-$versionCode.apk.part")

    /** 刪除所有待安裝 APK 與 `.part` 檔，除了 [keepVersionCode]（null = 全部刪除）。 */
    fun cleanupApks(context: Context, keepVersionCode: Int?) {
        val keepName = keepVersionCode?.let { "capask4ui-$it.apk" }
        updateDir(context).listFiles()?.forEach { file ->
            if (file.name != keepName) file.delete()
        }
    }

    private fun parseOrNull(raw: String): UpdateManifest? =
        runCatching { UpdateManifest.parse(raw) }.getOrNull()
}
