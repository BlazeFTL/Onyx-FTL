JAVA = "app/src/main/java/com/example"
LIBRARY = f"{JAVA}/ui/library/NocturneLibraryScreen.kt"
SETTINGS = f"{JAVA}/ui/settings/NavigationBarSettingsScreen.kt"
ACTIVITY = f"{JAVA}/OnyxMainActivity.kt"
MODELS = f"{JAVA}/model/NocturneModels.kt"
PREFS = f"{JAVA}/data/NocturnePrefs.kt"
STRINGS = "app/src/main/res/values/strings.xml"

CARDS = """
            item {
                Text(
                    text = stringResource(R.string.nav_video_menu_header),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = TextSecondary,
                    modifier = Modifier.padding(start = 4.dp, top = 6.dp)
                )
            }

            com.example.ui.library.OnyxVideoMenuEntries.forEach { entry ->
                item {
                    TopMenuToggleCard(
                        title = stringResource(entry.titleRes),
                        subtitle = stringResource(R.string.nav_video_menu_desc),
                        icon = entry.icon,
                        checked = entry.key !in com.example.ui.library.onyxHiddenVideoMenuSet(settings.hiddenVideoMenuItems),
                        enabled = true,
                        accentColor = accentColor,
                        rowTag = "nav_video_menu_${entry.key}_row",
                        toggleTag = "nav_video_menu_${entry.key}_toggle",
                        onCheckedChange = { checked ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onUpdateSettings {
                                it.copy(
                                    hiddenVideoMenuItems = com.example.ui.library.onyxToggleVideoMenu(
                                        it.hiddenVideoMenuItems,
                                        entry.key,
                                        checked
                                    )
                                )
                            }
                        }
                    )
                }
            }
"""


def gate(source, start, end, label, key):
    text = source.read(LIBRARY)
    if text.count(start) != 1:
        source.fail(LIBRARY, start, "start anchor not unique")
    begin = text.index(start)
    stop = text.find(end, begin + len(start)) if end else len(text)
    at = text.find(label, begin, stop)
    item = text.rfind("DropdownMenuItem(", begin, at)
    if stop < 0 or at < 0 or item < 0:
        source.fail(LIBRARY, label, "menu item missing")
    first = text.rfind("\n", 0, item) + 1
    close = source.closing(text, item + len("DropdownMenuItem"))
    last = text.index("\n", close) + 1
    indent = text[first:item]
    body = "".join(f"    {line}" for line in text[first:last].splitlines(True))
    wrapped = f'{indent}if ("{key}" !in LocalOnyxHiddenVideoMenu.current) {{\n{body}{indent}}}\n'
    source.write(LIBRARY, text[:first] + wrapped + text[last:])


def apply(source):
    source.after(
        MODELS,
        "    val showTopMenuNetworkStream: Boolean = true,\n",
        '    val hiddenVideoMenuItems: String = "",\n',
    )
    source.after(
        PREFS,
        "                showTopMenuNetworkStream = prefs.getBoolean(KEY_TOP_MENU_SHOW_NETWORK_STREAM, true),\n",
        '                hiddenVideoMenuItems = prefs.getString("onyx_hidden_video_menu", "").orEmpty(),\n',
    )
    source.after(
        PREFS,
        "                .putBoolean(KEY_TOP_MENU_SHOW_NETWORK_STREAM, value.showTopMenuNetworkStream)\n",
        '                .putString("onyx_hidden_video_menu", value.hiddenVideoMenuItems)\n',
    )
    anchor = "                        onUpdateSettings { it.copy(showTopMenuNetworkStream = checked) }\n" \
        "                    }\n" \
        "                )\n" \
        "            }\n"
    source.after(SETTINGS, anchor, CARDS)
    source.replace(
        STRINGS,
        "</resources>",
        '    <string name="nav_video_menu_header">VIDEO 3-DOT MENU</string>\n'
        '    <string name="nav_video_menu_desc">Show in video menu</string>\n'
        "</resources>",
    )
    source.replace(
        ACTIVITY,
        "                                NocturneLibraryScreen(\n"
        "                                    viewModel = viewModel\n"
        "                                )\n",
        "                                androidx.compose.runtime.CompositionLocalProvider(\n"
        "                                    com.example.ui.library.LocalOnyxShowFolderPath provides\n"
        "                                        globalSettings.showFolderPath,\n"
        "                                    com.example.ui.library.LocalOnyxHiddenVideoMenu provides\n"
        "                                        com.example.ui.library.onyxHiddenVideoMenuSet(globalSettings.hiddenVideoMenuItems)\n"
        "                                ) {\n"
        "                                    NocturneLibraryScreen(\n"
        "                                        viewModel = viewModel\n"
        "                                    )\n"
        "                                }\n",
    )
    source.after(
        SETTINGS,
        "                                        showTopMenuNetworkStream = true,\n",
        '                                        hiddenVideoMenuItems = "",\n',
    )
    source.after(
        SETTINGS,
        "        settings.showTopMenuNetworkStream &&\n",
        "        settings.hiddenVideoMenuItems.isEmpty() &&\n",
    )
    dropdown = ("private fun VideoRowActionsDropdown(", "private fun OnyxHistoryTabContent(")
    for label, key in (
        ("R.string.menu_pin_to_top", "pin"),
        ("R.string.menu_add_to_favorites", "favorite"),
        ("R.string.menu_add_to_playlist", "playlist"),
        ("R.string.action_share", "share"),
        ("R.string.action_rename", "rename"),
        ("R.string.menu_lock_in_vault", "vault"),
        ("R.string.menu_mark_watched", "watched"),
        ("R.string.action_delete", "delete"),
        ("R.string.menu_file_details", "details"),
    ):
        gate(source, dropdown[0], dropdown[1], label, key)
    for label, key in (
        ("R.string.menu_add_to_favorites", "favorite"),
        ("R.string.action_share", "share"),
        ("R.string.menu_lock_in_vault", "vault"),
        ("R.string.menu_file_details", "details"),
    ):
        gate(source, "R.string.cd_history_options", None, label, key)
