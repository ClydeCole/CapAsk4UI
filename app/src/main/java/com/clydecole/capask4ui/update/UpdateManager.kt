package com.clydecole.capask4ui.update

import android.app.DownloadManager
import android.content.Context
import com.clydecole.capask4ui.BuildConfig
import com.clydecole.capask4ui.logging.Diagnostics
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.channels.Channel
import java.io.File

/**
 * Coordinates the update flow:
 *
 * 1. [reconcile] checks whether a background DownloadManager download finished, verifies
 *    it, moves it into private storage and returns a verified pending update for the prompt.
 * 2. [checkForUpdate] only fetches the remote manifest and decides whether to offer a new
 *    download or an already verified APK. It never starts a download by itself.
 * 3. [startDownload] starts the download after the user chooses 立即更新 (foreground,
 *    resume-capable download into a `.part` file) or 後臺更新 (background DownloadManager).
 * 4. [watchForegroundDownload] runs the foreground download, reports progress/pause state,
 *    verifies the finished APK and reports Ready or Failed.
 *
 * Network and disk work always runs on [Dispatchers.IO]; failures never disturb the App.
 */
internal object UpdateManager {

    data class PendingUpdate(
        val manifest: UpdateManifest,
        val apkFile: File,
    )

    enum class FailureReason {
        START,
        DOWNLOAD,
        VERIFY,
        STORAGE,
        FETCH,
    }

    /** Outcome of refreshing `update.json` before retrying a failed download. */
    sealed interface RetryDecision {
        data class Download(val manifest: UpdateManifest) : RetryDecision
        data object UpToDate : RetryDecision
        data object Failed : RetryDecision
    }

    /** Outcome of refreshing `update.json` right before a cached prompt starts downloading. */
    sealed interface PreDownloadDecision {
        data class Download(val manifest: UpdateManifest) : PreDownloadDecision
        data class Replace(val manifest: UpdateManifest) : PreDownloadDecision
        data object UpToDate : PreDownloadDecision
        data object Failed : PreDownloadDecision
    }

    /** Outcome of verifying a completed download against the freshest manifest. */
    private sealed interface DownloadCheck {
        data class Valid(val manifest: UpdateManifest) : DownloadCheck
        data class Invalid(
            val manifest: UpdateManifest,
            val reason: String,
            val offerNewManifest: Boolean,
        ) : DownloadCheck
        data object UpToDate : DownloadCheck
    }

    sealed interface UpdateState {
        val manifest: UpdateManifest

        data class Idle(override val manifest: UpdateManifest) : UpdateState

        data class Fetching(override val manifest: UpdateManifest) : UpdateState

        data class Downloading(
            override val manifest: UpdateManifest,
            val downloadedBytes: Long,
            val totalBytes: Long,
        ) : UpdateState

        data class Paused(
            override val manifest: UpdateManifest,
            val downloadedBytes: Long,
            val totalBytes: Long,
        ) : UpdateState

        data class Verifying(override val manifest: UpdateManifest) : UpdateState

        data class Failed(
            override val manifest: UpdateManifest,
            val reason: FailureReason,
        ) : UpdateState

        data class Ready(val pending: PendingUpdate) : UpdateState {
            override val manifest: UpdateManifest get() = pending.manifest
        }
    }

    @Volatile
    private var activeForeground: ForegroundDownloadControl? = null

    suspend fun reconcile(context: Context): PendingUpdate? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        resumeCompletedDownload(app)
        loadValidPending(app)
    }

    /**
     * Update prompt that can be shown immediately on launch (verified APK first, otherwise a
     * late result deferred by the previous launch). Does not touch the network.
     */
    suspend fun cachedStartupState(
        context: Context,
        pending: PendingUpdate?,
    ): UpdateState? = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val deferred = validDeferredManifest(app)
        val cached = validCachedManifest(app)
        selectCachedState(pending, deferred, cached)
    }

    /**
     * Fetches `update.json` and returns what the UI should show, or null when nothing is
     * needed. [pending] is the verified APK returned by [reconcile], if any.
     */
    suspend fun checkForUpdate(context: Context, pending: PendingUpdate?): UpdateState? =
        withContext(Dispatchers.IO) {
            checkForUpdateBlocking(context.applicationContext, pending)
        }

    /**
     * Called when the startup check finishes after the splash stopped waiting. Only an
     * available update has to be written here; a verified pending APK was already persisted,
     * and `checkForUpdate` itself clears an outdated deferred manifest on `up_to_date`.
     */
    suspend fun deferLateResult(context: Context, state: UpdateState?) {
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            if (state is UpdateState.Idle) {
                UpdateStore.saveDeferredManifest(app, state.manifest)
            }
        }
    }

    suspend fun startDownload(
        context: Context,
        manifest: UpdateManifest,
        background: Boolean,
    ): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        if (background) {
            startBackgroundDownloadBlocking(app, manifest)
        } else {
            prepareForegroundDownloadBlocking(app, manifest)
        }
    }

    /**
     * Refreshes `update.json` after the user taps 立即更新 / 後臺更新 on a locally cached
     * prompt. A changed remote manifest replaces the prompt instead of downloading stale data.
     */
    suspend fun resolveBeforeDownload(
        context: Context,
        current: UpdateManifest,
    ): PreDownloadDecision = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        when (val result = UpdateChecker.fetch(app)) {
            is UpdateCheckResult.UpdateAvailable -> {
                UpdateStore.clearDeferredManifest(app)
                if (result.manifest == current) {
                    PreDownloadDecision.Download(result.manifest)
                } else {
                    PreDownloadDecision.Replace(result.manifest)
                }
            }

            is UpdateCheckResult.UpToDate -> {
                UpdateStore.clearDeferredManifest(app)
                if (UpdateStore.pendingManifest(app) != null) discardPending(app, "up_to_date")
                cancelActiveDownload(app)
                UpdateStore.cleanupApks(app, null)
                PreDownloadDecision.UpToDate
            }

            is UpdateCheckResult.Failed,
            is UpdateCheckResult.NotConfigured -> PreDownloadDecision.Failed
        }
    }

    suspend fun pauseDownload(context: Context): Boolean {
        val control = activeForeground ?: return false
        if (control.cancelled) return false
        control.pause()
        return true
    }

    suspend fun resumeDownload(context: Context): Boolean {
        val control = activeForeground ?: return false
        if (control.cancelled) return false
        control.resume()
        return true
    }

    suspend fun cancelDownload(context: Context, manifest: UpdateManifest? = null) {
        withContext(Dispatchers.IO) {
            val app = context.applicationContext
            val control = activeForeground
            control?.cancel()
            if (manifest != null) {
                UpdateStore.partialApkFile(app, manifest.versionCode).delete()
            }
            control?.partialFile?.delete()
            if (activeForeground === control) activeForeground = null
            cancelActiveDownload(app)
            Diagnostics.event("update_download_cancelled")
        }
    }

    /**
     * Runs the foreground download until it finishes, fails or is cancelled. [onState] is
     * called on the caller's coroutine context.
     */
    suspend fun watchForegroundDownload(
        context: Context,
        manifest: UpdateManifest,
        onState: (UpdateState?) -> Unit,
    ) = coroutineScope {
        val app = context.applicationContext
        val control = activeForeground
            ?.takeIf { it.manifest.versionCode == manifest.versionCode && !it.cancelled }
            ?: ForegroundDownloadControl(
                manifest,
                UpdateStore.partialApkFile(app, manifest.versionCode),
            ).also { activeForeground = it }

        val events = Channel<UpdateState?>(Channel.UNLIMITED)
        val worker = launch(Dispatchers.IO) {
            try {
                runForegroundDownload(app, control, manifest) { state ->
                    events.trySend(state)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Diagnostics.warn("update_download_failed", "reason" to "unexpected")
                if (activeForeground === control) control.partialFile.delete()
                events.trySend(UpdateState.Failed(manifest, FailureReason.DOWNLOAD))
            } finally {
                if (activeForeground === control) activeForeground = null
                events.close()
            }
        }
        for (state in events) onState(state)
        worker.join()
    }

    private suspend fun runForegroundDownload(
        context: Context,
        control: ForegroundDownloadControl,
        manifest: UpdateManifest,
        emit: (UpdateState?) -> Unit,
    ) {
        val partial = control.partialFile
        val total = manifest.sizeBytes
        partial.parentFile?.mkdirs()
        emit(
            UpdateState.Downloading(
                manifest,
                partial.length().coerceIn(0L, total),
                total,
            )
        )

        while (true) {
            currentCoroutineContext().ensureActive()
            if (control.cancelled) {
                if (activeForeground === control) partial.delete()
                return
            }
            if (control.paused) {
                emit(
                    UpdateState.Paused(
                        manifest,
                        partial.length().coerceIn(0L, total),
                        total,
                    )
                )
                control.awaitResume()
                continue
            }

            // Resume immediately on the next attempt: reconnect (DNS/TLS/Range) may take a
            // while, so do not leave the UI stuck on Paused until the first bytes arrive.
            val resumedBytes = partial.length().coerceIn(0L, total)
            emit(UpdateState.Downloading(manifest, resumedBytes, total))
            var lastEmitted = resumedBytes
            val result = ForegroundDownloader.transferOnce(manifest, control) { bytes ->
                val clamped = bytes.coerceIn(0L, total)
                if (clamped != lastEmitted) {
                    lastEmitted = clamped
                    emit(UpdateState.Downloading(manifest, clamped, total))
                }
            }
            when (result) {
                TransferResult.Complete -> {
                    emit(UpdateState.Downloading(manifest, total, total))
                    break
                }

                TransferResult.Paused -> Unit

                TransferResult.Cancelled -> {
                    if (activeForeground === control) partial.delete()
                    return
                }

                is TransferResult.Failed -> {
                    Diagnostics.warn("update_download_failed", "reason" to result.reason)
                    if (activeForeground === control) partial.delete()
                    emit(UpdateState.Failed(manifest, FailureReason.DOWNLOAD))
                    return
                }
            }
        }

        emit(UpdateState.Verifying(manifest))
        emit(completeForegroundDownload(context, control, manifest))
    }

    /**
     * Re-fetches `update.json` before a retry so a changed manifest or APK does not keep
     * retrying the stale URL / hash from the previous attempt. Failures are reported as
     * [RetryDecision.Failed] instead of reusing the stale manifest.
     */
    suspend fun resolveRetry(context: Context): RetryDecision =
        withContext(Dispatchers.IO) {
            when (val result = UpdateChecker.fetch(context.applicationContext)) {
                is UpdateCheckResult.UpdateAvailable -> RetryDecision.Download(result.manifest)
                is UpdateCheckResult.UpToDate -> RetryDecision.UpToDate
                is UpdateCheckResult.Failed,
                is UpdateCheckResult.NotConfigured -> RetryDecision.Failed
            }
        }

    private fun checkForUpdateBlocking(
        context: Context,
        pending: PendingUpdate?,
    ): UpdateState? {
        val deferred = validDeferredManifest(context)
        val cached = validCachedManifest(context)
        return when (val result = UpdateChecker.fetch(context)) {
            is UpdateCheckResult.NotConfigured,
            is UpdateCheckResult.Failed -> fallbackUpdateState(pending, deferred, cached)

            is UpdateCheckResult.UpToDate -> {
                UpdateStore.clearDeferredManifest(context)
                if (pending != null) discardPending(context, "up_to_date")
                cancelActiveDownload(context)
                UpdateStore.cleanupApks(context, null)
                null
            }

            is UpdateCheckResult.UpdateAvailable -> {
                val manifest = result.manifest
                if (manifest.versionCode <= BuildConfig.VERSION_CODE) {
                    UpdateStore.clearDeferredManifest(context)
                    if (pending != null) discardPending(context, "already_updated")
                    return null
                }
                UpdateStore.clearDeferredManifest(context)
                if (pending != null) {
                    when {
                        pending.manifest.versionCode == manifest.versionCode -> {
                            if (pending.manifest.sha256 != manifest.sha256 ||
                                pending.manifest.sizeBytes != manifest.sizeBytes
                            ) {
                                discardPending(context, "manifest_changed")
                                return UpdateState.Idle(manifest)
                            }
                            if (pending.manifest != manifest) {
                                UpdateStore.savePending(context, manifest)
                            }
                            return UpdateState.Ready(PendingUpdate(manifest, pending.apkFile))
                        }

                        pending.manifest.versionCode < manifest.versionCode -> {
                            discardPending(context, "newer_remote")
                            return UpdateState.Idle(manifest)
                        }

                        // Local pending is newer than the server manifest: keep it (no downgrade).
                        else -> return UpdateState.Ready(pending)
                    }
                }
                UpdateState.Idle(manifest)
            }
        }
    }

    /** Remote unavailable: keep showing a verified APK or the newest local manifest. */
    private fun fallbackUpdateState(
        pending: PendingUpdate?,
        deferred: UpdateManifest?,
        cached: UpdateManifest?,
    ): UpdateState? = selectCachedState(pending, deferred, cached)

    private fun selectCachedState(
        pending: PendingUpdate?,
        deferred: UpdateManifest?,
        cached: UpdateManifest?,
    ): UpdateState? {
        val prompt = listOfNotNull(cached, deferred).maxByOrNull { it.versionCode }
        return when {
            pending != null &&
                (prompt == null || pending.manifest.versionCode >= prompt.versionCode) ->
                UpdateState.Ready(pending)

            prompt != null -> UpdateState.Idle(prompt)
            else -> pending?.let { UpdateState.Ready(it) }
        }
    }

    private fun validDeferredManifest(context: Context): UpdateManifest? {
        val manifest = UpdateStore.deferredManifest(context) ?: return null
        if (manifest.versionCode <= BuildConfig.VERSION_CODE ||
            !UpdateChecker.isAllowedUrl(manifest.apkUrl)
        ) {
            UpdateStore.clearDeferredManifest(context)
            return null
        }
        return manifest
    }

    /** Last successful remote manifest, only when it still targets a newer version. */
    private fun validCachedManifest(context: Context): UpdateManifest? {
        val manifest = UpdateStore.lastManifest(context) ?: return null
        if (manifest.versionCode <= BuildConfig.VERSION_CODE ||
            !UpdateChecker.isAllowedUrl(manifest.apkUrl)
        ) {
            return null
        }
        return manifest
    }

    private fun prepareForegroundDownloadBlocking(
        context: Context,
        manifest: UpdateManifest,
    ): Boolean {
        if (!UpdateChecker.isAllowedUrl(manifest.apkUrl)) {
            Diagnostics.warn("update_check_failed", "reason" to "insecure_apk_url")
            return false
        }
        activeForeground?.let { old ->
            old.cancel()
            old.partialFile.delete()
        }
        activeForeground = null
        cancelActiveDownload(context)

        val partial = UpdateStore.partialApkFile(context, manifest.versionCode)
        partial.delete()
        activeForeground = ForegroundDownloadControl(manifest, partial)
        Diagnostics.event(
            "update_download_started",
            "from" to BuildConfig.VERSION_CODE,
            "to" to manifest.versionCode,
            "mode" to "foreground",
        )
        return true
    }

    private fun startBackgroundDownloadBlocking(
        context: Context,
        manifest: UpdateManifest,
    ): Boolean {
        if (!UpdateChecker.isAllowedUrl(manifest.apkUrl)) {
            Diagnostics.warn("update_check_failed", "reason" to "insecure_apk_url")
            return false
        }

        val existingId = UpdateStore.downloadId(context)
        val existing = UpdateStore.downloadingManifest(context)
        if (existingId != null && existing != null &&
            existing.versionCode == manifest.versionCode &&
            existing.sha256 == manifest.sha256 &&
            existing.sizeBytes == manifest.sizeBytes
        ) {
            return true
        }
        if (existingId != null) cancelActiveDownload(context)

        val id = try {
            UpdateDownloader.enqueue(context, manifest)
        } catch (_: Exception) {
            Diagnostics.warn("update_download_failed", "reason" to "enqueue")
            return false
        }
        UpdateStore.saveDownload(context, id, manifest)
        Diagnostics.event(
            "update_download_started",
            "from" to BuildConfig.VERSION_CODE,
            "to" to manifest.versionCode,
            "mode" to "background",
        )
        return true
    }

    private fun completeForegroundDownload(
        context: Context,
        control: ForegroundDownloadControl,
        manifest: UpdateManifest,
    ): UpdateState? {
        val partial = control.partialFile
        val result = when (val check = checkDownloadedWithFreshManifest(context, partial, manifest)) {
            is DownloadCheck.Valid -> completeVerifiedDownload(context, partial, check.manifest)
            is DownloadCheck.Invalid -> invalidDownloadState(check)
            DownloadCheck.UpToDate -> {
                discardAllUpdateFiles(context)
                null
            }
        }
        partial.delete()
        return result
    }

    private fun completeDownload(
        context: Context,
        id: Long,
        manifest: UpdateManifest,
    ): UpdateState? {
        val external = UpdateDownloader.externalApkFile(context, manifest)
        val result = when (val check = checkDownloadedWithFreshManifest(context, external, manifest)) {
            is DownloadCheck.Valid -> completeVerifiedDownload(context, external, check.manifest)
            is DownloadCheck.Invalid -> invalidDownloadState(check)
            DownloadCheck.UpToDate -> {
                discardAllUpdateFiles(context)
                null
            }
        }

        UpdateStore.clearDownload(context)
        UpdateDownloader.remove(context, id)
        external.delete()
        return result
    }

    /**
     * Re-fetches `update.json` when a download finishes so a manifest/APK rotation during the
     * transfer does not stay pinned to the startup manifest. If the remote cannot be reached
     * we keep verifying against [original] so an offline completion still works.
     */
    private fun checkDownloadedWithFreshManifest(
        context: Context,
        file: File,
        original: UpdateManifest,
    ): DownloadCheck {
        val fresh = when (val result = UpdateChecker.fetch(context.applicationContext)) {
            is UpdateCheckResult.UpdateAvailable -> result.manifest
            is UpdateCheckResult.UpToDate -> return DownloadCheck.UpToDate
            is UpdateCheckResult.NotConfigured,
            is UpdateCheckResult.Failed -> null
        }
        val target = fresh ?: original
        val reason = verifyDownloaded(context, file, target)
        if (reason == null) return DownloadCheck.Valid(target)
        val identityChanged = fresh != null && (
            fresh.versionCode != original.versionCode ||
                fresh.sha256 != original.sha256 ||
                fresh.sizeBytes != original.sizeBytes ||
                fresh.apkUrl != original.apkUrl
            )
        return DownloadCheck.Invalid(
            manifest = target,
            reason = reason,
            offerNewManifest = identityChanged,
        )
    }

    private fun invalidDownloadState(check: DownloadCheck.Invalid): UpdateState {
        Diagnostics.warn(
            "update_download_invalid",
            "version" to check.manifest.versionCode,
            "reason" to check.reason,
        )
        return if (check.offerNewManifest) {
            // The remote manifest changed while downloading; let the UI offer the fresh
            // manifest instead of retrying the stale hash forever.
            UpdateState.Idle(check.manifest)
        } else {
            UpdateState.Failed(check.manifest, FailureReason.VERIFY)
        }
    }

    private fun completeVerifiedDownload(
        context: Context,
        source: File,
        manifest: UpdateManifest,
    ): UpdateState {
        val target = UpdateStore.pendingApkFile(context, manifest.versionCode)
        if (copyAtomically(source, target)) {
            UpdateStore.savePending(context, manifest)
            UpdateStore.cleanupApks(context, manifest.versionCode)
            Diagnostics.event(
                "update_download_verified",
                "version" to manifest.versionCode,
                "bytes" to manifest.sizeBytes,
            )
            return UpdateState.Ready(PendingUpdate(manifest, target))
        }
        Diagnostics.warn(
            "update_download_invalid",
            "version" to manifest.versionCode,
            "reason" to "copy_failed",
        )
        target.delete()
        return UpdateState.Failed(manifest, FailureReason.STORAGE)
    }

    private fun discardAllUpdateFiles(context: Context) {
        UpdateStore.clearDeferredManifest(context)
        UpdateStore.clearPending(context)
        UpdateStore.cleanupApks(context, null)
    }

    private fun resumeCompletedDownload(context: Context) {
        val id = UpdateStore.downloadId(context) ?: return
        val manifest = UpdateStore.downloadingManifest(context)
        if (manifest == null || manifest.versionCode <= BuildConfig.VERSION_CODE) {
            cancelActiveDownload(context)
            return
        }

        val snapshot = UpdateDownloader.query(context, id)
        val status = snapshot?.status ?: -1
        val reason = snapshot?.reason ?: 0

        when (status) {
            DownloadManager.STATUS_SUCCESSFUL -> {
                completeDownload(context, id, manifest)
            }

            DownloadManager.STATUS_FAILED -> {
                Diagnostics.warn("update_download_failed", "reason" to reason)
                cancelActiveDownload(context)
            }

            -1 -> {
                UpdateStore.clearDownload(context)
                UpdateDownloader.externalApkFile(context, manifest).delete()
            }

            // STATUS_PENDING / STATUS_RUNNING / STATUS_PAUSED: wait for a later launch.
            else -> Unit
        }
    }

    /** Returns null when the file passes every check, otherwise a short failure reason. */
    private fun verifyDownloaded(
        context: Context,
        file: File,
        manifest: UpdateManifest,
    ): String? {
        if (!file.isFile) return "missing_file"
        if (file.length() != manifest.sizeBytes) return "size"
        val actualHash = ApkVerifier.sha256(file) ?: return "hash_unreadable"
        if (!actualHash.equals(manifest.sha256, ignoreCase = true)) return "sha256"
        if (!ApkVerifier.matchesInstalledApp(context, file)) return "signature"
        val apkVersion = ApkVerifier.versionCode(context, file) ?: return "apk_version_unreadable"
        if (apkVersion != manifest.versionCode.toLong()) return "apk_version"
        if (apkVersion <= BuildConfig.VERSION_CODE.toLong()) return "apk_not_newer"
        return null
    }

    private fun copyAtomically(source: File, target: File): Boolean = try {
        target.parentFile?.mkdirs()
        val temp = File(target.parentFile, "${target.name}.tmp")
        temp.delete()
        source.inputStream().use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        }
        target.delete()
        if (temp.renameTo(target)) {
            true
        } else {
            temp.delete()
            false
        }
    } catch (_: Exception) {
        false
    }

    private fun loadValidPending(context: Context): PendingUpdate? {
        val manifest = UpdateStore.pendingManifest(context)
        if (manifest == null) {
            UpdateStore.cleanupApks(context, null)
            return null
        }
        if (manifest.versionCode <= BuildConfig.VERSION_CODE) {
            discardPending(context, "already_updated")
            return null
        }
        val apkFile = UpdateStore.pendingApkFile(context, manifest.versionCode)
        if (!apkFile.isFile || apkFile.length() != manifest.sizeBytes) {
            discardPending(context, "missing_or_size")
            return null
        }
        val apkVersion = ApkVerifier.versionCode(context, apkFile)
        if (apkVersion == null ||
            apkVersion != manifest.versionCode.toLong() ||
            apkVersion <= BuildConfig.VERSION_CODE.toLong()
        ) {
            discardPending(context, "apk_version")
            return null
        }
        return PendingUpdate(manifest, apkFile)
    }

    private fun discardPending(context: Context, reason: String) {
        val existing = UpdateStore.pendingManifest(context)
        UpdateStore.clearPending(context)
        UpdateStore.cleanupApks(context, null)
        if (existing != null) {
            Diagnostics.event(
                "update_pending_discarded",
                "reason" to reason,
                "version" to existing.versionCode,
            )
        }
    }

    private fun cancelActiveDownload(context: Context) {
        val id = UpdateStore.downloadId(context)
        val manifest = UpdateStore.downloadingManifest(context)
        if (id != null) UpdateDownloader.remove(context, id)
        if (manifest != null) {
            UpdateDownloader.externalApkFile(context, manifest).delete()
        }
        UpdateStore.clearDownload(context)
    }
}
