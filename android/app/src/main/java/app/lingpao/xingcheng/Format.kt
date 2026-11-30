package app.lingpao.xingcheng

import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

private val Shanghai: ZoneId = ZoneId.of("Asia/Shanghai")

fun trimNumber(value: Double): String {
    val rounded = (value * 10.0).roundToInt() / 10.0
    return if (rounded % 1.0 == 0.0) rounded.toInt().toString()
    else String.format(Locale.US, "%.1f", rounded)
}

fun formatKm(value: Double?): String = if (value == null) "—" else "${trimNumber(value)} km"

fun formatKwh(value: Double?): String = if (value == null) "—" else "${trimNumber(value)} kWh"

fun formatEfficiency(value: Double?): String =
    if (value == null) "—" else "${trimNumber(value)} kWh/100km"

fun formatSpeed(value: Double?): String = if (value == null) "—" else "${trimNumber(value)} km/h"

fun formatSoc(value: Double?): String = if (value == null) "—" else "${trimNumber(value)}%"

fun formatDuration(minutes: Double?): String {
    if (minutes == null) return "—"
    val total = minutes.roundToInt()
    val hours = total / 60
    val mins = total % 60
    return when {
        hours > 0 && mins > 0 -> "${hours} 小时 ${mins} 分钟"
        hours > 0 -> "${hours} 小时"
        else -> "${mins} 分钟"
    }
}

fun formatDateTime(iso: String?): String {
    val zoned = parseShanghai(iso) ?: return iso?.ifBlank { "时间未知" } ?: "时间未知"
    return zoned.format(DateTimeFormatter.ofPattern("M月d日 HH:mm", Locale.CHINA))
}

fun formatRange(start: String?, end: String?): String {
    val from = parseShanghai(start) ?: return start?.ifBlank { "时间未知" } ?: "时间未知"
    val to = parseShanghai(end)
    val day = from.format(DateTimeFormatter.ofPattern("M月d日", Locale.CHINA))
    val a = from.format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
    if (to == null) return "$day $a"
    val b = to.format(DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA))
    return if (from.toLocalDate() == to.toLocalDate()) "$day $a – $b"
    else "$day $a – ${formatDateTime(end)}"
}

fun formatCoord(lat: Double?, lon: Double?): String {
    if (lat == null || lon == null) return "—"
    return String.format(Locale.US, "%.5f, %.5f", lat, lon)
}

fun periodMeta(period: Period): String {
    val parts = mutableListOf<String>()
    period.count?.let { parts += "$it 次" }
    period.kwh?.let { parts += "${trimNumber(it)} kWh" }
    period.kwhPer100km?.let { parts += "${trimNumber(it)} /100km" }
    return parts.joinToString(" · ").ifBlank { "—" }
}

private fun parseShanghai(iso: String?): java.time.ZonedDateTime? {
    if (iso.isNullOrBlank()) return null
    return try {
        OffsetDateTime.parse(iso).atZoneSameInstant(Shanghai)
    } catch (_: Exception) {
        null
    }
}
