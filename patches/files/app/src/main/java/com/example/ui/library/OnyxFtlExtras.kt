package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val LocalOnyxShowFolderPath = compositionLocalOf { true }

internal var onyxHiddenVideoMenu by mutableStateOf(emptySet<String>())

@Composable
internal fun OnyxSubtitleChip(tag: String, modifier: Modifier = Modifier) {
    Text(
        text = tag,
        color = Color.White,
        fontSize = 10.sp,
        lineHeight = 12.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        modifier = modifier
            .clip(RoundedCornerShape(2.dp))
            .background(Color(0xFF43DA86))
            .padding(horizontal = 3.dp)
            .testTag("video_subtitle_tag_pill")
    )
}

internal fun formatOnyxFolderPath(path: String): String {
    val clean = path.replace('\\', '/').trimEnd('/')
    if (!clean.startsWith("/")) return ""
    if (clean.startsWith("/storage/emulated/")) {
        val rest = clean.removePrefix("/storage/emulated/").substringAfter('/', "")
        return if (rest.isEmpty()) "Internal" else "Internal/$rest"
    }
    if (clean.startsWith("/storage/")) {
        val rest = clean.removePrefix("/storage/").substringAfter('/', "")
        return if (rest.isEmpty()) "SD card" else "SD card/$rest"
    }
    return clean
}

@Composable
internal fun OnyxFolderPathLine(path: String, color: Color, fontSize: TextUnit, fontFamily: FontFamily?) {
    if (!LocalOnyxShowFolderPath.current) return
    val label = remember(path) { formatOnyxFolderPath(path) }
    if (label.isEmpty()) return
    Text(
        text = label,
        color = color,
        fontSize = fontSize,
        fontFamily = fontFamily,
        maxLines = 1,
        overflow = TextOverflow.StartEllipsis,
        modifier = Modifier.fillMaxWidth()
    )
}
