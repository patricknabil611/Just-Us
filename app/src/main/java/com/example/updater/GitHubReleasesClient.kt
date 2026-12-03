package com.example.updater

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import java.util.Locale

/**
 * GitHub Releases API client & resumable APK downloader with size + SHA-256 verification.
 *
 * Security notes:
 * - Only HTTPS requests to allowlisted GitHub hosts are permitted.
 * - Optional read-only `Authorization: Bearer` header is attached ONLY to `api.github.com`
 *   and is strictly stripped across CDN redirects (`objects.githubusercontent.com`).
 * - Pure-Kotlin JSON parser avoids Android `org.json` stubs so all parsing is JVM-testable.
 */
object GitHubReleasesClient {

    private val CHECKSUM_HEX_REGEX = Regex("""\b([a-fA-F0-9]{64})\b""")

    suspend fun checkLatestRelease(
        installedVersionName: String,
        owner: String = UpdaterConfig.GITHUB_OWNER,
        repo: String = UpdaterConfig.GITHUB_REPO,
        authToken: String? = UpdaterConfig.resolveAuthToken(),
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        if (owner.isBlank() || repo.isBlank()) {
            return@withContext UpdateCheckResult.Failure(UpdateFailureReason.RepoNotConfigured)
        }

        val apiUrl = "${UpdaterConfig.GITHUB_API_BASE_URL}/repos/$owner/$repo/releases/latest"
        var connection: HttpURLConnection? = null
        try {
            connection = openApiConnection(apiUrl, authToken)
            val code = connection.responseCode

            when {
                code in 200..299 -> {
                    val body = connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                    val release = parseLatestReleaseJson(body)
                        ?: return@withContext UpdateCheckResult.Failure(
                            UpdateFailureReason.DownloadFailed("Invalid GitHub release payload"),
                        )
                    if (!SemanticVersion.isNewerVersion(release.tagName, installedVersionName)) {
                        return@withContext UpdateCheckResult.UpToDate(release.displayVersion)
                    }
                    if (release.apkAsset == null) {
                        return@withContext UpdateCheckResult.Failure(UpdateFailureReason.NoApkAsset)
                    }
                    return@withContext UpdateCheckResult.UpdateAvailable(release)
                }
                code == 403 || code == 429 -> {
                    val remaining = connection.getHeaderField("X-RateLimit-Remaining")?.toIntOrNull()
                    if (code == 429 || remaining == 0) {
                        val resetEpochSec = connection.getHeaderField("X-RateLimit-Reset")?.toLongOrNull()
                        val retryMinutes = resetEpochSec?.let { reset ->
                            val diffSec = (reset - System.currentTimeMillis() / 1000L).coerceAtLeast(60L)
                            ((diffSec + 59L) / 60L).toInt()
                        }
                        return@withContext UpdateCheckResult.Failure(
                            UpdateFailureReason.RateLimited(retryMinutes),
                        )
                    }
                    return@withContext UpdateCheckResult.Failure(UpdateFailureReason.RepoNotFoundOrUnauthorized)
                }
                code == 401 || code == 404 -> {
                    return@withContext UpdateCheckResult.Failure(UpdateFailureReason.RepoNotFoundOrUnauthorized)
                }
                else -> {
                    return@withContext UpdateCheckResult.Failure(
                        UpdateFailureReason.DownloadFailed("HTTP $code"),
                    )
                }
            }
        } catch (e: UnknownHostException) {
            return@withContext UpdateCheckResult.Failure(UpdateFailureReason.NoInternet)
        } catch (e: ConnectException) {
            return@withContext UpdateCheckResult.Failure(UpdateFailureReason.NoInternet)
        } catch (e: SocketTimeoutException) {
            return@withContext UpdateCheckResult.Failure(UpdateFailureReason.NoInternet)
        } catch (e: IOException) {
            return@withContext UpdateCheckResult.Failure(
                UpdateFailureReason.DownloadFailed(e.localizedMessage),
            )
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Fetches the optional SHA-256 checksum text asset and extracts the 64-char hex digest for [apkFileName].
     */
    suspend fun fetchExpectedSha256(
        checksumAsset: GitHubReleaseAsset,
        apkFileName: String,
        authToken: String? = UpdaterConfig.resolveAuthToken(),
    ): String? = withContext(Dispatchers.IO) {
        val downloadUrl = selectAssetDownloadUrl(checksumAsset, authToken)
        var connection: HttpURLConnection? = null
        try {
            connection = openDownloadConnectionWithRedirects(
                initialUrl = downloadUrl,
                authToken = authToken,
                rangeStartBytes = 0L,
                useApiOctetStream = !authToken.isNullOrBlank() && checksumAsset.apiUrl.isNotBlank(),
            )
            if (connection.responseCode !in 200..299) return@withContext null
            val text = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                reader.readText().take(65_536) // Guard against oversized non-checksum files
            }
            parseSha256Checksum(text, apkFileName)
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    /**
     * Downloads the release APK into [partFile] with HTTP Range resume support,
     * verifies file size and optional SHA-256 checksum, then atomically renames to [targetApkFile].
     *
     * Cooperative cancellation preserves [partFile] so the user can resume seamlessly later.
     */
    suspend fun downloadApkWithResume(
        apkAsset: GitHubReleaseAsset,
        partFile: File,
        targetApkFile: File,
        expectedSha256: String?,
        authToken: String? = UpdaterConfig.resolveAuthToken(),
        onProgress: (DownloadProgress) -> Unit,
        onVerifying: () -> Unit,
    ): Result<File> = withContext(Dispatchers.IO) {
        partFile.parentFile?.mkdirs()
        val downloadUrl = selectAssetDownloadUrl(apkAsset, authToken)
        val useApiOctetStream = !authToken.isNullOrBlank() && apkAsset.apiUrl.isNotBlank()

        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        if (apkAsset.sizeBytes > 0L && existingBytes > apkAsset.sizeBytes) {
            partFile.delete()
            existingBytes = 0L
        }

        // If partial file already holds the complete size, skip straight to verification
        if (apkAsset.sizeBytes > 0L && existingBytes == apkAsset.sizeBytes) {
            onProgress(DownloadProgress(existingBytes, apkAsset.sizeBytes, existingBytes))
            return@withContext verifyAndPromoteDownloadedApk(
                partFile = partFile,
                targetApkFile = targetApkFile,
                expectedSizeBytes = apkAsset.sizeBytes,
                expectedSha256 = expectedSha256,
                onVerifying = onVerifying,
            )
        }

        var connection: HttpURLConnection? = null
        try {
            connection = openDownloadConnectionWithRedirects(
                initialUrl = downloadUrl,
                authToken = authToken,
                rangeStartBytes = existingBytes,
                useApiOctetStream = useApiOctetStream,
            )

            var responseCode = connection.responseCode
            // If server rejects Range (416), discard partial file and restart cleanly from byte 0
            if (responseCode == 416 && existingBytes > 0L) {
                connection.disconnect()
                partFile.delete()
                existingBytes = 0L
                connection = openDownloadConnectionWithRedirects(
                    initialUrl = downloadUrl,
                    authToken = authToken,
                    rangeStartBytes = 0L,
                    useApiOctetStream = useApiOctetStream,
                )
                responseCode = connection.responseCode
            }

            if (responseCode == 403 || responseCode == 429) {
                val remaining = connection.getHeaderField("X-RateLimit-Remaining")?.toIntOrNull()
                if (responseCode == 429 || remaining == 0) {
                    return@withContext Result.failure(UpdateException(UpdateFailureReason.RateLimited(null)))
                }
                return@withContext Result.failure(UpdateException(UpdateFailureReason.RepoNotFoundOrUnauthorized))
            }
            if (responseCode != HttpURLConnection.HTTP_OK && responseCode != HttpURLConnection.HTTP_PARTIAL) {
                return@withContext Result.failure(
                    UpdateException(
                        UpdateFailureReason.DownloadFailed(
                            detail = "HTTP $responseCode",
                            canResume = partFile.exists() && partFile.length() > 0L,
                        ),
                    ),
                )
            }

            val appendMode = responseCode == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
            val resumedFrom = if (appendMode) existingBytes else 0L
            if (!appendMode && partFile.exists()) {
                partFile.delete()
            }

            val contentLengthHeader = connection.contentLengthLong
            val totalBytes = when {
                apkAsset.sizeBytes > 0L -> apkAsset.sizeBytes
                contentLengthHeader > 0L -> resumedFrom + contentLengthHeader
                else -> -1L
            }

            var downloadedBytes = resumedFrom
            onProgress(DownloadProgress(downloadedBytes, totalBytes, resumedFrom))

            val buffer = ByteArray(16 * 1024)
            var lastEmitTime = 0L
            BufferedInputStream(connection.inputStream).use { input ->
                FileOutputStream(partFile, appendMode).use { output ->
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read == -1) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmitTime >= 120L || (totalBytes > 0L && downloadedBytes >= totalBytes)) {
                            lastEmitTime = now
                            onProgress(DownloadProgress(downloadedBytes, totalBytes, resumedFrom))
                        }
                    }
                    output.flush()
                }
            }

            onProgress(DownloadProgress(downloadedBytes, totalBytes, resumedFrom))
            return@withContext verifyAndPromoteDownloadedApk(
                partFile = partFile,
                targetApkFile = targetApkFile,
                expectedSizeBytes = apkAsset.sizeBytes,
                expectedSha256 = expectedSha256,
                onVerifying = onVerifying,
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Preserve .part file so the user can resume cleanly!
            throw e
        } catch (e: UnknownHostException) {
            Result.failure(UpdateException(UpdateFailureReason.NoInternet))
        } catch (e: ConnectException) {
            Result.failure(UpdateException(UpdateFailureReason.NoInternet))
        } catch (e: SocketTimeoutException) {
            Result.failure(
                UpdateException(
                    UpdateFailureReason.DownloadFailed(
                        detail = e.localizedMessage,
                        canResume = partFile.exists() && partFile.length() > 0L,
                    ),
                ),
            )
        } catch (e: IOException) {
            Result.failure(
                UpdateException(
                    UpdateFailureReason.DownloadFailed(
                        detail = e.localizedMessage,
                        canResume = partFile.exists() && partFile.length() > 0L,
                    ),
                ),
            )
        } finally {
            connection?.disconnect()
        }
    }

    private fun verifyAndPromoteDownloadedApk(
        partFile: File,
        targetApkFile: File,
        expectedSizeBytes: Long,
        expectedSha256: String?,
        onVerifying: () -> Unit,
    ): Result<File> {
        onVerifying()
        val actualSize = partFile.length()
        if (expectedSizeBytes > 0L && actualSize != expectedSizeBytes) {
            partFile.delete()
            return Result.failure(
                UpdateException(UpdateFailureReason.FileSizeMismatch(expectedSizeBytes, actualSize)),
            )
        }
        if (!expectedSha256.isNullOrBlank()) {
            val actualHash = computeSha256Hex(partFile)
            if (!actualHash.equals(expectedSha256.trim(), ignoreCase = true)) {
                partFile.delete()
                return Result.failure(UpdateException(UpdateFailureReason.ChecksumMismatch))
            }
        }
        if (targetApkFile.exists()) {
            targetApkFile.delete()
        }
        val moved = partFile.renameTo(targetApkFile)
        if (!moved) {
            partFile.copyTo(targetApkFile, overwrite = true)
            partFile.delete()
        }
        return Result.success(targetApkFile)
    }

    fun computeSha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(16 * 1024)
        FileInputStream(file).use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { byte -> "%02x".format(Locale.US, byte) }
    }

    private fun selectAssetDownloadUrl(asset: GitHubReleaseAsset, authToken: String?): String {
        return if (!authToken.isNullOrBlank() && asset.apiUrl.isNotBlank()) {
            asset.apiUrl
        } else {
            asset.browserDownloadUrl.ifBlank { asset.apiUrl }
        }
    }

    private fun openApiConnection(url: String, authToken: String?): HttpURLConnection {
        require(UpdaterConfig.isAllowedDownloadUrl(url)) { "Untrusted GitHub API URL" }
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = UpdaterConfig.CONNECT_TIMEOUT_MS
            readTimeout = UpdaterConfig.READ_TIMEOUT_MS
            instanceFollowRedirects = false
            setRequestProperty("Accept", "application/vnd.github+json")
            setRequestProperty("X-GitHub-Api-Version", UpdaterConfig.GITHUB_API_VERSION)
            setRequestProperty("User-Agent", "JustUs-Android-Updater")
            if (!authToken.isNullOrBlank() && UpdaterConfig.shouldAttachAuthHeader(url)) {
                setRequestProperty("Authorization", "Bearer $authToken")
            }
        }
    }

    /**
     * Follows up to [UpdaterConfig.MAX_REDIRECTS] HTTPS redirects manually so we:
     * 1. Enforce [UpdaterConfig.isAllowedDownloadUrl] on every hop.
     * 2. NEVER forward `Authorization: Bearer` to signed CDN hosts (`objects.githubusercontent.com`).
     * 3. Preserve `Range: bytes=<offset>-` on the final asset download hop.
     */
    private fun openDownloadConnectionWithRedirects(
        initialUrl: String,
        authToken: String?,
        rangeStartBytes: Long,
        useApiOctetStream: Boolean,
    ): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(UpdaterConfig.MAX_REDIRECTS + 1) {
            if (!UpdaterConfig.isAllowedDownloadUrl(currentUrl)) {
                throw IOException("Blocked untrusted download host")
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = UpdaterConfig.CONNECT_TIMEOUT_MS
                readTimeout = UpdaterConfig.READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "JustUs-Android-Updater")
                val isApiHost = UpdaterConfig.shouldAttachAuthHeader(currentUrl)
                if (isApiHost) {
                    if (useApiOctetStream) {
                        setRequestProperty("Accept", "application/octet-stream")
                    }
                    setRequestProperty("X-GitHub-Api-Version", UpdaterConfig.GITHUB_API_VERSION)
                    if (!authToken.isNullOrBlank()) {
                        setRequestProperty("Authorization", "Bearer $authToken")
                    }
                }
                if (rangeStartBytes > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStartBytes-")
                }
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IOException("Empty redirect location")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IOException("Too many redirects while downloading update")
    }

    /**
     * Pure JVM-testable parser for GitHub `/repos/{owner}/{repo}/releases/latest` JSON.
     */
    fun parseLatestReleaseJson(rawJson: String): GitHubReleaseInfo? {
        if (rawJson.isBlank()) return null
        val root = runCatching { UpdaterJsonParser(rawJson).parseValue() }.getOrNull() as? Map<*, *>
            ?: return null
        val tagName = (root["tag_name"] as? String)?.trim().orEmpty()
        if (tagName.isEmpty()) return null
        val releaseName = (root["name"] as? String)?.trim().orEmpty()
        val body = (root["body"] as? String)?.trim().orEmpty()
        val publishedAt = (root["published_at"] as? String)?.trim().orEmpty()
        val htmlUrl = (root["html_url"] as? String)?.trim().orEmpty()

        val rawAssets = root["assets"] as? List<*> ?: emptyList<Any?>()
        val assets = rawAssets.mapNotNull { item ->
            val obj = item as? Map<*, *> ?: return@mapNotNull null
            val name = (obj["name"] as? String)?.trim().orEmpty()
            val browserUrl = (obj["browser_download_url"] as? String)?.trim().orEmpty()
            val apiUrl = (obj["url"] as? String)?.trim().orEmpty()
            if (name.isEmpty() || (browserUrl.isEmpty() && apiUrl.isEmpty())) return@mapNotNull null
            GitHubReleaseAsset(
                id = (obj["id"] as? Number)?.toLong() ?: 0L,
                name = name,
                sizeBytes = (obj["size"] as? Number)?.toLong() ?: -1L,
                apiUrl = apiUrl,
                browserDownloadUrl = browserUrl,
                contentType = (obj["content_type"] as? String)?.trim().orEmpty(),
            )
        }

        val apkAssets = assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
        val chosenApk = apkAssets.firstOrNull { it.name.contains("release", ignoreCase = true) }
            ?: apkAssets.firstOrNull()

        val checksumAsset = selectChecksumAsset(assets, chosenApk?.name)

        return GitHubReleaseInfo(
            tagName = tagName,
            releaseName = releaseName,
            body = body,
            publishedAt = publishedAt,
            htmlUrl = htmlUrl,
            apkAsset = chosenApk,
            checksumAsset = checksumAsset,
        )
    }

    internal fun selectChecksumAsset(
        assets: List<GitHubReleaseAsset>,
        apkFileName: String?,
    ): GitHubReleaseAsset? {
        if (assets.isEmpty()) return null
        if (!apkFileName.isNullOrBlank()) {
            val exact = assets.firstOrNull {
                it.name.equals("$apkFileName.sha256", ignoreCase = true) ||
                    it.name.equals("$apkFileName.sha256sum", ignoreCase = true) ||
                    it.name.equals("$apkFileName.sha256.txt", ignoreCase = true)
            }
            if (exact != null) return exact
        }
        return assets.firstOrNull { asset ->
            val lower = asset.name.lowercase(Locale.US)
            lower.endsWith(".sha256") ||
                lower.endsWith(".sha256sum") ||
                lower == "sha256sums" ||
                lower == "sha256sums.txt" ||
                lower == "checksums.txt" ||
                lower.contains("sha256")
        }
    }

    /**
     * Parses a SHA-256 checksum file supporting standard `sha256sum` format:
     * - `<64-hex>  just-us-v1.3.apk`
     * - `<64-hex> *just-us-v1.3.apk`
     * - `SHA256 (just-us-v1.3.apk) = <64-hex>`
     * - bare `<64-hex>` single-line checksum file
     */
    fun parseSha256Checksum(content: String, apkFileName: String): String? {
        val lines = content.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (lines.isEmpty()) return null

        // 1. Prefer a line explicitly naming the target APK file
        val matchingLine = lines.firstOrNull { line ->
            line.contains(apkFileName, ignoreCase = true) && CHECKSUM_HEX_REGEX.containsMatchIn(line)
        }
        if (matchingLine != null) {
            return CHECKSUM_HEX_REGEX.find(matchingLine)?.groupValues?.get(1)?.lowercase(Locale.US)
        }

        // 2. Fallback: if the file has a single checksum hash (e.g. just-us-v1.3.apk.sha256), use it
        val allMatches = lines.mapNotNull { line ->
            CHECKSUM_HEX_REGEX.find(line)?.groupValues?.get(1)?.lowercase(Locale.US)
        }
        return if (allMatches.size == 1) allMatches.first() else null
    }

    /**
     * Builds a safe, path-traversal-free filename inside `cacheDir/app_updates/`.
     */
    fun buildSafeApkFileName(tagName: String): String {
        val safeTag = tagName.trim()
            .replace(Regex("""[^A-Za-z0-9._-]"""), "_")
            .replace(Regex("""\.{2,}"""), "_")
            .trim('_', '.')
            .take(40)
            .ifEmpty { "latest" }
        return "just-us-$safeTag.apk"
    }
}

class UpdateException(val reason: UpdateFailureReason) : Exception(reason.toString())

/**
 * Lightweight RFC-8259 JSON parser (no Android org.json stub dependency) for GitHub Releases payloads.
 */
private class UpdaterJsonParser(private val input: String) {
    private var index = 0

    fun parseValue(): Any? {
        skipWhitespace()
        if (index >= input.length) return null
        return when (input[index]) {
            '{' -> parseObject()
            '[' -> parseArray()
            '"' -> parseString()
            't' -> consumeLiteral("true", true)
            'f' -> consumeLiteral("false", false)
            'n' -> consumeLiteral("null", null)
            else -> parseNumber()
        }
    }

    private fun parseObject(): Map<String, Any?> {
        expect('{')
        val map = LinkedHashMap<String, Any?>()
        skipWhitespace()
        if (peek() == '}') {
            index++
            return map
        }
        while (index < input.length) {
            skipWhitespace()
            val key = parseString()
            skipWhitespace()
            expect(':')
            val value = parseValue()
            map[key] = value
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                '}' -> {
                    index++
                    return map
                }
                else -> throw IllegalArgumentException("Unexpected char at $index")
            }
        }
        return map
    }

    private fun parseArray(): List<Any?> {
        expect('[')
        val list = ArrayList<Any?>()
        skipWhitespace()
        if (peek() == ']') {
            index++
            return list
        }
        while (index < input.length) {
            list.add(parseValue())
            skipWhitespace()
            when (peek()) {
                ',' -> index++
                ']' -> {
                    index++
                    return list
                }
                else -> throw IllegalArgumentException("Unexpected char at $index")
            }
        }
        return list
    }

    private fun parseString(): String {
        expect('"')
        val sb = StringBuilder()
        while (index < input.length) {
            val ch = input[index++]
            when (ch) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (index >= input.length) throw IllegalArgumentException("Unterminated escape")
                    when (val esc = input[index++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            val hex = input.substring(index, (index + 4).coerceAtMost(input.length))
                            index += 4
                            sb.append(hex.toInt(16).toChar())
                        }
                        else -> sb.append(esc)
                    }
                }
                else -> sb.append(ch)
            }
        }
        throw IllegalArgumentException("Unterminated string")
    }

    private fun parseNumber(): Number {
        val start = index
        if (peek() == '-') index++
        while (index < input.length && input[index] in "0123456789.eE+-") {
            index++
        }
        val token = input.substring(start, index)
        return if (token.contains('.') || token.contains('e', ignoreCase = true)) {
            token.toDouble()
        } else {
            token.toLong()
        }
    }

    private fun <T> consumeLiteral(literal: String, value: T): T {
        if (!input.startsWith(literal, index)) {
            throw IllegalArgumentException("Expected $literal at $index")
        }
        index += literal.length
        return value
    }

    private fun expect(expected: Char) {
        if (index >= input.length || input[index] != expected) {
            throw IllegalArgumentException("Expected '$expected' at $index")
        }
        index++
    }

    private fun peek(): Char? = if (index < input.length) input[index] else null

    private fun skipWhitespace() {
        while (index < input.length && input[index].isWhitespace()) {
            index++
        }
    }
}
