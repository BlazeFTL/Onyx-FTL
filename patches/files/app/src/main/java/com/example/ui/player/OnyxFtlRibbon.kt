package com.example.ui.player

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.QuickActionItem
import com.example.ui.theme.LocalOnyxThemeState
import com.example.ui.theme.SpaceGroteskFontFamily

private const val KEY_HIDDEN_RIBBON = "hidden_ribbon"

private var hiddenRibbonState by mutableStateOf<Set<String>?>(null)

private fun ribbonPrefs(context: Context) =
    context.getSharedPreferences("onyx_ftl", Context.MODE_PRIVATE)

internal fun onyxHiddenRibbon(context: Context): Set<String> =
    hiddenRibbonState ?: ribbonPrefs(context).getStringSet(KEY_HIDDEN_RIBBON, null).orEmpty()

private fun setRibbonItemHidden(context: Context, id: String, hidden: Boolean) {
    val current = onyxHiddenRibbon(context)
    val next = if (hidden) current + id else current - id
    hiddenRibbonState = next
    ribbonPrefs(context).edit().putStringSet(KEY_HIDDEN_RIBBON, next).apply()
}

@Composable
internal fun OnyxRibbonHideSection(tools: List<QuickActionItem>) {
    if (tools.isEmpty()) return
    val context = LocalContext.current
    val accent = LocalOnyxThemeState.current.cinemaSafeAccent
    var expanded by rememberSaveable { mutableStateOf(false) }
    val hidden = onyxHiddenRibbon(context)
    val shownCount = tools.count { it.id !in hidden }

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(vertical = 14.dp)
                .testTag("row_hide_shortcuts")
        ) {
            Text(
                text = stringResource(R.string.tools_hide_shortcuts),
                fontFamily = SpaceGroteskFontFamily,
                fontWeight = FontWeight.Medium,
                fontSize = 14.sp,
                color = Color.White,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (expanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.7f)
            )
        }
        if (expanded) {
            tools.chunked(2).forEach { pair ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    pair.forEach { item ->
                        val isHidden = item.id in hidden
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .weight(1f)
                                .toggleable(
                                    value = isHidden,
                                    enabled = isHidden || shownCount > 1,
                                    role = Role.Checkbox,
                                    onValueChange = { setRibbonItemHidden(context, item.id, it) }
                                )
                                .padding(vertical = 8.dp)
                                .testTag("hide_ribbon_${item.id}")
                        ) {
                            Checkbox(
                                checked = isHidden,
                                onCheckedChange = null,
                                colors = CheckboxDefaults.colors(
                                    checkedColor = accent,
                                    checkmarkColor = Color.Black,
                                    uncheckedColor = Color.White.copy(alpha = 0.6f)
                                )
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = item.localizedLabel(),
                                fontSize = 13.sp,
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}
