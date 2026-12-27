package com.example

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.AppIconStyle

/**
 * Manages immediate system-wide app icon switching across:
 * 1. Home screen / launcher `<activity-alias>` entries
 * 2. Recent Apps (`ActivityManager.TaskDescription`)
 *
 * Always enables the target alias FIRST and verifies before disabling the other 5 aliases
 * so the app can never be left without a visible launcher entry.
 */
object AppIconManager {

    private const val MAIN_ACTIVITY_TARGET_CLASS = "com.example.OnyxMainActivity"

    private fun isEffectivelyEnabled(style: AppIconStyle, state: Int): Boolean = when (state) {
        PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> style == AppIconStyle.PURE_ONYX
        else -> false
    }

    tailrec fun findActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }

    fun getCurrentlyEnabledIcon(context: Context): AppIconStyle {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val pkg = appContext.packageName
        val prefIcon = com.example.data.NocturnePrefs.getSelectedAppIconSync(appContext)
        val enabledIcons = AppIconStyle.entries.filter { style ->
            val state = runCatching {
                pm.getComponentEnabledSetting(ComponentName(pkg, style.aliasClassName))
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            isEffectivelyEnabled(style, state)
        }
        return when {
            enabledIcons.isEmpty() -> prefIcon
            prefIcon in enabledIcons -> prefIcon
            else -> enabledIcons.first()
        }
    }

    fun resolveCurrentlyAppliedIcon(context: Context): AppIconStyle = getCurrentlyEnabledIcon(context)

    /**
     * Post-update & startup launcher self-healing guard:
     * 1. Ensures the target activity (`OnyxMainActivity`) is never stuck disabled.
     * 2. Verifies exactly ONE of the 6 launcher `<activity-alias>` entries is effectively enabled
     *    (treating `COMPONENT_ENABLED_STATE_DEFAULT` as enabled ONLY for `PURE_ONYX` / `.MainActivity`).
     * 3. If 0 or >1 aliases are enabled, enables the saved preference (safely defaulting to `PURE_ONYX`)
     *    FIRST, verifies it is enabled, and only then disables the other 5 aliases.
     *
     * Returns `true` if any component state was repaired, `false` when already valid (no-op).
     */
    fun ensureValidLauncherState(context: Context): Boolean {
        return runCatching {
            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val pkg = appContext.packageName
            var repaired = false

            // 1. Guarantee targetActivity (.OnyxMainActivity) is never disabled.
            val targetActivityComponent = ComponentName(pkg, MAIN_ACTIVITY_TARGET_CLASS)
            val targetActivityState = runCatching {
                pm.getComponentEnabledSetting(targetActivityComponent)
            }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
            if (targetActivityState != PackageManager.COMPONENT_ENABLED_STATE_DEFAULT &&
                targetActivityState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            ) {
                runCatching {
                    pm.setComponentEnabledSetting(
                        targetActivityComponent,
                        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT,
                        PackageManager.DONT_KILL_APP
                    )
                    repaired = true
                }
            }

            // 2. Inspect all 6 launcher aliases using manifest default-enabled semantics.
            val enabledStyles = AppIconStyle.entries.filter { style ->
                val state = runCatching {
                    pm.getComponentEnabledSetting(ComponentName(pkg, style.aliasClassName))
                }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                isEffectivelyEnabled(style, state)
            }
            if (enabledStyles.size == 1) {
                return@runCatching repaired
            }

            // 3. Repair: 0 enabled or >1 enabled -> lock onto saved preference (default PURE_ONYX).
            val targetStyle = com.example.data.NocturnePrefs.getSelectedAppIconSync(appContext)
            val targetComponent = ComponentName(pkg, targetStyle.aliasClassName)
            val enableAttempt = runCatching {
                pm.setComponentEnabledSetting(
                    targetComponent,
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
            if (enableAttempt.isFailure) {
                return@runCatching repaired
            }
            val verifiedEnabled = runCatching {
                pm.getComponentEnabledSetting(targetComponent) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }.getOrDefault(false)
            if (!verifiedEnabled) {
                return@runCatching repaired
            }
            repaired = true

            AppIconStyle.entries.forEach { style ->
                if (style != targetStyle) {
                    val component = ComponentName(pkg, style.aliasClassName)
                    val state = runCatching {
                        pm.getComponentEnabledSetting(component)
                    }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                    if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                        runCatching {
                            pm.setComponentEnabledSetting(
                                component,
                                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                                PackageManager.DONT_KILL_APP
                            )
                        }
                    }
                }
            }
            repaired
        }.getOrDefault(false)
    }

    fun applyIconImmediately(
        context: Context,
        desired: AppIconStyle,
        finishTaskAfterSwap: Boolean = true
    ): Boolean {
        val appContext = context.applicationContext
        val activity = findActivity(context)
        val pm = appContext.packageManager
        val pkg = appContext.packageName

        // 1. Persist synchronously before touching components or task state
        com.example.data.NocturnePrefs.setSelectedAppIconSync(appContext, desired)

        // 2. Immediately refresh Recent Apps TaskDescription
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            updateTaskDescription(activity, desired)
        }

        // 3. Enable target alias FIRST and verify before disabling the other 5 aliases
        val targetComponent = ComponentName(pkg, desired.aliasClassName)
        val previousTargetState = runCatching {
            pm.getComponentEnabledSetting(targetComponent)
        }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
        var anyAliasChanged = previousTargetState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED

        if (previousTargetState != PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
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
        }

        val verifiedEnabled = runCatching {
            pm.getComponentEnabledSetting(targetComponent) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }.getOrDefault(false)
        if (!verifiedEnabled) {
            return false
        }

        // Explicitly disable all other 5 aliases (repairs any stale/stray enabled alias too)
        AppIconStyle.entries.forEach { style ->
            if (style != desired) {
                val component = ComponentName(pkg, style.aliasClassName)
                val state = runCatching {
                    pm.getComponentEnabledSetting(component)
                }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) {
                    anyAliasChanged = true
                    runCatching {
                        pm.setComponentEnabledSetting(
                            component,
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                            PackageManager.DONT_KILL_APP
                        )
                    }
                }
            }
        }

        // 4. Discard the old task's cached starting-window snapshot so the next cold launch
        //    starts cleanly with zero stale-icon flash.
        if (anyAliasChanged && finishTaskAfterSwap && activity != null && !activity.isFinishing && !activity.isDestroyed) {
            runCatching {
                activity.finishAndRemoveTask()
            }
        }
        return anyAliasChanged
    }

    fun updateTaskDescription(activity: Activity, style: AppIconStyle) {
        runCatching {
            val label = activity.getString(R.string.app_name).ifBlank { "Onyx" }
            val primaryColor = style.splashBgArgb
            val fullRes = style.fullPreviewDrawableRes

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val iconRes = fullRes ?: R.mipmap.ic_launcher_pure_onyx
                val desc = ActivityManager.TaskDescription.Builder()
                    .setLabel(label)
                    .setIcon(iconRes)
                    .setPrimaryColor(primaryColor)
                    .build()
                activity.setTaskDescription(desc)
                return@runCatching
            }

            val iconBitmap = decodeIconBitmap(activity, style, sizePx = 192) ?: return@runCatching
            @Suppress("DEPRECATION")
            activity.setTaskDescription(
                ActivityManager.TaskDescription(label, iconBitmap, primaryColor)
            )
        }
    }

    private fun decodeIconBitmap(context: Context, style: AppIconStyle, sizePx: Int): Bitmap? {
        return runCatching {
            val fullRes = style.fullPreviewDrawableRes
            if (fullRes != null) {
                val opts = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val raw = BitmapFactory.decodeResource(context.resources, fullRes, opts)
                    ?: return@runCatching null
                if (raw.width == sizePx && raw.height == sizePx) raw
                else Bitmap.createScaledBitmap(raw, sizePx, sizePx, true).also {
                    if (it !== raw) raw.recycle()
                }
            } else {
                val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                ContextCompat.getDrawable(context, style.backgroundDrawableRes)?.apply {
                    setBounds(0, 0, sizePx, sizePx)
                    draw(canvas)
                }
                ContextCompat.getDrawable(context, style.foregroundDrawableRes)?.apply {
                    setBounds(0, 0, sizePx, sizePx)
                    draw(canvas)
                }
                bitmap
            }
        }.getOrNull()
    }
}
