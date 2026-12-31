LIBRARY = "app/src/main/java/com/example/ui/library/NocturneLibraryScreen.kt"

GATE = "globalSettings.showSubtitleTag && globalSettings.showSubtitleTypeBadge"


def chip(indent, end, gate):
    pad = " " * indent
    inner = (
        "LocalOnyxSubtitleTagLookup.current(video)?.let {\n"
        f"    OnyxSubtitleChip(it, Modifier.padding(end = {end}.dp))\n"
        "}\n"
    )
    if gate:
        body = "".join(f"    {line}\n" for line in inner.splitlines())
        inner = f"if ({GATE}) {{\n{body}}}\n"
    return "".join(f"{pad}{line}\n" for line in inner.splitlines())


def apply(source):
    source.between(
        LIBRARY,
        '            // Compact bottom-left subtitle format badge ("SRT", "ASS", "VTT", "PGS", "SUB")\n',
        '            // Tiny bottom-right dark duration badge ("14:20")\n',
        "            val hasProgressBar = resolveThumbnailDisplayProgress(video) > 0f\n\n",
    )
    source.replace(
        LIBRARY,
        "            Spacer(modifier = Modifier.height(3.dp))\n"
        "            Row(verticalAlignment = Alignment.CenterVertically) {\n"
        "                if (isPinned) {\n",
        "            Spacer(modifier = Modifier.height(3.dp))\n"
        "            Row(verticalAlignment = Alignment.CenterVertically) {\n"
        + chip(16, 6, True)
        + "                if (isPinned) {\n",
    )

    source.between(
        LIBRARY,
        "            val gridSubtitleTag = if",
        "            if (durationLabel.isNotEmpty()) {",
        "",
    )
    source.replace(
        LIBRARY,
        "                Row(verticalAlignment = Alignment.CenterVertically) {\n"
        "                    if (isPinned) {\n"
        "                        val pinShape",
        "                Row(verticalAlignment = Alignment.CenterVertically) {\n"
        + chip(20, 5, True)
        + "                    if (isPinned) {\n"
        "                        val pinShape",
    )

    source.between(
        LIBRARY,
        "            val historySubtitleTag = LocalOnyxSubtitleTagLookup.current(video)\n",
        "            if (durationLabel.isNotEmpty()) {",
        "",
    )
    old_text = (
        "            Text(\n"
        "                text = watchedSubtitle,\n"
        "                fontFamily = JetBrainsMonoFontFamily,\n"
        "                fontSize = 10.sp,\n"
        "                letterSpacing = (-0.3).sp,\n"
        "                color = TextSecondary,\n"
        "                maxLines = 1,\n"
        "                softWrap = false,\n"
        "                overflow = TextOverflow.Ellipsis\n"
        "            )\n"
    )
    new_text = (
        "            Row(verticalAlignment = Alignment.CenterVertically) {\n"
        + chip(16, 6, False)
        + "".join(f"    {line}\n" for line in old_text.splitlines())
        + "            }\n"
    )
    source.replace(LIBRARY, old_text, new_text)
