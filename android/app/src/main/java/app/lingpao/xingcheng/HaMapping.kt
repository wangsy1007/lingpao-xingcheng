package app.lingpao.xingcheng

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

const val ENTITY_STATS = "sensor.ling_pao_a10_172743_xing_cheng_tong_ji"
const val ENTITY_LATEST = "sensor.ling_pao_a10_172743_zui_jin_xing_cheng"
const val ENTITY_TRACK = "sensor.ling_pao_a10_172743_xing_cheng_gui_ji"

private val Shanghai: ZoneId = ZoneId.of("Asia/Shanghai")
private val IsoSeconds: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")
private val BlankStates = setOf("", "unknown", "unavailable", "none", "null")
private const val TrackNote = "只有最近一段行程带有轨迹。这段只保留行程统计列表里的字段。"
private const val RolloverNote = "今日里程已在零点清零，最近一段行程仍是昨天的记录。"

data class HaSnapshot(
    val stats: JSONObject,
    val latest: JSONObject,
    val track: JSONObject,
)

fun mapSummary(snapshot: HaSnapshot, now: ZonedDateTime = ZonedDateTime.now(Shanghai)): Summary {
    val attrs = attrsOf(snapshot.stats)
    val state = stateText(snapshot.stats)
    val periods = listOf(
        period("today", "今日", attrs),
        period("days_7", "近7天", attrs),
        period("days_30", "近30天", attrs),
        period("total", "累计", attrs),
    )
    val today = periods.first()
    val todayKm = today.km ?: state?.takeUnless { it.lowercase() in BlankStates }?.toDoubleOrNull()
    val latest = mapLatest(snapshot)
    val rollover = todayKm == 0.0 && latest?.endedAt?.let { ended ->
        runCatching { OffsetDateTime.parse(ended).atZoneSameInstant(Shanghai).toLocalDate() }
            .getOrNull()
            ?.isBefore(now.withZoneSameInstant(Shanghai).toLocalDate())
    } == true
    val stored = periods.last().count
    val listed = mapTrips(snapshot).size
    return Summary(
        todayKm = todayKm,
        midnightRollover = rollover,
        rolloverNote = if (rollover) RolloverNote else null,
        periods = periods,
        reconstructedCount = attrs.optIntOrNull("补记段数"),
        gapCount = attrs.optIntOrNull("漏采记录数"),
        latestTripId = latest?.id,
        limits = Limits(
            listedTripCap = 10,
            listedCount = listed,
            storedTripCount = stored,
            olderTripsNotExposed = stored?.let { (it - listed).coerceAtLeast(0) },
            trackOnlyForLatest = true,
            streetAddressAvailable = false,
        ),
        updatedAt = toIso(snapshot.stats.opt("last_updated")),
        unavailable = state?.lowercase() == "unavailable" && attrs.length() == 0,
    )
}

fun mapTrips(snapshot: HaSnapshot): List<TripRow> {
    val track = mapTrack(snapshot)
    val raw = attrsOf(snapshot.stats).opt("最近行程") as? JSONArray ?: return emptyList()
    return buildList {
        for (index in 0 until raw.length()) {
            val item = raw.optJSONObject(index) ?: continue
            val id = item.stringOrNull("id") ?: continue
            add(
                TripRow(
                    id = id,
                    startedAt = toIso(item.opt("started_at")),
                    endedAt = toIso(item.opt("ended_at")),
                    distanceKm = item.optNum("distance_km"),
                    durationMin = item.optNum("duration_min"),
                    energyKwh = item.optNum("energy_kwh"),
                    efficiency = item.optNum("efficiency"),
                    reconstructed = item.optBoolean("reconstructed"),
                    hasTrack = hasTrack(id, track),
                ),
            )
        }
    }
}

fun mapDetail(snapshot: HaSnapshot, tripId: String): TripDetail {
    val latest = mapLatest(snapshot)
    if (latest != null && latest.id == tripId) return latest
    val row = mapTrips(snapshot).firstOrNull { it.id == tripId }
        ?: throw ApiException("这段行程不在最近列表里")
    return TripDetail(
        id = row.id,
        source = "list",
        startedAt = row.startedAt,
        endedAt = row.endedAt,
        distanceKm = row.distanceKm,
        durationMin = row.durationMin,
        energyKwh = row.energyKwh,
        efficiency = row.efficiency,
        reconstructed = row.reconstructed,
        hasTrack = row.hasTrack,
        avgSpeedKmh = null,
        startSocPercent = null,
        endSocPercent = null,
        pointCount = null,
        distanceSourceLabel = null,
        startLat = null,
        startLon = null,
        endLat = null,
        endLon = null,
        approxTime = false,
        frozen = false,
        trackNote = if (row.hasTrack) null else TrackNote,
    )
}

fun mapTrack(snapshot: HaSnapshot): Track {
    val attrs = attrsOf(snapshot.track)
    val raw = attrs.opt("points") as? JSONArray
    val points = buildList {
        if (raw == null) return@buildList
        for (index in 0 until raw.length()) {
            val point = raw.optJSONArray(index)?.let(::parsePoint) ?: continue
            add(point)
        }
    }
    val full = attrs.optIntOrNull("point_count_full") ?: points.size.takeIf { it > 0 }
    return Track(
        tripId = attrs.stringOrNull("trip_id"),
        coordinateSystem = attrs.stringOrNull("coordinate_system"),
        pointCountFull = full,
        points = points,
    )
}

private fun mapLatest(snapshot: HaSnapshot): TripDetail? {
    val attrs = attrsOf(snapshot.latest)
    val id = attrs.stringOrNull("id") ?: return null
    val track = mapTrack(snapshot)
    val tracked = hasTrack(id, track)
    val (startLat, startLon) = pair(attrs.opt("起点"))
    val (endLat, endLon) = pair(attrs.opt("终点"))
    val label = attrs.stringOrNull("里程口径")
    return TripDetail(
        id = id,
        source = "latest",
        startedAt = toIso(attrs.opt("开始")),
        endedAt = toIso(attrs.opt("结束")),
        distanceKm = attrs.optNum("里程_km"),
        durationMin = attrs.optNum("时长_分钟"),
        energyKwh = attrs.optNum("耗电_kwh"),
        efficiency = attrs.optNum("百公里能耗_kwh"),
        reconstructed = attrs.optBoolean("靠里程跳变补记"),
        hasTrack = tracked,
        avgSpeedKmh = attrs.optNum("平均速度_kmh"),
        startSocPercent = attrs.optNum("起始电量_%"),
        endSocPercent = attrs.optNum("结束电量_%"),
        pointCount = attrs.optIntOrNull("轨迹点数"),
        distanceSourceLabel = label,
        startLat = startLat,
        startLon = startLon,
        endLat = endLat,
        endLon = endLon,
        approxTime = attrs.optBoolean("时间近似"),
        frozen = attrs.optBoolean("车端失联收尾"),
        trackNote = if (tracked) null else TrackNote,
    )
}

private fun period(key: String, label: String, attrs: JSONObject): Period {
    val raw = attrs.optJSONObject(label) ?: JSONObject()
    return Period(
        key = key,
        label = label,
        count = raw.optIntOrNull("count"),
        km = raw.optNum("km"),
        kwh = raw.optNum("kwh"),
        kwhPer100km = raw.optNum("kwh_per_100km"),
    )
}

private fun hasTrack(tripId: String, track: Track): Boolean =
    track.tripId == tripId && track.points.isNotEmpty()

private fun parsePoint(raw: JSONArray): TrackPoint? {
    if (raw.length() < 2) return null
    val lat = numAt(raw, 0) ?: return null
    val lon = numAt(raw, 1) ?: return null
    return TrackPoint(
        lat = lat,
        lon = lon,
        speedKmh = if (raw.length() > 2) numAt(raw, 2) else null,
        recordedAt = if (raw.length() > 3) toIso(raw.opt(3)) else null,
        socPercent = if (raw.length() > 4) numAt(raw, 4) else null,
    )
}

private fun pair(value: Any?): Pair<Double?, Double?> {
    val array = value as? JSONArray ?: return null to null
    if (array.length() < 2) return null to null
    return numAt(array, 0) to numAt(array, 1)
}

private fun attrsOf(entity: JSONObject): JSONObject = entity.optJSONObject("attributes") ?: JSONObject()

private fun stateText(entity: JSONObject): String? {
    if (!entity.has("state") || entity.isNull("state")) return null
    return entity.optString("state")
}

private fun toIso(value: Any?): String? {
    if (value == null || value === JSONObject.NULL || value is Boolean) return null
    if (value is Number) {
        val seconds = value.toDouble()
        if (seconds.isNaN()) return null
        val instant = Instant.ofEpochMilli((seconds * 1000.0).roundToLong())
        return instant.atZone(Shanghai).format(IsoSeconds)
    }
    if (value is String) {
        val text = value.trim()
        if (text.isEmpty() || text.lowercase() in BlankStates) return null
        if (!text.contains(':')) return text.toDoubleOrNull()?.let { toIso(it) }
        return try {
            OffsetDateTime.parse(text).atZoneSameInstant(Shanghai).format(IsoSeconds)
        } catch (_: Exception) {
            try {
                LocalDateTime.parse(text).atZone(Shanghai).format(IsoSeconds)
            } catch (_: Exception) {
                null
            }
        }
    }
    return null
}

private fun numAt(array: JSONArray, index: Int): Double? {
    if (array.isNull(index)) return null
    return when (val value = array.opt(index)) {
        is Number -> value.toDouble().takeUnless { it.isNaN() }
        is String -> value.toDoubleOrNull()
        else -> null
    }
}

private fun JSONObject.optNum(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return when (val value = get(key)) {
        is Boolean -> null
        is Number -> value.toDouble().takeUnless { it.isNaN() }
        is String -> value.toDoubleOrNull()
        else -> null
    }
}

private fun JSONObject.optIntOrNull(key: String): Int? = optNum(key)?.toInt()

private fun JSONObject.stringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    return optString(key).trim().ifBlank { null }
}
