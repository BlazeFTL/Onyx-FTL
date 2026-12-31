JAVA = "app/src/main/java/com/example"
VIEWMODEL = f"{JAVA}/ui/NocturneViewModel.kt"
RESOLVER = f"{JAVA}/player/OnyxSubtitleTagResolver.kt"
ENGINE = f"{JAVA}/player/PlayerEngineManager.kt"
PREFS = f"{JAVA}/data/NocturnePrefs.kt"

INDEXING = """    private var subtitleIndexJob: Job? = null

    fun ensureFolderSidecarsIndexed(videos: List<VideoItem>) {
        if (videos.isEmpty() || !_globalSettings.value.showSubtitleTag) return
        val snapshot = videos.toList()
        val previous = subtitleIndexJob
        subtitleIndexJob = viewModelScope.launch(Dispatchers.IO) {
            previous?.join()
            val context = getApplication<Application>()
            val folders = LinkedHashSet<String>()
            for (video in snapshot) {
                val path = video.path
                val slash = path.lastIndexOf('/')
                if (slash > 0 && !path.startsWith("http", ignoreCase = true)) {
                    folders.add(path.substring(0, slash))
                }
            }
            val sidecars = com.example.player.OnyxSubtitleIndexer.sidecarMaps(context, folders)
            withContext(Dispatchers.Main) {
                val next = HashMap(_folderSidecarSubtitleMaps.value)
                for ((folder, map) in sidecars) {
                    if (map.isEmpty()) next.remove(folder) else next[folder] = map
                }
                _folderSidecarSubtitleMaps.value = next
            }
            com.example.player.OnyxSubtitleIndexer.embeddedTags(context, snapshot) { batch ->
                withContext(Dispatchers.Main) {
                    val next = HashMap(_cachedEmbeddedSubtitleTags.value)
                    next.putAll(batch)
                    _cachedEmbeddedSubtitleTags.value = next
                }
            }
        }
    }

"""

SIDECARS = """    fun indexFolderSidecars(
        folderPath: String,
        extraNames: Collection<String> = emptyList()
    ): Map<String, String> {
        val names = LinkedHashSet<String>(extraNames)
        try {
            File(folderPath).listFiles()?.forEach { if (it.isFile) names.add(it.name) }
        } catch (_: Exception) {
        }

        val result = HashMap<String, String>()
        for (name in names) {
            val dotIdx = name.lastIndexOf('.')
            if (dotIdx <= 0 || dotIdx == name.lastIndex) continue
            val ext = name.substring(dotIdx + 1)
            val tag = mapRawExtensionToTag(ext) ?: continue
            val rawBase = name.substring(0, dotIdx).trim().lowercase(Locale.US)
            if (rawBase.isEmpty()) continue
            recordWithPriority(result, rawBase, tag)

            val langDotIdx = rawBase.lastIndexOf('.')
            if (langDotIdx > 0 && rawBase.length - langDotIdx - 1 in 2..3) {
                val stripped = rawBase.substring(0, langDotIdx).trim()
                if (stripped.isNotEmpty() && stripped !in result) {
                    result[stripped] = tag
                }
            }
        }
        return result
    }

"""

DISPLAY_NAME = """    private fun resolveSubtitleDisplayName(uri: Uri): String {
        val fromProvider = if (uri.scheme == "content") {
            try {
                context.contentResolver.query(
                    uri,
                    arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { if (it.moveToFirst()) it.getString(0) else null }
            } catch (_: Exception) {
                null
            }
        } else {
            null
        }
        return fromProvider?.takeIf { it.isNotBlank() }
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "Subtitles.srt"
    }

"""


def apply(source):
    source.between(
        VIEWMODEL,
        "    private val indexedSidecarFolders: MutableSet<String> =\n",
        "    fun resolveSubtitleTagForVideo(video: VideoItem): String? {",
        INDEXING,
    )
    source.between(
        RESOLVER,
        "    fun indexFolderSidecars(folderPath: String): Map<String, String> {",
        "    private fun recordWithPriority",
        SIDECARS,
    )
    source.before(
        ENGINE,
        "    fun loadExternalSubtitleFile(uri: Uri, persistSelection: Boolean = true) {",
        DISPLAY_NAME,
    )
    source.replace(
        ENGINE,
        '        val name = uri.lastPathSegment?.substringAfterLast(\'/\') ?: "Subtitles.srt"\n',
        "        val name = resolveSubtitleDisplayName(uri)\n",
    )
    source.replace(
        ENGINE,
        "                OnyxSubtitleTagResolver.resolveExternalTag(uri.toString(), name)?.let { tag ->\n"
        "                    onManualSubtitleTagChanged?.invoke(videoKey, tag)\n"
        "                }\n",
        '                val tag = OnyxSubtitleTagResolver.normalizeExtensionToTag(name) ?: "SRT"\n'
        "                prefs.saveManualSubtitleTag(videoKey, tag)\n"
        "                onManualSubtitleTagChanged?.invoke(videoKey, tag)\n",
    )
    source.replace(
        ENGINE,
        "                OnyxSubtitleTagResolver.resolveExternalTag(uri.toString(), cleanLabel)?.let { tag ->\n"
        "                    onManualSubtitleTagChanged?.invoke(videoKey, tag)\n"
        "                }\n",
        "                val tag = OnyxSubtitleTagResolver.resolveExternalTag(uri.toString(), cleanLabel) ?: \"SRT\"\n"
        "                prefs.saveManualSubtitleTag(videoKey, tag)\n"
        "                onManualSubtitleTagChanged?.invoke(videoKey, tag)\n",
    )
    source.replace(
        PREFS,
        "                result[videoKey] = tag\n"
        "            }\n"
        "        }\n"
        "        return result\n"
        "    }\n",
        "                result[videoKey] = tag\n"
        "            }\n"
        "        }\n"
        "        for ((k, v) in all) {\n"
        '            if (k.startsWith("sub_manual_tag_") && v is String) {\n'
        '                result[k.removePrefix("sub_manual_tag_")] = v\n'
        "            }\n"
        "        }\n"
        "        return result\n"
        "    }\n"
        "\n"
        "    fun saveManualSubtitleTag(videoKey: String, tag: String) {\n"
        '        prefs.edit().putString("sub_manual_tag_$videoKey", tag).apply()\n'
        "    }\n",
    )
