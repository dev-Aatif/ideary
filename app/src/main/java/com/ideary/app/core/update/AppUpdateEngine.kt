package com.ideary.app.core.update

import com.ideary.app.core.model.DownloadProgress
import com.ideary.app.core.model.ReleaseInfo
import kotlinx.coroutines.flow.Flow

/**
 * Contract for checking for new app releases and downloading/verifying APK updates.
 */
interface AppUpdateEngine {
    /**
     * Checks whether a newer release than [currentVersion] is available.
     * Returns [Result.success] with [ReleaseInfo] if an update is available, or `null` if up to date.
     */
    suspend fun checkForUpdate(currentVersion: String): Result<ReleaseInfo?>

    /**
     * Downloads and fail-closed verifies (SHA-256 + signing certificate) the APK for [release].
     */
    fun downloadAndVerifyApk(release: ReleaseInfo): Flow<DownloadProgress>

    /**
     * Deletes previously cached update APKs and temporary files.
     */
    fun cleanupOldUpdates()
}
