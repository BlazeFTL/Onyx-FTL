package com.example.support

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.runtime.Immutable
import com.example.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

const val DEFAULT_SUPPORT_UPI_ID = "onyxplayer@ubi"
const val DEFAULT_SUPPORT_VERIFIED_BANK_NAME = "Sameer"
const val SUPPORT_CONFIG_URL =
    "https://raw.githubusercontent.com/groversam1211-ux/Onyx/main/notices/support_config.json"

@Immutable
data class SupportOnyxConfig(
    val upiId: String = DEFAULT_SUPPORT_UPI_ID,
    val verifiedBankName: String = DEFAULT_SUPPORT_VERIFIED_BANK_NAME,
    val qrImageUrl: String = "",
    val kofiUrl: String = ""
)

enum class SupportQrSource {
    REMOTE_FILE,
    BUNDLED_DRAWABLE,
    HIDDEN
}

object SupportOnyxManager {
    private const val PREFS_NAME = "onyx_support_prefs"
    private const val KEY_CONFIG_JSON = "onyx_support_config_json_v1"
    private const val KEY_REMOTE_QR_URL = "onyx_support_remote_qr_url_v1"
    private const val REMOTE_QR_FILE_NAME = "support_remote_qr.png"
    private const val REMOTE_QR_TEMP_FILE_NAME = "support_remote_qr.tmp"

    private const val GALLERY_FILE_NAME = "Onyx_UPI_QR.png"
    private const val GALLERY_SUBFOLDER = "Onyx"
    private const val GALLERY_DISPLAY_PATH = "Pictures/Onyx"

    private const val CONNECT_TIMEOUT_MS = 6_000
    private const val READ_TIMEOUT_MS = 6_000
    private const val MAX_REDIRECT_HOPS = 4
    private const val MAX_CONFIG_BYTES = 32_768
    private const val MAX_QR_BYTES = 2 * 1024 * 1024
    private const val USER_AGENT = "Onyx-Android"

    fun isValidHttpsUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (!trimmed.startsWith("https://", ignoreCase = true)) return false
        return runCatching {
            val parsed = URL(trimmed)
            parsed.protocol.equals("https", ignoreCase = true) && !parsed.host.isNullOrBlank()
        }.getOrDefault(false)
    }

    fun resolveSupportQrSource(
        config: SupportOnyxConfig,
        cachedRemoteQrFile: File?
    ): SupportQrSource {
        if (config.qrImageUrl.isNotBlank() && isValidHttpsUrl(config.qrImageUrl)) {
            return if (cachedRemoteQrFile != null &&
                cachedRemoteQrFile.exists() &&
                cachedRemoteQrFile.length() > 0L
            ) {
                SupportQrSource.REMOTE_FILE
            } else {
                SupportQrSource.HIDDEN
            }
        }
        return if (config.upiId.equals(DEFAULT_SUPPORT_UPI_ID, ignoreCase = true)) {
            SupportQrSource.BUNDLED_DRAWABLE
        } else {
            SupportQrSource.HIDDEN
        }
    }

    fun parseSupportConfigJson(rawJson: String): SupportOnyxConfig? {
        val trimmed = rawJson.trim()
        if (trimmed.isEmpty() || trimmed.toByteArray(Charsets.UTF_8).size > MAX_CONFIG_BYTES) {
            return null
        }
        return try {
            val obj = JSONObject(trimmed)
            val upiId = if (obj.has("upiId")) {
                obj.optStringSafe("upiId")
            } else {
                DEFAULT_SUPPORT_UPI_ID
            }
            val verifiedBankName = if (obj.has("verifiedBankName")) {
                obj.optStringSafe("verifiedBankName")
            } else {
                DEFAULT_SUPPORT_VERIFIED_BANK_NAME
            }
            val rawQrUrl = obj.optStringSafe("qrImageUrl")
            val qrImageUrl = rawQrUrl.takeIf { it.isNotEmpty() && isValidHttpsUrl(it) }.orEmpty()
            val rawKofiUrl = obj.optStringSafe("kofiUrl")
            val kofiUrl = rawKofiUrl.takeIf { it.isNotEmpty() && isValidHttpsUrl(it) }.orEmpty()

            SupportOnyxConfig(
                upiId = upiId,
                verifiedBankName = verifiedBankName,
                qrImageUrl = qrImageUrl,
                kofiUrl = kofiUrl
            )
        } catch (_: Exception) {
            null
        }
    }

    fun loadCachedConfig(context: Context): SupportOnyxConfig {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedJson = prefs.getString(KEY_CONFIG_JSON, null).orEmpty()
        return if (cachedJson.isNotBlank()) {
            parseSupportConfigJson(cachedJson) ?: SupportOnyxConfig()
        } else {
            SupportOnyxConfig()
        }
    }

    fun getCachedRemoteQrFile(context: Context, config: SupportOnyxConfig): File? {
        val targetUrl = config.qrImageUrl.trim()
        if (targetUrl.isEmpty() || !isValidHttpsUrl(targetUrl)) return null
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val cachedUrl = prefs.getString(KEY_REMOTE_QR_URL, null).orEmpty()
        if (cachedUrl != targetUrl) return null
        val file = File(context.filesDir, REMOTE_QR_FILE_NAME)
        return file.takeIf { it.exists() && it.length() > 0L }
    }

    suspend fun refreshConfigAndQr(
        context: Context,
        configUrl: String = SUPPORT_CONFIG_URL
    ): Pair<SupportOnyxConfig, File?> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fetchedConfig = fetchRemoteConfig(configUrl, prefs)
        val activeConfig = fetchedConfig ?: loadCachedConfig(appContext)
        val remoteQrFile = syncRemoteQrCacheIfNeeded(appContext, prefs, activeConfig)
        activeConfig to remoteQrFile
    }

    private fun fetchRemoteConfig(
        configUrl: String,
        prefs: android.content.SharedPreferences
    ): SupportOnyxConfig? {
        if (!isValidHttpsUrl(configUrl)) return null
        var connection: HttpURLConnection? = null
        return try {
            connection = openConnectionFollowingRedirects(configUrl) ?: return null
            val code = connection.responseCode
            if (code !in 200..299) return null
            val bytes = readBytesCapped(connection.inputStream, MAX_CONFIG_BYTES) ?: return null
            val body = bytes.toString(Charsets.UTF_8)
            val parsed = parseSupportConfigJson(body) ?: return null
            prefs.edit().putString(KEY_CONFIG_JSON, body).apply()
            parsed
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun syncRemoteQrCacheIfNeeded(
        context: Context,
        prefs: android.content.SharedPreferences,
        config: SupportOnyxConfig
    ): File? {
        val targetUrl = config.qrImageUrl.trim()
        val cacheFile = File(context.filesDir, REMOTE_QR_FILE_NAME)
        if (targetUrl.isEmpty() || !isValidHttpsUrl(targetUrl)) {
            if (prefs.contains(KEY_REMOTE_QR_URL)) {
                prefs.edit().remove(KEY_REMOTE_QR_URL).apply()
            }
            if (cacheFile.exists()) {
                runCatching { cacheFile.delete() }
            }
            return null
        }

        val cachedUrl = prefs.getString(KEY_REMOTE_QR_URL, null).orEmpty()
        if (cachedUrl == targetUrl && cacheFile.exists() && cacheFile.length() > 0L) {
            return cacheFile
        }

        var connection: HttpURLConnection? = null
        return try {
            connection = openConnectionFollowingRedirects(targetUrl) ?: return null
            val code = connection.responseCode
            if (code !in 200..299) return null
            val bytes = readBytesCapped(connection.inputStream, MAX_QR_BYTES) ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

            val tempFile = File(context.filesDir, REMOTE_QR_TEMP_FILE_NAME)
            FileOutputStream(tempFile).use { out ->
                out.write(bytes)
                out.flush()
            }
            if (cacheFile.exists()) {
                runCatching { cacheFile.delete() }
            }
            val committed = tempFile.renameTo(cacheFile) || runCatching {
                tempFile.copyTo(cacheFile, overwrite = true)
                tempFile.delete()
                true
            }.getOrDefault(false)
            if (committed && cacheFile.exists() && cacheFile.length() > 0L) {
                prefs.edit().putString(KEY_REMOTE_QR_URL, targetUrl).apply()
                cacheFile
            } else {
                runCatching { tempFile.delete() }
                null
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            null
        } finally {
            runCatching { connection?.disconnect() }
        }
    }

    private fun openConnectionFollowingRedirects(urlString: String): HttpURLConnection? {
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

    private fun readBytesCapped(inputStream: InputStream, maxBytes: Int): ByteArray? {
        return inputStream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(4 * 1024)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }

    fun decodeQrBitmap(context: Context, qrSource: SupportQrSource, remoteQrFile: File?): Bitmap? {
        val options = BitmapFactory.Options().apply { inScaled = false }
        return when (qrSource) {
            SupportQrSource.REMOTE_FILE -> {
                val file = remoteQrFile ?: return null
                if (!file.exists() || file.length() <= 0L) return null
                runCatching { BitmapFactory.decodeFile(file.absolutePath, options) }.getOrNull()
            }

            SupportQrSource.BUNDLED_DRAWABLE -> {
                runCatching {
                    BitmapFactory.decodeResource(context.resources, R.drawable.upi_onyx_qr, options)
                }.getOrNull()
            }

            SupportQrSource.HIDDEN -> null
        }
    }

    suspend fun saveQrToGallery(
        context: Context,
        remoteQrFile: File?
    ): Result<String> = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        val options = BitmapFactory.Options().apply { inScaled = false }
        val bitmap: Bitmap = try {
            if (remoteQrFile != null && remoteQrFile.exists() && remoteQrFile.length() > 0L) {
                BitmapFactory.decodeFile(remoteQrFile.absolutePath, options)
            } else {
                BitmapFactory.decodeResource(appContext.resources, R.drawable.upi_onyx_qr, options)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        } ?: return@withContext Result.failure(IllegalStateException("Unable to decode QR bitmap"))

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = appContext.contentResolver
                val values = android.content.ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, GALLERY_FILE_NAME)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(
                        MediaStore.Images.Media.RELATIVE_PATH,
                        "${Environment.DIRECTORY_PICTURES}/$GALLERY_SUBFOLDER"
                    )
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val uri: Uri = resolver.insert(
                    MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                    values
                ) ?: return@withContext Result.failure(
                    IllegalStateException("Unable to create MediaStore entry")
                )

                try {
                    val written = resolver.openOutputStream(uri)?.use { stream ->
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                    } ?: false
                    if (!written) {
                        throw IllegalStateException("Unable to write QR PNG stream")
                    }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    resolver.update(uri, values, null, null)
                    Result.success(GALLERY_DISPLAY_PATH)
                } catch (e: Exception) {
                    runCatching { resolver.delete(uri, null, null) }
                    Result.failure(e)
                }
            } else {
                @Suppress("DEPRECATION")
                val picturesDir = Environment.getExternalStoragePublicDirectory(
                    Environment.DIRECTORY_PICTURES
                )
                val targetDir = File(picturesDir, GALLERY_SUBFOLDER)
                if (!targetDir.exists() && !targetDir.mkdirs()) {
                    return@withContext Result.failure(
                        IllegalStateException("Unable to create Pictures/$GALLERY_SUBFOLDER")
                    )
                }
                val targetFile = File(targetDir, GALLERY_FILE_NAME)
                FileOutputStream(targetFile).use { stream ->
                    if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                        throw IllegalStateException("Unable to encode QR PNG")
                    }
                    stream.flush()
                }
                MediaScannerConnection.scanFile(
                    appContext,
                    arrayOf(targetFile.absolutePath),
                    arrayOf("image/png"),
                    null
                )
                Result.success(GALLERY_DISPLAY_PATH)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            runCatching {
                if (!bitmap.isRecycled) {
                    bitmap.recycle()
                }
            }
        }
    }

    private fun JSONObject.optStringSafe(key: String): String {
        if (!has(key) || isNull(key)) return ""
        return optString(key, "").trim()
    }
}
