package com.yuval.medtracker.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yuval.medtracker.data.DosePicture
import com.yuval.medtracker.data.DoseUnits
import com.yuval.medtracker.data.IconShape
import com.yuval.medtracker.data.IconSize
import com.yuval.medtracker.data.MedIcon
import com.yuval.medtracker.data.Medication

/** The colour drawn for each stored colour key. */
fun iconColor(key: String?): Color = when (key) {
    "white" -> Color(0xFFFAFAFA)
    "yellow" -> Color(0xFFFFD54F)
    "brown" -> Color(0xFF8D6E63)
    "pink" -> Color(0xFFF48FB1)
    "blue" -> Color(0xFF64B5F6)
    "orange" -> Color(0xFFFFB74D)
    "red" -> Color(0xFFE57373)
    "green" -> Color(0xFF81C784)
    "purple" -> Color(0xFFBA68C8)
    "grey" -> Color(0xFFBDBDBD)
    "black" -> Color(0xFF424242)
    else -> Color(0xFFFAFAFA)
}

/** Every drop looks the same. */
private val STANDARD_DROP = MedIcon(IconShape.DROP, IconSize.LARGE, "blue")

/** Pills, tablets and capsules are drawn tilted: left end high, right end low. */
private const val PILL_TILT = 35f

private fun outlineFor(fill: Color): Color =
    if (fill.red + fill.green + fill.blue < 0.9f) Color(0xFF9E9E9E) else lerp(fill, Color.Black, 0.5f)

/** How much of the box each size fills, so small, medium and large look different side by side. */
private fun IconSize.scale() = when (this) {
    IconSize.SMALL -> 0.62f
    IconSize.MEDIUM -> 0.8f
    IconSize.LARGE -> 1f
}

/**
 * Draws a medication's icon in a square [box]. With [half], only the left half of a pill shape is
 * drawn (half a pill). Everything is drawn in code; no image is used or stored.
 */
@Composable
fun MedIconView(icon: MedIcon, box: Dp = 22.dp, half: Boolean = false, modifier: Modifier = Modifier) {
    Canvas(modifier.size(box)) { drawMedIcon(icon, half && icon.shape.isPill) }
}

private fun DrawScope.drawMedIcon(original: MedIcon, half: Boolean) {
    // Drops have no size or colour: always the same blue drop.
    val icon = if (original.shape == IconShape.DROP) STANDARD_DROP else original
    val w = size.minDimension
    val s = w * icon.size.scale()
    val c = Offset(size.width / 2, size.height / 2)
    val fill = iconColor(icon.color)
    val line = outlineFor(fill)
    val stroke = Stroke(width = (w / 16f).coerceAtLeast(1.5f))

    /**
     * Draws a pill shape lying along its long axis, then tilted (left end high, right end low).
     * The split line is across the middle; as half a pill when [half], only the left half is drawn.
     * [halfHeight] is how far the pill reaches above and below its middle.
     */
    fun pill(halfHeight: Float, body: DrawScope.() -> Unit) {
        rotate(PILL_TILT, c) {
            if (half) {
                clipRect(right = c.x) { body() }
                // The broken edge of the half pill, only as tall as the pill.
                drawLine(line, Offset(c.x, c.y - halfHeight), Offset(c.x, c.y + halfHeight), strokeWidth = stroke.width)
            } else body()
        }
    }

    /** Score line across the middle of a tablet, where it splits when halved. */
    fun score(halfHeight: Float) =
        drawLine(line.copy(alpha = 0.6f), Offset(c.x, c.y - halfHeight * 0.65f), Offset(c.x, c.y + halfHeight * 0.65f), strokeWidth = stroke.width * 0.8f)

    // Tilted shapes are a little smaller so their corners stay inside the box.
    val p = s * 0.9f
    when (icon.shape) {
        IconShape.ROUND -> pill(p * 0.42f) {
            val r = p * 0.42f
            drawCircle(fill, r, c)
            drawCircle(line, r, c, style = stroke)
            score(r)
        }
        IconShape.OVAL -> pill(p * 0.275f) {
            val sz = Size(p * 0.95f, p * 0.55f)
            val tl = Offset(c.x - sz.width / 2, c.y - sz.height / 2)
            drawOval(fill, tl, sz)
            drawOval(line, tl, sz, style = stroke)
            score(sz.height / 2)
        }
        IconShape.CAPSULE -> pill(p * 0.23f) {
            val sz = Size(p * 0.98f, p * 0.46f)
            val tl = Offset(c.x - sz.width / 2, c.y - sz.height / 2)
            val radius = CornerRadius(sz.height / 2, sz.height / 2)
            drawRoundRect(fill, tl, sz, radius)
            clipRect(left = c.x) { drawRoundRect(iconColor(icon.color2 ?: icon.color), tl, sz, radius) }
            drawRoundRect(line, tl, sz, radius, style = stroke)
            drawLine(line, Offset(c.x, tl.y), Offset(c.x, tl.y + sz.height), strokeWidth = stroke.width)
        }
        IconShape.BOTTLE -> {
            val bodyW = s * 0.56f
            val bodyH = s * 0.62f
            val bodyTop = c.y + s / 2 - bodyH
            val left = c.x - bodyW / 2
            val glass = Color(0xFFF5F5F5)
            val glassLine = Color(0xFF9E9E9E)
            // Neck and cap.
            val neckW = bodyW * 0.45f
            val capH = s * 0.16f
            val neckH = s * 0.1f
            drawRect(Color(0xFF757575), Offset(c.x - neckW * 0.65f, bodyTop - neckH - capH), Size(neckW * 1.3f, capH))
            drawRect(glass, Offset(c.x - neckW / 2, bodyTop - neckH), Size(neckW, neckH))
            drawRect(glassLine, Offset(c.x - neckW / 2, bodyTop - neckH), Size(neckW, neckH), style = stroke)
            // Body with the liquid in its colour.
            val r = CornerRadius(bodyW * 0.18f)
            drawRoundRect(glass, Offset(left, bodyTop), Size(bodyW, bodyH), r)
            val liquidTop = bodyTop + bodyH * 0.3f
            clipRect(top = liquidTop) { drawRoundRect(fill, Offset(left, bodyTop), Size(bodyW, bodyH), r) }
            drawRoundRect(glassLine, Offset(left, bodyTop), Size(bodyW, bodyH), r, style = stroke)
        }
        IconShape.DROP -> {
            val h = s * 0.9f
            val r = h * 0.3f
            val top = c.y - h / 2
            val cy = c.y + h / 2 - r
            val p = Path().apply {
                moveTo(c.x, top)
                cubicTo(c.x + r * 0.35f, top + h * 0.25f, c.x + r, cy - r * 0.6f, c.x + r, cy)
                arcTo(androidx.compose.ui.geometry.Rect(c.x - r, cy - r, c.x + r, cy + r), 0f, 180f, false)
                cubicTo(c.x - r, cy - r * 0.6f, c.x - r * 0.35f, top + h * 0.25f, c.x, top)
                close()
            }
            drawPath(p, fill)
            drawPath(p, line, style = stroke)
        }
    }
}

/** A medication's icon followed by a small gap, for putting in front of its name. Nothing when it has no icon. */
@Composable
fun MedIconLead(med: Medication?, box: Dp = 22.dp) {
    val icon = med?.icon ?: return
    MedIconView(icon, box)
    Spacer(Modifier.width(8.dp))
}

/** A medication's name with its icon in front (if it has one). */
@Composable
fun MedName(
    med: Medication?,
    name: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyLarge,
    fontWeight: FontWeight? = null,
    box: Dp = 22.dp,
) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        MedIconLead(med, box)
        Text(name, style = style, fontWeight = fontWeight)
    }
}

private val DEFAULT_PILL = MedIcon(IconShape.ROUND, IconSize.LARGE, "white")
private val DEFAULT_DROP = STANDARD_DROP

/**
 * The picture of one dose: for pills ½, 1, 1½, 2, 2½ or 3 pills drawn, or one pill "× n"; for
 * drops 1 or 2 drops, or one drop "× n". For other units, just the medication's own icon.
 * Pills use the medication's icon when it is a pill shape (a plain white pill otherwise); drops
 * use its icon when it is a drop (a blue drop otherwise).
 */
@Composable
fun DoseIcons(med: Medication?, amount: String, unit: String, box: Dp = 18.dp, modifier: Modifier = Modifier) {
    val u = unit.ifBlank { med?.unit ?: "" }
    val picture = DoseUnits.picture(amount, u)
    val own = med?.icon
    val icon = when {
        DoseUnits.isPillUnit(u) -> own?.takeIf { it.shape.isPill } ?: DEFAULT_PILL
        DoseUnits.isDropUnit(u) -> own?.takeIf { it.shape == IconShape.DROP } ?: DEFAULT_DROP
        else -> own
    } ?: return
    val described = Modifier.semantics { contentDescription = "$amount $u".trim() }
    Row(
        modifier.then(described),
        horizontalArrangement = Arrangement.spacedBy(1.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when (picture) {
            is DosePicture.Count -> {
                repeat(picture.whole) { MedIconView(icon, box) }
                if (picture.half) MedIconView(icon, box, half = true)
            }
            is DosePicture.Times -> {
                MedIconView(icon, box)
                Text("× ${picture.amount}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
            }
            null -> MedIconView(icon, box)
        }
    }
}

/**
 * The dose picture only when the dose is counted (pills or drops); nothing for ml, mg and other
 * units, where the medication's icon already appears beside its name.
 */
@Composable
fun DosePictureOnly(med: Medication?, amount: String, unit: String, box: Dp = 16.dp) {
    val u = unit.ifBlank { med?.unit ?: "" }
    if (DoseUnits.isPillUnit(u) || DoseUnits.isDropUnit(u)) DoseIcons(med, amount, u, box)
}

/** Width of the picture in front of a name, so names in a list line up whatever the dose. */
val LEAD_WIDTH = 50.dp

/**
 * The picture in front of a medication's name where a dose is shown: the dose itself (½ to 3
 * pills, 1 or 2 drops, or one "× n") in place of the medication's icon. Pills are drawn side by side
 * (shown a little smaller when there are three, so they fit the same width). For ml, mg and other units it is the
 * medication's own icon. Always [LEAD_WIDTH] wide plus a gap, so names line up; nothing at all
 * when there is nothing to draw and [keepSpace] is false.
 */
@Composable
fun DoseLead(med: Medication?, amount: String, unit: String, keepSpace: Boolean = true, box: Dp = 22.dp) {
    val u = unit.ifBlank { med?.unit ?: "" }
    val own = med?.icon
    val counted = DoseUnits.isPillUnit(u) || DoseUnits.isDropUnit(u)
    val icon = when {
        DoseUnits.isPillUnit(u) -> own?.takeIf { it.shape.isPill } ?: DEFAULT_PILL
        DoseUnits.isDropUnit(u) -> own?.takeIf { it.shape == IconShape.DROP } ?: DEFAULT_DROP
        else -> own
    }
    if (icon == null) {
        if (keepSpace) Spacer(Modifier.width(LEAD_WIDTH + 8.dp))
        return
    }
    val picture = if (counted) DoseUnits.picture(amount, u) else null
    val described = Modifier.semantics { contentDescription = "$amount $u".trim() }
    androidx.compose.foundation.layout.Box(
        Modifier.width(LEAD_WIDTH).then(described),
        contentAlignment = Alignment.CenterStart,
    ) {
        when (picture) {
            is DosePicture.Count -> {
                val pieces = List(picture.whole) { false } + listOfNotNull(true.takeIf { picture.half })
                val each = minOf(box, LEAD_WIDTH / maxOf(1, pieces.size))
                pieces.forEachIndexed { i, half ->
                    MedIconView(icon, each, half = half, modifier = Modifier.offset(x = each * i))
                }
            }
            is DosePicture.Times -> Row(verticalAlignment = Alignment.CenterVertically) {
                MedIconView(icon, box)
                Text("×" + picture.amount, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
            null -> MedIconView(icon, box)
        }
    }
    Spacer(Modifier.width(8.dp))
}
