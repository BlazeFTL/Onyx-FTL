ENGINE = "app/src/main/java/com/example/player/PlayerEngineManager.kt"


def apply(source):
    source.replace(
        ENGINE,
        "            return DefaultAudioSink.Builder(context)\n"
        "                .setEnableFloatOutput(enableFloatOutput)\n",
        "            val fold = OnyxStereoFoldProcessor {\n"
        "                prefs.volumeBoostEnabled &&\n"
        "                    prefs.globalSettings.audioOutputChannelMode == AudioOutputChannelMode.AUTO &&\n"
        "                    !hasSurroundOutput(context)\n"
        "            }\n"
        "            val sink = DefaultAudioSink.Builder(context)\n"
        "                .setEnableFloatOutput(enableFloatOutput)\n",
    )
    source.replace(
        ENGINE,
        "                .setAudioProcessors(arrayOf(processor, equalizerProcessor))\n"
        "                .build()\n",
        "                .setAudioProcessors(arrayOf(fold, processor, equalizerProcessor))\n"
        "                .build()\n"
        "            return OnyxPcmAudioSink(sink)\n",
    )
    source.after(
        ENGINE,
        "        return MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->\n",
        "            if (mimeType == MimeTypes.AUDIO_AC3 ||\n"
        "                mimeType == MimeTypes.AUDIO_E_AC3 ||\n"
        "                mimeType == MimeTypes.AUDIO_E_AC3_JOC\n"
        "            ) {\n"
        "                return@MediaCodecSelector emptyList()\n"
        "            }\n",
    )
