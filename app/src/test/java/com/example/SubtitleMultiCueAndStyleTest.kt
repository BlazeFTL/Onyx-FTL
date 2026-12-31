package com.example

import androidx.media3.common.text.Cue
import com.example.model.OnyxSubtitleStyle
import com.example.model.SubtitleBorderStyle
import com.example.model.SubtitleCustomization
import com.example.player.OnyxAssSupport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleMultiCueAndStyleTest {

    @Test
    fun simultaneousTopAndBottomCuesStaySeparated() {
        val topCue = Cue.Builder()
            .setText("{\\an8\\fs14}Translation Note: Kyoto Station")
            .setLine(0.05f, Cue.LINE_TYPE_FRACTION)
            .setLineAnchor(Cue.ANCHOR_TYPE_START)
            .build()
        val bottomCue = Cue.Builder()
            .setText("We should catch the last train.")
            .setLine(0.95f, Cue.LINE_TYPE_FRACTION)
            .setLineAnchor(Cue.ANCHOR_TYPE_END)
            .build()

        val grouped = OnyxAssSupport.groupFallbackSubtitleCues(listOf(topCue, bottomCue))

        assertEquals("Translation Note: Kyoto Station", grouped.topMarkup)
        assertNull(grouped.middleMarkup)
        assertEquals("We should catch the last train.", grouped.bottomMarkup)
    }

    @Test
    fun inlineAssAlignmentTagRoutesUnsetLineCuesWithoutCollapsingBottomToCenter() {
        val topCue = Cue.Builder()
            .setText("{\\an8\\c&H0000FF&}Signboard Text")
            .build()
        val bottomCue = Cue.Builder()
            .setText("{\\fs10}Regular dialogue line")
            .build()

        val grouped = OnyxAssSupport.groupFallbackSubtitleCues(listOf(topCue, bottomCue))

        assertEquals("Signboard Text", grouped.topMarkup)
        assertNull(grouped.middleMarkup)
        assertEquals("Regular dialogue line", grouped.bottomMarkup)
    }

    @Test
    fun soloBottomDialogueRemainsBottomAnchored() {
        val dialogueCue = Cue.Builder()
            .setText("Wait for me!")
            .build()

        val grouped = OnyxAssSupport.groupFallbackSubtitleCues(listOf(dialogueCue))

        assertNull(grouped.topMarkup)
        assertNull(grouped.middleMarkup)
        assertEquals("Wait for me!", grouped.bottomMarkup)
    }

    @Test
    fun explicitMiddleCueRoutesOnlyToMiddleRegion() {
        val midCue = Cue.Builder()
            .setText("{\\an5}Chapter Two")
            .setLine(0.50f, Cue.LINE_TYPE_FRACTION)
            .setLineAnchor(Cue.ANCHOR_TYPE_MIDDLE)
            .build()
        val bottomCue = Cue.Builder()
            .setText("Let's begin.")
            .setLine(0.95f, Cue.LINE_TYPE_FRACTION)
            .setLineAnchor(Cue.ANCHOR_TYPE_END)
            .build()

        val grouped = OnyxAssSupport.groupFallbackSubtitleCues(listOf(midCue, bottomCue))

        assertNull(grouped.topMarkup)
        assertEquals("Chapter Two", grouped.middleMarkup)
        assertEquals("Let's begin.", grouped.bottomMarkup)
    }

    @Test
    fun inlineFontSizeAndColorTagsAreStrippedWhileSafeEmphasisSurvives() {
        val styledAssCue = Cue.Builder()
            .setText("{\\fs12\\c&H00FFFF&}<i>Important</i> <font color=\"#ff0000\">dialogue</font>")
            .setLine(0.92f, Cue.LINE_TYPE_FRACTION)
            .setLineAnchor(Cue.ANCHOR_TYPE_END)
            .build()

        val grouped = OnyxAssSupport.groupFallbackSubtitleCues(listOf(styledAssCue))

        assertEquals("<i>Important</i> dialogue", grouped.bottomMarkup)
    }

    @Test
    fun lineNumberTopCueDoesNotCollapseBottomDialogue() {
        val topLineCue = Cue.Builder()
            .setText("Top Caption")
            .setLine(0f, Cue.LINE_TYPE_NUMBER)
            .build()
        val bottomLineCue = Cue.Builder()
            .setText("Bottom Dialogue")
            .setLine(-1f, Cue.LINE_TYPE_NUMBER)
            .build()

        val grouped = OnyxAssSupport.groupFallbackSubtitleCues(listOf(topLineCue, bottomLineCue))

        assertEquals("Top Caption", grouped.topMarkup)
        assertNull(grouped.middleMarkup)
        assertEquals("Bottom Dialogue", grouped.bottomMarkup)
    }

    @Test
    fun duplicateSimultaneousCuesAreDeduplicatedPerRegion() {
        val cueA = Cue.Builder()
            .setText("Hello")
            .setLine(0.95f, Cue.LINE_TYPE_FRACTION)
            .build()
        val cueB = Cue.Builder()
            .setText("Hello")
            .setLine(0.95f, Cue.LINE_TYPE_FRACTION)
            .build()

        val grouped = OnyxAssSupport.groupFallbackSubtitleCues(listOf(cueA, cueB))

        assertEquals("Hello", grouped.bottomMarkup)
    }

    @Test
    fun libassBypassedWhenUserConfiguresBackgroundBoxOrGlassPillOrDisablesNativeAss() {
        val defaultAss = SubtitleCustomization(
            nativeAssStylingEnabled = true,
            backgroundOpacity = 0f,
            borderStyle = SubtitleBorderStyle.CRISP_OUTLINE,
            style = OnyxSubtitleStyle.ONYX_PILL
        )
        assertTrue(OnyxAssSupport.shouldUseLibassForTrack(true, defaultAss))

        val withBackgroundBox = defaultAss.copy(backgroundOpacity = 0.55f)
        assertFalse(OnyxAssSupport.shouldUseLibassForTrack(true, withBackgroundBox))

        val withGlassPillBorder = defaultAss.copy(borderStyle = SubtitleBorderStyle.GLASS_PILL)
        assertFalse(OnyxAssSupport.shouldUseLibassForTrack(true, withGlassPillBorder))

        assertFalse(OnyxAssSupport.shouldUseLibassForTrack(false, defaultAss))
    }

    @Test
    fun libassStaysEnabledForZeroOpacityAndNonGlassBorder() {
        val pureFloating = SubtitleCustomization(
            nativeAssStylingEnabled = true,
            backgroundOpacity = 0.01f,
            borderStyle = SubtitleBorderStyle.DROP_SHADOW,
            style = OnyxSubtitleStyle.PURE_FLOATING,
            fontSizeSp = 24f
        )
        assertTrue(OnyxAssSupport.shouldUseLibassForTrack(true, pureFloating))
    }
}
