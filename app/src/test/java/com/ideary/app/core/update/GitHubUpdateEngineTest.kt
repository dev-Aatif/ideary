package com.ideary.app.core.update

import com.ideary.app.core.model.DownloadProgress
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

@OptIn(ExperimentalCoroutinesApi::class)
class GitHubUpdateEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val testDispatcher = StandardTestDispatcher()

    @Test
    fun checkForUpdate_returnsReleaseWhenRemoteNewerAndNullWhenCurrent() = runTest(testDispatcher) {
        val payload = "fake-apk-bytes".toByteArray()
        val sha = sha256Hex(payload)
        val json = releaseJson(tag = "v1.1.0", digest = "sha256:$sha")

        val engine = GitHubUpdateEngine(
            updatesDir = tempFolder.newFolder("updates"),
            signatureVerifier = FakeSignatureVerifier(true),
            transport = FakeHttpTransport(textResponses = mapOf(GitHubUpdateEngine.DEFAULT_LATEST_RELEASE_URL to json)),
            ioDispatcher = testDispatcher
        )

        val available = engine.checkForUpdate("1.0.0").getOrThrow()
        assertNotNull(available)
        assertEquals("v1.1.0", available!!.tagName)

        val upToDate = engine.checkForUpdate("1.1.0").getOrThrow()
        assertNull(upToDate)

        val ahead = engine.checkForUpdate("1.2.0").getOrThrow()
        assertNull(ahead)
    }

    @Test
    fun downloadAndVerifyApk_matchingShaAndSignature_succeeds() = runTest(testDispatcher) {
        val updatesDir = tempFolder.newFolder("updates")
        val payload = "valid-signed-apk-content".toByteArray()
        val sha = sha256Hex(payload)
        val release = GitHubReleaseParser.parseLatestRelease(releaseJson("v1.1.0", "sha256:$sha"))!!

        val engine = GitHubUpdateEngine(
            updatesDir = updatesDir,
            signatureVerifier = FakeSignatureVerifier(true),
            transport = FakeHttpTransport(binaryPayloads = mapOf(release.apkDownloadUrl to payload)),
            ioDispatcher = testDispatcher
        )

        val events = engine.downloadAndVerifyApk(release).toList()
        val verified = events.filterIsInstance<DownloadProgress.Verified>().single()
        val finalFile = File(verified.apkFilePath)
        assertTrue(finalFile.exists())
        assertTrue(finalFile.name.endsWith(".apk"))
        assertFalse(File(updatesDir, "${finalFile.name}.tmp").exists())
    }

    @Test
    fun downloadAndVerifyApk_missingDigest_failsClosedWithoutSavingFile() = runTest(testDispatcher) {
        val updatesDir = tempFolder.newFolder("updates")
        val payload = "apk-without-digest".toByteArray()
        val release = GitHubReleaseParser.parseLatestRelease(releaseJson("v1.1.0", digest = null))!!

        val engine = GitHubUpdateEngine(
            updatesDir = updatesDir,
            signatureVerifier = FakeSignatureVerifier(true),
            transport = FakeHttpTransport(binaryPayloads = mapOf(release.apkDownloadUrl to payload)),
            ioDispatcher = testDispatcher
        )

        var failure: Throwable? = null
        try {
            engine.downloadAndVerifyApk(release).toList()
        } catch (t: Throwable) {
            failure = t
        }
        assertTrue(failure is SecurityException)
        assertTrue(updatesDir.listFiles().isNullOrEmpty())
    }

    @Test
    fun downloadAndVerifyApk_shaMismatchOrSignatureMismatch_deletesFilesAndFailsClosed() = runTest(testDispatcher) {
        val updatesDir = tempFolder.newFolder("updates")
        val payload = "tampered-apk-bytes".toByteArray()
        val wrongSha = "0".repeat(64)
        val releaseBadSha = GitHubReleaseParser.parseLatestRelease(releaseJson("v1.1.0", "sha256:$wrongSha"))!!

        val engineBadSha = GitHubUpdateEngine(
            updatesDir = updatesDir,
            signatureVerifier = FakeSignatureVerifier(true),
            transport = FakeHttpTransport(binaryPayloads = mapOf(releaseBadSha.apkDownloadUrl to payload)),
            ioDispatcher = testDispatcher
        )

        var shaErr: Throwable? = null
        try {
            engineBadSha.downloadAndVerifyApk(releaseBadSha).toList()
        } catch (t: Throwable) {
            shaErr = t
        }
        assertTrue(shaErr is SecurityException)
        assertTrue(updatesDir.listFiles().isNullOrEmpty())

        val goodSha = sha256Hex(payload)
        val releaseGoodSha = GitHubReleaseParser.parseLatestRelease(releaseJson("v1.1.0", "sha256:$goodSha"))!!
        val engineBadSig = GitHubUpdateEngine(
            updatesDir = updatesDir,
            signatureVerifier = FakeSignatureVerifier(false),
            transport = FakeHttpTransport(binaryPayloads = mapOf(releaseGoodSha.apkDownloadUrl to payload)),
            ioDispatcher = testDispatcher
        )

        var sigErr: Throwable? = null
        try {
            engineBadSig.downloadAndVerifyApk(releaseGoodSha).toList()
        } catch (t: Throwable) {
            sigErr = t
        }
        assertTrue(sigErr is SecurityException)
        assertTrue(updatesDir.listFiles().isNullOrEmpty())
    }

    @Test
    fun checkForUpdate_http404ReturnsNullWhileHttp500Fails() = runTest(testDispatcher) {
        val engine404 = GitHubUpdateEngine(
            updatesDir = tempFolder.newFolder("updates404"),
            signatureVerifier = FakeSignatureVerifier(true),
            transport = FakeHttpTransport(
                textErrors = mapOf(GitHubUpdateEngine.DEFAULT_LATEST_RELEASE_URL to HttpStatusException(404))
            ),
            ioDispatcher = testDispatcher
        )
        val result404 = engine404.checkForUpdate("1.0.0")
        assertTrue(result404.isSuccess)
        assertNull(result404.getOrNull())

        val engine500 = GitHubUpdateEngine(
            updatesDir = tempFolder.newFolder("updates500"),
            signatureVerifier = FakeSignatureVerifier(true),
            transport = FakeHttpTransport(
                textErrors = mapOf(GitHubUpdateEngine.DEFAULT_LATEST_RELEASE_URL to HttpStatusException(500))
            ),
            ioDispatcher = testDispatcher
        )
        val result500 = engine500.checkForUpdate("1.0.0")
        assertTrue(result500.isFailure)
        assertTrue(result500.exceptionOrNull() is HttpStatusException)
    }

    @Test
    fun downloadAndVerifyApk_sidecarSha256Fallback_succeedsAndFailsOnMismatch() = runTest(testDispatcher) {
        val updatesDir = tempFolder.newFolder("updatesSidecar")
        val payload = "apk-verified-via-sidecar".toByteArray()
        val goodSha = sha256Hex(payload)
        val release = GitHubReleaseParser.parseLatestRelease(
            releaseJsonWithSidecar(tag = "v1.1.0")
        )!!
        val sidecarUrl = release.sha256AssetUrl!!

        val engineOk = GitHubUpdateEngine(
            updatesDir = updatesDir,
            signatureVerifier = FakeSignatureVerifier(true),
            transport = FakeHttpTransport(
                textResponses = mapOf(sidecarUrl to "$goodSha  ${release.apkName}\n"),
                binaryPayloads = mapOf(release.apkDownloadUrl to payload)
            ),
            ioDispatcher = testDispatcher
        )
        val events = engineOk.downloadAndVerifyApk(release).toList()
        val verified = events.filterIsInstance<DownloadProgress.Verified>().single()
        assertTrue(File(verified.apkFilePath).exists())

        val wrongSha = "f".repeat(64)
        val engineBad = GitHubUpdateEngine(
            updatesDir = updatesDir,
            signatureVerifier = FakeSignatureVerifier(true),
            transport = FakeHttpTransport(
                textResponses = mapOf(sidecarUrl to "$wrongSha  ${release.apkName}\n"),
                binaryPayloads = mapOf(release.apkDownloadUrl to payload)
            ),
            ioDispatcher = testDispatcher
        )
        var failure: Throwable? = null
        try {
            engineBad.downloadAndVerifyApk(release).toList()
        } catch (t: Throwable) {
            failure = t
        }
        assertTrue(failure is SecurityException)
        assertTrue(updatesDir.listFiles().isNullOrEmpty())
    }

    @Test
    fun cleanupOldUpdates_deletesOnlyApkAndTmpFiles() {
        val updatesDir = tempFolder.newFolder("updatesCleanup")
        val staleApk = File(updatesDir, "ideary-update-1.0.1.apk").apply { writeText("apk") }
        val staleTmp = File(updatesDir, "ideary-update-1.0.2.apk.tmp").apply { writeText("tmp") }
        val unrelated = File(updatesDir, "keep-me.txt").apply { writeText("keep") }

        val engine = GitHubUpdateEngine(
            updatesDir = updatesDir,
            signatureVerifier = FakeSignatureVerifier(true),
            transport = FakeHttpTransport(),
            ioDispatcher = testDispatcher
        )
        engine.cleanupOldUpdates()

        assertFalse(staleApk.exists())
        assertFalse(staleTmp.exists())
        assertTrue(unrelated.exists())
    }

    private fun releaseJson(tag: String, digest: String?): String {
        val digestField = if (digest != null) """"digest": "$digest",""" else ""
        return """
            {
              "tag_name": "$tag",
              "name": "Ideary $tag",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/dev-Aatif/ideary/releases/tag/$tag",
              "body": "Bug fixes",
              "assets": [
                {
                  "name": "ideary-$tag.apk",
                  "size": 24,
                  $digestField
                  "browser_download_url": "https://github.com/dev-Aatif/ideary/releases/download/$tag/ideary-$tag.apk"
                }
              ]
            }
        """.trimIndent()
    }

    private fun releaseJsonWithSidecar(tag: String): String {
        return """
            {
              "tag_name": "$tag",
              "name": "Ideary $tag",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/dev-Aatif/ideary/releases/tag/$tag",
              "body": "Bug fixes",
              "assets": [
                {
                  "name": "ideary-$tag.apk",
                  "size": 24,
                  "browser_download_url": "https://github.com/dev-Aatif/ideary/releases/download/$tag/ideary-$tag.apk"
                },
                {
                  "name": "ideary-$tag.apk.sha256",
                  "size": 90,
                  "browser_download_url": "https://github.com/dev-Aatif/ideary/releases/download/$tag/ideary-$tag.apk.sha256"
                }
              ]
            }
        """.trimIndent()
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private class FakeSignatureVerifier(private val matches: Boolean) : ApkSignatureVerifier {
        override fun verifyMatchesInstalledApp(apkFile: File): Boolean = matches
    }

    private class FakeHttpTransport(
        private val textResponses: Map<String, String> = emptyMap(),
        private val binaryPayloads: Map<String, ByteArray> = emptyMap(),
        private val textErrors: Map<String, Throwable> = emptyMap()
    ) : UpdateHttpTransport {
        override suspend fun getText(url: String, maxBytes: Int, headers: Map<String, String>): String {
            textErrors[url]?.let { throw it }
            return textResponses[url] ?: throw IllegalStateException("No text stub for $url")
        }

        override suspend fun downloadFile(
            url: String,
            targetFile: File,
            expectedSizeBytes: Long,
            maxBytes: Long,
            onProgress: suspend (bytesRead: Long, totalBytes: Long) -> Unit
        ): ByteArray {
            val bytes = binaryPayloads[url] ?: throw IllegalStateException("No binary stub for $url")
            targetFile.writeBytes(bytes)
            onProgress(bytes.size.toLong(), bytes.size.toLong())
            return MessageDigest.getInstance("SHA-256").digest(bytes)
        }
    }
}
