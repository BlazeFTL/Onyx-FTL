import re

JAVA = "app/src/main/java/com/example"
ENGINE = f"{JAVA}/player/PlayerEngineManager.kt"
PROCESSOR = f"{JAVA}/player/OnyxEqualizerAudioProcessor.kt"
EQUALIZER = f"{JAVA}/ui/player/OnyxEqualizerDrawer.kt"
DRAWERS = f"{JAVA}/ui/player/PlayerRightDrawers.kt"
GRID = f"{JAVA}/ui/player/PowerGridAndSubDrawers.kt"
SEARCH = f"{JAVA}/ui/settings/SettingsSearchRegistry.kt"
PREFS = f"{JAVA}/data/NocturnePrefs.kt"
EXTENDED_STRING = re.compile(r'<string name="[a-z_]*extended_volume_boost[a-z_]*".*?</string>')


def upgrade(match):
    text = match.group(0)
    for old, new in (("300", "400"), ("৩০০", "৪০০"), ("٣٠٠", "٤٠٠"), ("۳۰۰", "۴۰۰"), ("३००", "४००")):
        text = text.replace(old, new)
    return text


def apply(source):
    source.replace(ENGINE, "    extendedBoostEnabled -> 3.0f\n", "    extendedBoostEnabled -> 4.0f\n")
    source.replace(ENGINE, "    extendedBoostEnabled -> 300\n", "    extendedBoostEnabled -> 400\n")
    source.replace(PROCESSOR, "MAX_VOLUME_BOOST_PERCENT = 300", "MAX_VOLUME_BOOST_PERCENT = 400")
    source.replace(EQUALIZER, "if (isExtendedBoostEnabled) 300 else 200", "if (isExtendedBoostEnabled) 400 else 200", count=3)
    for path, name in ((DRAWERS, "maxSliderVol"), (GRID, "maxBoost")):
        source.replace(path, "if (isExtendedBoostEnabled) 3.0f else 2.0f", "if (isExtendedBoostEnabled) 4.0f else 2.0f")
        source.replace(path, "if (isExtendedBoostEnabled) 300 else 200", "if (isExtendedBoostEnabled) 400 else 200")
    source.replace(PREFS, "getBoolean(KEY_EXTENDED_VOLUME_BOOST, false)", "getBoolean(KEY_EXTENDED_VOLUME_BOOST, true)")
    source.replace(SEARCH, '"Extended Volume Boost (300%)"', '"Extended Volume Boost (400%)"')
    source.replace(SEARCH, "Allow boosting up to 300%", "Allow boosting up to 400%")
    source.replace(SEARCH, 'listOf("300%", "extended volume boost"', 'listOf("400%", "extended volume boost"')
    for path in source.glob("app/src/main/res/values*/strings.xml"):
        source.write(path, EXTENDED_STRING.sub(upgrade, source.read(path)))
