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


def loudness(source):
    source.after(
        PROCESSOR,
        "    private var currentLinearGain: Float = 1f\n",
        "    private var limiterGain: Float = 1f\n"
        "    private var limiterReleaseStep: Float = 0f\n",
    )
    source.replace(
        PROCESSOR,
        "        currentLinearGain = 1f\n        wasProcessingActive = false\n",
        "        currentLinearGain = 1f\n"
        "        limiterGain = 1f\n"
        "        limiterReleaseStep = (1.0 - exp(-1.0 / (LIMITER_RELEASE_SEC * fs))).toFloat()\n"
        "        wasProcessingActive = false\n",
    )
    source.replace(
        PROCESSOR,
        "        currentLinearGain = 1f\n    }\n",
        "        currentLinearGain = 1f\n        limiterGain = 1f\n    }\n",
    )
    source.replace(
        PROCESSOR,
        "        val targetLinearGain = volBoostPercent.coerceIn(100, MAX_VOLUME_BOOST_PERCENT) / 100f\n",
        "        val boostRatio = volBoostPercent.coerceIn(100, MAX_VOLUME_BOOST_PERCENT) / 100f\n"
        "        val targetLinearGain = boostRatio * sqrt(boostRatio)\n"
        "        val limiterActive = boostRatio > 1f\n"
        "        val releaseStep = limiterReleaseStep\n"
        "        var limGain = limiterGain\n",
    )
    source.replace(
        PROCESSOR,
        "                    if (drcActive) {\n                        val absVal = abs(sample)\n",
        "                    if (drcActive || limiterActive) {\n                        val absVal = abs(sample)\n",
        count=2,
    )
    source.replace(
        PROCESSOR,
        "                val totalGain = compGain * linGain\n",
        "                var totalGain = compGain * linGain\n"
        "                if (limiterActive) {\n"
        "                    limGain += releaseStep * (1f - limGain)\n"
        "                    val peak = framePeak * totalGain * limGain\n"
        "                    if (peak > SOFT_CLIP_KNEE) limGain *= SOFT_CLIP_KNEE / peak\n"
        "                    totalGain *= limGain\n"
        "                }\n",
        count=2,
    )
    source.replace(
        PROCESSOR,
        "        currentLinearGain = linGain\n",
        "        currentLinearGain = linGain\n"
        "        limiterGain = if (limiterActive && limGain.isFinite()) limGain else 1f\n",
    )
    source.before(
        PROCESSOR,
        "        private const val SOFT_CLIP_KNEE = 0.95f\n",
        "        private const val LIMITER_RELEASE_SEC = 0.150\n",
    )


def downmix(source):
    source.after(
        ENGINE,
        "    var lastConfiguredInputChannels: Int = 0\n",
        "\n    @Volatile\n    var autoDownmix: Boolean = false\n",
    )
    source.replace(
        ENGINE,
        "        if (outputChannelMode == AudioOutputChannelMode.AUTO && stereoMode == StereoMode.STEREO) {\n",
        "        if (!autoDownmix && outputChannelMode == AudioOutputChannelMode.AUTO && stereoMode == StereoMode.STEREO) {\n",
    )
    source.replace(
        ENGINE,
        "        return channelCount > 2 && outputChannelMode != AudioOutputChannelMode.AUTO\n",
        "        return channelCount > 2 && (autoDownmix || outputChannelMode != AudioOutputChannelMode.AUTO)\n",
    )
    source.after(
        ENGINE,
        "    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager\n",
        "\n"
        "    private fun hasSurroundOutput(): Boolean =\n"
        "        audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {\n"
        "            it.type == android.media.AudioDeviceInfo.TYPE_HDMI ||\n"
        "                it.type == android.media.AudioDeviceInfo.TYPE_HDMI_ARC\n"
        "        }\n",
    )
    source.replace(
        ENGINE,
        "            val processor = MultichannelStereoDownmixProcessor().apply {\n",
        "            val surroundOutput = hasSurroundOutput()\n"
        "            val processor = MultichannelStereoDownmixProcessor().apply {\n"
        "                autoDownmix = !surroundOutput\n",
    )
    source.replace(
        ENGINE,
        "            return DefaultAudioSink.Builder(context)\n",
        "            val sink = DefaultAudioSink.Builder(context)\n",
    )
    source.replace(
        ENGINE,
        "                .setAudioProcessors(arrayOf(processor, equalizerProcessor))\n"
        "                .build()\n",
        "                .setAudioProcessors(arrayOf(processor, equalizerProcessor))\n"
        "                .build()\n"
        "            return if (surroundOutput) sink else OnyxPcmAudioSink(sink)\n",
    )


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
    loudness(source)
    downmix(source)
