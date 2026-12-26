package com.ideary.app.core.update

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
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
        if (PackageInfoCompat.getLongVersionCode(archiveInfo) < PackageInfoCompat.getLongVersionCode(installedInfo)) {
            return false
        }

        val installedSigners = extractSignerInfo(installedInfo)
        val archiveSigners = extractSignerInfo(archiveInfo)
        if (installedSigners.certs.isEmpty() || archiveSigners.certs.isEmpty()) return false

        return if (installedSigners.hasMultipleSigners || archiveSigners.hasMultipleSigners) {
            archiveSigners.certs == installedSigners.certs
        } else {
            archiveSigners.certs.any { it in installedSigners.certs }
        }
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

    private fun extractSignerInfo(packageInfo: PackageInfo): SignerInfo {
        val signatures: Array<out Signature>?
        val hasMultipleSigners: Boolean
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = packageInfo.signingInfo ?: return SignerInfo(emptySet(), false)
            hasMultipleSigners = signingInfo.hasMultipleSigners()
            signatures = if (hasMultipleSigners) {
                signingInfo.apkContentsSigners
            } else {
                signingInfo.signingCertificateHistory
            }
        } else {
            @Suppress("DEPRECATION")
            signatures = packageInfo.signatures
            hasMultipleSigners = (signatures?.size ?: 0) > 1
        }

        if (signatures.isNullOrEmpty()) return SignerInfo(emptySet(), hasMultipleSigners)
        val digest = MessageDigest.getInstance("SHA-256")
        val certs = signatures.map { sig ->
            digest.digest(sig.toByteArray()).joinToString("") { byte -> "%02x".format(byte) }
        }.toSet()
        return SignerInfo(certs = certs, hasMultipleSigners = hasMultipleSigners)
    }

    private data class SignerInfo(
        val certs: Set<String>,
        val hasMultipleSigners: Boolean
    )
}
