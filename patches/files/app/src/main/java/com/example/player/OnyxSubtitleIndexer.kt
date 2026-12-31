package com.example.player

import android.content.Context
import android.os.SystemClock
import android.provider.MediaStore
import com.example.model.VideoItem
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal object OnyxSubtitleIndexer {
    private const val PREFS = "onyx_subtitle_probe"
    private val EXTENSIONS = arrayOf("srt", "ass", "ssa", "vtt", "sub", "sup")

    fun sidecarMaps(context: Context, folders: Collection<String>): Map<String, Map<String, String>> {
        val stored = mediaStoreSubtitles(context)
        val result = HashMap<String, Map<String, String>>()
        for (folder in folders) {
            result[folder] = OnyxSubtitleTagResolver.indexFolderSidecars(folder, stored[folder].orEmpty())
        }
        return result
    }

    private fun mediaStoreSubtitles(context: Context): Map<String, List<String>> {
        val result = HashMap<String, MutableList<String>>()
        val column = MediaStore.Files.FileColumns.DATA
        try {
            context.contentResolver.query(
                MediaStore.Files.getContentUri("external"),
                arrayOf(column),
                EXTENSIONS.joinToString(" OR ") { "$column LIKE ?" },
                Array(EXTENSIONS.size) { "%." + EXTENSIONS[it] },
                null
            )?.use { cursor ->
                while (cursor.moveToNext()) {
                    val path = cursor.getString(0) ?: continue
                    val slash = path.lastIndexOf('/')
                    if (slash <= 0) continue
                    result.getOrPut(path.substring(0, slash)) { ArrayList() }.add(path.substring(slash + 1))
                }
            }
        } catch (_: Exception) {
        }
        return result
    }

    suspend fun embeddedTags(
        context: Context,
        videos: List<VideoItem>,
        publish: suspend (Map<String, String>) -> Unit
    ) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        var editor = prefs.edit()
        var pending = 0
        var batch = HashMap<String, String>()
        var publishedAt = SystemClock.elapsedRealtime()
        for (video in videos) {
            currentCoroutineContext().ensureActive()
            val scheme = video.uri.scheme
            if (scheme != "content" && scheme != "file") continue
            val key = video.uriString
            val stamp = "${video.sizeBytes}:${video.dateModifiedSec}:"
            val cached = prefs.getString(key, null)
            val tag = if (cached != null && cached.startsWith(stamp)) {
                cached.substring(stamp.length)
            } else {
                val probed = OnyxSubtitleProbe.probe(context.contentResolver, video.uri) ?: continue
                editor.putString(key, stamp + probed)
                if (++pending >= 32) {
                    editor.apply()
                    editor = prefs.edit()
                    pending = 0
                }
                probed
            }
            if (tag.isNotEmpty()) batch[key] = tag
            if (batch.isNotEmpty() && SystemClock.elapsedRealtime() - publishedAt >= 300L) {
                publish(batch)
                batch = HashMap()
                publishedAt = SystemClock.elapsedRealtime()
            }
        }
        if (pending > 0) editor.apply()
        if (batch.isNotEmpty()) publish(batch)
    }
}
