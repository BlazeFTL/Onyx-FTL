package com.example.notice

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.NocturnePrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class HomepageNoticeManagerTest {

    @Test
    fun `parseManifestJson parses all four sizes and unknown size falls back to STANDARD`() {
        val cases = listOf(
            "COMPACT" to HomepageNoticeSize.COMPACT,
            "STANDARD" to HomepageNoticeSize.STANDARD,
            "EXPANDED" to HomepageNoticeSize.EXPANDED,
            "DIALOG" to HomepageNoticeSize.DIALOG,
            "UNKNOWN_SIZE" to HomepageNoticeSize.STANDARD,
            "" to HomepageNoticeSize.STANDARD
        )
        cases.forEach { (rawSize, expected) ->
            val json = """
                {
                  "active": true,
                  "id": "size_test_$rawSize",
                  "size": "$rawSize",
                  "title": "Hello"
                }
            """.trimIndent()
            val parsed = HomepageNoticeManager.parseManifestJson(json)
            assertNotNull("Expected valid manifest for size=$rawSize", parsed)
            assertEquals(expected, parsed!!.size)
        }
    }

    @Test
    fun `parseManifestJson handles icon fallbacks and maxHeightFraction clamping`() {
        val iconCases = listOf(
            "HEART" to HomepageNoticeIcon.HEART,
            "sparkles" to HomepageNoticeIcon.SPARKLES,
            "MEGAPHONE" to HomepageNoticeIcon.MEGAPHONE,
            "INFO" to HomepageNoticeIcon.INFO,
            "GIFT" to HomepageNoticeIcon.GIFT,
            "NONE" to HomepageNoticeIcon.NONE,
            "ROCKET_UNKNOWN" to HomepageNoticeIcon.NONE
        )
        iconCases.forEach { (rawIcon, expected) ->
            val json = """
                {"active": true, "id": "icon_$rawIcon", "icon": "$rawIcon", "title": "Icon"}
            """.trimIndent()
            assertEquals(expected, HomepageNoticeManager.parseManifestJson(json)?.icon)
        }

        val low = HomepageNoticeManager.parseManifestJson(
            """{"active":true,"id":"h1","maxHeightFraction":0.10,"title":"Low"}"""
        )!!
        assertEquals(0.25f, low.maxHeightFraction, 0.001f)

        val high = HomepageNoticeManager.parseManifestJson(
            """{"active":true,"id":"h2","maxHeightFraction":0.95,"title":"High"}"""
        )!!
        assertEquals(0.88f, high.maxHeightFraction, 0.001f)

        val defaultZero = HomepageNoticeManager.parseManifestJson(
            """{"active":true,"id":"h3","title":"Default"}"""
        )!!
        assertEquals(0f, defaultZero.maxHeightFraction, 0.001f)
    }

    @Test
    fun `parseManifestJson rejects non-https URLs, invalid buttons, inactive notices, and malformed JSON`() {
        assertNull(HomepageNoticeManager.parseManifestJson("{not valid json"))
        assertNull(HomepageNoticeManager.parseManifestJson(""))
        assertNull(
            HomepageNoticeManager.parseManifestJson("""{"active":false,"id":"n1","title":"Off"}""")
        )
        assertNull(
            HomepageNoticeManager.parseManifestJson("""{"active":true,"id":"   ","title":"No ID"}""")
        )
        assertNull(
            HomepageNoticeManager.parseManifestJson("""{"active":true,"id":"n2","title":"","body":""}""")
        )

        val badUrlsJson = """
            {
              "active": true,
              "id": "url_test",
              "title": "Security test",
              "primaryButton": {"label": "Insecure", "action": "OPEN_URL", "url": "http://example.com"},
              "secondaryButton": {"label": "Evil", "action": "OPEN_URL", "url": "javascript:alert(1)"}
            }
        """.trimIndent()
        val parsedBad = HomepageNoticeManager.parseManifestJson(badUrlsJson)!!
        assertNull(parsedBad.primaryButton)
        assertNull(parsedBad.secondaryButton)

        val goodButtonsJson = """
            {
              "active": true,
              "id": "good_btns",
              "title": "Good Buttons",
              "body": "Body text",
              "bullets": ["First", "  ", "Second"],
              "primaryButton": {"label": "Open", "action": "OPEN_URL", "url": "https://github.com/groversam1211-ux/Onyx"},
              "secondaryButton": {"label": "Copy", "action": "COPY_TEXT", "copyValue": "onyx@example.com"}
            }
        """.trimIndent()
        val parsedGood = HomepageNoticeManager.parseManifestJson(goodButtonsJson)!!
        assertEquals(listOf("First", "Second"), parsedGood.bullets)
        assertEquals("https://github.com/groversam1211-ux/Onyx", parsedGood.primaryButton?.url)
        assertEquals(HomepageNoticeActionType.COPY_TEXT, parsedGood.secondaryButton?.action)
        assertEquals("onyx@example.com", parsedGood.secondaryButton?.copyValue)
    }

    @Test
    fun `isNoticeEligible gates dismissed IDs, version range, minDaysInstalled, and expiresAt`() {
        val nowMs = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            set(2026, Calendar.JUNE, 15, 12, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val tenDaysAgoMs = nowMs - (10L * 86_400_000L)
        val twoDaysAgoMs = nowMs - (2L * 86_400_000L)

        val base = HomepageNoticeManifest(
            active = true,
            id = "notice_v1",
            size = HomepageNoticeSize.STANDARD,
            maxHeightFraction = 0f,
            icon = HomepageNoticeIcon.INFO,
            badge = "NOTICE",
            title = "Hello",
            body = "Details",
            bullets = emptyList(),
            footerNote = "",
            primaryButton = null,
            secondaryButton = null,
            ignoreLabel = "Dismiss",
            minVersionCode = 50,
            maxVersionCode = 100,
            minDaysInstalled = 5,
            expiresAt = "2026-06-15"
        )

        // Eligible within version range, install age, and on expiry day UTC
        assertTrue(
            HomepageNoticeManager.isNoticeEligible(base, 75, tenDaysAgoMs, emptySet(), nowMs)
        )
        // Dismissed ID blocked; brand-new ID allowed immediately
        assertFalse(
            HomepageNoticeManager.isNoticeEligible(base, 75, tenDaysAgoMs, setOf("notice_v1"), nowMs)
        )
        assertTrue(
            HomepageNoticeManager.isNoticeEligible(
                base.copy(id = "notice_v2"),
                75,
                tenDaysAgoMs,
                setOf("notice_v1"),
                nowMs
            )
        )
        // Version bounds
        assertFalse(HomepageNoticeManager.isNoticeEligible(base, 49, tenDaysAgoMs, emptySet(), nowMs))
        assertFalse(HomepageNoticeManager.isNoticeEligible(base, 101, tenDaysAgoMs, emptySet(), nowMs))
        // Min days installed
        assertFalse(HomepageNoticeManager.isNoticeEligible(base, 75, twoDaysAgoMs, emptySet(), nowMs))
        // Expired yesterday
        assertFalse(
            HomepageNoticeManager.isNoticeEligible(
                base.copy(expiresAt = "2026-06-14"),
                75,
                tenDaysAgoMs,
                emptySet(),
                nowMs
            )
        )
        // Malformed expiry ignored safely
        assertTrue(
            HomepageNoticeManager.isNoticeEligible(
                base.copy(expiresAt = "not-a-date"),
                75,
                tenDaysAgoMs,
                emptySet(),
                nowMs
            )
        )
    }

    @Test
    fun `NocturnePrefs isolates dismissedHomepageNoticeIds from update ignoredNoticeIds and bounds to 60`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NocturnePrefs(context)
        prefs.getSharedPreferencesForBackup().edit().clear().commit()

        prefs.addIgnoredNoticeId("update_notice_99")
        prefs.addDismissedHomepageNoticeId("home_notice_1")

        assertEquals(setOf("update_notice_99"), prefs.ignoredNoticeIds)
        assertEquals(setOf("home_notice_1"), prefs.dismissedHomepageNoticeIds)

        for (i in 2..75) {
            prefs.addDismissedHomepageNoticeId("home_notice_$i")
        }
        assertEquals(60, prefs.dismissedHomepageNoticeIds.size)
        assertTrue(prefs.dismissedHomepageNoticeIds.contains("home_notice_75"))

        prefs.homepageNoticeEtag = "\"abc-123\""
        prefs.homepageNoticeCachedJson = """{"active":true,"id":"cached","title":"Hi"}"""
        assertEquals("\"abc-123\"", prefs.homepageNoticeEtag)
        assertTrue(prefs.homepageNoticeCachedJson.contains("\"cached\""))
    }
}
