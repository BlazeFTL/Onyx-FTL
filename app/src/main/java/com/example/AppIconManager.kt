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

    tailrec fun findActivity(context: Context): Activity? = when (context) {
        is Activity -> context
        is ContextWrapper -> findActivity(context.baseContext)
        else -> null
    }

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

        val applied = resolveCurrentlyAppliedIcon(appContext)
        if (applied == desired) {
            return false
        }

        // 3. Enable target alias FIRST and verify before disabling the other 5 aliases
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

        // 4. Discard the old task's cached starting-window snapshot so the next cold launch
        //    renders directly from the newly enabled <activity-alias> icon with zero flash.
        if (finishTaskAfterSwap && activity != null && !activity.isFinishing && !activity.isDestroyed) {
            runCatching {
                activity.finishAndRemoveTask()
            }
        }
        return true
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
