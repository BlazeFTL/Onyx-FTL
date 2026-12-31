import re

LIBRARY = "app/src/main/java/com/example/ui/library/NocturneLibraryScreen.kt"

FOLDER_ROW = ("fun OnyxBorderlessFolderRow(", "private fun OnyxCinemaFolderGridCard(", "14.sp", (("new", 1), ("last", 1)))
VIDEO_ROWS = ("fun OnyxBorderlessVideoRow(", "private fun VideoRowActionsDropdown(", "12.sp", (("pin", 2), ("last", 2), ("new", 2)))

VERTICAL = r"vertical = (?:if \(\w+\) [\d.]+\.dp else )?[\d.]+\.dp"


def resize(source, start, end, height, badges):
    for name, expected in badges:
        marker = f"text = stringResource(R.string.badge_{name}),"
        text = source.read(LIBRARY)
        begin = text.find(start)
        stop = text.find(end, begin + 1)
        if begin < 0 or stop < 0:
            source.fail(LIBRARY, start, "row region missing")
        region = text[begin:stop]
        positions = [found.start() for found in re.finditer(re.escape(marker), region)]
        if len(positions) != expected:
            source.fail(LIBRARY, marker, f"expected {expected} match(es), found {len(positions)}")
        for position in reversed(positions):
            box = region.rfind("Box(", 0, position)
            head, changed = re.subn(VERTICAL, "vertical = 0.dp", region[box:position])
            if box < 0 or changed != 1:
                source.fail(LIBRARY, marker, "badge padding missing")
            indent = " " * (position - region.rfind("\n", 0, position) - 1)
            tail = region[position + len(marker):]
            region = f"{region[:box]}{head}{marker}\n{indent}lineHeight = {height},{tail}"
        source.write(LIBRARY, text[:begin] + region + text[stop:])


def apply(source):
    resize(source, *FOLDER_ROW)
    resize(source, *VIDEO_ROWS)
