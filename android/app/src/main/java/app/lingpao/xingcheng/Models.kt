package app.lingpao.xingcheng

import org.json.JSONObject

data class Period(
    val key: String,
    val label: String,
    val count: Int?,
    val km: Double?,
    val kwh: Double?,
    val kwhPer100km: Double?,
)

data class Limits(
    val listedTripCap: Int,
    val listedCount: Int,
    val storedTripCount: Int?,
    val olderTripsNotExposed: Int?,
    val trackOnlyForLatest: Boolean,
    val streetAddressAvailable: Boolean,
)

data class Summary(
    val todayKm: Double?,
    val midnightRollover: Boolean,
    val rolloverNote: String?,
    val periods: List<Period>,
    val reconstructedCount: Int?,
    val gapCount: Int?,
    val latestTripId: String?,
    val limits: Limits,
    val updatedAt: String?,
    val unavailable: Boolean,
)

data class TripRow(
    val id: String,
    val startedAt: String?,
    val endedAt: String?,
    val distanceKm: Double?,
    val durationMin: Double?,
    val energyKwh: Double?,
    val efficiency: Double?,
    val reconstructed: Boolean,
    val hasTrack: Boolean,
    val avgSpeedKmh: Double? = null,
    val startSocPercent: Double? = null,
    val endSocPercent: Double? = null,
    val pointCount: Int? = null,
    val trackDropped: Boolean = false,
    val approxTime: Boolean = false,
)

data class TripDetail(
    val id: String,
    val source: String,
    val startedAt: String?,
    val endedAt: String?,
    val distanceKm: Double?,
    val durationMin: Double?,
    val energyKwh: Double?,
    val efficiency: Double?,
    val reconstructed: Boolean,
    val hasTrack: Boolean,
    val avgSpeedKmh: Double?,
    val startSocPercent: Double?,
    val endSocPercent: Double?,
    val pointCount: Int?,
    val distanceSourceLabel: String?,
    val startLat: Double?,
    val startLon: Double?,
    val endLat: Double?,
    val endLon: Double?,
    val approxTime: Boolean,
    val frozen: Boolean,
    val trackNote: String?,
    val trackDropped: Boolean = false,
)

data class TrackPoint(
    val lat: Double,
    val lon: Double,
    val speedKmh: Double?,
    val recordedAt: String?,
    val socPercent: Double?,
)

data class Track(
    val tripId: String?,
    val coordinateSystem: String?,
    val pointCountFull: Int?,
    val points: List<TrackPoint>,
)

class ApiException(message: String) : Exception(message)

fun parseSummary(json: JSONObject): Summary {
    val periods = json.optJSONArray("periods").toList().map { item ->
        val obj = item as JSONObject
        Period(
            key = obj.optString("key"),
            label = obj.optString("label"),
            count = obj.intOrNull("count"),
            km = obj.doubleOrNull("km"),
            kwh = obj.doubleOrNull("kwh"),
            kwhPer100km = obj.doubleOrNull("kwh_per_100km"),
        )
    }
    val limits = json.optJSONObject("limits") ?: JSONObject()
    return Summary(
        todayKm = json.doubleOrNull("today_km"),
        midnightRollover = json.optBoolean("midnight_rollover"),
        rolloverNote = json.stringOrNull("rollover_note"),
        periods = periods,
        reconstructedCount = json.intOrNull("reconstructed_count"),
        gapCount = json.intOrNull("gap_count"),
        latestTripId = json.stringOrNull("latest_trip_id"),
        limits = Limits(
            listedTripCap = limits.optInt("listed_trip_cap", 10),
            listedCount = limits.optInt("listed_count"),
            storedTripCount = limits.intOrNull("stored_trip_count"),
            olderTripsNotExposed = limits.intOrNull("older_trips_not_exposed"),
            trackOnlyForLatest = limits.optBoolean("track_only_for_latest", true),
            streetAddressAvailable = limits.optBoolean("street_address_available", false),
        ),
        updatedAt = json.stringOrNull("updated_at"),
        unavailable = json.optBoolean("unavailable"),
    )
}

fun parseTrips(json: JSONObject): List<TripRow> {
    return json.optJSONArray("trips").toList().map { item ->
        val obj = item as JSONObject
        TripRow(
            id = obj.getString("id"),
            startedAt = obj.stringOrNull("started_at"),
            endedAt = obj.stringOrNull("ended_at"),
            distanceKm = obj.doubleOrNull("distance_km"),
            durationMin = obj.doubleOrNull("duration_min"),
            energyKwh = obj.doubleOrNull("energy_kwh"),
            efficiency = obj.doubleOrNull("efficiency_kwh_per_100km"),
            reconstructed = obj.optBoolean("reconstructed"),
            hasTrack = obj.optBoolean("has_track"),
        )
    }
}

fun parseDetail(json: JSONObject): TripDetail = TripDetail(
    id = json.getString("id"),
    source = json.optString("source"),
    startedAt = json.stringOrNull("started_at"),
    endedAt = json.stringOrNull("ended_at"),
    distanceKm = json.doubleOrNull("distance_km"),
    durationMin = json.doubleOrNull("duration_min"),
    energyKwh = json.doubleOrNull("energy_kwh"),
    efficiency = json.doubleOrNull("efficiency_kwh_per_100km"),
    reconstructed = json.optBoolean("reconstructed"),
    hasTrack = json.optBoolean("has_track"),
    avgSpeedKmh = json.doubleOrNull("avg_speed_kmh"),
    startSocPercent = json.doubleOrNull("start_soc_percent"),
    endSocPercent = json.doubleOrNull("end_soc_percent"),
    pointCount = json.intOrNull("point_count"),
    distanceSourceLabel = json.stringOrNull("distance_source_label"),
    startLat = json.doubleOrNull("start_lat"),
    startLon = json.doubleOrNull("start_lon"),
    endLat = json.doubleOrNull("end_lat"),
    endLon = json.doubleOrNull("end_lon"),
    approxTime = json.optBoolean("approx_time"),
    frozen = json.optBoolean("frozen"),
    trackNote = json.stringOrNull("track_note"),
)

fun parseTrack(json: JSONObject): Track {
    val points = json.optJSONArray("points").toList().mapNotNull { item ->
        val obj = item as? JSONObject ?: return@mapNotNull null
        val lat = obj.doubleOrNull("lat") ?: return@mapNotNull null
        val lon = obj.doubleOrNull("lon") ?: return@mapNotNull null
        TrackPoint(
            lat = lat,
            lon = lon,
            speedKmh = obj.doubleOrNull("speed_kmh"),
            recordedAt = obj.stringOrNull("recorded_at"),
            socPercent = obj.doubleOrNull("soc_percent"),
        )
    }
    return Track(
        tripId = json.stringOrNull("trip_id"),
        coordinateSystem = json.stringOrNull("coordinate_system"),
        pointCountFull = json.intOrNull("point_count_full"),
        points = points,
    )
}

private fun JSONObject.doubleOrNull(key: String): Double? {
    if (!has(key) || isNull(key)) return null
    return when (val value = get(key)) {
        is Number -> value.toDouble()
        is String -> value.toDoubleOrNull()
        else -> null
    }
}

private fun JSONObject.intOrNull(key: String): Int? = doubleOrNull(key)?.toInt()

private fun JSONObject.stringOrNull(key: String): String? {
    if (!has(key) || isNull(key)) return null
    val text = optString(key)
    return text.ifBlank { null }
}

private fun org.json.JSONArray?.toList(): List<Any> {
    if (this == null) return emptyList()
    return List(length()) { index -> get(index) }
}
