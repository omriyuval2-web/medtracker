package com.yuval.medtracker.ui

import android.content.Context
import com.yuval.medtracker.R
import com.yuval.medtracker.data.RuleEngine
import com.yuval.medtracker.data.RuleKind
import com.yuval.medtracker.data.ViolationSnapshot
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val zone: ZoneId get() = ZoneId.systemDefault()
private val hm = DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())
private val dayHm = DateTimeFormatter.ofPattern("EEE d MMM HH:mm", Locale.getDefault())
private val dayName = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())
private val shortDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())

fun localDate(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

/** "13:05" today, "Yesterday 13:05", "Tomorrow 01:05", otherwise "Mon 3 Nov 13:05". */
fun Context.fmtTime(ms: Long): String {
    val date = localDate(ms)
    val today = LocalDate.now(zone)
    val t = Instant.ofEpochMilli(ms).atZone(zone)
    return when (date) {
        today -> hm.format(t)
        today.minusDays(1) -> getString(R.string.time_yesterday, hm.format(t))
        today.plusDays(1) -> getString(R.string.time_tomorrow, hm.format(t))
        else -> dayHm.format(t)
    }
}

fun fmtClock(ms: Long): String = hm.format(Instant.ofEpochMilli(ms).atZone(zone))

fun fmtDate(date: LocalDate): String = shortDate.format(date)

private val shortDay = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

/** "Tue 11 Nov". */
fun fmtShortDay(date: LocalDate): String = shortDay.format(date)

fun fmtIsoDate(iso: String?): String? = iso?.let { runCatching { fmtDate(LocalDate.parse(it)) }.getOrNull() }

fun Context.fmtDayHeader(date: LocalDate): String {
    val today = LocalDate.now(zone)
    return when (date) {
        today -> getString(R.string.day_today)
        today.minusDays(1) -> getString(R.string.day_yesterday)
        else -> dayName.format(date)
    }
}

/** "2 h 10 m", "45 m", "1 d 3 h". */
fun Context.fmtDuration(ms: Long): String {
    val totalMin = abs(ms) / 60_000
    val d = totalMin / (24 * 60)
    val h = (totalMin / 60) % 24
    val m = totalMin % 60
    return when {
        d > 0 -> getString(R.string.dur_d_h, d.toInt(), h.toInt())
        h > 0 -> getString(R.string.dur_h_m, h.toInt(), m.toInt())
        m > 0 -> getString(R.string.dur_m, m.toInt())
        else -> getString(R.string.dur_under_minute)
    }
}

fun Context.fmtAgo(ms: Long, now: Long): String = getString(R.string.relative_ago, fmtDuration(now - ms))

/** 6.0 -> "6", 1.5 -> "1.5". */
fun fmtNumber(v: Double): String =
    if (v == Math.floor(v) && !v.isInfinite()) v.toLong().toString()
    else String.format(Locale.US, "%.2f", v).trimEnd('0').trimEnd('.')

fun fmtTemperature(v: Double): String = String.format(Locale.US, "%.1f", v)

/** Parses user input that may use a comma as decimal separator. */
fun parseNumber(s: String): Double? = s.trim().replace(',', '.').toDoubleOrNull()

fun Context.fmtAge(isoDob: String?): String? {
    val dob = isoDob?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
    val p = Period.between(dob, LocalDate.now(zone))
    if (p.isNegative) return null
    return when {
        p.years >= 2 -> getString(R.string.age_years, p.years)
        p.years >= 1 -> getString(R.string.age_years_months, p.years, p.months)
        else -> getString(R.string.age_months, p.months)
    }
}

// ---- Rule wording ----

fun Context.ruleName(kind: RuleKind, hours: Double, capCount: Int?, typeName: String?, relatedName: String? = null): String = when (kind) {
    RuleKind.OWN_INTERVAL -> getString(R.string.rule_name_interval, fmtNumber(hours))
    RuleKind.TYPE_RELATIONSHIP -> getString(R.string.rule_name_type, fmtNumber(hours), typeName ?: "")
    RuleKind.MED_RELATIONSHIP -> getString(R.string.rule_name_rel, fmtNumber(hours), relatedName ?: "")
    RuleKind.WINDOW_CAP -> getString(R.string.rule_name_cap, capCount ?: 0, fmtNumber(hours))
}

/** 'Would violate set rule "6 h between doses" · no violation from 19:05' */
fun Context.wouldViolateText(kind: RuleKind, hours: Double, capCount: Int?, typeName: String?, clearFrom: Long?, relatedName: String? = null): String {
    val name = ruleName(kind, hours, capCount, typeName, relatedName)
    return if (clearFrom != null) getString(R.string.would_violate_named, name, fmtTime(clearFrom))
    else getString(R.string.would_violate_named_plain, name)
}

fun Context.wouldViolateText(line: RuleEngine.RuleLine) =
    wouldViolateText(line.kind, line.hours, line.capCount, null, line.clearFrom, line.relatedName)

/** The full rule-check line shown in the record screen's panel. */
fun Context.ruleLineText(line: RuleEngine.RuleLine, at: Long, nameOf: (uid: String?, fallback: String) -> String): String {
    val h = fmtNumber(line.hours)
    val ref = line.reference
    return when (line.kind) {
        RuleKind.OWN_INTERVAL -> when {
            ref == null -> getString(R.string.rule_own_none, h)
            line.referenceIsLater -> getString(
                R.string.rule_own_later_violated, fmtTime(ref.givenAt),
                nameOf(ref.recordedByUid, ref.recordedByName), h, fmtTime(line.clearFrom!!),
            )
            line.violated -> getString(
                R.string.rule_own_prev_violated, fmtTime(ref.givenAt),
                nameOf(ref.recordedByUid, ref.recordedByName), fmtDuration(at - ref.givenAt), h, fmtTime(line.clearFrom!!),
            )
            else -> getString(
                R.string.rule_own_prev_ok, fmtTime(ref.givenAt),
                nameOf(ref.recordedByUid, ref.recordedByName), fmtDuration(at - ref.givenAt), h,
            )
        }
        // No longer checked (relationships are per medication now); kept so the code covers every kind.
        RuleKind.TYPE_RELATIONSHIP -> wouldViolateText(line)
        RuleKind.MED_RELATIONSHIP -> {
            val other = line.relatedName ?: ""
            when {
                ref == null -> getString(R.string.rule_rel_none, other, h)
                line.referenceIsLater -> getString(R.string.rule_rel_later_violated, other, h, fmtTime(ref.givenAt), fmtTime(line.clearFrom!!))
                line.violated -> getString(R.string.rule_rel_prev_violated, other, h, fmtTime(ref.givenAt), fmtTime(line.clearFrom!!))
                else -> getString(R.string.rule_rel_prev_ok, other, h, fmtTime(ref.givenAt))
            }
        }
        RuleKind.WINDOW_CAP ->
            if (line.violated) getString(R.string.rule_cap_violated, line.countInWindow, line.capCount ?: 0, h, fmtTime(line.clearFrom!!))
            else getString(R.string.rule_cap_ok, line.countInWindow, line.capCount ?: 0, h)
    }
}

/** A stored rule-check snapshot line, shown on the entry detail. */
fun Context.snapshotText(v: ViolationSnapshot): String {
    val base = wouldViolateText(v.kind, v.hours, v.capCount, v.typeName, null, v.relatedName)
    return when {
        v.kind == RuleKind.WINDOW_CAP && v.countInWindow != null -> getString(R.string.snapshot_cap, base, v.countInWindow)
        v.referenceAt != null -> getString(R.string.snapshot_with_ref, base, v.referenceMedication ?: "", fmtTime(v.referenceAt))
        else -> base
    }
}
