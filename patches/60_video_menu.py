JAVA = "app/src/main/java/com/example"
LIBRARY = f"{JAVA}/ui/library/NocturneLibraryScreen.kt"
SETTINGS = f"{JAVA}/ui/settings/NavigationBarSettingsScreen.kt"
MODELS = f"{JAVA}/model/NocturneModels.kt"
PREFS = f"{JAVA}/data/NocturnePrefs.kt"
STRINGS = "app/src/main/res/values/strings.xml"

DROPDOWN = (
    "private fun VideoRowActionsDropdown(",
    "private fun OnyxHistoryTabContent(",
    (
        ("menu_pin_to_top", "pin"),
        ("menu_add_to_favorites", "favorite"),
        ("menu_add_to_playlist", "playlist"),
        ("action_share", "share"),
        ("action_rename", "rename"),
        ("menu_lock_in_vault", "vault"),
        ("menu_mark_watched", "watched"),
        ("action_delete", "delete"),
        ("menu_file_details", "details"),
    ),
)

HISTORY = (
    "private fun OnyxHistoryVideoRow(",
    "private fun OnyxSearchTabContent(",
    (
        ("menu_add_to_favorites", "favorite"),
        ("action_share", "share"),
        ("menu_lock_in_vault", "vault"),
        ("menu_file_details", "details"),
    ),
)

TOGGLES = (
    ("favorite", "tab_favorites", "Icons.Rounded.FavoriteBorder"),
    ("playlist", "menu_add_to_playlist", "Icons.AutoMirrored.Filled.PlaylistAdd"),
    ("vault", "menu_lock_in_vault", "Icons.Default.Lock"),
    ("pin", "menu_pin_to_top", "com.example.ui.library.OnyxPinTopIcon"),
    ("share", "action_share", "Icons.Default.Share"),
    ("rename", "action_rename", "Icons.Default.Edit"),
    ("watched", "menu_mark_watched", "Icons.Default.DoneAll"),
    ("delete", "action_delete", "Icons.Default.DeleteOutline"),
    ("details", "menu_file_details", "Icons.Default.Info"),
)

IMPORTS = (
    "androidx.compose.material.icons.automirrored.filled.PlaylistAdd",
    "androidx.compose.material.icons.filled.DeleteOutline",
    "androidx.compose.material.icons.filled.DoneAll",
    "androidx.compose.material.icons.filled.Edit",
    "androidx.compose.material.icons.filled.Info",
    "androidx.compose.material.icons.filled.Share",
    "androidx.compose.material.icons.rounded.FavoriteBorder",
)

HEADER = """            item {
                Spacer(modifier = Modifier.height(6.dp))
                Column(
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 4.dp)
                ) {
                    Text(
                        text = stringResource(R.string.nav_video_menu_header),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp,
                        letterSpacing = 1.sp,
                        color = TextSecondary
                    )
                    Text(
                        text = stringResource(R.string.nav_video_menu_hint),
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            }

"""


def card(key, title, icon):
    return f"""            item {{
                TopMenuToggleCard(
                    title = stringResource(R.string.{title}),
                    subtitle = stringResource(R.string.nav_video_menu_item_desc),
                    icon = {icon},
                    checked = "{key}" !in settings.hiddenVideoMenuItems,
                    enabled = true,
                    accentColor = accentColor,
                    rowTag = "video_menu_{key}_row",
                    toggleTag = "video_menu_{key}_toggle",
                    onCheckedChange = {{ checked ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onUpdateSettings {{
                            val hidden = it.hiddenVideoMenuItems
                            it.copy(hiddenVideoMenuItems = if (checked) hidden - "{key}" else hidden + "{key}")
                        }}
                    }}
                )
            }}

"""


def gate(source, start, end, items):
    for label, key in items:
        text = source.read(LIBRARY)
        begin = text.find(start)
        stop = text.find(end, begin + 1)
        if begin < 0 or stop < 0:
            source.fail(LIBRARY, start, "menu region missing")
        found = text.find(f"R.string.{label}", begin, stop)
        call = text.rfind("DropdownMenuItem(", begin, found)
        if found < 0 or call < 0:
            source.fail(LIBRARY, f"R.string.{label}", "menu item missing")
        condition = f'if ("{key}" !in onyxHiddenVideoMenu) '
        source.write(LIBRARY, text[:call] + condition + text[call:])


def apply(source):
    source.after(
        MODELS,
        "    val showTopMenuNetworkStream: Boolean = true,\n",
        "    val hiddenVideoMenuItems: Set<String> = emptySet(),\n",
    )
    source.after(
        PREFS,
        "                showTopMenuNetworkStream = prefs.getBoolean(KEY_TOP_MENU_SHOW_NETWORK_STREAM, true),\n",
        '                hiddenVideoMenuItems = prefs.getString("onyx_hidden_video_menu", "").orEmpty()\n'
        "                    .split(',').filter { it.isNotEmpty() }.toSet(),\n",
    )
    source.after(
        PREFS,
        "                .putBoolean(KEY_TOP_MENU_SHOW_NETWORK_STREAM, value.showTopMenuNetworkStream)\n",
        '                .putString("onyx_hidden_video_menu", value.hiddenVideoMenuItems.joinToString(","))\n',
    )
    source.after(
        LIBRARY,
        "    val globalSettings by viewModel.globalSettings.collectAsState()\n"
        "    val navBarSizePreview by viewModel.navBarSizePreview.collectAsState()\n",
        "    androidx.compose.runtime.SideEffect { onyxHiddenVideoMenu = globalSettings.hiddenVideoMenuItems }\n",
    )
    gate(source, *DROPDOWN)
    gate(source, *HISTORY)

    text = source.read(SETTINGS)
    for name in IMPORTS:
        line = f"import {name}\n"
        if line not in text:
            source.before(SETTINGS, "import androidx.compose.material.icons.Icons\n", line)
    source.before(
        SETTINGS,
        "        }\n\n        // 5. LIVE BAR SIZE CUSTOMIZATION FLOATING CARD\n",
        "\n" + HEADER + "".join(card(*toggle) for toggle in TOGGLES).rstrip() + "\n",
    )
    source.replace(
        SETTINGS,
        "        settings.showTopMenuNetworkStream &&\n",
        "        settings.showTopMenuNetworkStream &&\n        settings.hiddenVideoMenuItems.isEmpty() &&\n",
    )
    source.replace(
        SETTINGS,
        "                                        showTopMenuNetworkStream = true,\n",
        "                                        showTopMenuNetworkStream = true,\n"
        "                                        hiddenVideoMenuItems = emptySet(),\n",
    )
    source.after(
        STRINGS,
        '    <string name="meta_folder_path">Folder Path</string>\n',
        '    <string name="nav_video_menu_header">VIDEO MENU (⋮)</string>\n'
        '    <string name="nav_video_menu_hint">Choose which actions appear in a video’s ⋮ menu.</string>\n'
        '    <string name="nav_video_menu_item_desc">Show in video ⋮ menu</string>\n',
    )
