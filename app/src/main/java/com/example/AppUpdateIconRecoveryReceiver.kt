package com.example

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * Post-update self-healing receiver invoked by Android on `MY_PACKAGE_REPLACED`.
 * Guarantees `OnyxMainActivity` stays enabled and exactly one launcher `<activity-alias>`
 * (defaulting safely to `.MainActivity` / `PURE_ONYX`) is active after any app update.
 */
class AppUpdateIconRecoveryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        runCatching {
            AppIconManager.ensureValidLauncherState(context.applicationContext)
        }
    }
}
