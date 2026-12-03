package com.ideary.app.core.update

import com.ideary.app.core.domain.SemVer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class GitHubReleaseParserTest {

    private val validSha = "a".repeat(64)

    @Test
    fun parseLatestRelease_validJsonWithDigest_extractsReleaseAndSha256() {
        val json = """
            {
              "tag_name": "v1.2.0",
              "name": "Ideary 1.2.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/dev-Aatif/ideary/releases/tag/v1.2.0",
              "body": "Line 1\nLine 2",
              "assets": [
                {
                  "name": "ideary-v1.2.0-unsigned.apk",
                  "size": 1000,
                  "browser_download_url": "https://github.com/dev-Aatif/ideary/releases/download/v1.2.0/ideary-v1.2.0-unsigned.apk"
                },
                {
                  "name": "ideary-v1.2.0.apk",
                  "size": 2048000,
                  "digest": "sha256:$validSha",
                  "browser_download_url": "https://github.com/dev-Aatif/ideary/releases/download/v1.2.0/ideary-v1.2.0.apk"
                }
              ]
            }
        """.trimIndent()

        val release = GitHubReleaseParser.parseLatestRelease(json)
        assertNotNull(release)
        assertEquals("v1.2.0", release!!.tagName)
        assertEquals(SemVer(1, 2, 0), release.version)
        assertEquals("ideary-v1.2.0.apk", release.apkName)
        assertEquals(2048000L, release.apkSizeBytes)
        assertEquals(validSha, release.expectedSha256)
        assertEquals("Line 1\nLine 2", release.releaseNotes)
    }

    @Test
    fun parseLatestRelease_skipsDraftPreReleaseAndUntrustedHost() {
        val draftJson = """{"tag_name":"v1.3.0","draft":true,"prerelease":false,"assets":[]}"""
        assertNull(GitHubReleaseParser.parseLatestRelease(draftJson))

        val preJson = """{"tag_name":"v1.3.0-rc.1","draft":false,"prerelease":true,"assets":[]}"""
        assertNull(GitHubReleaseParser.parseLatestRelease(preJson))

        val untrustedAssetJson = """
            {
              "tag_name": "v1.3.0",
              "draft": false,
              "prerelease": false,
              "assets": [
                {
                  "name": "ideary.apk",
                  "size": 100,
                  "browser_download_url": "http://evil.example.com/ideary.apk"
                }
              ]
            }
        """.trimIndent()
        assertNull(GitHubReleaseParser.parseLatestRelease(untrustedAssetJson))
    }

    @Test
    fun parseSha256Text_supportsSingleAndMultiLineFormats() {
        val shaB = "b".repeat(64)
        val shaC = "c".repeat(64)
        assertEquals(shaB, GitHubReleaseParser.parseSha256Text("$shaB  ideary-v1.2.0.apk\n", "ideary-v1.2.0.apk"))

        val multi = """
            $shaB  other-file.zip
            $shaC  ideary-v1.2.0.apk
        """.trimIndent()
        assertEquals(shaC, GitHubReleaseParser.parseSha256Text(multi, "ideary-v1.2.0.apk"))
    }
}
