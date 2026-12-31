package com.example.player

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.nio.ByteBuffer
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.tanh

@OptIn(UnstableApi::class)
internal class OnyxPcmAudioSink(sink: AudioSink) : ForwardingAudioSink(sink) {
    override fun supportsFormat(format: Format): Boolean =
        format.sampleMimeType == MimeTypes.AUDIO_RAW && super.supportsFormat(format)

    override fun getFormatSupport(format: Format): Int =
        if (format.sampleMimeType == MimeTypes.AUDIO_RAW) {
            super.getFormatSupport(format)
        } else {
            AudioSink.SINK_FORMAT_UNSUPPORTED
        }
}

@OptIn(UnstableApi::class)
internal class OnyxStereoFoldProcessor(private val enabled: () -> Boolean) : BaseAudioProcessor() {
    private var weights = FloatArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT ||
            inputAudioFormat.channelCount !in 3..8 ||
            !enabled()
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val channels = inputAudioFormat.channelCount
        val frameBytes = channels * 2
        val frames = inputBuffer.remaining() / frameBytes
        if (frames <= 0) {
            inputBuffer.position(inputBuffer.limit())
            return
        }
        if (weights.size != channels * 2) weights = weightsFor(channels)
        val output = replaceOutputBuffer(frames * 4)
        var index = inputBuffer.position()
        repeat(frames) {
            var left = 0f
            var right = 0f
            for (channel in 0 until channels) {
                val sample = inputBuffer.getShort(index + channel * 2).toFloat()
                left += sample * weights[channel * 2]
                right += sample * weights[channel * 2 + 1]
            }
            output.putShort(limit(left))
            output.putShort(limit(right))
            index += frameBytes
        }
        inputBuffer.position(index)
        output.flip()
    }

    private fun weightsFor(channels: Int): FloatArray {
        val frontLeft = 1f to 0f
        val frontRight = 0f to 1f
        val center = 1f to 1f
        val sideLeft = 0.7f to 0f
        val sideRight = 0f to 0.7f
        val lfe = 0.25f to 0.25f
        val backCenter = 0.5f to 0.5f
        val layout = when (channels) {
            3 -> listOf(frontLeft, frontRight, center)
            4 -> listOf(frontLeft, frontRight, sideLeft, sideRight)
            5 -> listOf(frontLeft, frontRight, center, sideLeft, sideRight)
            6 -> listOf(frontLeft, frontRight, center, lfe, sideLeft, sideRight)
            7 -> listOf(frontLeft, frontRight, center, lfe, backCenter, sideLeft, sideRight)
            else -> listOf(frontLeft, frontRight, center, lfe, sideLeft, sideRight, sideLeft, sideRight)
        }
        return FloatArray(channels * 2) { index ->
            val pair = layout[index / 2]
            if (index % 2 == 0) pair.first else pair.second
        }
    }

    private fun limit(value: Float): Short {
        val normalized = value / 32768f
        val magnitude = abs(normalized)
        val shaped = if (magnitude <= 0.8f) {
            normalized
        } else {
            sign(normalized) * (0.8f + 0.2f * tanh((magnitude - 0.8f) / 0.2f))
        }
        return (shaped * 32767f).roundToInt().toShort()
    }
}

internal fun hasSurroundOutput(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false
    val manager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return false
    return manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any {
        it.type == AudioDeviceInfo.TYPE_HDMI || it.type == AudioDeviceInfo.TYPE_HDMI_ARC
    }
}
