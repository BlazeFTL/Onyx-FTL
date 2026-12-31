import re

GRADLE = "app/build.gradle.kts"

OPTIONS = """val onyxOptimize = providers.gradleProperty("onyx.optimize").orNull != "false"
val onyxAbis = (providers.gradleProperty("onyx.abis").orNull ?: "arm64-v8a").split(",")

"""


def override(source, pattern, template):
    text, found = re.subn(pattern, template, source.read(GRADLE))
    if found != 1:
        source.fail(GRADLE, pattern, f"expected 1 match(es), found {found}")
    source.write(GRADLE, text)


def apply(source):
    source.before(GRADLE, "android {\n  namespace", OPTIONS)
    override(
        source,
        r"versionCode = (\d+)",
        r'versionCode = providers.gradleProperty("onyx.versionCode").orNull?.toInt() ?: \1',
    )
    override(
        source,
        r'versionName = "([^"]+)"',
        r'versionName = providers.gradleProperty("onyx.versionName").orNull ?: "\1"',
    )
    source.replace(
        GRADLE,
        "      isCrunchPngs = false\n"
        "      isMinifyEnabled = true\n"
        "      isShrinkResources = true\n",
        "      isCrunchPngs = onyxOptimize\n"
        "      isMinifyEnabled = onyxOptimize\n"
        "      isShrinkResources = onyxOptimize\n",
    )
    source.replace(
        GRADLE,
        '      include("arm64-v8a", "armeabi-v7a")\n'
        "      isUniversalApk = true\n",
        "      include(*onyxAbis.toTypedArray())\n"
        "      isUniversalApk = false\n",
    )
    source.replace(
        GRADLE,
        '      pickFirsts += "**/libass.so"\n'
        "    }\n",
        '      pickFirsts += "**/libass.so"\n'
        "      useLegacyPackaging = onyxOptimize\n"
        "    }\n"
        "    if (onyxOptimize) {\n"
        "      resources {\n"
        '        excludes += setOf("DebugProbesKt.bin", "kotlin-tooling-metadata.json", "META-INF/*.version")\n'
        "      }\n"
        "    }\n",
    )
