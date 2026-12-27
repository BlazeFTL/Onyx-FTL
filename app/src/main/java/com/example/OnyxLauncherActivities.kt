package com.example

import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle

/**
 * Isolated lightweight trampoline base activity for launcher icon switching.
 *
 * Each concrete subclass gets its own manifest `<activity>` entry and dedicated
 * `Theme.OnyxLaunch.*` theme so Android's StartingWindow / SplashScreen cache is
 * strictly isolated per icon and can never flash a previously selected icon.
 */
abstract class BaseOnyxLauncherActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                runCatching { splashScreenView.remove() }
            }
        }
        super.onCreate(savedInstanceState)

        val forwardIntent = Intent(this, OnyxMainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            intent?.extras?.let { putExtras(it) }
        }
        startActivity(forwardIntent)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            overrideActivityTransition(OVERRIDE_TRANSITION_OPEN, 0, 0)
            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
        } else {
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }

        finish()
    }
}

class MainActivity : BaseOnyxLauncherActivity()

class MainActivityAliasAureole : BaseOnyxLauncherActivity()

class MainActivityAliasExpressiveMint : BaseOnyxLauncherActivity()

class MainActivityAliasExpressivePlum : BaseOnyxLauncherActivity()

class MainActivityAliasWarmCeramic : BaseOnyxLauncherActivity()

class MainActivityAliasStudioHardware : BaseOnyxLauncherActivity()
