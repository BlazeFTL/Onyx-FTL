package com.example

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import com.example.model.AppIconStyle

/**
 * Safely applies launcher `<activity-alias>` switches strictly when the app stops (`onStop()`),
 * so browsing icons in Settings never kicks the user out of the app mid-tap.
 *
 * Always enables the target alias FIRST and verifies before disabling the other 5 aliases
 * so the app can never be left without a visible launcher entry.
 */
object AppIconManager {

    fun resolveCurrentlyAppliedIcon(context: Context): AppIconStyle {
        val pm = context.packageManager
        val pkg = context.packageName
        AppIconStyle.entries.forEach { style ->
            val state = runCatching {
                pm.getComponentEnabledSetting(ComponentName(pkg, style.aliasClassName))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
                return style
            }
        }
        return AppIconStyle.PURE_ONYX
    }

    fun applyIconIfNeeded(context: Context, desired: AppIconStyle): Boolean {
        val pm = context.packageManager
        val pkg = context.packageName
        val applied = resolveCurrentlyAppliedIcon(context)
        if (applied == desired) {
            return false
        }

        val targetComponent = ComponentName(pkg, desired.aliasClassName)
        val enableResult = runCatching {
            pm.setComponentEnabledSetting(
                targetComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
        }
        if (enableResult.isFailure) {
            return false
        }

        // Verify the target alias is actually enabled before disabling any previous alias
        val verifiedEnabled = runCatching {
            pm.getComponentEnabledSetting(targetComponent) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }.getOrDefault(false)
        if (!verifiedEnabled) {
            return false
        }

        AppIconStyle.entries.forEach { style ->
            if (style != desired) {
                runCatching {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, style.aliasClassName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        }
        return true
    }
}
