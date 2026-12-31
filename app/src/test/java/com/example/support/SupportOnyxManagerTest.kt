package com.example.support

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SupportOnyxManagerTest {

    @Test
    fun defaultsMatchBundledUpiAndEmptyOptionalUrls() {
        val config = SupportOnyxConfig()
        assertEquals(DEFAULT_SUPPORT_UPI_ID, config.upiId)
        assertEquals(DEFAULT_SUPPORT_VERIFIED_BANK_NAME, config.verifiedBankName)
        assertEquals("", config.qrImageUrl)
        assertEquals("", config.kofiUrl)
    }

    @Test
    fun parseValidConfigWithKofiAndQrImageUrl() {
        val raw = """
            {
              "upiId": "newcreator@upi",
              "verifiedBankName": "Sameer G",
              "qrImageUrl": "https://raw.githubusercontent.com/groversam1211-ux/Onyx/main/notices/qr.png",
              "kofiUrl": "https://ko-fi.com/onyxplayer"
            }
        """.trimIndent()

        val parsed = SupportOnyxManager.parseSupportConfigJson(raw)
        assertNotNull(parsed)
        assertEquals("newcreator@upi", parsed!!.upiId)
        assertEquals("Sameer G", parsed.verifiedBankName)
        assertEquals(
            "https://raw.githubusercontent.com/groversam1211-ux/Onyx/main/notices/qr.png",
            parsed.qrImageUrl
        )
        assertEquals("https://ko-fi.com/onyxplayer", parsed.kofiUrl)
    }

    @Test
    fun parseRejectsNonHttpsUrlsAndPreservesValidUpi() {
        val raw = """
            {
              "upiId": "onyxplayer@ubi",
              "verifiedBankName": "Sameer",
              "qrImageUrl": "http://example.com/qr.png",
              "kofiUrl": "javascript:alert(1)"
            }
        """.trimIndent()

        val parsed = SupportOnyxManager.parseSupportConfigJson(raw)
        assertNotNull(parsed)
        assertEquals("onyxplayer@ubi", parsed!!.upiId)
        assertEquals("", parsed.qrImageUrl)
        assertEquals("", parsed.kofiUrl)
    }

    @Test
    fun parseMalformedJsonReturnsNullAndCacheFallsBackToDefaults() {
        assertNull(SupportOnyxManager.parseSupportConfigJson("{not valid json"))
        assertNull(SupportOnyxManager.parseSupportConfigJson(""))

        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("onyx_support_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("onyx_support_config_json_v1", "{broken").commit()

        val loaded = SupportOnyxManager.loadCachedConfig(context)
        assertEquals(DEFAULT_SUPPORT_UPI_ID, loaded.upiId)
        assertEquals(DEFAULT_SUPPORT_VERIFIED_BANK_NAME, loaded.verifiedBankName)
    }

    @Test
    fun remoteQrSyncSafeguardPreventsStaleBundledQrMismatch() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val defaultConfig = SupportOnyxConfig()
        assertEquals(
            SupportQrSource.BUNDLED_DRAWABLE,
            SupportOnyxManager.resolveSupportQrSource(defaultConfig, cachedRemoteQrFile = null)
        )

        // Different UPI ID with no remote QR URL -> MUST hide bundled QR
        val changedUpiNoQr = SupportOnyxConfig(upiId = "otherhandle@upi", qrImageUrl = "")
        assertEquals(
            SupportQrSource.HIDDEN,
            SupportOnyxManager.resolveSupportQrSource(changedUpiNoQr, cachedRemoteQrFile = null)
        )

        // Remote QR URL configured but file missing -> MUST hide QR until cached
        val remoteQrNotCached = SupportOnyxConfig(
            upiId = "otherhandle@upi",
            qrImageUrl = "https://example.com/new_qr.png"
        )
        assertEquals(
            SupportQrSource.HIDDEN,
            SupportOnyxManager.resolveSupportQrSource(remoteQrNotCached, cachedRemoteQrFile = null)
        )

        // Remote QR URL configured and cached non-empty file present -> use REMOTE_FILE
        val tempQr = File(context.cacheDir, "test_support_remote_qr.png")
        try {
            tempQr.writeBytes(byteArrayOf(1, 2, 3, 4))
            assertTrue(tempQr.exists())
            assertEquals(
                SupportQrSource.REMOTE_FILE,
                SupportOnyxManager.resolveSupportQrSource(remoteQrNotCached, cachedRemoteQrFile = tempQr)
            )
        } finally {
            tempQr.delete()
        }
    }

    @Test
    fun cachedRemoteQrFileRequiresMatchingUrlAndExistingFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = context.getSharedPreferences("onyx_support_prefs", Context.MODE_PRIVATE)
        val qrFile = File(context.filesDir, "support_remote_qr.png")
        val targetUrl = "https://raw.githubusercontent.com/groversam1211-ux/Onyx/main/notices/qr_v2.png"

        try {
            qrFile.writeBytes(byteArrayOf(10, 20, 30))
            prefs.edit().putString("onyx_support_remote_qr_url_v1", targetUrl).commit()

            val matchingConfig = SupportOnyxConfig(upiId = "other@upi", qrImageUrl = targetUrl)
            assertNotNull(SupportOnyxManager.getCachedRemoteQrFile(context, matchingConfig))

            val differentUrlConfig = SupportOnyxConfig(
                upiId = "other@upi",
                qrImageUrl = "https://raw.githubusercontent.com/groversam1211-ux/Onyx/main/notices/qr_v3.png"
            )
            assertNull(SupportOnyxManager.getCachedRemoteQrFile(context, differentUrlConfig))
        } finally {
            qrFile.delete()
            prefs.edit().clear().commit()
        }
    }

    @Test
    fun parseRespectsExplicitEmptyUpiIdForKofiOnlyMode() {
        val raw = """
            {
              "upiId": "",
              "verifiedBankName": "",
              "kofiUrl": "https://ko-fi.com/onyxplayer"
            }
        """.trimIndent()
        val parsed = SupportOnyxManager.parseSupportConfigJson(raw)
        assertNotNull(parsed)
        assertEquals("", parsed!!.upiId)
        assertEquals("", parsed.verifiedBankName)
        assertEquals("https://ko-fi.com/onyxplayer", parsed.kofiUrl)
    }
}
