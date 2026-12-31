package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R

internal val LocalOnyxShowFolderPath = compositionLocalOf { true }
internal val LocalOnyxHiddenVideoMenu = compositionLocalOf<Set<String>> { emptySet() }

internal class OnyxVideoMenuEntry(val key: String, val titleRes: Int, val icon: ImageVector)

internal val OnyxVideoMenuEntries: List<OnyxVideoMenuEntry>
    get() = listOf(
        OnyxVideoMenuEntry("favorite", R.string.menu_add_to_favorites, Icons.Rounded.Favorite),
        OnyxVideoMenuEntry("playlist", R.string.menu_add_to_playlist, Icons.AutoMirrored.Filled.PlaylistAdd),
        OnyxVideoMenuEntry("vault", R.string.menu_lock_in_vault, Icons.Filled.Lock),
        OnyxVideoMenuEntry("pin", R.string.menu_pin_to_top, Icons.Filled.PushPin),
        OnyxVideoMenuEntry("share", R.string.action_share, Icons.Filled.Share),
        OnyxVideoMenuEntry("rename", R.string.action_rename, Icons.Filled.Edit),
        OnyxVideoMenuEntry("watched", R.string.menu_mark_watched, Icons.Filled.DoneAll),
        OnyxVideoMenuEntry("delete", R.string.action_delete, Icons.Filled.DeleteOutline),
        OnyxVideoMenuEntry("details", R.string.menu_file_details, Icons.Filled.Info)
    )

internal fun onyxHiddenVideoMenuSet(value: String): Set<String> =
    value.split(',').filterTo(HashSet()) { it.isNotEmpty() }

internal fun onyxToggleVideoMenu(value: String, key: String, visible: Boolean): String {
    val hidden = LinkedHashSet(onyxHiddenVideoMenuSet(value))
    if (visible) hidden.remove(key) else hidden.add(key)
    return hidden.joinToString(",")
}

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
internal fun OnyxFolderPathLine(path: String, color: Color, fontSize: TextUnit = 10.sp) {
    if (!LocalOnyxShowFolderPath.current) return
    val label = remember(path) { formatOnyxFolderPath(path) }
    if (label.isEmpty()) return
    Text(
        text = label,
        color = color.copy(alpha = 0.8f),
        fontSize = fontSize,
        lineHeight = fontSize * 1.3f,
        maxLines = 1,
        overflow = TextOverflow.StartEllipsis,
        modifier = Modifier.fillMaxWidth()
    )
}
