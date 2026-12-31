package com.example

import android.app.Activity
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.OrientationEventListener
import android.view.PixelCopy
import android.view.Surface
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal class OnyxExitSnapshot(private val activity: Activity) {
    var image: Bitmap? by mutableStateOf<Bitmap?>(null)
        private set

    private var takenAt = 0L
    private var pending: CompletableDeferred<Unit>? = null
    private var heldSideways = false

    private val orientationListener = object : OrientationEventListener(activity) {
        override fun onOrientationChanged(orientation: Int) {
            if (orientation != OrientationEventListener.ORIENTATION_UNKNOWN) {
                heldSideways = orientation in 60..120 || orientation in 240..300
            }
        }
    }

    fun track(enabled: Boolean) {
        if (enabled && orientationListener.canDetectOrientation()) {
            orientationListener.enable()
        } else {
            orientationListener.disable()
        }
    }

    fun returnsToPortrait(): Boolean {
        val resolver = activity.contentResolver
        return if (Settings.System.getInt(resolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1) {
            !heldSideways
        } else {
            Settings.System.getInt(resolver, Settings.System.USER_ROTATION, Surface.ROTATION_0) == Surface.ROTATION_0
        }
    }

    suspend fun capture() {
        val running = pending
        if (running != null) {
            running.await()
            return
        }
        if (image != null && SystemClock.uptimeMillis() - takenAt < 800L) return
        val done = CompletableDeferred<Unit>()
        pending = done
        try {
            image = copyWindow()
            takenAt = SystemClock.uptimeMillis()
        } finally {
            pending = null
            done.complete(Unit)
        }
    }

    fun release() {
        image = null
    }

    private suspend fun copyWindow(): Bitmap? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return null
        val view = activity.window.decorView
        if (view.width <= 0 || view.height <= view.width) return null
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val copied = withTimeoutOrNull(150L) {
            suspendCancellableCoroutine<Boolean> { continuation ->
                try {
                    PixelCopy.request(
                        activity.window,
                        bitmap,
                        { result ->
                            if (continuation.isActive) continuation.resume(result == PixelCopy.SUCCESS)
                        },
                        Handler(Looper.getMainLooper())
                    )
                } catch (_: IllegalArgumentException) {
                    continuation.resume(false)
                }
            }
        }
        return if (copied == true) bitmap else null
    }
}

@Composable
internal fun OnyxExitSnapshotImage(bitmap: Bitmap, rotation: Int, modifier: Modifier = Modifier) {
    val image = remember(bitmap) { bitmap.asImageBitmap() }
    Canvas(modifier = modifier) {
        val width = size.width.toInt()
        val height = size.height.toInt()
        if (width > height) {
            rotate(degrees = if (rotation == Surface.ROTATION_270) 90f else -90f) {
                drawImage(
                    image = image,
                    dstOffset = IntOffset((width - height) / 2, (height - width) / 2),
                    dstSize = IntSize(height, width)
                )
            }
        } else {
            drawImage(image = image, dstSize = IntSize(width, height))
        }
    }
}
