ACTIVITY = "app/src/main/java/com/example/OnyxMainActivity.kt"

IMPORTS = (
    "androidx.lifecycle.lifecycleScope",
    "kotlinx.coroutines.Dispatchers",
    "kotlinx.coroutines.launch",
)


def add_imports(source):
    text = source.read(ACTIVITY)
    missing = "".join(f"import {name}\n" for name in IMPORTS if f"import {name}\n" not in text)
    if missing:
        first = text.index("\nimport ") + 1
        source.write(ACTIVITY, text[:first] + missing + text[first:])


def capture(source):
    source.after(
        ACTIVITY,
        "    private val viewModel: NocturneViewModel by viewModels()\n",
        "    private val exitSnapshot by lazy { OnyxExitSnapshot(this) }\n",
    )
    source.replace(
        ACTIVITY,
        "        viewModel.onRequestPreOrientation = { targetOrientation ->\n"
        "            com.example.player.applyActivityOrientationIfNeeded(this, targetOrientation)\n"
        "        }\n",
        "        viewModel.onRequestPreOrientation = { targetOrientation ->\n"
        "            if (viewModel.isPlayerFullScreenOpen.value || viewModel.isVaultContextOpen()) {\n"
        "                com.example.player.applyActivityOrientationIfNeeded(this, targetOrientation)\n"
        "            } else {\n"
        "                lifecycleScope.launch(Dispatchers.Main.immediate) {\n"
        "                    exitSnapshot.capture()\n"
        "                    com.example.player.applyActivityOrientationIfNeeded(this@OnyxMainActivity, targetOrientation)\n"
        "                }\n"
        "            }\n"
        "        }\n",
    )
    source.after(
        ACTIVITY,
        "        viewModel.onRequestPreOrientation = null\n",
        "        exitSnapshot.track(false)\n",
    )
    source.replace(
        ACTIVITY,
        "            val isPlayerOpen by viewModel.isPlayerFullScreenOpen.collectAsState()\n",
        "            val requestedPlayerOpen by viewModel.isPlayerFullScreenOpen.collectAsState()\n"
        "            var isSnapshotTaken by remember { mutableStateOf(requestedPlayerOpen) }\n"
        "            LaunchedEffect(requestedPlayerOpen) {\n"
        "                if (requestedPlayerOpen && !isSnapshotTaken && !viewModel.isVaultContextOpen()) {\n"
        "                    exitSnapshot.capture()\n"
        "                }\n"
        "                isSnapshotTaken = requestedPlayerOpen\n"
        "            }\n"
        "            val isPlayerOpen = requestedPlayerOpen && isSnapshotTaken\n",
    )


def sequence(source):
    source.after(
        ACTIVITY,
        "            val isCurrentlyLandscape = liveOrientationState == Configuration.ORIENTATION_LANDSCAPE\n",
        "            val exitTargetsPortrait = remember(isPlayerOpen) { exitSnapshot.returnsToPortrait() }\n",
    )
    source.replace(
        ACTIVITY,
        "(wasPlayerOpen && isCurrentlyLandscape))",
        "(wasPlayerOpen && isCurrentlyLandscape && exitTargetsPortrait))",
    )
    source.after(
        ACTIVITY,
        "                    wasPlayerOpen = true\n",
        "                    exitSnapshot.track(true)\n",
    )
    source.replace(
        ACTIVITY,
        "                } else {\n"
        "                    if (wasPlayerOpen) {\n",
        "                } else {\n"
        "                    exitSnapshot.track(false)\n"
        "                    if (wasPlayerOpen) {\n",
    )
    source.replace(
        ACTIVITY,
        "                        val exitedFromLandscape =\n"
        "                            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE\n",
        "                        val exitedFromLandscape = exitTargetsPortrait &&\n"
        "                            resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE\n",
    )
    source.replace(
        ACTIVITY,
        "                                revealPortraitLibraryBehindVeil = true\n"
        "                                withFrameNanos { }\n"
        "                                withFrameNanos { }\n",
        "                                if (!viewModel.isPlayerFullScreenOpen.value && !isFinishing && !isDestroyed) {\n"
        "                                    WindowInsetsControllerCompat(window, window.decorView)\n"
        "                                        .show(WindowInsetsCompat.Type.systemBars())\n"
        "                                }\n"
        "                                revealPortraitLibraryBehindVeil = true\n"
        "                                withFrameNanos { }\n"
        "                                withFrameNanos { }\n"
        "                                if (exitSnapshot.image != null) delay(240L)\n",
    )
    source.after(
        ACTIVITY,
        "                            } finally {\n"
        "                                awaitingPortraitExit = false\n"
        "                                revealPortraitLibraryBehindVeil = false\n",
        "                                if (!viewModel.isPlayerFullScreenOpen.value) exitSnapshot.release()\n",
    )
    source.after(
        ACTIVITY,
        "                        } else {\n"
        "                            wasPlayerOpen = false\n",
        "                            exitSnapshot.release()\n",
    )


def veil(source):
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
    source.replace(
        ACTIVITY,
        "                            } else if (suppressLibraryDuringLandscapeFlip) {\n"
        "                                Box(\n"
        "                                    modifier = Modifier\n"
        "                                        .fillMaxSize()\n"
        "                                        .background(Color(0xFF000000))\n"
        "                                )\n",
        "                            } else if (suppressLibraryDuringLandscapeFlip) {\n"
        "                                Box(\n"
        "                                    modifier = Modifier\n"
        "                                        .fillMaxSize()\n"
        "                                        .background(rootBackingColor)\n"
        "                                        .background(rootOnyxTheme.canvasBackgroundBrush)\n"
        "                                )\n",
    )
    source.between(
        ACTIVITY,
        "                    // Frame-0 solid #000000 exit veil",
        "                    // Point 3C: Solid #000000 privacy shield",
        "                    androidx.compose.animation.AnimatedVisibility(\n"
        "                        visible = isLandscapeExitVeilActive,\n"
        "                        enter = EnterTransition.None,\n"
        "                        exit = androidx.compose.animation.fadeOut(animationSpec = tween(durationMillis = 120))\n"
        "                    ) {\n"
        "                        val exitRotation = remember {\n"
        "                            window.decorView.display?.rotation ?: android.view.Surface.ROTATION_90\n"
        "                        }\n"
        "                        Box(\n"
        "                            modifier = Modifier\n"
        "                                .fillMaxSize()\n"
        "                                .background(rootBackingColor)\n"
        "                                .background(rootOnyxTheme.canvasBackgroundBrush)\n"
        "                                .pointerInput(Unit) {\n"
        "                                    awaitPointerEventScope {\n"
        "                                        while (true) { awaitPointerEvent() }\n"
        "                                    }\n"
        "                                }\n"
        "                        ) {\n"
        "                            exitSnapshot.image?.let { shot ->\n"
        "                                OnyxExitSnapshotImage(shot, exitRotation, Modifier.fillMaxSize())\n"
        "                            }\n"
        "                        }\n"
        "                    }\n\n",
    )


def apply(source):
    add_imports(source)
    capture(source)
    sequence(source)
    veil(source)
