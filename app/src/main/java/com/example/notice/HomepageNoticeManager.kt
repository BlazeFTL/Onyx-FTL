package com.example.notice

import com.example.data.NocturnePrefs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

const val HOMEPAGE_NOTICE_URL =
    "https://raw.githubusercontent.com/groversam1211-ux/Onyx/main/notices/homepage_notice.json"

object HomepageNoticeManager {
    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_REDIRECT_HOPS = 4
    private const val MAX_BODY_BYTES = 32_768
    private const val USER_AGENT = "Onyx-Android"
    private const val MILLIS_PER_DAY = 86_400_000L
    private val ISO_DATE_REGEX = Regex("""^\d{4}-\d{2}-\d{2}$""")

    suspend fun fetchManifest(
        prefs: NocturnePrefs,
        urlString: String = HOMEPAGE_NOTICE_URL
    ): HomepageNoticeManifest? = withContext(Dispatchers.IO) {
        fetchManifestInternal(
            urlString = urlString,
            savedEtag = prefs.homepageNoticeEtag,
            savedCachedJson = prefs.homepageNoticeCachedJson,
            onSaveCache = { newEtag, body ->
                prefs.homepageNoticeEtag = newEtag
                prefs.homepageNoticeCachedJson = body
            },
            allowRetryWithoutEtag = true
        )
    }

    private fun fetchManifestInternal(
        urlString: String,
        savedEtag: String,
        savedCachedJson: String,
        onSaveCache: (etag: String, body: String) -> Unit,
        allowRetryWithoutEtag: Boolean
    ): HomepageNoticeManifest? {
        if (!isValidHttpsUrl(urlString)) return null
        var connection: HttpURLConnection? = null
        return try {
            val etagToSend = savedEtag.trim().takeIf { allowRetryWithoutEtag && it.isNotEmpty() }
            connection = openConnectionFollowingRedirects(
                urlString = urlString,
                ifNoneMatch = etagToSend
            ) ?: return null

            val code = connection.responseCode
            when {
                code == HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    if (savedCachedJson.isNotBlank()) {
                        parseManifestJson(savedCachedJson)
                    } else if (allowRetryWithoutEtag) {
                        runCatching { connection.disconnect() }
                        connection = null
                        fetchManifestInternal(
                            urlString = urlString,
                            savedEtag = "",
                            savedCachedJson = "",
                            onSaveCache = onSaveCache,
                            allowRetryWithoutEtag = false
                        )
                    } else {
                        null
                    }
                }

                code in 200..299 -> {
                    val body = readBodyCapped(connection.inputStream, MAX_BODY_BYTES) ?: return null
                    val newEtag = connection.getHeaderField("ETag")?.trim().orEmpty()
                    onSaveCache(newEtag, body)
                    parseManifestJson(body)
                }

                else -> null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        } finally {
            try {
                connection?.disconnect()
            } catch (_: Exception) {
            }
        }
    }

    private fun openConnectionFollowingRedirects(
        urlString: String,
        ifNoneMatch: String?
    ): HttpURLConnection? {
        var currentUrl = urlString
        var redirects = 0
        while (redirects <= MAX_REDIRECT_HOPS) {
            if (!isValidHttpsUrl(currentUrl)) return null
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                if (!ifNoneMatch.isNullOrBlank() && redirects == 0) {
                    setRequestProperty("If-None-Match", ifNoneMatch)
                }
            }
            val code = try {
                conn.responseCode
            } catch (ce: CancellationException) {
                runCatching { conn.disconnect() }
                throw ce
            } catch (_: Exception) {
                runCatching { conn.disconnect() }
                return null
            }
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")?.trim()
                runCatching { conn.disconnect() }
                if (location.isNullOrEmpty()) return null
                val resolved = runCatching { URL(URL(currentUrl), location).toString() }.getOrNull()
                    ?: return null
                if (!isValidHttpsUrl(resolved)) return null
                currentUrl = resolved
                redirects++
            } else {
                return conn
            }
        }
        return null
    }

    private fun readBodyCapped(inputStream: InputStream, maxBytes: Int): String? {
        return inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    return null
                }
                out.write(buffer, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    internal fun isValidHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        return trimmed.startsWith("https://", ignoreCase = true) && trimmed.length > "https://".length
    }

    fun parseManifestJson(rawJson: String): HomepageNoticeManifest? {
        if (rawJson.isBlank() || rawJson.toByteArray(Charsets.UTF_8).size > MAX_BODY_BYTES) {
            return null
        }
        return try {
            val obj = JSONObject(rawJson)
            val active = obj.optBoolean("active", false)
            val id = obj.optString("id", "").trim()
            val title = obj.optString("title", "").trim()
            val body = obj.optString("body", "").trim()

            if (!active || id.isBlank() || (title.isBlank() && body.isBlank())) {
                return null
            }

            val size = parseSize(obj.optString("size", ""))
            val rawMaxHeight = obj.optDouble("maxHeightFraction", 0.0)
            val maxHeightFraction = if (rawMaxHeight.isFinite() && rawMaxHeight > 0.0) {
                rawMaxHeight.toFloat().coerceIn(0.25f, 0.88f)
            } else {
                0f
            }
            val icon = parseIcon(obj.optString("icon", ""))
            val badge = obj.optString("badge", "").trim()
            val bullets = buildList {
                val arr = obj.optJSONArray("bullets")
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val line = arr.optString(i, "").trim()
                        if (line.isNotEmpty()) add(line)
                    }
                }
            }
            val footerNote = obj.optString("footerNote", "").trim()
            val primaryButton = parseButton(obj.optJSONObject("primaryButton"))
            val secondaryButton = parseButton(obj.optJSONObject("secondaryButton"))
            val ignoreLabel = obj.optString("ignoreLabel", "").trim()
            val minVersionCode = obj.optInt("minVersionCode", 0).coerceAtLeast(0)
            val maxVersionCode = obj.optInt("maxVersionCode", 0).coerceAtLeast(0)
            val minDaysInstalled = obj.optInt("minDaysInstalled", 0).coerceAtLeast(0)
            val expiresAt = obj.optString("expiresAt", "").trim()

            HomepageNoticeManifest(
                active = active,
                id = id,
                size = size,
                maxHeightFraction = maxHeightFraction,
                icon = icon,
                badge = badge,
                title = title,
                body = body,
                bullets = bullets,
                footerNote = footerNote,
                primaryButton = primaryButton,
                secondaryButton = secondaryButton,
                ignoreLabel = ignoreLabel,
                minVersionCode = minVersionCode,
                maxVersionCode = maxVersionCode,
                minDaysInstalled = minDaysInstalled,
                expiresAt = expiresAt
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun parseSize(raw: String): HomepageNoticeSize {
        return when (raw.trim().uppercase(Locale.US)) {
            "COMPACT" -> HomepageNoticeSize.COMPACT
            "EXPANDED" -> HomepageNoticeSize.EXPANDED
            "DIALOG" -> HomepageNoticeSize.DIALOG
            else -> HomepageNoticeSize.STANDARD
        }
    }

    private fun parseIcon(raw: String): HomepageNoticeIcon {
        return when (raw.trim().uppercase(Locale.US)) {
            "HEART" -> HomepageNoticeIcon.HEART
            "SPARKLES" -> HomepageNoticeIcon.SPARKLES
            "MEGAPHONE" -> HomepageNoticeIcon.MEGAPHONE
            "INFO" -> HomepageNoticeIcon.INFO
            "GIFT" -> HomepageNoticeIcon.GIFT
            else -> HomepageNoticeIcon.NONE
        }
    }

    private fun parseButton(obj: JSONObject?): HomepageNoticeButton? {
        if (obj == null) return null
        val label = obj.optString("label", "").trim()
        if (label.isEmpty()) return null
        val rawAction = obj.optString("action", "").trim().uppercase(Locale.US)
        val action = when (rawAction) {
            "OPEN_URL" -> HomepageNoticeActionType.OPEN_URL
            "COPY_TEXT" -> HomepageNoticeActionType.COPY_TEXT
            "OPEN_SUPPORT_SHEET" -> HomepageNoticeActionType.OPEN_SUPPORT_SHEET
            else -> return null
        }
        val trimmedUrl = obj.optString("url", "").trim()
        val validUrl = if (isValidHttpsUrl(trimmedUrl)) trimmedUrl else ""
        val copyValue = obj.optString("copyValue", "").trim()

        return when (action) {
            HomepageNoticeActionType.OPEN_URL -> {
                if (validUrl.isEmpty()) null else HomepageNoticeButton(label, action, url = validUrl)
            }

            HomepageNoticeActionType.COPY_TEXT -> {
                if (copyValue.isEmpty() && validUrl.isEmpty()) {
                    null
                } else {
                    HomepageNoticeButton(label, action, url = validUrl, copyValue = copyValue)
                }
            }

            HomepageNoticeActionType.OPEN_SUPPORT_SHEET -> {
                HomepageNoticeButton(label, action, url = validUrl, copyValue = copyValue)
            }
        }
    }

    fun isNoticeEligible(
        manifest: HomepageNoticeManifest,
        currentVersionCode: Int,
        firstInstallTimeMs: Long,
        dismissedIds: Set<String>,
        nowMs: Long = System.currentTimeMillis()
    ): Boolean {
        if (!manifest.active || manifest.id.isBlank()) return false
        if (manifest.id in dismissedIds) return false
        if (manifest.minVersionCode > 0 && currentVersionCode < manifest.minVersionCode) return false
        if (manifest.maxVersionCode > 0 && currentVersionCode > manifest.maxVersionCode) return false

        if (manifest.minDaysInstalled > 0 && firstInstallTimeMs > 0L) {
            val elapsedDays = ((nowMs - firstInstallTimeMs).coerceAtLeast(0L)) / MILLIS_PER_DAY
            if (elapsedDays < manifest.minDaysInstalled) return false
        }

        if (manifest.expiresAt.isNotBlank()) {
            val expiryMs = parseExpiryEndOfUtcDayMs(manifest.expiresAt)
            if (expiryMs != null && nowMs > expiryMs) return false
        }

        return true
    }

    internal fun parseExpiryEndOfUtcDayMs(rawDate: String): Long? {
        val trimmed = rawDate.trim()
        if (!ISO_DATE_REGEX.matches(trimmed)) return null
        return try {
            val formatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
                isLenient = false
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val startOfDayMs = formatter.parse(trimmed)?.time ?: return null
            startOfDayMs + MILLIS_PER_DAY - 1L
        } catch (_: Exception) {
            null
        }
    }
}
