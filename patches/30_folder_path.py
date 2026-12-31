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


def line(indent, path, color, size):
    return f"{' ' * indent}OnyxFolderPathLine({path}, {color}, {size})\n"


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


def lists(source):
    source.after_block(
        LIBRARY,
        "if (subtitleText.isNotEmpty()) {\n"
        "                    Spacer(modifier = Modifier.height(2.dp))\n"
        "                    val formattedRowSub",
        "{",
        line(16, "folder.path", "TextSecondary", "11.sp"),
    )


def pockets(source):
    source.after_block(
        HOME,
        "                Spacer(modifier = Modifier.height(if (isThreeCol) 3.dp else 5.dp))\n",
        "Text(",
        line(16, "folder.path", "if (onyxTheme.isMaterialExpressive) m3eSubtitleColor else TextSecondary", "9.5.sp"),
    )
    for indent, gap, name, path, color, size in (
        (16, "3.dp", "formattedSub", "folder.path", "frostedSubtitleColor", "9.5.sp"),
        (20, "2.dp", "formattedTabSub", "folder.path", "tabSpec.subtitleColor", "9.5.sp"),
        (20, "2.5.dp", "formattedSleeveSub", "folderPath", "sleeveSpec.subtitleColor", "9.sp"),
        (16, "2.5.dp", "formattedAltSub", "folderPath", "sleeveSubtitleColor", "9.sp"),
    ):
        pad = " " * indent
        source.after_block(
            POCKETS,
            f"{pad}Spacer(modifier = Modifier.height({gap}))\n{pad}val {name}",
            "Text(",
            line(indent, path, color, size),
        )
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
    for gap, name, color, size in (
        ("if (isMini)", "formattedFolioSub", "folioSubtitleColor", "if (isMini) 8.sp else 9.sp"),
        ("2.dp)", "formattedUnboundSub", "subtitleColor", "9.sp"),
        ("1.5.dp)", "formattedFolioUnboundSub", "folioUnboundSubtitleColor", "9.sp"),
    ):
        anchor = (
            "if (data.subtitleText.isNotEmpty()) {\n"
            f"                    Spacer(modifier = Modifier.height({gap}"
        )
        source.after_block(FOLIO, anchor, "{", line(16, "data.folderPath", color, size))


def apply(source):
    setting(source)
    lists(source)
    pockets(source)
    folio(source)
