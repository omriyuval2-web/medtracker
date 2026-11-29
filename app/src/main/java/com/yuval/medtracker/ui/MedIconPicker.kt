package com.yuval.medtracker.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.R
import com.yuval.medtracker.data.DoseUnits
import com.yuval.medtracker.data.ICON_COLORS
import com.yuval.medtracker.data.IconShape
import com.yuval.medtracker.data.IconSize
import com.yuval.medtracker.data.MedIcon
import com.yuval.medtracker.data.Medication

@Composable
fun shapeName(s: IconShape): String = stringResource(
    when (s) {
        IconShape.ROUND -> R.string.icon_shape_round
        IconShape.OVAL -> R.string.icon_shape_oval
        IconShape.CAPSULE -> R.string.icon_shape_capsule
        IconShape.BOTTLE -> R.string.icon_shape_bottle
        IconShape.DROP -> R.string.icon_shape_drop
    },
)

@Composable
fun sizeName(s: IconSize): String = stringResource(
    when (s) {
        IconSize.SMALL -> R.string.icon_size_small
        IconSize.MEDIUM -> R.string.icon_size_medium
        IconSize.LARGE -> R.string.icon_size_large
    },
)

@Composable
fun colorName(key: String): String = stringResource(
    when (key) {
        "white" -> R.string.icon_color_white
        "yellow" -> R.string.icon_color_yellow
        "brown" -> R.string.icon_color_brown
        "pink" -> R.string.icon_color_pink
        "blue" -> R.string.icon_color_blue
        "orange" -> R.string.icon_color_orange
        "red" -> R.string.icon_color_red
        "green" -> R.string.icon_color_green
        "purple" -> R.string.icon_color_purple
        "grey" -> R.string.icon_color_grey
        else -> R.string.icon_color_black
    },
)

/**
 * The medication page's "Appearance" section: shape (or none), size and colour, with a preview
 * of the icon next to the name and as a dose. [unit] is the page's default unit, for the preview.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MedIconPicker(name: String, unit: String, icon: MedIcon?, onChange: (MedIcon?) -> Unit) {
    SectionTitle(stringResource(R.string.icon_title))
    Text(stringResource(R.string.icon_hint), style = MaterialTheme.typography.bodySmall)

    // Preview: next to the name, and as a dose.
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                MedIconView(icon, 44.dp)
                Spacer(Modifier.width(12.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(name.ifBlank { stringResource(R.string.editmed_name) }, style = MaterialTheme.typography.titleMedium)
                if (icon == null) Text(stringResource(R.string.icon_none_preview), style = MaterialTheme.typography.bodySmall)
            }
            if (icon != null) {
                val sample = previewMed(name, unit, icon)
                val dose = if (DoseUnits.isPillUnit(unit) || DoseUnits.isDropUnit(unit)) "2" else "1"
                DoseIcons(sample, dose, unit, 20.dp)
            }
        }
    }

    Text(stringResource(R.string.icon_shape), style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilterChip(selected = icon == null, onClick = { onChange(null) }, label = { Text(stringResource(R.string.icon_shape_none)) })
        IconShape.entries.forEach { s ->
            FilterChip(
                selected = icon?.shape == s,
                onClick = {
                    onChange(
                        if (s == IconShape.DROP) MedIcon(s, IconSize.LARGE, "blue")
                        else (icon?.takeIf { it.shape != IconShape.DROP } ?: MedIcon(s, IconSize.MEDIUM, "white"))
                            .copy(shape = s, color2 = if (s == IconShape.CAPSULE) icon?.color2 ?: "white" else null),
                    )
                },
                leadingIcon = { MedIconView(MedIcon(s, IconSize.LARGE, icon?.color ?: "white", if (s == IconShape.CAPSULE) icon?.color2 ?: "blue" else null), 22.dp) },
                label = { Text(shapeName(s)) },
            )
        }
    }
    // Drops are just drops: no size or colour to choose.
    if (icon == null || icon.shape == IconShape.DROP) return

    Text(stringResource(R.string.icon_size), style = MaterialTheme.typography.labelLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        IconSize.entries.forEach { sz ->
            FilterChip(
                selected = icon.size == sz,
                onClick = { onChange(icon.copy(size = sz)) },
                leadingIcon = { MedIconView(icon.copy(size = sz), 26.dp) },
                label = { Text(sizeName(sz)) },
            )
        }
    }

    val capsule = icon.shape == IconShape.CAPSULE
    ColorRow(
        label = stringResource(if (capsule) R.string.icon_color_first else R.string.icon_color, colorName(icon.color)),
        selected = icon.color,
        onPick = { onChange(icon.copy(color = it)) },
    )
    if (capsule) {
        val second = icon.color2 ?: icon.color
        ColorRow(
            label = stringResource(R.string.icon_color_second, colorName(second)),
            selected = second,
            onPick = { onChange(icon.copy(color2 = it)) },
        )
    }
}

private fun previewMed(name: String, unit: String, icon: MedIcon) =
    Medication("", name, null, unit, emptyList(), "", null, null, null, false, true, emptyMap(), icon)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorRow(label: String, selected: String, onPick: (String) -> Unit) {
    Text(label, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ICON_COLORS.forEach { key ->
            val isOn = key == selected
            val fill = iconColor(key)
            val name = colorName(key)
            Box(
                Modifier
                    .size(40.dp)
                    .border(if (isOn) 3.dp else 1.dp, if (isOn) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline, CircleShape)
                    .padding(if (isOn) 5.dp else 3.dp)
                    .background(fill, CircleShape)
                    .clickable { onPick(key) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center,
            ) {
                if (isOn) {
                    val dark = fill.red + fill.green + fill.blue < 1.6f
                    Icon(Icons.Filled.Check, contentDescription = null, tint = if (dark) Color.White else Color(0xFF212121), modifier = Modifier.size(20.dp))
                }
            }
        }
    }
}

/** Keeps a chosen icon across screen rotation: "shape|size|color|color2" ("" = no icon). */
val MedIconSaver = androidx.compose.runtime.saveable.Saver<MedIcon?, String>(
    save = { i -> if (i == null) "" else listOf(i.shape.key, i.size.key, i.color, i.color2 ?: "").joinToString("|") },
    restore = { s ->
        if (s.isEmpty()) null else s.split("|").let { p ->
            MedIcon.fromMap(mapOf("shape" to p.getOrNull(0), "size" to p.getOrNull(1), "color" to p.getOrNull(2), "color2" to p.getOrNull(3)?.ifEmpty { null }))
        }
    },
)
