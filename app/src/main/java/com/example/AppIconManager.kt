package com.example

import android.app.Activity
import android.app.ActivityManager
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.model.AppIconStyle

/**
 * Manages immediate system-wide app icon switching across:
 * 1. Home screen / launcher direct `OnyxMainActivity` subclass `<activity>` entries
 * 2. Android 12+ `SplashScreen.setSplashScreenTheme(...)`
 * 3. Recent Apps (`ActivityManager.TaskDescription`)
 *
 * Always enables the target subclass FIRST and verifies before disabling the other 5 subclasses
 * so the app can never be left without a visible launcher entry.
 */
object AppIconManager {

    fun createMainActivityIntent(context: Context): Intent {
        val activeClassName = getCurrentlyEnabledIcon(context).aliasClassName
        return Intent().setComponent(ComponentName(context.packageName, activeClassName))
    }

    fun syncSystemSplashTheme(activity: Activity, style: AppIconStyle) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                activity.splashScreen.setSplashScreenTheme(style.launchThemeRes)
            }
        }
    }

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
     * 1. Verifies exactly ONE of the 6 launcher `<activity>` subclasses is effectively enabled
     *    (treating `COMPONENT_ENABLED_STATE_DEFAULT` as enabled ONLY for `PURE_ONYX` / `.MainActivity`).
     * 2. If 0 or >1 subclasses are enabled, enables the saved preference (safely defaulting to `PURE_ONYX`)
     *    FIRST, verifies it is enabled, and only then disables the other 5 subclasses with `DONT_KILL_APP`.
     *
     * Returns `true` if any component state was repaired, `false` when already valid (no-op).
     */
    fun ensureValidLauncherState(context: Context): Boolean {
        return runCatching {
            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val pkg = appContext.packageName

            // 1. Inspect all 6 launcher subclasses using manifest default-enabled semantics.
            val enabledStyles = AppIconStyle.entries.filter { style ->
                val state = runCatching {
                    pm.getComponentEnabledSetting(ComponentName(pkg, style.aliasClassName))
                }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                isEffectivelyEnabled(style, state)
            }
            if (enabledStyles.size == 1) {
                return@runCatching false
            }

            // 2. Repair: 0 enabled or >1 enabled -> lock onto saved preference (default PURE_ONYX).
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
                return@runCatching false
            }
            val verifiedEnabled = runCatching {
                pm.getComponentEnabledSetting(targetComponent) ==
                    PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            }.getOrDefault(false)
            if (!verifiedEnabled) {
                return@runCatching false
            }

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
            true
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

        // 2. Immediately sync Android 12+ system splash theme and Recent Apps TaskDescription
        if (activity != null && !activity.isFinishing && !activity.isDestroyed) {
            syncSystemSplashTheme(activity, desired)
            updateTaskDescription(activity, desired)
        }

        // 3. Enable target subclass FIRST and verify before disabling the other 5 subclasses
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

        // 4. Collect the other 5 subclass components that are not already DISABLED.
        val otherComponentsToDisable = AppIconStyle.entries
            .filter { it != desired }
            .mapNotNull { style ->
                val component = ComponentName(pkg, style.aliasClassName)
                val state = runCatching {
                    pm.getComponentEnabledSetting(component)
                }.getOrDefault(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT)
                if (state != PackageManager.COMPONENT_ENABLED_STATE_DISABLED) component else null
            }
        if (otherComponentsToDisable.isNotEmpty()) {
            anyAliasChanged = true
        }

        // 5. Order so the currently running activity component is disabled very last.
        val runningClassName = activity?.javaClass?.name
        val orderedToDisable = if (runningClassName != null) {
            val nonRunning = otherComponentsToDisable.filter { it.className != runningClassName }
            val running = otherComponentsToDisable.filter { it.className == runningClassName }
            nonRunning + running
        } else {
            otherComponentsToDisable
        }
        val finalToDisable = orderedToDisable.lastOrNull()
        val disableBeforeFinish = if (orderedToDisable.size > 1) orderedToDisable.dropLast(1) else emptyList()

        disableBeforeFinish.forEach { component ->
            runCatching {
                pm.setComponentEnabledSetting(
                    component,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
            }
        }

        // 6. Finish and remove the old task FIRST, then disable the final old component with flags = 0
        //    so Android terminates the stale process cleanly and broadcasts a full launcher/SystemUI update.
        if (anyAliasChanged && finishTaskAfterSwap && activity != null && !activity.isFinishing && !activity.isDestroyed) {
            runCatching {
                activity.finishAndRemoveTask()
            }
            if (finalToDisable != null) {
                runCatching {
                    pm.setComponentEnabledSetting(
                        finalToDisable,
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        0
                    )
                }
            }
        } else if (finalToDisable != null) {
            runCatching {
                pm.setComponentEnabledSetting(
                    finalToDisable,
                    PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                    PackageManager.DONT_KILL_APP
                )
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
