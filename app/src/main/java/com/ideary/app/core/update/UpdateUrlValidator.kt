package com.ideary.app.core.update

import java.net.URI

/**
 * Enforces strict HTTPS + host allowlisting for GitHub Releases API and asset downloads,
 * preventing insecure HTTP downgrades or cross-domain redirect hijacking.
 */
object UpdateUrlValidator {

    private const val API_HOST = "api.github.com"

    private val ALLOWED_DOWNLOAD_HOSTS = setOf(
        "github.com",
        "objects.githubusercontent.com",
        "release-assets.githubusercontent.com",
        "github-releases.githubusercontent.com"
    )

    fun isAllowedApiUrl(url: String): Boolean = hasAllowedHttpsHost(url, setOf(API_HOST))

    fun isAllowedDownloadUrl(url: String): Boolean = hasAllowedHttpsHost(url, ALLOWED_DOWNLOAD_HOSTS)

    private fun hasAllowedHttpsHost(url: String, allowedHosts: Set<String>): Boolean {
        val uri = runCatching { URI(url) }.getOrNull() ?: return false
        val scheme = uri.scheme?.lowercase() ?: return false
        val host = uri.host?.lowercase() ?: return false
        return scheme == "https" && host in allowedHosts
    }
}
