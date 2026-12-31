ACTIVITY = "app/src/main/java/com/example/OnyxMainActivity.kt"


def apply(source):
    source.replace(
        ACTIVITY,
        "                                    setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT)\n"
        "                                    WindowInsetsControllerCompat(window, window.decorView)\n"
        "                                        .hide(WindowInsetsCompat.Type.systemBars())\n",
        "                                    setWindowRotationAnimation(WindowManager.LayoutParams.ROTATION_ANIMATION_JUMPCUT)\n"
        "                                    WindowInsetsControllerCompat(window, window.decorView)\n"
        "                                        .show(WindowInsetsCompat.Type.systemBars())\n",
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
        "                        exit = androidx.compose.animation.fadeOut(animationSpec = tween(durationMillis = 160))\n"
        "                    ) {\n"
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
        "                        )\n"
        "                    }\n\n",
    )
