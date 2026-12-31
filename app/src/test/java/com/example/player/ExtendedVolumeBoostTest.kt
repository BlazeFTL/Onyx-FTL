package com.example.player

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.example.data.NocturneBackupManager
import com.example.data.NocturnePrefs
import com.example.ui.settings.searchSettingsRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

@OptIn(UnstableApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExtendedVolumeBoostTest {

    @Test
    fun `equalizer processor clamps boost percent to 300`() {
        val processor = OnyxEqualizerAudioProcessor()
        processor.volumeBoostPercent = 450
        assertEquals(300, processor.volumeBoostPercent)

        processor.updateAll(
            enabled = false,
            bandGainsDb = FloatArray(5),
            bassBoostPercent = 0,
            volumeBoostPercent = 999
        )
        assertEquals(300, processor.volumeBoostPercent)
    }

    @Test
    fun `equalizer processor soft clips loud float pcm at 300 percent boost`() {
        val processor = OnyxEqualizerAudioProcessor()
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_FLOAT)
        processor.configure(format)
        processor.flush()
        processor.volumeBoostPercent = 300

        // Feed enough frames for gain smoothing (15 ms) to ramp close to 3.0x linear gain.
        val frames = 4096
        val channels = 2
        val input = ByteBuffer.allocateDirect(frames * channels * 4).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val sample = if (i % 2 == 0) 0.95f else -0.98f
            input.putFloat(sample)
            input.putFloat(-sample)
        }
        input.flip()

        processor.queueInput(input)
        val output = processor.output
        assertEquals(frames * channels * 4, output.remaining())

        var maxAbs = 0f
        while (output.hasRemaining()) {
            val s = output.float
            assertTrue("Expected finite sample but got $s", s.isFinite())
            assertTrue("Expected soft-clipped sample within [-1, 1] but got $s", s in -1.0f..1.0f)
            val mag = abs(s)
            if (mag > maxAbs) maxAbs = mag
        }
        assertTrue("Expected loud signal to reach near full scale, got $maxAbs", maxAbs > 0.90f)
    }

    @Test
    fun `equalizer processor boosts quiet pcm16 and stays bounded on loud pcm16 at 300 percent`() {
        val processor = OnyxEqualizerAudioProcessor()
        val format = AudioProcessor.AudioFormat(48_000, 2, C.ENCODING_PCM_16BIT)
        processor.configure(format)
        processor.flush()
        processor.volumeBoostPercent = 300

        // Quiet pass: confirm measurable gain boost above original amplitude 2000.
        val frames = 4096
        val channels = 2
        val quietIn = ByteBuffer.allocateDirect(frames * channels * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val s: Short = if (i % 2 == 0) 2000 else -2000
            quietIn.putShort(s)
            quietIn.putShort(s)
        }
        quietIn.flip()

        processor.queueInput(quietIn)
        val quietOut = processor.output
        assertEquals(frames * channels * 2, quietOut.remaining())
        var lastQuietAbs = 0
        while (quietOut.hasRemaining()) {
            val sample = quietOut.short.toInt()
            assertTrue("PCM16 sample out of range: $sample", sample in -32768..32767)
            lastQuietAbs = abs(sample)
        }
        assertTrue("Expected quiet signal boosted well above 4000 (200%), got $lastQuietAbs", lastQuietAbs > 4800)

        // Loud pass: confirm no wrap-around/overflow past signed 16-bit bounds.
        val loudIn = ByteBuffer.allocateDirect(frames * channels * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until frames) {
            val s: Short = if (i % 2 == 0) 32000 else -32000
            loudIn.putShort(s)
            loudIn.putShort((-s).toShort())
        }
        loudIn.flip()

        processor.queueInput(loudIn)
        val loudOut = processor.output
        assertEquals(frames * channels * 2, loudOut.remaining())
        while (loudOut.hasRemaining()) {
            val sample = loudOut.short.toInt()
            assertTrue("PCM16 sample out of range: $sample", sample in -32768..32767)
        }
    }

    @Test
    fun `resolve max volume multiplier and percent follow boost toggles`() {
        assertEquals(1.0f, resolveMaxVolumeMultiplier(boostEnabled = false, extendedBoostEnabled = false), 0.0001f)
        assertEquals(100, resolveMaxVolumeBoostPercent(boostEnabled = false, extendedBoostEnabled = false))

        assertEquals(1.0f, resolveMaxVolumeMultiplier(boostEnabled = false, extendedBoostEnabled = true), 0.0001f)
        assertEquals(100, resolveMaxVolumeBoostPercent(boostEnabled = false, extendedBoostEnabled = true))

        assertEquals(2.0f, resolveMaxVolumeMultiplier(boostEnabled = true, extendedBoostEnabled = false), 0.0001f)
        assertEquals(200, resolveMaxVolumeBoostPercent(boostEnabled = true, extendedBoostEnabled = false))

        assertEquals(3.0f, resolveMaxVolumeMultiplier(boostEnabled = true, extendedBoostEnabled = true), 0.0001f)
        assertEquals(300, resolveMaxVolumeBoostPercent(boostEnabled = true, extendedBoostEnabled = true))
    }

    @Test
    fun `player engine clamps volume down when extended or master boost is turned off`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NocturnePrefs(context)
        prefs.getSharedPreferencesForBackup().edit().clear().commit()

        val engine = PlayerEngineManager(context, prefs, eagerInitExoPlayer = false)
        try {
            assertFalse(engine.isExtendedVolumeBoostEnabled.value)
            assertEquals(2.0f, engine.maxVolumeMultiplier(), 0.0001f)
            assertEquals(200, engine.maxVolumeBoostPercent())

            engine.toggleVolumeBoostEnabled(true)
            engine.setExtendedVolumeBoostEnabled(true)
            assertEquals(3.0f, engine.maxVolumeMultiplier(), 0.0001f)
            assertEquals(300, engine.maxVolumeBoostPercent())

            engine.setVirtualVolume(2.6f)
            assertEquals(2.6f, engine.virtualVolume.value, 0.001f)

            engine.setVirtualVolume(3.8f)
            assertEquals(3.0f, engine.virtualVolume.value, 0.001f)

            // Disabling extended boost clamps > 2.0f down to 2.0f.
            engine.setExtendedVolumeBoostEnabled(false)
            assertFalse(engine.isExtendedVolumeBoostEnabled.value)
            assertEquals(2.0f, engine.maxVolumeMultiplier(), 0.0001f)
            assertEquals(2.0f, engine.virtualVolume.value, 0.001f)

            // Disabling master boost clamps > 1.0f down to 1.0f.
            engine.toggleVolumeBoostEnabled(false)
            assertEquals(1.0f, engine.maxVolumeMultiplier(), 0.0001f)
            assertEquals(1.0f, engine.virtualVolume.value, 0.001f)
        } finally {
            engine.release()
        }
    }

    @Test
    fun `prefs defaults to false and older backup missing key resets extended boost to false`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NocturnePrefs(context)
        val sp = prefs.getSharedPreferencesForBackup()
        sp.edit().clear().commit()

        assertFalse(prefs.extendedVolumeBoostEnabled)

        prefs.extendedVolumeBoostEnabled = true
        assertTrue(prefs.extendedVolumeBoostEnabled)

        val exportedJson = JSONObject(NocturneBackupManager.exportBackup(prefs).json)
        val settingsObj = exportedJson.getJSONObject("settings")
        assertTrue(settingsObj.has(NocturnePrefs.KEY_EXTENDED_VOLUME_BOOST))

        // Simulate an older backup that predates extended_volume_boost_enabled.
        settingsObj.remove(NocturnePrefs.KEY_EXTENDED_VOLUME_BOOST)
        val parsed = NocturneBackupManager.parseAndValidateBackup(exportedJson.toString()).getOrThrow()

        NocturneBackupManager.applyBackup(prefs, parsed, includeHistory = false)
        assertFalse(prefs.extendedVolumeBoostEnabled)
    }

    @Test
    fun `settings search finds extended volume boost toggle for 300 percent query`() {
        val results = searchSettingsRegistry("300%")
        val match = results.firstOrNull { it.id == "audio_extended_volume_boost" }
        assertTrue("Expected audio_extended_volume_boost in search results for '300%'", match != null)
        assertTrue(match!!.isToggle)
    }
}
