package com.ideary.app.core.model

import com.ideary.app.core.domain.SemVer

/**
 * Metadata for an available GitHub Release APK update.
 */
data class ReleaseInfo(
    val tagName: String,
    val version: SemVer,
    val title: String,
    val releaseNotes: String,
    val apkName: String,
    val apkDownloadUrl: String,
    val apkSizeBytes: Long,
    val expectedSha256: String?,
    val sha256AssetUrl: String?,
    val htmlUrl: String
)

/**
 * Progress emissions from downloading and verifying an update APK.
 */
sealed interface DownloadProgress {
    data class Progress(val bytesRead: Long, val totalBytes: Long) : DownloadProgress {
        val percent: Int?
            get() = if (totalBytes > 0L) ((bytesRead * 100L) / totalBytes).toInt().coerceIn(0, 100) else null
    }

    data class Verified(val apkFilePath: String) : DownloadProgress
}

/**
 * Presentation-ready state machine for the in-app update checker and installer.
 */
sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class UpToDate(val currentVersion: String) : UpdateState
    data class Available(val release: ReleaseInfo) : UpdateState
    data class Downloading(val release: ReleaseInfo, val progressPercent: Int?) : UpdateState
    data class ReadyToInstall(val release: ReleaseInfo, val apkFilePath: String) : UpdateState
    data class PermissionRequired(val release: ReleaseInfo, val apkFilePath: String) : UpdateState
    data class Error(val message: String, val isBackground: Boolean = false) : UpdateState
}
