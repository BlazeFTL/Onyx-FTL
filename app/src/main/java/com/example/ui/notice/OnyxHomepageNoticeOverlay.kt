package com.example.ui.notice

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.model.AppBaseThemeMode
import com.example.model.AppUiTheme
import com.example.notice.HomepageNoticeActionType
import com.example.notice.HomepageNoticeButton
import com.example.notice.HomepageNoticeIcon
import com.example.notice.HomepageNoticeManifest
import com.example.notice.HomepageNoticeSize
import com.example.ui.components.rememberOnyxReducedMotion
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalOnyxThemeState
import com.example.ui.theme.OnyxThemeState
import com.example.ui.theme.SpaceGroteskFontFamily
import kotlinx.coroutines.launch
import java.util.Locale

@Immutable
private data class HomepageNoticeColors(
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
    val dividerColor: Color,
    val topWashColor: Color,
    val accentTint: Color,
    val dragHandleColor: Color,
    val scrimColor: Color
)

private fun resolveHomepageNoticeColors(onyxTheme: OnyxThemeState): HomepageNoticeColors {
    val isLight = onyxTheme.isLightTheme
    val scrim = if (isLight) Color.Black.copy(alpha = 0.34f) else Color.Black.copy(alpha = 0.62f)

    return when {
        onyxTheme.isMaterialExpressive || onyxTheme.isMaterialTonalSurfaceActive -> {
            val outline = onyxTheme.m3OutlineVariant.copy(alpha = if (isLight) 0.55f else 0.45f)
            HomepageNoticeColors(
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
                dividerColor = onyxTheme.m3OutlineVariant.copy(alpha = 0.40f),
                topWashColor = onyxTheme.m3Primary.copy(alpha = if (isLight) 0.06f else 0.09f),
                accentTint = onyxTheme.m3Primary,
                dragHandleColor = onyxTheme.m3OnSurfaceVariant.copy(alpha = 0.40f),
                scrimColor = scrim
            )
        }

        onyxTheme.isAureoleTheme -> {
            HomepageNoticeColors(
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
                dividerColor = onyxTheme.hairlineDividerColor,
                topWashColor = onyxTheme.accentColor.copy(alpha = if (isLight) 0.09f else 0.12f),
                accentTint = onyxTheme.accentColor,
                dragHandleColor = onyxTheme.secondaryTextColor.copy(alpha = 0.36f),
                scrimColor = scrim
            )
        }

        onyxTheme.appUiTheme == AppUiTheme.OBSIDIAN_WIREFRAME -> {
            HomepageNoticeColors(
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
                dividerColor = onyxTheme.hairlineDividerColor,
                topWashColor = Color.Transparent,
                accentTint = onyxTheme.accentColor,
                dragHandleColor = onyxTheme.glassBorderColor.copy(alpha = 0.72f),
                scrimColor = scrim
            )
        }

        onyxTheme.baseThemeMode == AppBaseThemeMode.AMOLED ||
            onyxTheme.appUiTheme == AppUiTheme.PURE_ONYX -> {
            HomepageNoticeColors(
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
                dividerColor = onyxTheme.hairlineDividerColor,
                topWashColor = onyxTheme.accentColor.copy(alpha = 0.11f),
                accentTint = onyxTheme.accentColor,
                dragHandleColor = Color.White.copy(alpha = 0.28f),
                scrimColor = scrim
            )
        }

        onyxTheme.appUiTheme == AppUiTheme.DYNAMIC_CINEMA -> {
            HomepageNoticeColors(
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
                dividerColor = onyxTheme.hairlineDividerColor,
                topWashColor = onyxTheme.dynamicCinemaAmbientColor.copy(alpha = if (isLight) 0.08f else 0.12f),
                accentTint = onyxTheme.accentColor,
                dragHandleColor = onyxTheme.secondaryTextColor.copy(alpha = 0.36f),
                scrimColor = scrim
            )
        }

        else -> {
            // PURE_GLASS, SMOKED_HORIZON, CARBON_SLATE, MIDNIGHT_OBSIDIAN, TUNGSTEN_NOIR, Light mode
            HomepageNoticeColors(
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
                dividerColor = onyxTheme.hairlineDividerColor,
                topWashColor = onyxTheme.accentColor.copy(alpha = if (isLight) 0.08f else 0.11f),
                accentTint = onyxTheme.accentColor,
                dragHandleColor = onyxTheme.secondaryTextColor.copy(alpha = 0.36f),
                scrimColor = scrim
            )
        }
    }
}

private fun resolveNoticeIcon(icon: HomepageNoticeIcon): ImageVector? {
    return when (icon) {
        HomepageNoticeIcon.NONE -> null
        HomepageNoticeIcon.HEART -> Icons.Filled.Favorite
        HomepageNoticeIcon.SPARKLES -> Icons.Filled.AutoAwesome
        HomepageNoticeIcon.MEGAPHONE -> Icons.Filled.Campaign
        HomepageNoticeIcon.INFO -> Icons.Filled.Info
        HomepageNoticeIcon.GIFT -> Icons.Filled.CardGiftcard
    }
}

private fun resolveDefaultMaxHeightFraction(size: HomepageNoticeSize): Float {
    return when (size) {
        HomepageNoticeSize.COMPACT -> 0.38f
        HomepageNoticeSize.STANDARD -> 0.62f
        HomepageNoticeSize.EXPANDED -> 0.82f
        HomepageNoticeSize.DIALOG -> 0.80f
    }
}

private fun resolveTitleFontSize(size: HomepageNoticeSize) = when (size) {
    HomepageNoticeSize.COMPACT -> 17.sp
    HomepageNoticeSize.STANDARD,
    HomepageNoticeSize.DIALOG -> 20.sp
    HomepageNoticeSize.EXPANDED -> 22.sp
}

private fun resolveTitleLineHeight(size: HomepageNoticeSize) = when (size) {
    HomepageNoticeSize.COMPACT -> 22.sp
    HomepageNoticeSize.STANDARD,
    HomepageNoticeSize.DIALOG -> 25.sp
    HomepageNoticeSize.EXPANDED -> 28.sp
}

@Composable
fun OnyxHomepageNoticeOverlay(
    manifest: HomepageNoticeManifest,
    onIgnore: () -> Unit,
    onDismiss: () -> Unit,
    onButtonClick: (HomepageNoticeButton) -> Unit
) {
    val onyxTheme = LocalOnyxThemeState.current
    val colors = remember(onyxTheme) { resolveHomepageNoticeColors(onyxTheme) }
    val reducedMotion = rememberOnyxReducedMotion()
    val effectiveMaxFraction = if (manifest.maxHeightFraction > 0f) {
        manifest.maxHeightFraction.coerceIn(0.25f, 0.88f)
    } else {
        resolveDefaultMaxHeightFraction(manifest.size)
    }

    if (manifest.size == HomepageNoticeSize.DIALOG) {
        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                usePlatformDefaultWidth = false
            )
        ) {
            BoxWithConstraints(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp)
            ) {
                val maxDialogHeight = (maxHeight * effectiveMaxFraction).coerceAtLeast(180.dp)
                val dialogShape = RoundedCornerShape(26.dp)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 420.dp)
                        .heightIn(max = maxDialogHeight)
                        .clip(dialogShape)
                        .background(colors.containerColor)
                        .background(
                            Brush.verticalGradient(
                                0.0f to colors.topWashColor,
                                0.34f to Color.Transparent,
                                1.0f to Color.Transparent
                            )
                        )
                        .border(colors.borderWidth, colors.borderColor, dialogShape)
                        .testTag("onyx_homepage_notice_dialog")
                ) {
                    HomepageNoticeBodyContent(
                        manifest = manifest,
                        colors = colors,
                        contentHorizontalPadding = 22.dp,
                        contentTopPadding = 22.dp,
                        contentBottomPadding = 20.dp,
                        showDragHandle = false,
                        onIgnore = onIgnore,
                        onButtonClick = onButtonClick,
                        dragModifier = Modifier
                    )
                }
            }
        }
    } else {
        val enterProgress = remember { Animatable(if (reducedMotion) 1f else 0f) }
        val dragOffsetY = remember { Animatable(0f) }
        val scope = rememberCoroutineScope()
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

        Dialog(
            onDismissRequest = onDismiss,
            properties = DialogProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false
            )
        ) {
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
                val maxSheetHeight = (maxHeight * effectiveMaxFraction).coerceAtLeast(180.dp)
                val isCompact = manifest.size == HomepageNoticeSize.COMPACT
                val horizontalPad = if (isCompact) 18.dp else 22.dp
                val bottomPad = if (isCompact) 14.dp else 18.dp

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
                        .testTag("onyx_homepage_notice_sheet")
                ) {
                    HomepageNoticeBodyContent(
                        manifest = manifest,
                        colors = colors,
                        contentHorizontalPadding = horizontalPad,
                        contentTopPadding = 10.dp,
                        contentBottomPadding = bottomPad,
                        showDragHandle = true,
                        onIgnore = onIgnore,
                        onButtonClick = onButtonClick,
                        dragModifier = dragDismissModifier
                    )
                }
            }
        }
    }
}

@Composable
private fun HomepageNoticeBodyContent(
    manifest: HomepageNoticeManifest,
    colors: HomepageNoticeColors,
    contentHorizontalPadding: Dp,
    contentTopPadding: Dp,
    contentBottomPadding: Dp,
    showDragHandle: Boolean,
    onIgnore: () -> Unit,
    onButtonClick: (HomepageNoticeButton) -> Unit,
    dragModifier: Modifier
) {
    val isCompact = manifest.size == HomepageNoticeSize.COMPACT
    val iconVector = remember(manifest.icon) { resolveNoticeIcon(manifest.icon) }
    val activeLocale = LocalConfiguration.current.locales.let {
        if (it.isEmpty) Locale.getDefault() else it[0]
    }
    val ignoreText = manifest.ignoreLabel.ifBlank { "Ignore" }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = contentTopPadding, bottom = contentBottomPadding)
    ) {
        if (showDragHandle) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .then(dragModifier)
                    .padding(bottom = if (isCompact) 8.dp else 12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .width(38.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(colors.dragHandleColor)
                )
            }
        }

        // Scrollable content area so sticky bottom actions NEVER clip on small screens / large fonts
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f, fill = false)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = contentHorizontalPadding)
        ) {
            if (isCompact) {
                // Compact layout: inline icon + title + concise body
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (iconVector != null) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.badgeBg)
                                .then(
                                    if (colors.badgeBorderWidth > 0.dp && colors.badgeBorder != Color.Transparent) {
                                        Modifier.border(
                                            colors.badgeBorderWidth,
                                            colors.badgeBorder,
                                            RoundedCornerShape(10.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                        ) {
                            Icon(
                                imageVector = iconVector,
                                contentDescription = null,
                                tint = colors.accentTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        if (manifest.badge.isNotBlank()) {
                            Text(
                                text = manifest.badge.uppercase(activeLocale),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                                color = colors.badgeFg,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (manifest.title.isNotBlank()) {
                            Text(
                                text = manifest.title,
                                fontFamily = SpaceGroteskFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = resolveTitleFontSize(manifest.size),
                                lineHeight = resolveTitleLineHeight(manifest.size),
                                color = colors.titleColor,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
                if (manifest.body.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = manifest.body,
                        fontFamily = InterFontFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = colors.bodyColor
                    )
                }
                if (manifest.footerNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = manifest.footerNote,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = colors.mutedColor
                    )
                }
            } else {
                // Standard / Expanded / Dialog layout: badge + icon row, title, body, bullets card, footerNote
                if (manifest.badge.isNotBlank() || iconVector != null) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (showDragHandle) dragModifier else Modifier)
                    ) {
                        if (manifest.badge.isNotBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(50))
                                    .background(colors.badgeBg)
                                    .then(
                                        if (colors.badgeBorderWidth > 0.dp && colors.badgeBorder != Color.Transparent) {
                                            Modifier.border(
                                                colors.badgeBorderWidth,
                                                colors.badgeBorder,
                                                RoundedCornerShape(50)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 11.dp, vertical = 5.dp)
                                    .testTag("homepage_notice_badge")
                            ) {
                                if (iconVector != null) {
                                    Icon(
                                        imageVector = iconVector,
                                        contentDescription = null,
                                        tint = colors.accentTint,
                                        modifier = Modifier.size(13.dp)
                                    )
                                }
                                Text(
                                    text = manifest.badge.uppercase(activeLocale),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.5.sp,
                                    letterSpacing = 0.8.sp,
                                    color = colors.badgeFg,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        } else if (iconVector != null) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(RoundedCornerShape(11.dp))
                                    .background(colors.badgeBg)
                                    .then(
                                        if (colors.badgeBorderWidth > 0.dp && colors.badgeBorder != Color.Transparent) {
                                            Modifier.border(
                                                colors.badgeBorderWidth,
                                                colors.badgeBorder,
                                                RoundedCornerShape(11.dp)
                                            )
                                        } else {
                                            Modifier
                                        }
                                    )
                            ) {
                                Icon(
                                    imageVector = iconVector,
                                    contentDescription = null,
                                    tint = colors.accentTint,
                                    modifier = Modifier.size(19.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                if (manifest.title.isNotBlank()) {
                    Text(
                        text = manifest.title,
                        fontFamily = SpaceGroteskFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = resolveTitleFontSize(manifest.size),
                        lineHeight = resolveTitleLineHeight(manifest.size),
                        color = colors.titleColor,
                        modifier = Modifier.testTag("homepage_notice_title")
                    )
                }

                if (manifest.body.isNotBlank()) {
                    if (manifest.title.isNotBlank()) Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = manifest.body,
                        fontFamily = InterFontFamily,
                        fontSize = 13.5.sp,
                        lineHeight = 19.5.sp,
                        color = colors.bodyColor,
                        modifier = Modifier.testTag("homepage_notice_body")
                    )
                }

                if (manifest.bullets.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(colors.innerCardColor)
                            .border(0.8.dp, colors.borderColor, RoundedCornerShape(16.dp))
                            .padding(horizontal = 14.dp, vertical = 12.dp)
                    ) {
                        manifest.bullets.forEach { bullet ->
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(9.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(
                                    modifier = Modifier
                                        .padding(top = 7.dp)
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(colors.accentTint)
                                )
                                Text(
                                    text = bullet,
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.5.sp,
                                    lineHeight = 19.5.sp,
                                    color = colors.titleColor,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                if (manifest.footerNote.isNotBlank()) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = manifest.footerNote,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp,
                        color = colors.mutedColor
                    )
                }
            }
        }

        // Sticky bottom action bar
        Spacer(modifier = Modifier.height(if (isCompact) 12.dp else 14.dp))
        if (!isCompact) {
            HorizontalDivider(
                thickness = 0.75.dp,
                color = colors.dividerColor,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }

        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = contentHorizontalPadding)
        ) {
            val primary = manifest.primaryButton
            val secondary = manifest.secondaryButton

            if (isCompact) {
                // Single bottom row: [Ignore] + [Primary]
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    NoticeSecondaryButton(
                        label = ignoreText,
                        colors = colors,
                        onClick = onIgnore,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("homepage_notice_ignore_button")
                    )
                    if (primary != null) {
                        NoticePrimaryButton(
                            button = primary,
                            colors = colors,
                            onClick = { onButtonClick(primary) },
                            modifier = Modifier
                                .weight(1.15f)
                                .testTag("homepage_notice_primary_button")
                        )
                    }
                }
            } else {
                if (secondary != null) {
                    NoticeSecondaryButton(
                        label = secondary.label,
                        colors = colors,
                        onClick = { onButtonClick(secondary) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("homepage_notice_secondary_button")
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    NoticeSecondaryButton(
                        label = ignoreText,
                        colors = colors,
                        onClick = onIgnore,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("homepage_notice_ignore_button")
                    )
                    if (primary != null) {
                        NoticePrimaryButton(
                            button = primary,
                            colors = colors,
                            onClick = { onButtonClick(primary) },
                            modifier = Modifier
                                .weight(1.25f)
                                .testTag("homepage_notice_primary_button")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NoticePrimaryButton(
    button: HomepageNoticeButton,
    colors: HomepageNoticeColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val trailingIcon = when (button.action) {
        HomepageNoticeActionType.OPEN_URL -> Icons.AutoMirrored.Filled.OpenInNew
        HomepageNoticeActionType.COPY_TEXT -> Icons.Filled.ContentCopy
        HomepageNoticeActionType.OPEN_SUPPORT_SHEET -> null
    }
    Button(
        onClick = onClick,
        shape = colors.buttonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = colors.primaryBtnBg,
            contentColor = colors.primaryBtnFg
        ),
        modifier = modifier.heightIn(min = 48.dp)
    ) {
        Text(
            text = button.label,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (trailingIcon != null) {
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = trailingIcon,
                contentDescription = null,
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun NoticeSecondaryButton(
    label: String,
    colors: HomepageNoticeColors,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val borderMod = if (colors.secondaryBtnBorder != Color.Transparent) {
        Modifier.border(0.95.dp, colors.secondaryBtnBorder, colors.buttonShape)
    } else {
        Modifier
    }
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(colors.buttonShape)
            .background(colors.secondaryBtnBg)
            .then(borderMod)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 14.sp,
            color = colors.secondaryBtnFg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
