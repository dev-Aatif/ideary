package com.ideary.app.core.update

import android.content.Context
import com.ideary.app.core.domain.SemVer
import com.ideary.app.core.model.DownloadProgress
import com.ideary.app.core.model.ReleaseInfo
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest

/**
 * HTTP transport abstraction allowing pure JVM unit testing of [GitHubUpdateEngine].
 */
interface UpdateHttpTransport {
    suspend fun getText(url: String, maxBytes: Int, headers: Map<String, String> = emptyMap()): String
    suspend fun downloadFile(
        url: String,
        targetFile: File,
        expectedSizeBytes: Long,
        maxBytes: Long,
        onProgress: suspend (bytesRead: Long, totalBytes: Long) -> Unit
    ): ByteArray
}

/**
 * Exception carrying an HTTP status code from [UpdateHttpTransport].
 */
class HttpStatusException(
    val statusCode: Int,
    message: String = "HTTP $statusCode while fetching update resource"
) : IOException(message)

/**
 * Production [UpdateHttpTransport] using [HttpURLConnection] with disabled automatic redirects,
 * strict HTTPS + host allowlist validation per hop, explicit timeouts, and bounded response sizes.
 */
class HttpsUrlConnectionTransport : UpdateHttpTransport {

    override suspend fun getText(
        url: String,
        maxBytes: Int,
        headers: Map<String, String>
    ): String {
        val connection = openValidatedConnection(
            url,
            isApiRequest = UpdateUrlValidator.isAllowedApiUrl(url),
            headers = headers,
            readTimeoutMs = API_READ_TIMEOUT_MS
        )
        val completionHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                runCatching { connection.disconnect() }
            }
        }
        return try {
            val contentLength = connection.contentLengthLong
            if (contentLength > maxBytes) {
                throw IOException("Response exceeds maximum allowed size ($maxBytes bytes)")
            }
            connection.inputStream.use { input ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8 * 1024)
                var total = 0
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read == -1) break
                    total += read
                    if (total > maxBytes) {
                        throw IOException("Response exceeded maximum allowed size ($maxBytes bytes)")
                    }
                    out.write(buffer, 0, read)
                }
                out.toString(Charsets.UTF_8.name())
            }
        } finally {
            completionHandle.dispose()
            connection.disconnect()
        }
    }

    override suspend fun downloadFile(
        url: String,
        targetFile: File,
        expectedSizeBytes: Long,
        maxBytes: Long,
        onProgress: suspend (bytesRead: Long, totalBytes: Long) -> Unit
    ): ByteArray {
        val connection = openValidatedConnection(
            url,
            isApiRequest = false,
            headers = emptyMap(),
            readTimeoutMs = DOWNLOAD_READ_TIMEOUT_MS
        )
        val completionHandle = currentCoroutineContext().job.invokeOnCompletion { cause ->
            if (cause is CancellationException) {
                runCatching { connection.disconnect() }
            }
        }
        return try {
            val headerLength = connection.contentLengthLong
            val totalExpected = when {
                headerLength > 0L -> headerLength
                expectedSizeBytes > 0L -> expectedSizeBytes
                else -> -1L
            }
            if (totalExpected > maxBytes) {
                throw IOException("APK exceeds maximum allowed size ($maxBytes bytes)")
            }
            val digest = MessageDigest.getInstance("SHA-256")
            var totalRead = 0L
            connection.inputStream.use { input ->
                FileOutputStream(targetFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        totalRead += read
                        if (totalRead > maxBytes) {
                            throw IOException("Downloaded APK exceeded maximum allowed size ($maxBytes bytes)")
                        }
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                        onProgress(totalRead, totalExpected)
                    }
                }
            }
            digest.digest()
        } finally {
            completionHandle.dispose()
            connection.disconnect()
        }
    }

    private fun openValidatedConnection(
        initialUrl: String,
        isApiRequest: Boolean,
        headers: Map<String, String>,
        readTimeoutMs: Int
    ): HttpURLConnection {
        var currentUrl = initialUrl
        for (hop in 0..MAX_REDIRECTS) {
            val allowed = if (isApiRequest) {
                UpdateUrlValidator.isAllowedApiUrl(currentUrl)
            } else {
                UpdateUrlValidator.isAllowedDownloadUrl(currentUrl)
            }
            if (!allowed) {
                throw SecurityException("Untrusted or non-HTTPS URL rejected: $currentUrl")
            }

            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = readTimeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", "Ideary-Android-Updater")
                headers.forEach { (k, v) -> setRequestProperty(k, v) }
            }

            val status = conn.responseCode
            if (status in 300..399) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Redirect response missing Location header")
                }
                currentUrl = URI(currentUrl).resolve(location).toString()
                continue
            }

            if (status !in 200..299) {
                conn.disconnect()
                throw HttpStatusException(status)
            }
            return conn
        }
        throw IOException("Too many redirects ($MAX_REDIRECTS)")
    }

    private companion object {
        const val MAX_REDIRECTS = 5
        const val CONNECT_TIMEOUT_MS = 10_000
        const val API_READ_TIMEOUT_MS = 15_000
        const val DOWNLOAD_READ_TIMEOUT_MS = 30_000
    }
}

/**
 * GitHub Releases self-update engine for `dev-Aatif/ideary`.
 * Enforces fail-closed SHA-256 digest and signing-certificate verification before install.
 */
class GitHubUpdateEngine(
    private val updatesDir: File,
    private val signatureVerifier: ApkSignatureVerifier,
    private val transport: UpdateHttpTransport = HttpsUrlConnectionTransport(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val latestReleaseApiUrl: String = DEFAULT_LATEST_RELEASE_URL
) : AppUpdateEngine {

    constructor(
        context: Context,
        ioDispatcher: CoroutineDispatcher = Dispatchers.IO
    ) : this(
        updatesDir = File(context.cacheDir, UPDATES_SUBDIR),
        signatureVerifier = AndroidApkSignatureVerifier(context.applicationContext),
        ioDispatcher = ioDispatcher
    )

    override suspend fun checkForUpdate(currentVersion: String): Result<ReleaseInfo?> = withContext(ioDispatcher) {
        try {
            val currentSemVer = SemVer.parse(currentVersion)
                ?: throw IllegalArgumentException("Invalid current app version: $currentVersion")

            val json = transport.getText(
                url = latestReleaseApiUrl,
                maxBytes = MAX_API_JSON_BYTES,
                headers = mapOf("Accept" to "application/vnd.github+json")
            )
            val release = GitHubReleaseParser.parseLatestRelease(json)
            val available = release?.takeIf { it.version > currentSemVer }
            Result.success(available)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpStatusException) {
            if (e.statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
                Result.success(null)
            } else {
                Result.failure(e)
            }
        } catch (t: Throwable) {
            Result.failure(t)
        }
    }

    override fun downloadAndVerifyApk(release: ReleaseInfo): Flow<DownloadProgress> = flow {
        if (!UpdateUrlValidator.isAllowedDownloadUrl(release.apkDownloadUrl)) {
            throw SecurityException("Untrusted APK download URL")
        }
        updatesDir.mkdirs()
        cleanupOldUpdatesInternal()

        val tempFile = File(updatesDir, "ideary-update-${release.version}.apk.tmp")
        val finalFile = File(updatesDir, "ideary-update-${release.version}.apk")
        tempFile.delete()
        finalFile.delete()

        var succeeded = false
        try {
            val expectedHex = resolveExpectedSha256(release)
                ?: throw SecurityException("Release is missing a SHA-256 verification digest")
            val expectedBytes = hexToBytes(expectedHex)

            val computedBytes = transport.downloadFile(
                url = release.apkDownloadUrl,
                targetFile = tempFile,
                expectedSizeBytes = release.apkSizeBytes,
                maxBytes = MAX_APK_BYTES,
                onProgress = { read, total ->
                    emit(DownloadProgress.Progress(read, total))
                }
            )

            if (!MessageDigest.isEqual(computedBytes, expectedBytes)) {
                throw SecurityException("Downloaded APK failed SHA-256 integrity verification")
            }

            if (!signatureVerifier.verifyMatchesInstalledApp(tempFile)) {
                throw SecurityException("Downloaded APK signing certificate does not match installed app")
            }

            if (!tempFile.renameTo(finalFile)) {
                throw IOException("Failed to finalize verified update APK")
            }
            succeeded = true
            emit(DownloadProgress.Verified(finalFile.absolutePath))
        } finally {
            if (!succeeded) {
                tempFile.delete()
                finalFile.delete()
            }
        }
    }.flowOn(ioDispatcher)

    override fun cleanupOldUpdates() {
        cleanupOldUpdatesInternal()
    }

    private suspend fun resolveExpectedSha256(release: ReleaseInfo): String? {
        release.expectedSha256?.let { return it }
        val shaUrl = release.sha256AssetUrl ?: return null
        if (!UpdateUrlValidator.isAllowedDownloadUrl(shaUrl)) return null
        val shaText = transport.getText(url = shaUrl, maxBytes = MAX_SHA256_TEXT_BYTES)
        return GitHubReleaseParser.parseSha256Text(shaText, release.apkName)
    }

    private fun cleanupOldUpdatesInternal() {
        if (!updatesDir.exists()) return
        updatesDir.listFiles()?.forEach { file ->
            if (file.isFile && (file.name.endsWith(".apk") || file.name.endsWith(".tmp"))) {
                file.delete()
            }
        }
    }

    private fun hexToBytes(hex: String): ByteArray {
        require(hex.length == 64) { "Invalid SHA-256 digest length" }
        return ByteArray(32) { i ->
            hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    companion object {
        const val DEFAULT_LATEST_RELEASE_URL = "https://api.github.com/repos/dev-Aatif/ideary/releases/latest"
        const val UPDATES_SUBDIR = "updates"
        const val MAX_API_JSON_BYTES = 512 * 1024
        const val MAX_SHA256_TEXT_BYTES = 64 * 1024
        const val MAX_APK_BYTES = 50 * 1024 * 1024L
    }
}
