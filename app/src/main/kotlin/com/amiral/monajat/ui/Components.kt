package com.amiral.monajat.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun AppCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val p = palette
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(bottom = 14.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(p.surface)
            .border(1.dp, p.line, RoundedCornerShape(20.dp))
            .padding(18.dp),
        content = content,
    )
}

@Composable
fun CardTitle(text: String, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = palette.text, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) {
    Text(
        text, fontSize = 12.sp, color = palette.muted, lineHeight = 21.sp,
        modifier = modifier.padding(top = 8.dp),
    )
}

@Composable
fun SettingRow(
    title: String,
    desc: String? = null,
    modifier: Modifier = Modifier,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.text)
            if (desc != null) Text(desc, fontSize = 12.5.sp, color = palette.muted, lineHeight = 20.sp, modifier = Modifier.padding(top = 2.dp))
        }
        trailing()
    }
    Divider()
}

@Composable
fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(palette.line.copy(alpha = 0.7f)))
}

@Composable
fun Badge(text: String, modifier: Modifier = Modifier, danger: Boolean = false, muted: Boolean = false) {
    val p = palette
    val bg = when {
        danger -> p.danger.copy(alpha = 0.15f)
        muted -> p.surface2
        else -> p.goldSoft
    }
    val fg = when {
        danger -> p.danger
        muted -> p.muted
        else -> p.gold
    }
    Text(
        text, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = fg, maxLines = 1,
        modifier = modifier.clip(RoundedCornerShape(20.dp)).background(bg).padding(horizontal = 10.dp, vertical = 3.dp),
    )
}

@Composable
fun GoldSwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val p = palette
    Switch(
        checked = checked,
        onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = Color.White,
            checkedTrackColor = p.gold,
            checkedBorderColor = p.gold,
            uncheckedThumbColor = Color.White,
            uncheckedTrackColor = p.line,
            uncheckedBorderColor = p.line,
        ),
    )
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val p = palette
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) p.gold else p.line)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, danger: Boolean = false, onClick: () -> Unit) {
    val p = palette
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(p.surface2)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text, color = if (danger) p.danger else p.text, fontWeight = FontWeight.Medium,
            fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun SmallIconButton(label: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    val p = palette
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(p.surface2)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label, fontSize = 13.sp,
            color = (if (danger) p.danger else p.muted).copy(alpha = if (enabled) 1f else 0.35f),
        )
    }
}

/** − value + control used for gaps. */
@Composable
fun Stepper(value: String, onMinus: () -> Unit, onPlus: () -> Unit) {
    val p = palette
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        StepButton("+", onPlus)
        Text(
            value, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = p.text,
            modifier = Modifier.width(92.dp), maxLines = 2,
            style = TextStyle(textAlign = androidx.compose.ui.text.style.TextAlign.Center),
        )
        StepButton("−", onMinus)
    }
}

@Composable
private fun StepButton(label: String, onClick: () -> Unit) {
    val p = palette
    Box(
        Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(p.surface2)
            .border(1.dp, p.line, RoundedCornerShape(12.dp)).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Text(label, fontSize = 18.sp, color = p.text) }
}

@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    val p = palette
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.surface2).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEachIndexed { i, label ->
            val sel = i == selected
            Box(
                Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                    .background(if (sel) p.surface else Color.Transparent)
                    .clickable { onSelect(i) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label, fontSize = 13.sp,
                    fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal,
                    color = if (sel) p.gold else p.muted,
                )
            }
        }
    }
}

@Composable
fun RadioDot(selected: Boolean) {
    val p = palette
    Box(
        Modifier.size(20.dp).border(2.dp, if (selected) p.gold else p.muted, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Box(Modifier.size(10.dp).clip(CircleShape).background(p.gold))
    }
}

@Composable
fun Chip(text: String, ok: Boolean = false, danger: Boolean = false, onSurface: Boolean = false) {
    val p = palette
    val bg = when {
        ok || danger -> if (onSurface) p.surface else p.goldSoft
        else -> if (onSurface) p.surface else p.surface2
    }
    val fg = when {
        danger -> p.danger
        ok -> p.gold
        else -> p.muted
    }
    Text(
        text, fontSize = 10.5.sp, color = fg, fontWeight = if (ok) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(bg).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

@Composable
fun WarnBox(text: String) {
    val p = palette
    Text(
        text, fontSize = 12.5.sp, lineHeight = 22.sp, color = p.text,
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp)
            .clip(RoundedCornerShape(14.dp)).background(p.danger.copy(alpha = 0.12f))
            .border(BorderStroke(1.dp, p.danger), RoundedCornerShape(14.dp)).padding(12.dp),
    )
}

@Composable
fun VSpace(h: Int) = Spacer(Modifier.height(h.dp))

/** App playback volume, 0..100 %. Independent of the phone's volume keys (see PlaybackService). */
@Composable
fun VolumeControl(percent: Int, onChange: (Int) -> Unit) {
    val p = palette
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (percent == 0) "🔇" else if (percent < 50) "🔉" else "🔊", fontSize = 22.sp)
        Slider(
            value = percent / 100f,
            onValueChange = { onChange((it * 100f).toInt().coerceIn(0, 100)) },
            valueRange = 0f..1f,
            modifier = Modifier.weight(1f),
            colors = SliderDefaults.colors(
                thumbColor = p.gold,
                activeTrackColor = p.gold,
                inactiveTrackColor = p.line,
            ),
        )
        Text(
            "${percent.toString().map { '۰' + (it - '0') }.joinToString("")}٪",
            fontWeight = FontWeight.Bold, fontSize = 15.sp, color = p.text, modifier = Modifier.width(48.dp),
        )
    }
}
