JAVA = "app/src/main/java/com/example"
UI = f"{JAVA}/ui/library"
LIBRARY = f"{UI}/NocturneLibraryScreen.kt"
HOME = f"{UI}/HomeFolderLayouts.kt"
POCKETS = f"{UI}/GlassPocketStyles.kt"
FOLIO = f"{UI}/FolioFolderStyles.kt"
MODALS = f"{UI}/LibraryModals.kt"
MODELS = f"{JAVA}/model/NocturneModels.kt"
PREFS = f"{JAVA}/data/NocturnePrefs.kt"
STRINGS = "app/src/main/res/values/strings.xml"


def line(indent, path, color, size, font="JetBrainsMonoFontFamily"):
    return f"{' ' * indent}OnyxFolderPathLine({path}, {color}, {size}, {font})\n"


def setting(source):
    source.after(
        MODELS,
        "    val showFolderTotalSize: Boolean = true,\n",
        "    val showFolderPath: Boolean = true,\n",
    )
    source.after(
        PREFS,
        '                showFolderTotalSize = prefs.getBoolean("onyx_show_folder_total_size", true),\n',
        '                showFolderPath = prefs.getBoolean("onyx_show_folder_path", true),\n',
    )
    source.after(
        PREFS,
        '                .putBoolean("onyx_show_folder_total_size", value.showFolderTotalSize)\n',
        '                .putBoolean("onyx_show_folder_path", value.showFolderPath)\n',
    )
    source.before(
        MODALS,
        "                    MetadataCheckboxRow(\n"
        "                        label = stringResource(R.string.meta_new_tag_folders),\n",
        "                    MetadataCheckboxRow(\n"
        "                        label = stringResource(R.string.meta_folder_path),\n"
        "                        checked = globalSettings.showFolderPath,\n"
        "                        interactive = isInteractive,\n"
        "                        onCheckedChange = { checked ->\n"
        "                            onUpdateMetadataSettings { it.copy(showFolderPath = checked) }\n"
        "                        }\n"
        "                    )\n",
    )
    source.after(
        STRINGS,
        '    <string name="meta_folder_size">Folder Size</string>\n',
        '    <string name="meta_folder_path">Folder Path</string>\n',
    )
    source.replace(
        LIBRARY,
        "                            LocalOnyxSubtitleTagLookup provides subtitleTagLookup\n",
        "                            LocalOnyxSubtitleTagLookup provides subtitleTagLookup,\n"
        "                            LocalOnyxShowFolderPath provides globalSettings.showFolderPath\n",
    )


def under(source, path, marker, closing, addition):
    text = source.read(path)
    if text.count(marker) != 1:
        source.fail(path, marker, "marker not unique")
    stop = text.find(closing, text.index(marker))
    if stop < 0:
        source.fail(path, closing, "closing missing")
    stop += len(closing)
    source.write(path, text[:stop] + addition + text[stop:])


def closing(text_indent, wrapped=False):
    end = f"\n{' ' * text_indent})\n"
    if wrapped:
        end += f"{' ' * (text_indent - 4)}}}\n"
    return end


def lists(source):
    under(source, LIBRARY, "text = formattedRowSub,", closing(20, True),
          line(16, "folder.path", "TextSecondary", "subtitleFontSize", "null"))


def pockets(source):
    under(source, HOME, "text = formattedSub,", closing(16),
          line(16, "folder.path", "if (onyxTheme.isMaterialExpressive) m3eSubtitleColor else TextSecondary", "if (isThreeCol) 9.5.sp else 11.sp"))
    under(source, POCKETS, "text = formattedSub,", closing(16),
          line(16, "folder.path", "frostedSubtitleColor", "11.sp"))
    under(source, POCKETS, "text = formattedTabSub,", closing(20),
          line(20, "folder.path", "tabSpec.subtitleColor", "11.sp"))
    under(source, POCKETS, "text = formattedSleeveSub,", closing(20),
          line(20, "folderPath", "sleeveSpec.subtitleColor", "10.5.sp"))
    under(source, POCKETS, "text = formattedAltSub,", closing(16),
          line(16, "folderPath", "sleeveSubtitleColor", "10.5.sp"))
    source.replace(
        POCKETS,
        "        name = folder.name,\n"
        "        subtitleText = subtitleText,\n"
        "        frontVideo = frontVideo,\n",
        "        name = folder.name,\n"
        "        folderPath = folder.path,\n"
        "        subtitleText = subtitleText,\n"
        "        frontVideo = frontVideo,\n",
    )
    source.replace(
        POCKETS,
        "private fun SleevePocketFolderCardContent(\n"
        "    bucketId: String,\n"
        "    name: String,\n",
        "private fun SleevePocketFolderCardContent(\n"
        "    bucketId: String,\n"
        "    name: String,\n"
        "    folderPath: String,\n",
    )


def folio(source):
    under(source, FOLIO, "text = formattedFolioSub,", closing(20, True),
          line(16, "data.folderPath", "folioSubtitleColor", "subtitleFontSize"))
    under(source, FOLIO, "text = formattedUnboundSub,", closing(20, True),
          line(16, "data.folderPath", "subtitleColor", "if (isCompactSleeve) 10.2.sp else 11.sp"))
    under(source, FOLIO, "text = formattedFolioUnboundSub,", closing(20, True),
          line(16, "data.folderPath", "folioUnboundSubtitleColor", "if (isCompactFolder) 9.8.sp else 10.2.sp"))


def apply(source):
    setting(source)
    lists(source)
    pockets(source)
    folio(source)
