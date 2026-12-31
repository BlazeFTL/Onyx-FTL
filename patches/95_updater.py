MANAGER = "app/src/main/java/com/example/update/UpdateNoticeManager.kt"


def apply(source):
    source.replace(
        MANAGER,
        "https://raw.githubusercontent.com/groversam1211-ux/Onyx/main/update.json",
        "https://github.com/BlazeFTL/Onyx-FTL/releases/latest/download/update.json",
    )
