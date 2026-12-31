package com.example.ui.support

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.R
import com.example.model.AppBaseThemeMode
import com.example.model.AppUiTheme
import com.example.support.SupportOnyxConfig
import com.example.support.SupportOnyxManager
import com.example.support.SupportQrSource
import com.example.ui.components.rememberOnyxReducedMotion
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOnyxThemeState
import com.example.ui.theme.OnyxThemeState
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
private data class SupportSheetColors(
    val containerColor: Color,
    val innerCardColor: Color,
    val borderColor: Color,
    val borderWidth: Dp,
    val primaryBtnBg: Color,
    val primaryBtnFg: Color,
    val secondaryBtnBg: Color,
    val secondaryBtnFg: Color,
    val secondaryBtnBorder: Color,
    val buttonShape: Shape,
    val badgeBg: Color,
    val badgeFg: Color,
    val badgeBorder: Color,
    val badgeBorderWidth: Dp,
    val titleColor: Color,
    val bodyColor: Color,
    val mutedColor: Color,
    val topWashColor: Color,
    val dragHandleColor: Color,
    val scrimColor: Color,
    val qrCardBorderColor: Color,
    val qrCardBorderWidth: Dp
)

private fun resolveSupportSheetColors(onyxTheme: OnyxThemeState): SupportSheetColors {
    val isLight = onyxTheme.isLightTheme
    val scrim = if (isLight) Color.Black.copy(alpha = 0.34f) else Color.Black.copy(alpha = 0.62f)
    val qrBorderColor = if (isLight) Color.Black.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.08f)
    val qrBorderWidth = if (isLight) 1.dp else 0.5.dp

    return when {
        onyxTheme.isMaterialExpressive || onyxTheme.isMaterialTonalSurfaceActive -> {
            val outline = onyxTheme.m3OutlineVariant.copy(alpha = if (isLight) 0.55f else 0.45f)
            SupportSheetColors(
                containerColor = onyxTheme.m3SurfaceContainerHigh,
                innerCardColor = onyxTheme.m3SurfaceContainerHighest,
                borderColor = outline,
                borderWidth = 1.dp,
                primaryBtnBg = onyxTheme.m3Primary,
                primaryBtnFg = onyxTheme.m3OnPrimary,
                secondaryBtnBg = onyxTheme.m3SecondaryContainer,
                secondaryBtnFg = onyxTheme.m3OnSecondaryContainer,
                secondaryBtnBorder = Color.Transparent,
                buttonShape = RoundedCornerShape(50),
                badgeBg = onyxTheme.m3PrimaryContainer,
                badgeFg = onyxTheme.m3OnPrimaryContainer,
                badgeBorder = Color.Transparent,
                badgeBorderWidth = 0.dp,
                titleColor = onyxTheme.m3OnSurface,
                bodyColor = onyxTheme.m3OnSurfaceVariant,
                mutedColor = onyxTheme.m3OnSurfaceVariant.copy(alpha = 0.78f),
                topWashColor = onyxTheme.m3Primary.copy(alpha = if (isLight) 0.06f else 0.09f),
                dragHandleColor = onyxTheme.m3OnSurfaceVariant.copy(alpha = 0.40f),
                scrimColor = scrim,
                qrCardBorderColor = qrBorderColor,
                qrCardBorderWidth = qrBorderWidth
            )
        }

        onyxTheme.isAureoleTheme -> {
            SupportSheetColors(
                containerColor = onyxTheme.modalSurfaceColor,
                innerCardColor = onyxTheme.glassElevatedColor,
                borderColor = onyxTheme.glassBorderColor,
                borderWidth = onyxTheme.glassBorderWidth.coerceAtLeast(0.85.dp),
                primaryBtnBg = onyxTheme.accentColor,
                primaryBtnFg = onyxTheme.onAccentColor,
                secondaryBtnBg = onyxTheme.glassElevatedColor,
                secondaryBtnFg = onyxTheme.primaryTextColor,
                secondaryBtnBorder = onyxTheme.glassBorderColor,
                buttonShape = RoundedCornerShape(18.dp),
                badgeBg = onyxTheme.badgeFillColor,
                badgeFg = onyxTheme.primaryTextColor,
                badgeBorder = onyxTheme.badgeBorderColor,
                badgeBorderWidth = onyxTheme.badgeBorderWidth,
                titleColor = onyxTheme.primaryTextColor,
                bodyColor = onyxTheme.secondaryTextColor,
                mutedColor = onyxTheme.mutedTextColor,
                topWashColor = onyxTheme.accentColor.copy(alpha = if (isLight) 0.09f else 0.12f),
                dragHandleColor = onyxTheme.secondaryTextColor.copy(alpha = 0.36f),
                scrimColor = scrim,
                qrCardBorderColor = qrBorderColor,
                qrCardBorderWidth = qrBorderWidth
            )
        }

        onyxTheme.appUiTheme == AppUiTheme.OBSIDIAN_WIREFRAME -> {
            SupportSheetColors(
                containerColor = onyxTheme.modalSurfaceColor,
                innerCardColor = Color.Transparent,
                borderColor = onyxTheme.glassBorderColor,
                borderWidth = 1.1.dp,
                primaryBtnBg = onyxTheme.accentColor,
                primaryBtnFg = onyxTheme.onAccentColor,
                secondaryBtnBg = Color.Transparent,
                secondaryBtnFg = onyxTheme.primaryTextColor,
                secondaryBtnBorder = onyxTheme.glassBorderColor,
                buttonShape = RoundedCornerShape(14.dp),
                badgeBg = Color.Transparent,
                badgeFg = onyxTheme.primaryTextColor,
                badgeBorder = onyxTheme.glassBorderColor,
                badgeBorderWidth = 1.dp,
                titleColor = onyxTheme.primaryTextColor,
                bodyColor = onyxTheme.secondaryTextColor,
                mutedColor = onyxTheme.mutedTextColor,
                topWashColor = Color.Transparent,
                dragHandleColor = onyxTheme.glassBorderColor.copy(alpha = 0.72f),
                scrimColor = scrim,
                qrCardBorderColor = onyxTheme.glassBorderColor,
                qrCardBorderWidth = 1.dp
            )
        }

        onyxTheme.baseThemeMode == AppBaseThemeMode.AMOLED ||
            onyxTheme.appUiTheme == AppUiTheme.PURE_ONYX -> {
            SupportSheetColors(
                containerColor = Color(0xF80B0C10),
                innerCardColor = Color(0xFF14161D),
                borderColor = Color.White.copy(alpha = 0.16f),
                borderWidth = 1.dp,
                primaryBtnBg = onyxTheme.accentColor,
                primaryBtnFg = onyxTheme.onAccentColor,
                secondaryBtnBg = Color(0xFF171A22),
                secondaryBtnFg = onyxTheme.primaryTextColor,
                secondaryBtnBorder = Color.White.copy(alpha = 0.16f),
                buttonShape = RoundedCornerShape(14.dp),
                badgeBg = onyxTheme.accentColor.copy(alpha = 0.16f),
                badgeFg = onyxTheme.accentColor,
                badgeBorder = onyxTheme.accentColor.copy(alpha = 0.36f),
                badgeBorderWidth = 0.85.dp,
                titleColor = onyxTheme.primaryTextColor,
                bodyColor = onyxTheme.secondaryTextColor,
                mutedColor = onyxTheme.mutedTextColor,
                topWashColor = onyxTheme.accentColor.copy(alpha = 0.11f),
                dragHandleColor = Color.White.copy(alpha = 0.28f),
                scrimColor = scrim,
                qrCardBorderColor = qrBorderColor,
                qrCardBorderWidth = qrBorderWidth
            )
        }

        onyxTheme.appUiTheme == AppUiTheme.DYNAMIC_CINEMA -> {
            SupportSheetColors(
                containerColor = onyxTheme.modalSurfaceColor,
                innerCardColor = onyxTheme.glassElevatedColor,
                borderColor = onyxTheme.glassBorderColor,
                borderWidth = onyxTheme.glassBorderWidth.coerceAtLeast(0.85.dp),
                primaryBtnBg = onyxTheme.accentColor,
                primaryBtnFg = onyxTheme.onAccentColor,
                secondaryBtnBg = onyxTheme.glassElevatedColor,
                secondaryBtnFg = onyxTheme.primaryTextColor,
                secondaryBtnBorder = onyxTheme.glassBorderColor,
                buttonShape = RoundedCornerShape(14.dp),
                badgeBg = onyxTheme.badgeFillColor,
                badgeFg = onyxTheme.primaryTextColor,
                badgeBorder = onyxTheme.badgeBorderColor,
                badgeBorderWidth = onyxTheme.badgeBorderWidth,
                titleColor = onyxTheme.primaryTextColor,
                bodyColor = onyxTheme.secondaryTextColor,
                mutedColor = onyxTheme.mutedTextColor,
                topWashColor = onyxTheme.dynamicCinemaAmbientColor.copy(alpha = if (isLight) 0.08f else 0.12f),
                dragHandleColor = onyxTheme.secondaryTextColor.copy(alpha = 0.36f),
                scrimColor = scrim,
                qrCardBorderColor = qrBorderColor,
                qrCardBorderWidth = qrBorderWidth
            )
        }

        else -> {
            SupportSheetColors(
                containerColor = onyxTheme.modalSurfaceColor,
                innerCardColor = onyxTheme.glassElevatedColor,
                borderColor = onyxTheme.glassBorderColor,
                borderWidth = onyxTheme.glassBorderWidth.coerceAtLeast(0.85.dp),
                primaryBtnBg = onyxTheme.accentColor,
                primaryBtnFg = onyxTheme.onAccentColor,
                secondaryBtnBg = onyxTheme.glassElevatedColor,
                secondaryBtnFg = onyxTheme.primaryTextColor,
                secondaryBtnBorder = onyxTheme.glassBorderColor,
                buttonShape = RoundedCornerShape(14.dp),
                badgeBg = onyxTheme.badgeFillColor,
                badgeFg = onyxTheme.primaryTextColor,
                badgeBorder = onyxTheme.badgeBorderColor,
                badgeBorderWidth = onyxTheme.badgeBorderWidth,
                titleColor = onyxTheme.primaryTextColor,
                bodyColor = onyxTheme.secondaryTextColor,
                mutedColor = onyxTheme.mutedTextColor,
                topWashColor = onyxTheme.accentColor.copy(alpha = if (isLight) 0.08f else 0.11f),
                dragHandleColor = onyxTheme.secondaryTextColor.copy(alpha = 0.36f),
                scrimColor = scrim,
                qrCardBorderColor = qrBorderColor,
                qrCardBorderWidth = qrBorderWidth
            )
        }
    }
}

@Composable
fun OnyxSupportSheet(
    config: SupportOnyxConfig,
    remoteQrFile: File?,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val onyxTheme = LocalOnyxThemeState.current
    val colors = remember(onyxTheme) { resolveSupportSheetColors(onyxTheme) }
    val reducedMotion = rememberOnyxReducedMotion()
    val scope = rememberCoroutineScope()

    val enterProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
    val dragOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    val easeOutDecel = remember { CubicBezierEasing(0.16f, 1f, 0.3f, 1f) }

    LaunchedEffect(reducedMotion) {
        if (reducedMotion) {
            enterProgress.snapTo(1f)
        } else {
            enterProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 280, easing = easeOutDecel)
            )
        }
    }

    val qrSource = remember(config, remoteQrFile?.absolutePath, remoteQrFile?.lastModified()) {
        SupportOnyxManager.resolveSupportQrSource(config, remoteQrFile)
    }

    val qrImageBitmap by produceState<ImageBitmap?>(
        initialValue = null,
        key1 = qrSource,
        key2 = remoteQrFile?.absolutePath,
        key3 = remoteQrFile?.lastModified()
    ) {
        value = if (qrSource == SupportQrSource.HIDDEN) {
            null
        } else {
            withContext(Dispatchers.IO) {
                SupportOnyxManager.decodeQrBitmap(context, qrSource, remoteQrFile)?.asImageBitmap()
            }
        }
    }

    var copiedFeedback by remember { mutableStateOf(false) }
    var savedFeedback by remember { mutableStateOf(false) }
    var isSavingQr by remember { mutableStateOf(false) }

    LaunchedEffect(copiedFeedback) {
        if (copiedFeedback) {
            delay(1_800L)
            copiedFeedback = false
        }
    }

    LaunchedEffect(savedFeedback) {
        if (savedFeedback) {
            delay(2_000L)
            savedFeedback = false
        }
    }

    val copyUpiAction: () -> Unit = {
        val upiId = config.upiId.trim()
        if (upiId.isNotEmpty()) {
            runCatching {
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                clipboard?.setPrimaryClip(ClipData.newPlainText("Onyx UPI ID", upiId))
            }
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            copiedFeedback = true
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                Toast.makeText(
                    context,
                    context.getString(R.string.support_onyx_copied_toast),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val saveQrAction: () -> Unit = {
        if (!isSavingQr && qrSource != SupportQrSource.HIDDEN) {
            isSavingQr = true
            scope.launch {
                val fileForSave = if (qrSource == SupportQrSource.REMOTE_FILE) remoteQrFile else null
                val result = SupportOnyxManager.saveQrToGallery(context, fileForSave)
                isSavingQr = false
                result.onSuccess {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    savedFeedback = true
                    Toast.makeText(
                        context,
                        context.getString(R.string.support_onyx_saved_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure {
                    Toast.makeText(
                        context,
                        context.getString(R.string.support_onyx_save_failed_toast),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    val openKofiAction: () -> Unit = {
        val target = config.kofiUrl.trim()
        if (SupportOnyxManager.isValidHttpsUrl(target)) {
            runCatching {
                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(target))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
            }
        }
    }

    BackHandler(onBack = onDismiss)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BackHandler(onBack = onDismiss)
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.scrimColor.copy(alpha = colors.scrimColor.alpha * enterProgress.value))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            val sheetShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
            val maxSheetHeight = (maxHeight * 0.90f).coerceAtLeast(240.dp)

            val dragDismissModifier = Modifier.pointerInput(dismissThresholdPx) {
                detectVerticalDragGestures(
                    onVerticalDrag = { change, dragAmount ->
                        change.consume()
                        val next = (dragOffsetY.value + dragAmount).coerceAtLeast(0f)
                        scope.launch { dragOffsetY.snapTo(next) }
                    },
                    onDragEnd = {
                        if (dragOffsetY.value >= dismissThresholdPx) {
                            onDismiss()
                        } else {
                            scope.launch {
                                dragOffsetY.animateTo(0f, tween(durationMillis = 180))
                            }
                        }
                    },
                    onDragCancel = {
                        scope.launch {
                            dragOffsetY.animateTo(0f, tween(durationMillis = 180))
                        }
                    }
                )
            }

            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .heightIn(max = maxSheetHeight)
                    .graphicsLayer {
                        val hiddenOffset = size.height.coerceAtLeast(1f)
                        translationY = (1f - enterProgress.value) * hiddenOffset + dragOffsetY.value
                    }
                    .clip(sheetShape)
                    .background(colors.containerColor)
                    .background(
                        Brush.verticalGradient(
                            0.0f to colors.topWashColor,
                            0.36f to Color.Transparent,
                            1.0f to Color.Transparent
                        )
                    )
                    .border(colors.borderWidth, colors.borderColor, sheetShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    )
                    .navigationBarsPadding()
                    .testTag("support_onyx_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 10.dp, bottom = 18.dp)
                ) {
                    // Drag handle
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(dragDismissModifier)
                            .padding(top = 2.dp, bottom = 8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 38.dp, height = 4.dp)
                                .clip(CircleShape)
                                .background(colors.dragHandleColor)
                        )
                    }

                    // Header row (draggable) with compact close button
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(dragDismissModifier)
                            .padding(start = 22.dp, end = 10.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.badgeBg)
                                .then(
                                    if (colors.badgeBorderWidth > 0.dp) {
                                        Modifier.border(
                                            colors.badgeBorderWidth,
                                            colors.badgeBorder,
                                            RoundedCornerShape(12.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Favorite,
                                contentDescription = null,
                                tint = colors.badgeFg,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = stringResource(R.string.support_onyx_title),
                            fontFamily = SpaceGroteskFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            lineHeight = 25.sp,
                            color = colors.titleColor,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("support_onyx_close_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(R.string.support_onyx_close_cd),
                                tint = colors.mutedColor,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Scrollable body
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 22.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.support_onyx_body),
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = colors.bodyColor,
                            modifier = Modifier.fillMaxWidth()
                        )

                        val hasUpi = config.upiId.isNotBlank()
                        val showQr = hasUpi && qrSource != SupportQrSource.HIDDEN

                        if (hasUpi) {
                            if (showQr) {
                                Spacer(modifier = Modifier.height(16.dp))
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .widthIn(max = 210.dp)
                                        .heightIn(min = 140.dp, max = 250.dp)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(Color.White)
                                        .border(
                                            colors.qrCardBorderWidth,
                                            colors.qrCardBorderColor,
                                            RoundedCornerShape(20.dp)
                                        )
                                        .padding(12.dp)
                                ) {
                                    val bmp = qrImageBitmap
                                    if (bmp != null) {
                                        Image(
                                            bitmap = bmp,
                                            contentDescription = stringResource(R.string.support_onyx_qr_cd),
                                            contentScale = ContentScale.Fit,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    } else {
                                        CircularProgressIndicator(
                                            strokeWidth = 2.dp,
                                            color = colors.primaryBtnBg,
                                            modifier = Modifier.size(24.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            // Tappable UPI ID pill
                            val pillShape = RoundedCornerShape(14.dp)
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .clip(pillShape)
                                    .background(colors.innerCardColor)
                                    .border(colors.borderWidth, colors.borderColor, pillShape)
                                    .clickable(onClick = copyUpiAction)
                                    .padding(horizontal = 14.dp, vertical = 10.dp)
                                    .testTag("support_onyx_upi_pill")
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = stringResource(R.string.support_onyx_upi_region_label),
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = colors.mutedColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = config.upiId,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.titleColor,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Icon(
                                    imageVector = if (copiedFeedback) {
                                        Icons.Filled.Check
                                    } else {
                                        Icons.Filled.ContentCopy
                                    },
                                    contentDescription = stringResource(R.string.support_onyx_copy_upi_button),
                                    tint = if (copiedFeedback) colors.primaryBtnBg else colors.mutedColor,
                                    modifier = Modifier.size(18.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            // Side-by-side equal-width buttons (Copy UPI spans full width if QR hidden)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Button(
                                    onClick = copyUpiAction,
                                    shape = colors.buttonShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colors.primaryBtnBg,
                                        contentColor = colors.primaryBtnFg
                                    ),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("support_onyx_copy_upi_button")
                                ) {
                                    Icon(
                                        imageVector = if (copiedFeedback) {
                                            Icons.Filled.Check
                                        } else {
                                            Icons.Filled.ContentCopy
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(17.dp)
                                    )
                                    Spacer(modifier = Modifier.width(7.dp))
                                    Text(
                                        text = stringResource(
                                            if (copiedFeedback) {
                                                R.string.support_onyx_copied_button
                                            } else {
                                                R.string.support_onyx_copy_upi_button
                                            }
                                        ),
                                        fontFamily = SpaceGroteskFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                if (showQr) {
                                    Button(
                                        onClick = saveQrAction,
                                        enabled = !isSavingQr,
                                        shape = colors.buttonShape,
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = colors.secondaryBtnBg,
                                            contentColor = colors.secondaryBtnFg,
                                            disabledContainerColor = colors.secondaryBtnBg.copy(alpha = 0.65f),
                                            disabledContentColor = colors.secondaryBtnFg.copy(alpha = 0.65f)
                                        ),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .then(
                                                if (colors.secondaryBtnBorder != Color.Transparent) {
                                                    Modifier.border(
                                                        colors.borderWidth,
                                                        colors.secondaryBtnBorder,
                                                        colors.buttonShape
                                                    )
                                                } else {
                                                    Modifier
                                                }
                                            )
                                            .testTag("support_onyx_save_qr_button")
                                    ) {
                                        if (isSavingQr) {
                                            CircularProgressIndicator(
                                                strokeWidth = 2.dp,
                                                color = colors.secondaryBtnFg,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (savedFeedback) {
                                                    Icons.Filled.Check
                                                } else {
                                                    Icons.Filled.Download
                                                },
                                                contentDescription = null,
                                                modifier = Modifier.size(17.dp)
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(7.dp))
                                        Text(
                                            text = stringResource(
                                                if (savedFeedback) {
                                                    R.string.support_onyx_saved_button
                                                } else {
                                                    R.string.support_onyx_save_qr_button
                                                }
                                            ),
                                            fontFamily = SpaceGroteskFontFamily,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }

                        if (config.kofiUrl.isNotBlank() && SupportOnyxManager.isValidHttpsUrl(config.kofiUrl)) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = openKofiAction,
                                shape = colors.buttonShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.secondaryBtnBg,
                                    contentColor = colors.secondaryBtnFg
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .then(
                                        if (colors.secondaryBtnBorder != Color.Transparent) {
                                            Modifier.border(
                                                colors.borderWidth,
                                                colors.secondaryBtnBorder,
                                                colors.buttonShape
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .testTag("support_onyx_kofi_button")
                            ) {
                                Text(
                                    text = stringResource(R.string.support_onyx_kofi_button),
                                    fontFamily = SpaceGroteskFontFamily,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(7.dp))
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        if (hasUpi) {
                            Spacer(modifier = Modifier.height(12.dp))
                            val footerText = if (config.verifiedBankName.isNotBlank()) {
                                stringResource(
                                    R.string.support_onyx_footer_with_name,
                                    config.verifiedBankName
                                )
                            } else {
                                stringResource(R.string.support_onyx_footer_plain)
                            }
                            Text(
                                text = footerText,
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                textAlign = TextAlign.Center,
                                color = colors.mutedColor,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }
            }
        }
    }
}
