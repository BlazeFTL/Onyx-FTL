ACTIVITY = "app/src/main/java/com/example/OnyxMainActivity.kt"

ORIENTATION = """            var wasPlayerOpen by remember { mutableStateOf(isPlayerOpen) }
            val libraryMount = remember { booleanArrayOf(false) }
            val parkedLibrarySize = remember { intArrayOf(0, 0) }
            val portraitLibraryConfig = remember { arrayOfNulls<Configuration>(1) }
            val rootFocusManager = androidx.compose.ui.platform.LocalFocusManager.current
            val isExitingPlayer = !isPlayerOpen && wasPlayerOpen
            androidx.compose.runtime.SideEffect {
                if (isExitingPlayer && !isFinishing && !isDestroyed) {
                    wasPlayerOpen = false
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    WindowInsetsControllerCompat(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                }
            }
            LaunchedEffect(isPlayerOpen) {
                applyAdaptivePeakRefreshRate(isPlayerOpen = isPlayerOpen)
                if (isPlayerOpen) {
                    wasPlayerOpen = true
                    rootFocusManager.clearFocus(force = true)
                    setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT)
                } else if (!viewModel.isPlayerFullScreenOpen.value && !isFinishing && !isDestroyed) {
                    requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    WindowInsetsControllerCompat(window, window.decorView)
                        .show(WindowInsetsCompat.Type.systemBars())
                    delay(500L)
                    setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_ROTATE)
                }
            }

"""

CONTENT = """                        if (!isPlayerOpen) libraryMount[0] = true
                        if (!isPlayerOpen && resolvedConfig.orientation == Configuration.ORIENTATION_PORTRAIT) {
                            portraitLibraryConfig[0] = resolvedConfig
                        }
                        val libraryConfig =
                            if (isPlayerOpen) portraitLibraryConfig[0] ?: resolvedConfig else resolvedConfig
                        if (libraryMount[0] && !(isPlayerOpen && isVaultContextActive)) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .onyxParked(isPlayerOpen, parkedLibrarySize)
                            ) {
                                CompositionLocalProvider(LocalConfiguration provides libraryConfig) {
                                    NocturneLibraryScreen(
                                        viewModel = viewModel
                                    )
                                }
                            }
                        }
                        if (isPlayerOpen) {
                            NocturnePlayerScreen(
                                viewModel = viewModel,
                                onBackToLibrary = {
                                    viewModel.closeFullScreenPlayer()
                                }
                            )
                        }
                    }

"""


def apply(source):
    source.between(
        ACTIVITY,
        "            // Release peak refresh-rate lock while VideoPlayerScreen is open",
        "            // Point 6.1:",
        ORIENTATION,
    )
    source.replace(
        ACTIVITY,
        "LaunchedEffect(isPlayerOpen, isLandscapeExitVeilActive, isSplashFinished,",
        "LaunchedEffect(isPlayerOpen, isSplashFinished,",
    )
    source.replace(
        ACTIVITY,
        "if (isPlayerOpen || isLandscapeExitVeilActive || isSplashFinished) {",
        "if (isPlayerOpen || isSplashFinished) {",
    )
    source.replace(
        ACTIVITY,
        "val targetArgb = if (isPlayerOpen || isLandscapeExitVeilActive) {",
        "val targetArgb = if (isPlayerOpen) {",
    )
    source.replace(
        ACTIVITY,
        "if (isPlayerOpen || isLandscapeExitVeilActive || !isSplashFinished) Color(0xFF000000)",
        "if (isPlayerOpen || !isSplashFinished) Color(0xFF000000)",
    )
    source.replace(
        ACTIVITY,
        "if (isPlayerOpen || isLandscapeExitVeilActive) Modifier.background(Color(0xFF000000))",
        "if (isPlayerOpen) Modifier.background(Color(0xFF000000))",
    )
    source.between(
        ACTIVITY,
        "                        AnimatedContent(\n",
        "                    // Point 3C: Solid #000000 privacy shield",
        CONTENT,
    )
