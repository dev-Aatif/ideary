package com.ideary.app.core.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import java.io.File
import java.security.MessageDigest

/**
 * Verifies that a downloaded APK archive matches the installed app's package name
 * and signing certificate before Android's package installer is invoked.
 */
interface ApkSignatureVerifier {
    fun verifyMatchesInstalledApp(apkFile: File): Boolean
}

/**
 * Production [ApkSignatureVerifier] backed by Android [PackageManager].
 */
class AndroidApkSignatureVerifier(
    private val context: Context
) : ApkSignatureVerifier {

    override fun verifyMatchesInstalledApp(apkFile: File): Boolean {
        if (!apkFile.exists() || !apkFile.isFile) return false
        val pm = context.packageManager
        val installedInfo = getInstalledPackageInfo(pm) ?: return false
        val archiveInfo = getArchivePackageInfo(pm, apkFile.absolutePath) ?: return false

        if (archiveInfo.packageName != context.packageName) return false

        val installedCerts = extractSignerSha256Set(installedInfo)
        val archiveCerts = extractSignerSha256Set(archiveInfo)
        if (installedCerts.isEmpty() || archiveCerts.isEmpty()) return false

        return archiveCerts.any { it in installedCerts }
    }

    private fun getInstalledPackageInfo(pm: PackageManager): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    private fun getArchivePackageInfo(pm: PackageManager, apkPath: String): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNING_CERTIFICATES)
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageArchiveInfo(apkPath, PackageManager.GET_SIGNATURES)
            }
        }.getOrNull()
    }

    private fun extractSignerSha256Set(packageInfo: PackageInfo): Set<String> {
        val signatures: Array<out Signature>? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = packageInfo.signingInfo ?: return emptySet()
            if (signingInfo.hasMultipleSigners()) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            packageInfo.signatures
        }

        if (signatures.isNullOrEmpty()) return emptySet()
        val digest = MessageDigest.getInstance("SHA-256")
        return signatures.map { sig ->
            digest.digest(sig.toByteArray()).joinToString("") { byte -> "%02x".format(byte) }
        }.toSet()
    }
}
