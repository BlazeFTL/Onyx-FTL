UI = "app/src/main/java/com/example/ui/player"
PLAYER = f"{UI}/NocturnePlayerScreen.kt"
DRAWER = f"{UI}/PowerGridAndSubDrawers.kt"
STRINGS = "app/src/main/res/values/strings.xml"


def apply(source):
    source.between(
        PLAYER,
        "                    val primaryTools = remember(orderedRibbonTools) {\n",
        "                    // Single continuous reverse-indexed list",
        "                    val hiddenRibbon = if (isHudCustomizeMode) emptySet() else onyxHiddenRibbon(androidx.compose.ui.platform.LocalContext.current)\n"
        "                    val shownRibbonTools = remember(orderedRibbonTools, hiddenRibbon) {\n"
        "                        toVisualRibbonOrder(orderedRibbonTools).filterNot { it.id in hiddenRibbon }\n"
        "                    }\n"
        "                    val primaryTools = remember(shownRibbonTools) { shownRibbonTools.takeLast(5) }\n"
        "                    val secondaryTools = remember(shownRibbonTools) { shownRibbonTools.dropLast(5) }\n",
    )
    source.replace(
        PLAYER,
        "val expandArrowAlpha = (1f - expandProgress).coerceIn(0f, 1f)\n",
        "val expandArrowAlpha = if (secondaryTools.isEmpty()) 0f else (1f - expandProgress).coerceIn(0f, 1f)\n",
    )
    source.after(
        PLAYER,
        "                        hiddenToolIds = globalSettings.hiddenPlayerToolIds,\n",
        "                        ribbonTools = toVisualRibbonOrder(normalizeRibbonOrder(pinnedRibbonItems, hudSlotAssignments)),\n",
    )
    source.before(
        DRAWER,
        "    onHideTool: (String) -> Unit = {},\n",
        "    ribbonTools: List<com.example.model.QuickActionItem> = emptyList(),\n",
    )
    source.after(
        DRAWER,
        'modifier = Modifier.testTag("switch_shortcuts_ribbon")\n'
        "                    )\n"
        "                }\n",
        "\n                OnyxRibbonHideSection(ribbonTools)\n",
    )
    source.after(
        STRINGS,
        '    <string name="tools_switch_quick_ribbon">Quick Shortcuts Ribbon</string>\n',
        '    <string name="tools_hide_shortcuts">Hide Shortcuts</string>\n',
    )
