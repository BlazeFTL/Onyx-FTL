package com.example.ui.library

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.NocturneBackupManager
import com.example.data.NocturnePrefs
import com.example.model.BottomTab
import com.example.model.NavigationBarMode
import com.example.model.NocturneGlobalSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TopOverflowMenuCustomizationTest {

    @Test
    fun `global settings defaults enable all three top menu items`() {
        val defaults = NocturneGlobalSettings()
        assertTrue(defaults.showTopMenuVault)
        assertTrue(defaults.showTopMenuLibrary)
        assertTrue(defaults.showTopMenuNetworkStream)
    }

    @Test
    fun `prefs first-run migration hides Vault from top menu only when Vault is already in dock`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NocturnePrefs(context)
        val sp = prefs.getSharedPreferencesForBackup()

        // Case 1: Default tabs (no Vault in dock), missing key -> showTopMenuVault = true
        sp.edit().clear().commit()
        val freshDefaults = prefs.globalSettings
        assertTrue(freshDefaults.showTopMenuVault)
        assertTrue(freshDefaults.showTopMenuLibrary)
        assertTrue(freshDefaults.showTopMenuNetworkStream)

        // Case 2: Vault already in dock, missing key -> showTopMenuVault = false
        sp.edit()
            .clear()
            .putString("onyx_bottom_nav_tabs_v1", "HOME,VAULT,SETTINGS")
            .commit()
        assertFalse(prefs.globalSettings.showTopMenuVault)
        assertTrue(prefs.globalSettings.showTopMenuLibrary)
        assertTrue(prefs.globalSettings.showTopMenuNetworkStream)

        // Case 3: Explicit true override persists even when Vault is in dock
        prefs.globalSettings = prefs.globalSettings.copy(
            showTopMenuVault = true,
            showTopMenuLibrary = false,
            showTopMenuNetworkStream = false
        )
        val reloaded = prefs.globalSettings
        assertTrue(reloaded.showTopMenuVault)
        assertFalse(reloaded.showTopMenuLibrary)
        assertFalse(reloaded.showTopMenuNetworkStream)
    }

    @Test
    fun `backup manager round-trips all three top menu flags and resets legacy missing keys`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = NocturnePrefs(context)
        val sp = prefs.getSharedPreferencesForBackup()
        sp.edit().clear().commit()

        prefs.globalSettings = prefs.globalSettings.copy(
            bottomNavTabs = listOf(BottomTab.HOME, BottomTab.VAULT, BottomTab.SETTINGS),
            showTopMenuVault = true,
            showTopMenuLibrary = false,
            showTopMenuNetworkStream = false
        )

        val exported = NocturneBackupManager.exportBackup(prefs)
        assertTrue(exported.json.contains(NocturnePrefs.KEY_TOP_MENU_SHOW_VAULT))
        assertTrue(exported.json.contains(NocturnePrefs.KEY_TOP_MENU_SHOW_LIBRARY))
        assertTrue(exported.json.contains(NocturnePrefs.KEY_TOP_MENU_SHOW_NETWORK_STREAM))

        val parsed = NocturneBackupManager.parseAndValidateBackup(exported.json).getOrThrow()
        sp.edit().clear().commit()
        NocturneBackupManager.applyBackup(prefs, parsed, includeHistory = false)
        assertTrue(prefs.globalSettings.showTopMenuVault)
        assertFalse(prefs.globalSettings.showTopMenuLibrary)
        assertFalse(prefs.globalSettings.showTopMenuNetworkStream)

        // Legacy backup missing all three keys restores smart defaults (Vault hidden when in dock, others true)
        val legacyJson = """
            {
              "app": "Onyx",
              "schemaVersion": 1,
              "exportedAtMs": 1700000000000,
              "settings": {
                "onyx_bottom_nav_tabs_v1": {"type": "string", "value": "HOME,VAULT,SETTINGS"}
              },
              "historyAndState": {}
            }
        """.trimIndent()
        val legacyParsed = NocturneBackupManager.parseAndValidateBackup(legacyJson).getOrThrow()
        NocturneBackupManager.applyBackup(prefs, legacyParsed, includeHistory = false)
        assertFalse(prefs.globalSettings.showTopMenuVault)
        assertTrue(prefs.globalSettings.showTopMenuLibrary)
        assertTrue(prefs.globalSettings.showTopMenuNetworkStream)
    }

    @Test
    fun `visibility logic covers FIXED and AUTO_HIDE Vault duplication and all-hidden auto-hide`() {
        val vaultTabs = listOf(BottomTab.HOME, BottomTab.VAULT, BottomTab.SETTINGS)

        for (mode in listOf(NavigationBarMode.FIXED, NavigationBarMode.AUTO_HIDE)) {
            val hiddenByDefault = resolveTopOverflowMenuVisibility(
                settings = NocturneGlobalSettings(
                    navBarMode = mode,
                    bottomNavTabs = vaultTabs,
                    showTopMenuVault = false,
                    showTopMenuLibrary = true,
                    showTopMenuNetworkStream = true
                ),
                activeBottomTabs = vaultTabs,
                isPromotedShortcutDisplayedOnHeader = false
            )
            assertFalse(hiddenByDefault.showVaultRow)
            assertTrue(hiddenByDefault.showLibraryRow)
            assertTrue(hiddenByDefault.showNetworkStreamRow)
            assertFalse(hiddenByDefault.showSettingsRow)
            assertTrue(hiddenByDefault.hasAnyItems)
            assertFalse(hiddenByDefault.showDivider)

            val explicitlyInBoth = resolveTopOverflowMenuVisibility(
                settings = NocturneGlobalSettings(
                    navBarMode = mode,
                    bottomNavTabs = vaultTabs,
                    showTopMenuVault = true,
                    showTopMenuLibrary = true,
                    showTopMenuNetworkStream = true
                ),
                activeBottomTabs = vaultTabs,
                isPromotedShortcutDisplayedOnHeader = false
            )
            assertTrue(explicitlyInBoth.showVaultRow)
            assertTrue(explicitlyInBoth.hasAnyItems)

            val allHidden = resolveTopOverflowMenuVisibility(
                settings = NocturneGlobalSettings(
                    navBarMode = mode,
                    bottomNavTabs = vaultTabs,
                    showTopMenuVault = false,
                    showTopMenuLibrary = false,
                    showTopMenuNetworkStream = false
                ),
                activeBottomTabs = vaultTabs,
                isPromotedShortcutDisplayedOnHeader = true
            )
            assertEquals(0, allHidden.otherOverflowItemCount)
            assertFalse(allHidden.hasAnyItems)
            assertFalse(allHidden.showDivider)
        }
    }

    @Test
    fun `visibility logic prevents duplicate Vault in HIDDEN mode and handles pinned Settings safely`() {
        // HIDDEN mode with VAULT already in shortcuts never renders duplicate Vault row
        val hiddenWithVault = resolveTopOverflowMenuVisibility(
            settings = NocturneGlobalSettings(
                navBarMode = NavigationBarMode.HIDDEN,
                bottomNavTabs = listOf(BottomTab.HOME, BottomTab.VAULT, BottomTab.SETTINGS),
                showTopMenuVault = true,
                showTopMenuLibrary = true,
                showTopMenuNetworkStream = false
            ),
            activeBottomTabs = listOf(BottomTab.HOME, BottomTab.VAULT, BottomTab.SETTINGS),
            isPromotedShortcutDisplayedOnHeader = false
        )
        assertEquals(listOf(BottomTab.VAULT, BottomTab.SETTINGS), hiddenWithVault.displayedShortcutTabs)
        assertFalse(hiddenWithVault.showVaultRow)
        assertTrue(hiddenWithVault.showLibraryRow)
        assertFalse(hiddenWithVault.showNetworkStreamRow)
        assertTrue(hiddenWithVault.showDivider)
        assertTrue(hiddenWithVault.hasAnyItems)

        // HIDDEN mode with only Settings active, all 3 extra toggles OFF, unpinned
        val settingsOnlyUnpinned = NocturneGlobalSettings(
            navBarMode = NavigationBarMode.HIDDEN,
            bottomNavTabs = listOf(BottomTab.HOME, BottomTab.SETTINGS),
            pinFirstShortcutToHomeTopBar = false,
            showTopMenuVault = false,
            showTopMenuLibrary = false,
            showTopMenuNetworkStream = false
        )
        val unpinnedVisibility = resolveTopOverflowMenuVisibility(
            settings = settingsOnlyUnpinned,
            activeBottomTabs = settingsOnlyUnpinned.bottomNavTabs,
            isPromotedShortcutDisplayedOnHeader = true
        )
        assertEquals(listOf(BottomTab.SETTINGS), unpinnedVisibility.displayedShortcutTabs)
        assertEquals(0, unpinnedVisibility.otherOverflowItemCount)
        assertFalse(unpinnedVisibility.showDivider)
        assertTrue(unpinnedVisibility.hasAnyItems)

        // HIDDEN mode with only Settings active, all 3 extra toggles OFF, pinned to Home top bar
        val settingsOnlyPinned = settingsOnlyUnpinned.copy(pinFirstShortcutToHomeTopBar = true)
        val homePinnedVisibility = resolveTopOverflowMenuVisibility(
            settings = settingsOnlyPinned,
            activeBottomTabs = settingsOnlyPinned.bottomNavTabs,
            isPromotedShortcutDisplayedOnHeader = true
        )
        assertTrue(homePinnedVisibility.displayedShortcutTabs.isEmpty())
        assertEquals(0, homePinnedVisibility.otherOverflowItemCount)
        assertFalse(homePinnedVisibility.showDivider)
        assertFalse(homePinnedVisibility.hasAnyItems)

        // Non-Home headers do not display the promoted shortcut, so overflow keeps Settings accessible
        val nonHomePinnedVisibility = resolveTopOverflowMenuVisibility(
            settings = settingsOnlyPinned,
            activeBottomTabs = settingsOnlyPinned.bottomNavTabs,
            isPromotedShortcutDisplayedOnHeader = false
        )
        assertEquals(listOf(BottomTab.SETTINGS), nonHomePinnedVisibility.displayedShortcutTabs)
        assertFalse(nonHomePinnedVisibility.showDivider)
        assertTrue(nonHomePinnedVisibility.hasAnyItems)
    }
}
