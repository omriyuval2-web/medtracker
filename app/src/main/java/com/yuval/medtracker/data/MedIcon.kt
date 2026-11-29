package com.yuval.medtracker.data

/** Shapes a medication icon can have. */
enum class IconShape(val key: String) {
    ROUND("round"), OVAL("oval"), CAPSULE("capsule"), BOTTLE("bottle"), DROP("drop");

    /** Shapes that are counted as pills in a dose (½, 1, 2, ...). */
    val isPill get() = this == ROUND || this == OVAL || this == CAPSULE

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
}

enum class IconSize(val key: String) {
    SMALL("small"), MEDIUM("medium"), LARGE("large");

    companion object { fun of(key: String?) = entries.firstOrNull { it.key == key } }
}

/** Colours offered for icons, stored by key; the app maps each key to a colour. */
val ICON_COLORS = listOf("white", "yellow", "brown", "pink", "blue", "orange", "red", "green", "purple", "grey", "black")

/**
 * What a medication looks like, drawn in code from these few fields, so no image is saved.
 * [color2] is the second half of a two-colour capsule (null = same as [color]).
 */
data class MedIcon(
    val shape: IconShape,
    val size: IconSize,
    val color: String,
    val color2: String? = null,
) {
    fun toMap(): Map<String, Any?> = mapOf("shape" to shape.key, "size" to size.key, "color" to color, "color2" to color2)

    companion object {
        fun fromMap(m: Map<*, *>): MedIcon? {
            val shape = IconShape.of(m["shape"] as? String) ?: return null
            return MedIcon(
                shape = shape,
                size = IconSize.of(m["size"] as? String) ?: IconSize.MEDIUM,
                color = (m["color"] as? String)?.takeIf { it in ICON_COLORS } ?: "white",
                color2 = (m["color2"] as? String)?.takeIf { it in ICON_COLORS },
            )
        }
    }
}

/** How a dose is pictured: a number of whole pills plus maybe a half, or one icon with "× n". */
sealed class DosePicture {
    /** [whole] whole pills (or drops), then a half pill when [half]. */
    data class Count(val whole: Int, val half: Boolean) : DosePicture()
    /** One icon with the amount written next to it, e.g. "× 4". */
    data class Times(val amount: String) : DosePicture()
}

object DoseUnits {
    private val PILL = setOf("pill", "pills", "tablet", "tablets", "tab", "tabs", "capsule", "capsules", "caplet", "caplets")
    private val DROP = setOf("drop", "drops", "gtt", "gtts")

    fun isPillUnit(unit: String) = unit.trim().lowercase() in PILL
    fun isDropUnit(unit: String) = unit.trim().lowercase() in DROP

    /** Reads amounts like "1", "0.5", "1,5", "½", "1½", "1 1/2", "1/2". Null if it isn't a plain number. */
    fun parseAmount(text: String): Double? {
        val t = text.trim().replace(',', '.')
        if (t.isEmpty()) return null
        t.toDoubleOrNull()?.let { return it }
        Regex("""^(\d+)?\s*(½|(\d+)/(\d+))$""").matchEntire(t)?.let { m ->
            val whole = m.groupValues[1].toDoubleOrNull() ?: 0.0
            val frac = if (m.groupValues[2] == "½") 0.5 else {
                val d = m.groupValues[4].toDouble()
                if (d == 0.0) return null
                m.groupValues[3].toDouble() / d
            }
            return whole + frac
        }
        return null
    }

    /**
     * Pills: ½, 1, 1½, 2, 2½ or 3 are drawn (whole pills plus a half); anything else is one pill "× n".
     * Drops: 1 or 2 are drawn; anything else (no half drops) is one drop "× n". Null when not counted.
     */
    fun picture(amount: String, unit: String): DosePicture? {
        val n = parseAmount(amount) ?: return null
        if (n <= 0) return null
        val whole = Math.floor(n).toInt()
        val frac = n - whole
        return when {
            isPillUnit(unit) ->
                if (n <= 3 && (frac == 0.0 || frac == 0.5)) DosePicture.Count(whole, frac == 0.5)
                else DosePicture.Times(amount.trim())
            isDropUnit(unit) ->
                if (frac == 0.0 && whole <= 2) DosePicture.Count(whole, false)
                else DosePicture.Times(amount.trim())
            else -> null
        }
    }
}
