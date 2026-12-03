package com.ideary.app.core.update

import com.ideary.app.core.domain.SemVer
import com.ideary.app.core.model.ReleaseInfo

/**
 * Parses GitHub Releases API JSON payloads and SHA-256 sidecar checksum files.
 */
object GitHubReleaseParser {

    private val SHA256_HEX_REGEX = Regex("""\b([0-9a-fA-F]{64})\b""")

    /**
     * Parses a GitHub `/releases/latest` JSON payload into [ReleaseInfo], or returns null
     * if the release is a draft, pre-release, lacks a valid SemVer tag, or lacks a safe APK asset.
     */
    fun parseLatestRelease(json: String): ReleaseInfo? {
        val root = SimpleJsonParser.parseObject(json)
        if ((root["draft"] as? Boolean) == true) return null
        if ((root["prerelease"] as? Boolean) == true) return null

        val tagName = (root["tag_name"] as? String)?.trim().orEmpty()
        val version = SemVer.parse(tagName) ?: return null

        val htmlUrl = (root["html_url"] as? String)?.trim().orEmpty()
        val title = (root["name"] as? String)?.trim()?.ifEmpty { tagName } ?: tagName
        val releaseNotes = (root["body"] as? String)?.trim().orEmpty()

        @Suppress("UNCHECKED_CAST")
        val rawAssets = root["assets"] as? List<Map<String, Any?>> ?: return null

        val apkAssets = rawAssets.filter { asset ->
            val name = (asset["name"] as? String).orEmpty()
            name.endsWith(".apk", ignoreCase = true)
        }
        val selectedApk = apkAssets.firstOrNull { asset ->
            val name = (asset["name"] as? String).orEmpty()
            !name.contains("unsigned", ignoreCase = true)
        } ?: apkAssets.firstOrNull() ?: return null

        val apkName = (selectedApk["name"] as? String)?.trim().orEmpty()
        val apkDownloadUrl = (selectedApk["browser_download_url"] as? String)?.trim().orEmpty()
        if (apkName.isEmpty() || !UpdateUrlValidator.isAllowedDownloadUrl(apkDownloadUrl)) {
            return null
        }

        val apkSizeBytes = (selectedApk["size"] as? Number)?.toLong()?.coerceAtLeast(0L) ?: 0L
        val expectedSha256 = extractAssetDigest(selectedApk["digest"] as? String)
        val sha256AssetUrl = findSha256AssetUrl(rawAssets, apkName)

        return ReleaseInfo(
            tagName = tagName,
            version = version,
            title = title,
            releaseNotes = releaseNotes,
            apkName = apkName,
            apkDownloadUrl = apkDownloadUrl,
            apkSizeBytes = apkSizeBytes,
            expectedSha256 = expectedSha256,
            sha256AssetUrl = sha256AssetUrl,
            htmlUrl = htmlUrl
        )
    }

    /**
     * Extracts a 64-character lowercase SHA-256 hex digest from GitHub's `digest` field
     * (e.g. `"sha256:abcd..."`).
     */
    fun extractAssetDigest(rawDigest: String?): String? {
        val value = rawDigest?.trim() ?: return null
        val hex = if (value.startsWith("sha256:", ignoreCase = true)) {
            value.substringAfter(':').trim()
        } else {
            value
        }
        return hex.takeIf { it.length == 64 && it.all { ch -> ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' } }
            ?.lowercase()
    }

    /**
     * Extracts a 64-character SHA-256 hex digest from a `.sha256` or `sha256sums.txt` text payload.
     */
    fun parseSha256Text(text: String, expectedFileName: String?): String? {
        val lines = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (!expectedFileName.isNullOrBlank()) {
            val matchingLine = lines.firstOrNull { line ->
                line.contains(expectedFileName, ignoreCase = true) && SHA256_HEX_REGEX.containsMatchIn(line)
            }
            if (matchingLine != null) {
                return SHA256_HEX_REGEX.find(matchingLine)?.groupValues?.get(1)?.lowercase()
            }
        }
        if (lines.size == 1) {
            return SHA256_HEX_REGEX.find(lines.first())?.groupValues?.get(1)?.lowercase()
        }
        return null
    }

    private fun findSha256AssetUrl(assets: List<Map<String, Any?>>, apkName: String): String? {
        val exactMatch = assets.firstOrNull { asset ->
            val name = (asset["name"] as? String).orEmpty()
            name.equals("$apkName.sha256", ignoreCase = true) ||
                name.equals("$apkName.sha256sum", ignoreCase = true)
        }
        val fallbackMatch = assets.firstOrNull { asset ->
            val name = (asset["name"] as? String).orEmpty()
            name.endsWith(".sha256", ignoreCase = true) ||
                name.equals("sha256sums.txt", ignoreCase = true) ||
                name.equals("checksums.txt", ignoreCase = true)
        }
        val candidateUrl = ((exactMatch ?: fallbackMatch)?.get("browser_download_url") as? String)?.trim()
        return candidateUrl?.takeIf { UpdateUrlValidator.isAllowedDownloadUrl(it) }
    }
}
