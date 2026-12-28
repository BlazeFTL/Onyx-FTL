package com.example

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.graphics.drawable.ColorDrawable
import android.hardware.display.DisplayManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.view.drawToBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import android.graphics.Bitmap
import com.example.data.NocturnePrefs
import com.example.data.VideoThumbnailCache
import com.example.diagnostics.OnyxCrashLogger
import com.example.locale.OnyxLocaleManager
import com.example.model.LibrarySubScreen
import com.example.player.OnyxPlayerCoordinator
import com.example.ui.NocturneViewModel
import com.example.ui.library.NocturneLibraryScreen
import com.example.ui.player.NocturnePlayerScreen
import com.example.ui.splash.CapturedSplashIconMetrics
import com.example.ui.theme.LocalOnyxThemeState
import com.example.ui.theme.MyApplicationTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File

private const val TEMP_ALLOW_VAULT_SCREENSHOTS = false

internal data class DisplayModeCandidate(
    val modeId: Int,
    val physicalWidth: Int,
    val physicalHeight: Int,
    val refreshRate: Float
)

internal data class AdaptiveDisplaySelection(
    val preferredDisplayModeId: Int,
    val preferredRefreshRate: Float,
    val detectedRefreshRateHz: Float
)

internal fun selectAdaptivePeakDisplayMode(
    currentMode: DisplayModeCandidate,
    supportedModes: List<DisplayModeCandidate>,
    isPowerSaveMode: Boolean,
    systemRefreshRateCapHz: Float? = null
): AdaptiveDisplaySelection {
    if (isPowerSaveMode) {
        return AdaptiveDisplaySelection(
            preferredDisplayModeId = 0,
            preferredRefreshRate = 0f,
            detectedRefreshRateHz = currentMode.refreshRate.coerceIn(60f, 165f)
        )
    }
    val sameResolutionModes = supportedModes.filter { mode ->
        mode.physicalWidth == currentMode.physicalWidth &&
            mode.physicalHeight == currentMode.physicalHeight
    }
    val effectiveCap = systemRefreshRateCapHz?.takeIf { it > 0f && it.isFinite() }
    val cappedModes = if (effectiveCap != null) {
        sameResolutionModes.filter { it.refreshRate <= effectiveCap + 0.5f }
    } else {
        sameResolutionModes
    }
    val bestMode = cappedModes.maxByOrNull { it.refreshRate }
        ?: sameResolutionModes.maxByOrNull { it.refreshRate }
        ?: currentMode
    return AdaptiveDisplaySelection(
        preferredDisplayModeId = bestMode.modeId,
        preferredRefreshRate = bestMode.refreshRate,
        detectedRefreshRateHz = bestMode.refreshRate.coerceIn(60f, 165f)
    )
}

internal fun resolveSystemRefreshRateCapHz(context: Context): Float? {
    val cr = context.contentResolver ?: return null
    val candidates = mutableListOf<Float>()
    runCatching {
        val peak = Settings.System.getFloat(cr, "peak_refresh_rate", 0f)
        if (peak.isFinite() && peak in 30f..300f) {
            candidates.add(peak)
        }
    }
    runCatching {
        val miuiUser = Settings.System.getInt(cr, "user_refresh_rate", 0)
        if (miuiUser in 30..300) {
            candidates.add(miuiUser.toFloat())
        }
    }
    runCatching {
        val miuiRate = Settings.System.getInt(cr, "miui_refresh_rate", 0)
        if (miuiRate in 30..300) {
            candidates.add(miuiRate.toFloat())
        }
    }
    return candidates.minOrNull()
}

internal fun isActionableExternalVideoIntent(intent: Intent?): Boolean {
    if (intent?.action != Intent.ACTION_VIEW) return false
    if (intent.data == null) return false
    val launchedFromHistory = (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) != 0
    return !launchedFromHistory
}

internal fun resolveExternalIntentMeta(context: Context, uri: Uri): Pair<String, Long> {
    var displayName: String? = null
    var sizeBytes = -1L
    try {
        if (uri.scheme.equals("content", ignoreCase = true)) {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) {
                        displayName = cursor.getString(nameIdx)?.trim()?.takeIf { it.isNotEmpty() }
                    }
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        sizeBytes = cursor.getLong(sizeIdx)
                    }
                }
            }
        } else if (uri.scheme.equals("file", ignoreCase = true)) {
            val f = uri.path?.let { File(it) }
            if (f != null) {
                displayName = f.name.takeIf { it.isNotBlank() }
                if (f.exists()) sizeBytes = f.length()
            }
        }
    } catch (_: Exception) {
    }
    if (displayName.isNullOrBlank() && uri.scheme.equals("content", ignoreCase = true)) {
        val localFile = com.example.ui.player.tryResolveReadableLocalFile(context, uri)
        if (localFile != null) {
            displayName = localFile.name.takeIf { it.isNotBlank() }
            if (sizeBytes <= 0L) sizeBytes = localFile.length()
        }
    }
    val fallbackName = runCatching {
        val seg = uri.lastPathSegment?.substringAfterLast('/')
        if (!seg.isNullOrBlank()) Uri.decode(seg).substringAfterLast('/') else null
    }.getOrNull()?.takeIf { it.isNotBlank() }
        ?: OnyxLocaleManager.getLocalizedContext(context).getString(R.string.external_video_fallback)
    return (displayName ?: fallbackName) to sizeBytes
}

open class OnyxMainActivity : ComponentActivity() {
    private val viewModel: NocturneViewModel by viewModels()
    private val _deviceRefreshRateHz = MutableStateFlow(60f)
    val deviceRefreshRateHz: StateFlow<Float> = _deviceRefreshRateHz.asStateFlow()
    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var liveOrientationState by mutableIntStateOf(Configuration.ORIENTATION_PORTRAIT)
    private var hasSystemSplashHandedOff by mutableStateOf(true)
    private var isSplashFinishedState by mutableStateOf(true)
    private var hasSplashDissolveStartedState by mutableStateOf(true)
    private var shouldRestoreActivePlayerFlag: Boolean = false
    @Volatile
    private var hasOverlayRequestedSystemSplashRemoval: Boolean = false
    private val splashFailSafeHandler = Handler(Looper.getMainLooper())
    private var pendingSystemSplashFailSafeRunnable: Runnable? = null
    private var pendingOverlayWatchdogRunnable: Runnable? = null

    private fun setWindowRotationAnimation(mode: Int) {
        if (isFinishing || isDestroyed) return
        runCatching {
            val lp = window.attributes
            if (lp.rotationAnimation != mode) {
                lp.rotationAnimation = mode
                window.attributes = lp
            }
        }
    }

    private fun getActiveDisplayCompat(): android.view.Display? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            display
        } else {
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay
        }
    }

    private fun applyAdaptivePeakRefreshRate(isPlayerOpen: Boolean = viewModel.isPlayerFullScreenOpen.value) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val activeDisplay = getActiveDisplayCompat() ?: return
        val currentMode = activeDisplay.mode ?: return
        val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
        val isPowerSave = powerManager?.isPowerSaveMode == true

        val currentCandidate = DisplayModeCandidate(
            modeId = currentMode.modeId,
            physicalWidth = currentMode.physicalWidth,
            physicalHeight = currentMode.physicalHeight,
            refreshRate = currentMode.refreshRate
        )
        val supportedCandidates = activeDisplay.supportedModes.map { mode ->
            DisplayModeCandidate(
                modeId = mode.modeId,
                physicalWidth = mode.physicalWidth,
                physicalHeight = mode.physicalHeight,
                refreshRate = mode.refreshRate
            )
        }
        val selection = selectAdaptivePeakDisplayMode(
            currentMode = currentCandidate,
            supportedModes = supportedCandidates,
            isPowerSaveMode = isPowerSave,
            systemRefreshRateCapHz = resolveSystemRefreshRateCapHz(this)
        )

        if (_deviceRefreshRateHz.value != selection.detectedRefreshRateHz) {
            _deviceRefreshRateHz.value = selection.detectedRefreshRateHz
        }
        viewModel.updateDeviceRefreshRateHz(selection.detectedRefreshRateHz)

        // Request the safe native-resolution mode selected by selectAdaptivePeakDisplayMode,
        // which strictly respects battery saver (returns 0/0f) and system refresh-rate caps
        // (peak_refresh_rate / user_refresh_rate / miui_refresh_rate) so capped devices (e.g.
        // 90Hz-capped 120Hz panels) are never forced above their system cap. Yield to OS policy
        // only while the Video Player is open so video frame-rate matching stays untouched.
        val shouldYieldToSystemPolicy = isPlayerOpen
        val targetModeId = if (shouldYieldToSystemPolicy) 0 else selection.preferredDisplayModeId
        val targetRefreshRate = if (shouldYieldToSystemPolicy) 0f else selection.preferredRefreshRate

        runCatching {
            val attrs = window.attributes
            if (
                attrs.preferredDisplayModeId != targetModeId ||
                attrs.preferredRefreshRate != targetRefreshRate
            ) {
                attrs.preferredDisplayModeId = targetModeId
                attrs.preferredRefreshRate = targetRefreshRate
                window.attributes = attrs
            }
        }
    }

    private fun cancelSystemSplashFailSafe() {
        pendingSystemSplashFailSafeRunnable?.let { splashFailSafeHandler.removeCallbacks(it) }
        pendingSystemSplashFailSafeRunnable = null
    }

    private fun cancelOverlayWatchdog() {
        pendingOverlayWatchdogRunnable?.let { splashFailSafeHandler.removeCallbacks(it) }
        pendingOverlayWatchdogRunnable = null
    }

    private fun scheduleSystemSplashFailSafeRemoval() {
        cancelSystemSplashFailSafe()
        val runnable = Runnable {
            pendingSystemSplashFailSafeRunnable = null
            removePendingSystemSplash()
        }
        pendingSystemSplashFailSafeRunnable = runnable
        splashFailSafeHandler.postDelayed(runnable, SYSTEM_SPLASH_FAILSAFE_MS)
    }

    private fun removePendingSystemSplash() {
        cancelSystemSplashFailSafe()
    }

    private fun forceDismissAllSplashOverlays() {
        cancelOverlayWatchdog()
        hasOverlayRequestedSystemSplashRemoval = true
        removePendingSystemSplash()
        hasSystemSplashHandedOff = true
        isSplashFinishedState = true
        hasSplashDissolveStartedState = true
        runCatching { viewModel.setSplashVisible(false) }
    }

    private fun clearLingeringSplashIfPlayerActive() {
        if (shouldRestoreActivePlayerFlag || viewModel.isPlayerFullScreenOpen.value) {
            forceDismissAllSplashOverlays()
        }
    }

    private fun forwardExternalVideoToPlayerActivity(
        incoming: Intent,
        finishSelfAfterForward: Boolean
    ): Boolean {
        if (!isActionableExternalVideoIntent(incoming)) return false
        val uri = incoming.data ?: return false
        val forwardIntent = Intent(this, ExternalPlayerActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            val resolvedType = incoming.type?.takeIf { it.isNotBlank() }
                ?: runCatching { contentResolver.getType(uri) }.getOrNull()
                ?: "video/*"
            setDataAndType(uri, resolvedType)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            clipData = incoming.clipData ?: android.content.ClipData.newRawUri("video", uri)
            incoming.getStringExtra("title")?.let { putExtra("title", it) }
            incoming.getStringArrayExtra("headers")?.let { putExtra("headers", it) }
            incoming.getBundleExtra("headers")?.let { putExtra("headers", it) }
        }
        startActivity(forwardIntent)
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
        if (finishSelfAfterForward) {
            finish()
        }
        return true
    }

    private fun measureVisibleSquircleBounds(
        bitmap: Bitmap,
        windowLeftPx: Int,
        windowTopPx: Int,
        iconWidthPx: Int,
        iconHeightPx: Int
    ): CapturedSplashIconMetrics {
        val bw = bitmap.width
        val bh = bitmap.height
        var minX = bw
        var maxX = -1
        var minY = bh
        var maxY = -1

        if (bw > 0 && bh > 0) {
            val pixels = IntArray(bw * bh)
            bitmap.getPixels(pixels, 0, bw, 0, 0, bw, bh)
            var y = 0
            while (y < bh) {
                val rowOffset = y * bw
                var x = 0
                while (x < bw) {
                    if (android.graphics.Color.alpha(pixels[rowOffset + x]) > 200) {
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                    }
                    x += 2
                }
                y += 2
            }
        }

        val scaleX = if (bw > 0) iconWidthPx.toFloat() / bw.toFloat() else 1f
        val scaleY = if (bh > 0) iconHeightPx.toFloat() / bh.toFloat() else 1f
        val scannedWidth = if (maxX > minX) (maxX - minX).toFloat() * scaleX else 0f
        val scannedHeight = if (maxY > minY) (maxY - minY).toFloat() * scaleY else 0f
        val scannedMin = minOf(scannedWidth, scannedHeight)

        val sqLeft: Float
        val sqTop: Float
        val sqWidth: Float
        val sqHeight: Float
        val screenSqCenterX: Float
        val screenSqCenterY: Float
        val screenSqSize: Float

        if (maxX <= minX || maxY <= minY || scannedMin < iconWidthPx * 0.40f) {
            val fallbackSize = iconWidthPx * 0.68f
            screenSqCenterX = windowLeftPx + iconWidthPx / 2f
            screenSqCenterY = windowTopPx + iconHeightPx / 2f
            sqWidth = fallbackSize
            sqHeight = fallbackSize
            sqLeft = screenSqCenterX - fallbackSize / 2f
            sqTop = screenSqCenterY - fallbackSize / 2f
            screenSqSize = fallbackSize
        } else {
            sqLeft = windowLeftPx + minX.toFloat() * scaleX
            sqTop = windowTopPx + minY.toFloat() * scaleY
            sqWidth = scannedWidth
            sqHeight = scannedHeight
            screenSqCenterX = sqLeft + sqWidth / 2f
            screenSqCenterY = sqTop + sqHeight / 2f
            screenSqSize = scannedMin
        }

        return CapturedSplashIconMetrics(
            bitmap = bitmap.asImageBitmap(),
            iconWindowLeftPx = windowLeftPx,
            iconWindowTopPx = windowTopPx,
            iconWidthPx = iconWidthPx,
            iconHeightPx = iconHeightPx,
            sqWindowLeftPx = sqLeft,
            sqWindowTopPx = sqTop,
            sqWidthPx = sqWidth,
            sqHeightPx = sqHeight,
            screenSqCenterXPx = screenSqCenterX,
            screenSqCenterYPx = screenSqCenterY,
            screenSqSizePx = screenSqSize
        )
    }

    private var activeConfigurationState by mutableStateOf<Configuration?>(null)
    private var localeRevisionState by mutableIntStateOf(0)

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(com.example.locale.OnyxLocaleManager.wrapContext(newBase))
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        liveOrientationState = newConfig.orientation
        activeConfigurationState = Configuration(newConfig)
        localeRevisionState++
    }

    private fun handleLocaleAppliedInPlace(language: com.example.locale.OnyxAppLanguage) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            val updated = com.example.locale.OnyxLocaleManager.applyLocaleToResources(this, language)
            activeConfigurationState = updated
        } else {
            val targetLocale = com.example.locale.OnyxLocaleManager.resolveTargetLocale(language)
            java.util.Locale.setDefault(targetLocale)
            val nextConfig = Configuration(resources.configuration)
            nextConfig.setLocale(targetLocale)
            nextConfig.setLayoutDirection(targetLocale)
            activeConfigurationState = nextConfig
        }
        localeRevisionState++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        OnyxCrashLogger.install(applicationContext)
        liveOrientationState = resources.configuration.orientation
        activeConfigurationState = Configuration(resources.configuration)
        com.example.locale.OnyxLocaleManager.onLocaleAppliedListener = { lang ->
            runOnUiThread {
                if (!isFinishing && !isDestroyed) {
                    handleLocaleAppliedInPlace(lang)
                }
            }
        }
        window.setBackgroundDrawable(ColorDrawable(ContextCompat.getColor(this, R.color.onyx_splash_bg)))

        // Guard against Android spawning a duplicate launcher OnyxMainActivity on top of an existing task
        // when the user switches away (e.g., to YouTube) and taps the Onyx launcher icon from Home.
        if (!isTaskRoot &&
            intent?.hasCategory(Intent.CATEGORY_LAUNCHER) == true &&
            intent?.action == Intent.ACTION_MAIN
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                splashScreen.setOnExitAnimationListener { splashScreenView ->
                    try {
                        splashScreenView.remove()
                    } catch (_: Throwable) {
                    }
                }
            }
            super.onCreate(savedInstanceState)
            finish()
            return
        }

        if (isActionableExternalVideoIntent(intent)) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                splashScreen.setOnExitAnimationListener { splashScreenView ->
                    try {
                        splashScreenView.remove()
                    } catch (_: Throwable) {
                    }
                }
            }
            super.onCreate(savedInstanceState)
            forwardExternalVideoToPlayerActivity(intent, finishSelfAfterForward = true)
            return
        }

        // Restore active player ONLY when Android preserves savedInstanceState (app stayed in Recents
        // and OS reclaimed the process).
        val restorePlayerOpen = savedInstanceState?.getBoolean(STATE_PLAYER_OPEN, false) == true
        val restorePlayerUri = savedInstanceState?.getString(STATE_PLAYER_URI)
        val restorePlayerTitle = savedInstanceState?.getString(STATE_PLAYER_TITLE).orEmpty()
        val restorePlayerPosMs = savedInstanceState?.getLong(STATE_PLAYER_POS_MS, 0L) ?: 0L
        val shouldRestoreActivePlayer = restorePlayerOpen && !restorePlayerUri.isNullOrBlank()
        shouldRestoreActivePlayerFlag = shouldRestoreActivePlayer

        val bypassSplashAnimation = !com.example.model.ENABLE_STARTUP_ANIMATION_FEATURE ||
            !NocturnePrefs.isStartupAnimationEnabled(applicationContext)
        hasCompletedColdProcessSplash = true
        hasOverlayRequestedSystemSplashRemoval = true
        hasSystemSplashHandedOff = true
        isSplashFinishedState = true
        hasSplashDissolveStartedState = true

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            // Single clean launch transition driven directly by the enabled <activity-alias> icon.
            // Dismiss the system SplashScreenView immediately with zero 2-stage icon swap or hold.
            splashScreen.setOnExitAnimationListener { splashScreenView ->
                try {
                    splashScreenView.remove()
                } catch (_: Throwable) {
                }
                hasSystemSplashHandedOff = true
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val initialBarStyle = if (viewModel.globalSettings.value.baseThemeMode == com.example.model.AppBaseThemeMode.LIGHT) {
            SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        } else {
            SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        }
        enableEdgeToEdge(
            statusBarStyle = initialBarStyle,
            navigationBarStyle = initialBarStyle
        )
        @Suppress("DEPRECATION")
        window.statusBarColor = android.graphics.Color.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = android.graphics.Color.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        AppIconManager.ensureValidLauncherState(this)
        val initialSelectedIcon = AppIconManager.getCurrentlyEnabledIcon(applicationContext)
        AppIconManager.clearSystemSplashThemeOverride(this)
        AppIconManager.updateTaskDescription(this, initialSelectedIcon)
        OnyxPlayerCoordinator.registerMainActivity(this)
        viewModel.onRequestPreOrientation = { targetOrientation ->
            com.example.player.applyActivityOrientationIfNeeded(this, targetOrientation)
        }

        if (intent?.getBooleanExtra(EXTRA_RESTORE_FROM_PIP, false) == true) {
            viewModel.expandFromDedicatedSystemPip()
        } else if (intent?.getBooleanExtra(OnyxMediaPlaybackService.EXTRA_OPEN_ACTIVE_PLAYER, false) == true) {
            viewModel.reopenActiveBackgroundPlayerIfPresent()
        }

        if (viewModel.isPlayerFullScreenOpen.value) {
            forceDismissAllSplashOverlays()
        } else if (!bypassSplashAnimation) {
            // Activity-level unconditional fail-safe watchdog in case Compose frame clock pauses mid-splash
            val watchdog = Runnable {
                pendingOverlayWatchdogRunnable = null
                if (!isFinishing && !isDestroyed && !isSplashFinishedState) {
                    forceDismissAllSplashOverlays()
                    viewModel.onSplashAnimationFinished()
                }
            }
            pendingOverlayWatchdogRunnable = watchdog
            splashFailSafeHandler.postDelayed(watchdog, ACTIVITY_SPLASH_WATCHDOG_MS)
        }

        // Universal Native-Resolution Peak Refresh Rate Controller (60Hz - 165Hz + LTPO & Battery Saver safe)
        applyAdaptivePeakRefreshRate()
        val dm = getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager
        if (dm != null) {
            displayManager = dm
            val listener = object : DisplayManager.DisplayListener {
                override fun onDisplayAdded(displayId: Int) {}
                override fun onDisplayRemoved(displayId: Int) {}
                override fun onDisplayChanged(displayId: Int) {
                    val currentDisplayId = getActiveDisplayCompat()?.displayId
                    if (currentDisplayId != null && displayId == currentDisplayId) {
                        applyAdaptivePeakRefreshRate()
                    }
                }
            }
            displayListener = listener
            dm.registerDisplayListener(listener, Handler(Looper.getMainLooper()))
        }

        if (bypassSplashAnimation) {
            viewModel.setSplashVisible(false)
            if (shouldRestoreActivePlayer && !viewModel.isPlayerFullScreenOpen.value && restorePlayerUri != null) {
                // Non-blocking process-death restore: never block Main thread before setContent mounts.
                // Compose + SurfaceView mount immediately on Frame 1 while URI readability is verified on IO.
                viewModel.deferInitialLibraryScanUntilFirstFrame()
                viewModel.restoreActivePlayerFromInstanceStateAsync(
                    uriString = restorePlayerUri,
                    title = restorePlayerTitle,
                    positionMs = restorePlayerPosMs,
                    onUnreadable = {
                        if (!isFinishing && !isDestroyed) {
                            shouldRestoreActivePlayerFlag = false
                            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                            WindowInsetsControllerCompat(window, window.decorView)
                                .show(WindowInsetsCompat.Type.systemBars())
                            Toast.makeText(
                                this@OnyxMainActivity,
                                OnyxLocaleManager.getLocalizedContext(this@OnyxMainActivity)
                                    .getString(R.string.toast_video_unavailable_home),
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                )
            }
        } else {
            viewModel.setSplashVisible(true)
        }

        setContent {
            val lifecycleOwner = LocalLifecycleOwner.current
            val globalSettings by viewModel.globalSettings.collectAsState()
            val dynamicCinemaColorArgb by viewModel.dynamicCinemaColorArgb.collectAsState()
            val hasStoragePermission by viewModel.hasStoragePermission.collectAsState()
            val isInitialScanComplete by viewModel.isInitialScanCompleteFlow.collectAsState()
            val activeTab by viewModel.activeTab.collectAsState()
            val activeSubScreen by viewModel.activeSubScreen.collectAsState()
            val isPlayingFromVault by viewModel.isPlayingFromVault.collectAsState()
            val isVaultUnlocked by viewModel.isVaultUnlocked.collectAsState()
            val isPlayerOpen by viewModel.isPlayerFullScreenOpen.collectAsState()

            val isSplashFinished = isSplashFinishedState
            val hasSplashDissolveStarted = hasSplashDissolveStartedState
            var isAppInBackground by remember { mutableStateOf(false) }

            LaunchedEffect(Unit) {
                if (!hasSystemSplashHandedOff) {
                    delay(350L)
                    hasSystemSplashHandedOff = true
                }
            }

            LaunchedEffect(isSplashFinished) {
                viewModel.setSplashVisible(!isSplashFinished)
            }

            LaunchedEffect(globalSettings.selectedAppIcon) {
                AppIconManager.updateTaskDescription(this@OnyxMainActivity, globalSettings.selectedAppIcon)
            }

            LaunchedEffect(isPlayerOpen) {
                if (isPlayerOpen) {
                    window.setBackgroundDrawableResource(android.R.color.black)
                    window.decorView.setBackgroundColor(android.graphics.Color.BLACK)
                    clearLingeringSplashIfPlayerActive()
                }
            }

            val isVaultTabOpen =
                activeSubScreen == LibrarySubScreen.NONE && activeTab == com.example.model.BottomTab.VAULT
            val isVaultContextActive =
                activeSubScreen == LibrarySubScreen.PRIVATE_VAULT || isVaultTabOpen || isPlayingFromVault

            // Point 3C: Enable FLAG_SECURE ONLY while inside Vault or playing a Vault video; clear otherwise
            LaunchedEffect(isVaultContextActive) {
                if (isVaultContextActive && !TEMP_ALLOW_VAULT_SCREENSHOTS) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            // Release peak refresh-rate lock while VideoPlayerScreen is open; restore orientation & system bars
            // ONLY after the player SurfaceView has completely exited composition so WindowManager's rotation
            // snapshot captures a clean surface. On landscape exit, raise a Frame-0 opaque black veil,
            // suppress Library composition until portrait lands, and commit ROTATION_ANIMATION_JUMPCUT early
            // so landscape folders never flash, slide in from off-screen, or spin 90 degrees.
            val isCurrentlyLandscape = liveOrientationState == Configuration.ORIENTATION_LANDSCAPE
            var wasPlayerOpen by remember { mutableStateOf(isPlayerOpen) }
            var awaitingPortraitExit by remember { mutableStateOf(false) }
            var revealPortraitLibraryBehindVeil by remember { mutableStateOf(false) }
            val isLandscapeExitVeilActive =
                !isPlayerOpen && (awaitingPortraitExit || (wasPlayerOpen && isCurrentlyLandscape))
            val suppressLibraryDuringLandscapeFlip =
                isLandscapeExitVeilActive && !revealPortraitLibraryBehindVeil
            LaunchedEffect(isPlayerOpen) {
                applyAdaptivePeakRefreshRate(isPlayerOpen = isPlayerOpen)
                if (isPlayerOpen) {
                    awaitingPortraitExit = false
                    revealPortraitLibraryBehindVeil = false
                    wasPlayerOpen = true
                    // Commit JUMPCUT while the player is open so WMS already has it active before Back is pressed.
                    setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT)
                } else {
                    if (wasPlayerOpen) {
                        val exitedFromLandscape =
                            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
                        if (exitedFromLandscape) {
                            awaitingPortraitExit = true
                            revealPortraitLibraryBehindVeil = false
                            wasPlayerOpen = false
                            try {
                                // Step A: Commit fullscreen JUMPCUT & hidden system bars (~1 frame) before flipping.
                                if (!viewModel.isPlayerFullScreenOpen.value && !isFinishing && !isDestroyed) {
                                    setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT)
                                    WindowInsetsControllerCompat(window, window.decorView)
                                        .hide(WindowInsetsCompat.Type.systemBars())
                                }
                                withFrameNanos { }

                                // Step B: Trigger orientation flip cleanly without competing system-bar animation.
                                if (!viewModel.isPlayerFullScreenOpen.value && !isFinishing && !isDestroyed) {
                                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                }

                                // Step C: Wait for portrait config (360ms fail-safe for tablets / Auto-Rotate sideways).
                                withTimeoutOrNull(360L) {
                                    snapshotFlow {
                                        liveOrientationState == Configuration.ORIENTATION_PORTRAIT
                                    }.first { it }
                                }

                                // Step D: Mount Library directly in portrait behind the veil & wait 2 layout/draw frames.
                                revealPortraitLibraryBehindVeil = true
                                withFrameNanos { }
                                withFrameNanos { }

                                // Step E: Reveal the laid-out portrait Library and restore system bars.
                                awaitingPortraitExit = false
                                if (!viewModel.isPlayerFullScreenOpen.value && !isFinishing && !isDestroyed) {
                                    WindowInsetsControllerCompat(window, window.decorView)
                                        .show(WindowInsetsCompat.Type.systemBars())
                                }

                                // Step F: Non-blocking cleanup so we never cancel JUMPCUT mid-transition.
                                delay(220L)
                                if (!viewModel.isPlayerFullScreenOpen.value && !isFinishing && !isDestroyed) {
                                    setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_ROTATE)
                                }
                            } finally {
                                awaitingPortraitExit = false
                                revealPortraitLibraryBehindVeil = false
                                if (!viewModel.isPlayerFullScreenOpen.value && !isFinishing && !isDestroyed) {
                                    WindowInsetsControllerCompat(window, window.decorView)
                                        .show(WindowInsetsCompat.Type.systemBars())
                                    setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_ROTATE)
                                }
                            }
                        } else {
                            wasPlayerOpen = false
                            awaitingPortraitExit = false
                            revealPortraitLibraryBehindVeil = false
                            withFrameNanos { }
                            withFrameNanos { }
                            if (!viewModel.isPlayerFullScreenOpen.value && !isFinishing && !isDestroyed) {
                                requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                                WindowInsetsControllerCompat(window, window.decorView)
                                    .show(WindowInsetsCompat.Type.systemBars())
                                setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_ROTATE)
                            }
                        }
                    } else if (!viewModel.isPlayerFullScreenOpen.value && !isFinishing && !isDestroyed) {
                        requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                        WindowInsetsControllerCompat(window, window.decorView)
                            .show(WindowInsetsCompat.Type.systemBars())
                        setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_ROTATE)
                    }
                }
            }

            // Point 6.1: Whenever Vault locks (e.g., 5-second background timer triggers isVaultUnlocked = false)
            // while Vault playback or fullscreen player was active, pause playback and restore system status bar
            LaunchedEffect(isVaultUnlocked, isPlayingFromVault, isPlayerOpen, isVaultTabOpen) {
                if (!isVaultUnlocked && (isPlayingFromVault || activeSubScreen == LibrarySubScreen.PRIVATE_VAULT || isVaultTabOpen)) {
                    if (isPlayingFromVault) {
                        viewModel.playerEngine.pause()
                    }
                    WindowInsetsControllerCompat(window, window.decorView)
                        .show(WindowInsetsCompat.Type.statusBars())
                }
            }

            // Point 3B: 5-second background timer for Vault & Recents privacy shield
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_PAUSE -> {
                            if (viewModel.isVaultContextOpen() ||
                                viewModel.isPlayingFromVault.value
                            ) {
                                isAppInBackground = true
                            }
                        }
                        Lifecycle.Event.ON_STOP -> {
                            isAppInBackground = true
                            viewModel.onAppBackgroundedOrStopped()
                        }
                        Lifecycle.Event.ON_START -> {
                            viewModel.onAppForegrounded()
                            isAppInBackground = false
                            if (viewModel.isPlayerFullScreenOpen.value) {
                                clearLingeringSplashIfPlayerActive()
                                WindowInsetsControllerCompat(window, window.decorView).apply {
                                    systemBarsBehavior =
                                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                    hide(WindowInsetsCompat.Type.systemBars())
                                }
                            }
                        }
                        Lifecycle.Event.ON_RESUME -> {
                            isAppInBackground = false
                            if (!viewModel.isPlayerFullScreenOpen.value) {
                                viewModel.recheckStoragePermission()
                            }
                            if (viewModel.isPlayerFullScreenOpen.value) {
                                clearLingeringSplashIfPlayerActive()
                                WindowInsetsControllerCompat(window, window.decorView).apply {
                                    systemBarsBehavior =
                                        WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                                    hide(WindowInsetsCompat.Type.systemBars())
                                }
                            }
                        }
                        else -> {}
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                }
            }

            // Point 5A: Request upfront storage permissions right after the startup animation completes
            LaunchedEffect(isSplashFinished, hasStoragePermission) {
                if (isSplashFinished && hasStoragePermission) {
                    viewModel.checkUpfrontStoragePermissionsOnStartup()
                }
            }

            // Exit Dissolve (1550ms – 1850ms): Home screen scales cleanly into place (0.98f -> 1.0f)
            val homeEntranceScale by animateFloatAsState(
                targetValue = if (hasSplashDissolveStarted || isSplashFinished) 1.0f else 0.98f,
                animationSpec = tween(
                    durationMillis = 222,
                    easing = FastOutSlowInEasing
                ),
                label = "homeEntranceScale"
            )

            val resolvedConfig = activeConfigurationState ?: LocalConfiguration.current
            val resolvedLayoutDirection = if (resolvedConfig.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) {
                LayoutDirection.Rtl
            } else {
                LayoutDirection.Ltr
            }
            // Observe localeRevisionState so configuration-driven reads recompose immediately in-place
            val _localeRev = localeRevisionState
            CompositionLocalProvider(
                LocalConfiguration provides resolvedConfig,
                LocalLayoutDirection provides resolvedLayoutDirection
            ) {
                MyApplicationTheme(
                    accentOption = globalSettings.accentTheme,
                    globalSettings = globalSettings,
                    dynamicCinemaColorArgb = dynamicCinemaColorArgb,
                    isPlayerOpen = isPlayerOpen
                ) {
                    val rootOnyxTheme = LocalOnyxThemeState.current
                    val rootBackingColor = if (isPlayerOpen) Color(0xFF000000) else rootOnyxTheme.backgroundCanvasColor
                    // Keep native Android window surface matched to active theme polarity to prevent flashes
                    LaunchedEffect(isPlayerOpen, isLandscapeExitVeilActive, isSplashFinished, rootBackingColor, _localeRev) {
                        if (isPlayerOpen || isLandscapeExitVeilActive || isSplashFinished) {
                            val targetArgb = if (isPlayerOpen || isLandscapeExitVeilActive) {
                                android.graphics.Color.BLACK
                            } else {
                                rootBackingColor.toArgb()
                            }
                            window.setBackgroundDrawable(ColorDrawable(targetArgb))
                            window.decorView.setBackgroundColor(targetArgb)
                        }
                    }
                    // Root container background matches active theme polarity outside the player (pure #000000 inside player / exit veil)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                if (isPlayerOpen || isLandscapeExitVeilActive || !isSplashFinished) Color(0xFF000000)
                                else rootBackingColor
                            )
                    ) {
                    // Plain Compose Box (never a Material Surface wrapper) so SurfaceView punch-through is never blocked
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .let { mod ->
                                if (!isSplashFinished) {
                                    mod.then(
                                        Modifier.graphicsLayer {
                                            scaleX = homeEntranceScale
                                            scaleY = homeEntranceScale
                                        }
                                    )
                                } else {
                                    mod
                                }
                            }
                            .then(
                                if (isPlayerOpen || isLandscapeExitVeilActive) Modifier.background(Color(0xFF000000))
                                else if (isSplashFinished) Modifier.background(rootBackingColor)
                                else Modifier.background(rootOnyxTheme.canvasBackgroundBrush)
                            )
                    ) {
                        AnimatedContent(
                            targetState = isPlayerOpen,
                            transitionSpec = {
                                if (!targetState) {
                                    // Exiting player: instant Frame-0 swap with zero competing fadeIn/scaleIn so the
                                    // fully opaque Library UI replaces the detached SurfaceView before orientation rotates.
                                    EnterTransition.None.togetherWith(ExitTransition.None)
                                } else {
                                    // Entering player: instant Frame-0 cut to pure #000000 player root so no
                                    // light-theme library frame crossfades or flashes during portrait-to-landscape rotation.
                                    EnterTransition.None.togetherWith(ExitTransition.None)
                                }
                            },
                            label = "NocturneRootTransition"
                        ) { showPlayer ->
                            if (showPlayer) {
                                NocturnePlayerScreen(
                                    viewModel = viewModel,
                                    onBackToLibrary = {
                                        viewModel.closeFullScreenPlayer()
                                    }
                                )
                            } else if (suppressLibraryDuringLandscapeFlip) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .background(Color(0xFF000000))
                                )
                            } else {
                                NocturneLibraryScreen(
                                    viewModel = viewModel
                                )
                            }
                        }
                    }

                    // Frame-0 solid #000000 exit veil masking landscape-to-portrait return until Library lays out in portrait
                    if (isLandscapeExitVeilActive) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF000000))
                                .pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) { awaitPointerEvent() }
                                    }
                                }
                        )
                    }

                    // Point 3C: Solid #000000 privacy shield when Vault or Vault playback is backgrounded
                    if (isVaultContextActive && isAppInBackground) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xFF000000))
                        )
                    }

                    // Single clean launch splash: no redundant in-app icon splash overlay after Android SplashScreen.
                }
            }
            }
        }

        // Defensive post-mount cleanup so no lingering splash state can ever survive over a restored/active player
        window.decorView.post {
            if (!isFinishing && !isDestroyed) {
                clearLingeringSplashIfPlayerActive()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (isActionableExternalVideoIntent(intent)) {
            forwardExternalVideoToPlayerActivity(intent, finishSelfAfterForward = false)
            return
        }
        // Tapping the Onyx launcher icon or Media3 playback notification while OnyxMainActivity is already alive (singleTask):
        // Never re-trigger splash or reset active playback; guarantee any lingering splash overlay is gone.
        forceDismissAllSplashOverlays()
        if (intent.getBooleanExtra(EXTRA_RESTORE_FROM_PIP, false)) {
            viewModel.expandFromDedicatedSystemPip()
        } else if (intent.getBooleanExtra(OnyxMediaPlaybackService.EXTRA_OPEN_ACTIVE_PLAYER, false)) {
            viewModel.reopenActiveBackgroundPlayerIfPresent()
        }
        if (viewModel.isPlayerFullScreenOpen.value) {
            WindowInsetsControllerCompat(window, window.decorView).apply {
                systemBarsBehavior =
                    WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(WindowInsetsCompat.Type.systemBars())
            }
        } else {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowInsetsControllerCompat(window, window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        val isPlayerOpen = viewModel.isPlayerFullScreenOpen.value &&
            !viewModel.isPlayingFromVault.value &&
            !viewModel.isExternalIntentSession.value
        val activeVideo = viewModel.playerEngine.currentVideo.value
        if (isPlayerOpen && activeVideo != null && !activeVideo.isExternalIntent) {
            outState.putBoolean(STATE_PLAYER_OPEN, true)
            outState.putString(STATE_PLAYER_URI, activeVideo.uri.toString())
            outState.putString(STATE_PLAYER_TITLE, activeVideo.title)
            outState.putLong(STATE_PLAYER_POS_MS, viewModel.getLiveExactPlayerPositionMs())
        } else {
            outState.putBoolean(STATE_PLAYER_OPEN, false)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!viewModel.isPlayerFullScreenOpen.value) return
        if (viewModel.isPlayingFromVault.value) return
        val engine = viewModel.playerEngine
        val isPlayingActive = engine.isPlaying.value || engine.playWhenReady.value
        if (!isPlayingActive) return

        // Respect explicit Music-Only Mode or per-session Background Play toggle
        if (engine.isMusicOnlyMode.value || viewModel.isBackgroundPlayEnabled.value) {
            com.example.player.OnyxMediaSessionBridge.ensureServiceConnected(this)
            engine.triggerSmoothSwitchAudioFade()
            return
        }

        val settings = viewModel.globalSettings.value
        when (settings.backgroundPipBehavior) {
            com.example.model.BackgroundPipBehavior.AUTO_PIP -> {
                val wantsCustomPopup = settings.pipWindowMode ==
                    com.example.model.PipWindowMode.CUSTOM_RESIZABLE_POPUP
                if (wantsCustomPopup && com.example.player.OnyxFloatingPopupManager.canDrawOverlays(this)) {
                    viewModel.enterCustomResizablePopup(activity = this, moveToBack = false)
                } else if (com.example.player.OnyxSystemPipController.isSystemPipSupported(this)) {
                    if (!com.example.player.OnyxPipSessionHolder.isPipSessionActive) {
                        viewModel.enterDedicatedSystemPip(
                            activity = this,
                            initiatedByUserLeave = true
                        )
                    }
                }
            }
            com.example.model.BackgroundPipBehavior.BACKGROUND_AUDIO -> {
                com.example.player.OnyxMediaSessionBridge.ensureServiceConnected(this)
                engine.triggerSmoothSwitchAudioFade()
            }
            com.example.model.BackgroundPipBehavior.PAUSE_ON_EXIT -> {
                // Standard ON_PAUSE / ON_STOP pause path handles this cleanly
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (com.example.player.OnyxFloatingPopupManager.isShowing) {
            viewModel.dismissCustomResizablePopup(
                restoreToFullscreen = viewModel.playerEngine.currentVideo.value != null,
                pauseIfConfigured = false
            )
        }
        removePendingSystemSplash()
        clearLingeringSplashIfPlayerActive()
        window.decorView.post {
            if (!isFinishing && !isDestroyed) {
                clearLingeringSplashIfPlayerActive()
            }
        }
        val isPlayerOpen = viewModel.isPlayerFullScreenOpen.value
        applyAdaptivePeakRefreshRate(isPlayerOpen = isPlayerOpen)
        val inSystemPip = com.example.player.OnyxPipSessionHolder.isPipSessionActive
        viewModel.setSystemPipMode(inSystemPip)
        if (!isPlayerOpen) {
            requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            WindowInsetsControllerCompat(window, window.decorView)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW) {
            VideoThumbnailCache.trimHalf()
        }
    }

    override fun onStop() {
        if (!isChangingConfigurations) {
            AppIconManager.applyPendingIconOnBackground(applicationContext)
        }
        super.onStop()
    }

    override fun onDestroy() {
        cancelSystemSplashFailSafe()
        cancelOverlayWatchdog()
        com.example.locale.OnyxLocaleManager.onLocaleAppliedListener = null
        viewModel.onRequestPreOrientation = null
        OnyxPlayerCoordinator.unregisterMainActivity(this)
        displayListener?.let { listener ->
            try {
                displayManager?.unregisterDisplayListener(listener)
            } catch (_: Exception) {
            }
        }
        displayListener = null
        displayManager = null
        removePendingSystemSplash()
        super.onDestroy()
    }

    companion object {
        const val EXTRA_RESTORE_FROM_PIP = "extra_restore_from_pip"
        @Volatile
        private var hasCompletedColdProcessSplash: Boolean = false
        private const val SYSTEM_SPLASH_FAILSAFE_MS = 450L
        private const val ACTIVITY_SPLASH_WATCHDOG_MS = 2500L
        private const val STATE_PLAYER_OPEN = "state_player_open"
        private const val STATE_PLAYER_URI = "state_player_uri"
        private const val STATE_PLAYER_TITLE = "state_player_title"
        private const val STATE_PLAYER_POS_MS = "state_player_pos_ms"
    }
}
