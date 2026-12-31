import re

GRADLE = "app/build.gradle.kts"

PROPERTIES = """val ftlShrink = providers.gradleProperty("ftlShrink").orNull?.toBoolean() ?: true
val ftlAbis = providers.gradleProperty("ftlAbis").orNull?.split(",") ?: listOf("arm64-v8a")

"""


def substitute(source, pattern, replacement):
    text, count = re.subn(pattern, replacement, source.read(GRADLE))
    if count != 1:
        source.fail(GRADLE, pattern, f"expected 1 match, found {count}")
    source.write(GRADLE, text)


def apply(source):
    source.before(GRADLE, "android {\n  namespace", PROPERTIES)
    substitute(
        source,
        r"versionCode = (\d+)",
        r'versionCode = providers.gradleProperty("ftlVersionCode").orNull?.toInt() ?: \1',
    )
    substitute(
        source,
        r'versionName = ("[^"]*")',
        r'versionName = providers.gradleProperty("ftlVersionName").orNull ?: \1',
    )
    source.after(
        GRADLE,
        "  signingConfigs {\n",
        '    create("ftl") {\n'
        '      storeFile = file("${rootDir}/ftl-signing.p12")\n'
        '      storeType = "PKCS12"\n'
        '      storePassword = "onyxftl"\n'
        '      keyAlias = "onyxftl"\n'
        '      keyPassword = "onyxftl"\n'
        "    }\n",
    )
    source.replace(
        GRADLE,
        "      isCrunchPngs = false\n"
        "      isMinifyEnabled = true\n"
        "      isShrinkResources = true\n",
        '      signingConfig = signingConfigs.getByName("ftl")\n'
        "      isCrunchPngs = ftlShrink\n"
        "      isMinifyEnabled = ftlShrink\n"
        "      isShrinkResources = ftlShrink\n",
    )
    source.replace(
        GRADLE,
        '      include("arm64-v8a", "armeabi-v7a")\n'
        "      isUniversalApk = true\n",
        "      include(*ftlAbis.toTypedArray())\n"
        "      isUniversalApk = false\n",
    )
    source.after(
        GRADLE,
        '      pickFirsts += "**/libass.so"\n',
        "      useLegacyPackaging = ftlShrink\n",
    )
