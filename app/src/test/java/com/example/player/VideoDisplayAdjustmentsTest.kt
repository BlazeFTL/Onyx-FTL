package com.example.player

import android.content.Context
import android.graphics.Paint
import android.graphics.RenderEffect
import android.view.TextureView
import androidx.test.core.app.ApplicationProvider
import com.example.data.NocturneBackupManager
import com.example.data.NocturnePrefs
import com.example.model.RememberStateConfig
import com.example.model.VideoDisplaySettings
import com.example.model.VideoPicturePreset
import com.example.ui.player.OnyxVideoColorPipeline
import com.example.ui.settings.searchSettingsRegistry
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class VideoDisplayAdjustmentsTest {

    private fun needsTextureEffects(settings: VideoDisplaySettings): Boolean =
        settings.hasActiveColorGrading() || settings.hasActiveGeometry()

    @Test
    fun `displayAdjustmentsAllVideos defaults to false and older backup missing key falls back to false`() {
        assertFalse(RememberStateConfig().displayAdjustmentsAllVideos)

        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NocturnePrefs(context)
        val sp = prefs.getSharedPreferencesForBackup()
        sp.edit().clear().commit()

        assertFalse(prefs.globalSettings.rememberState.displayAdjustmentsAllVideos)

        prefs.globalSettings = prefs.globalSettings.copy(
            rememberState = prefs.globalSettings.rememberState.copy(
                displayAdjustmentsAllVideos = true
            )
        )
        assertTrue(prefs.globalSettings.rememberState.displayAdjustmentsAllVideos)

        prefs.setVideoDisplayAdjustments(
            "content://media/video/a",
            VideoDisplaySettings(saturationPercent = 140f, mirrorHorizontally = true)
        )

        val exportedJson = JSONObject(NocturneBackupManager.exportBackup(prefs).json)
        val settingsObj = exportedJson.getJSONObject("settings")
        assertTrue(settingsObj.has(NocturnePrefs.KEY_REM_DISPLAY_ADJUSTMENTS_ALL_VIDEOS))

        // Simulate older backup that predates both keys.
        settingsObj.remove(NocturnePrefs.KEY_REM_DISPLAY_ADJUSTMENTS_ALL_VIDEOS)
        settingsObj.remove(NocturnePrefs.KEY_VIDEO_DISPLAY_ADJUSTMENTS)

        val parsed = NocturneBackupManager.parseAndValidateBackup(exportedJson.toString()).getOrThrow()
        NocturneBackupManager.applyBackup(prefs, parsed, includeHistory = false)

        assertFalse(prefs.globalSettings.rememberState.displayAdjustmentsAllVideos)
        assertTrue(prefs.videoDisplayAdjustmentsMap.isEmpty())
    }

    @Test
    fun `per video isolation prevents bleed from global stage2_disp keys and deletes entry on neutral reset`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NocturnePrefs(context)
        prefs.getSharedPreferencesForBackup().edit().clear().commit()

        val videoA = "content://media/video/101"
        val videoB = "content://media/video/202"

        // Seed non-neutral global stage2_disp_* values to ensure they do NOT bleed in per-video mode.
        prefs.videoDisplaySettings = VideoDisplaySettings(
            brightnessOffset = 22f,
            contrastPercent = 118f,
            saturationPercent = 145f,
            warmthTint = 35f,
            shadowLiftPercent = 20f,
            picturePreset = null,
            mirrorHorizontally = true,
            canvasRotationDeg = 180,
            showBatteryAndClock = false,
            showRemainingTimeOnTimeline = true,
            showQuickShortcutsRibbon = false
        )

        val gradedMirroredA = VideoDisplaySettings(
            saturationPercent = 155f,
            warmthTint = 40f,
            picturePreset = null,
            mirrorHorizontally = true,
            canvasRotationDeg = 90
        )
        prefs.setVideoDisplayAdjustments(videoA, gradedMirroredA)

        // Video B has no entry -> clean neutral adjustments (global UI flags preserved).
        val resolvedB = prefs.resolveDisplaySettingsForVideo(
            uriString = videoB,
            displayAdjustmentsAllVideos = false
        )
        assertEquals(0f, resolvedB.brightnessOffset, 0.001f)
        assertEquals(100f, resolvedB.contrastPercent, 0.001f)
        assertEquals(100f, resolvedB.saturationPercent, 0.001f)
        assertEquals(0f, resolvedB.warmthTint, 0.001f)
        assertEquals(0f, resolvedB.shadowLiftPercent, 0.001f)
        assertFalse(resolvedB.mirrorHorizontally)
        assertEquals(0, resolvedB.canvasRotationDeg)
        assertTrue(resolvedB.videoDisplayEnabled)
        assertFalse(resolvedB.showBatteryAndClock)
        assertTrue(resolvedB.showRemainingTimeOnTimeline)
        assertFalse(resolvedB.showQuickShortcutsRibbon)
        assertFalse(resolvedB.hasActiveColorGrading())
        assertFalse(resolvedB.hasActiveGeometry())
        assertFalse(needsTextureEffects(resolvedB))

        // Reopening Video A restores Video A's exact saved adjustments.
        val resolvedA = prefs.resolveDisplaySettingsForVideo(
            uriString = videoA,
            displayAdjustmentsAllVideos = false
        )
        assertEquals(155f, resolvedA.saturationPercent, 0.001f)
        assertEquals(40f, resolvedA.warmthTint, 0.001f)
        assertTrue(resolvedA.mirrorHorizontally)
        assertEquals(90, resolvedA.canvasRotationDeg)
        assertTrue(resolvedA.hasActiveColorGrading())
        assertTrue(resolvedA.hasActiveGeometry())
        assertTrue(needsTextureEffects(resolvedA))

        // Resetting Video A colors and disabling mirror/rotation evaluates neutral and deletes saved entry.
        val resetA = resolvedA
            .withPresetApplied(VideoPicturePreset.ORIGINAL)
            .copy(mirrorHorizontally = false, canvasRotationDeg = 0)
        assertFalse(resetA.hasActiveColorGrading())
        assertFalse(resetA.hasActiveGeometry())
        assertFalse(needsTextureEffects(resetA))

        prefs.setVideoDisplayAdjustments(videoA, resetA)
        assertNull(prefs.getVideoDisplayAdjustments(videoA))
        assertFalse(videoA in prefs.videoDisplayAdjustmentsMap)
    }

    @Test
    fun `global mode carries adjustments from video A to video B`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NocturnePrefs(context)
        prefs.getSharedPreferencesForBackup().edit().clear().commit()

        val videoA = "content://media/video/aaa"
        val videoB = "content://media/video/bbb"

        prefs.videoDisplaySettings = VideoDisplaySettings(
            brightnessOffset = -12f,
            saturationPercent = 132f,
            warmthTint = 25f,
            picturePreset = null,
            mirrorHorizontally = true,
            canvasRotationDeg = 270
        )

        val resolvedA = prefs.resolveDisplaySettingsForVideo(videoA, displayAdjustmentsAllVideos = true)
        val resolvedB = prefs.resolveDisplaySettingsForVideo(videoB, displayAdjustmentsAllVideos = true)

        assertEquals(-12f, resolvedA.brightnessOffset, 0.001f)
        assertEquals(-12f, resolvedB.brightnessOffset, 0.001f)
        assertEquals(132f, resolvedB.saturationPercent, 0.001f)
        assertEquals(25f, resolvedB.warmthTint, 0.001f)
        assertTrue(resolvedB.mirrorHorizontally)
        assertEquals(270, resolvedB.canvasRotationDeg)
    }

    @Test
    fun `pipeline clears render effect and layer paint and invalidates when returning to neutral or video disabled`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val recordedRenderEffects = mutableListOf<RenderEffect?>()
        val recordedLayerPaints = mutableListOf<Paint?>()
        var invalidateCount = 0

        val textureView = object : TextureView(context) {
            override fun setRenderEffect(renderEffect: RenderEffect?) {
                recordedRenderEffects.add(renderEffect)
                super.setRenderEffect(renderEffect)
            }

            override fun setLayerPaint(paint: Paint?) {
                recordedLayerPaints.add(paint)
                super.setLayerPaint(paint)
            }

            override fun invalidate() {
                invalidateCount++
                super.invalidate()
            }
        }

        // Apply active color grading first, then verify returning to neutral clears RenderEffect + Paint + invalidates.
        OnyxVideoColorPipeline.applyColorGrading(
            textureView,
            VideoDisplaySettings(saturationPercent = 150f, warmthTint = 30f)
        )
        assertTrue(recordedRenderEffects.isNotEmpty())
        assertTrue(recordedRenderEffects.last() != null)
        val invAfterApply = invalidateCount
        assertTrue(invAfterApply > 0)

        OnyxVideoColorPipeline.applyColorGrading(
            textureView,
            VideoDisplaySettings(saturationPercent = 100f, warmthTint = 0f)
        )
        assertNull("Expected RenderEffect cleared to null on neutral reset", recordedRenderEffects.last())
        assertNull("Expected LayerPaint cleared to null on neutral reset", recordedLayerPaints.last())
        assertTrue("Expected invalidate() called on neutral reset", invalidateCount > invAfterApply)

        // Re-apply and verify videoDisplayEnabled = false also clears effect cleanly.
        OnyxVideoColorPipeline.applyColorGrading(
            textureView,
            VideoDisplaySettings(brightnessOffset = 15f, videoDisplayEnabled = true)
        )
        assertTrue(recordedRenderEffects.last() != null)
        val invBeforeDisable = invalidateCount

        OnyxVideoColorPipeline.applyColorGrading(
            textureView,
            VideoDisplaySettings(brightnessOffset = 15f, videoDisplayEnabled = false)
        )
        assertNull("Expected RenderEffect cleared when videoDisplayEnabled = false", recordedRenderEffects.last())
        assertNull("Expected LayerPaint cleared when videoDisplayEnabled = false", recordedLayerPaints.last())
        assertTrue("Expected invalidate() called when videoDisplayEnabled = false", invalidateCount > invBeforeDisable)
    }

    @Test
    fun `settings search indexes remember_state_display_adjustments_all_videos toggle`() {
        val results = searchSettingsRegistry("Display & Color")
        val match = results.firstOrNull { it.id == "remember_state_display_adjustments_all_videos" }
        assertTrue("Expected remember_state_display_adjustments_all_videos in search results", match != null)
        assertTrue(match!!.isToggle)
    }
}
