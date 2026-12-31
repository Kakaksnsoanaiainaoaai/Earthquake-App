package com.example.data.engine

import com.example.data.config.EndpointConfig
import com.example.data.model.BmkgGempaDto
import com.example.data.model.DeviceSettings
import com.example.data.model.EarthquakeRecord
import com.example.data.model.LocationMode
import com.example.data.model.RiskLevel
import com.example.data.model.TsunamiStatus
import com.example.data.model.UsgsFeatureDto
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class RawSeismicEvent(
    val source: String, // "BMKG" or "USGS"
    val refId: String,
    val magnitude: Double,
    val latitude: Double,
    val longitude: Double,
    val depthKm: Double,
    val locationName: String,
    val eventTimeMs: Long,
    val tsunamiStatus: TsunamiStatus,
    val tsunamiMessage: String?,
    val feltReport: String?,
    val shakemapUrl: String?
)

data class MergeResult(
    val mergedEvents: List<EarthquakeRecord>,
    val duplicateCount: Int
)

/**
 * Pure, testable earthquake processing engine:
 * - Official DTO parsing & validation
 * - Cross-source duplicate detection & BMKG+USGS merging
 * - Haversine distance calculation
 * - Multi-factor Risk Level 0..3 evaluation
 * - Notification eligibility filtering
 */
object EarthquakeProcessor {

    private val isoFormats = listOf(
        "yyyy-MM-dd'T'HH:mm:ssXXX",
        "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",
        "yyyy-MM-dd'T'HH:mm:ss'Z'"
    )

    fun parseBmkgDto(dto: BmkgGempaDto): RawSeismicEvent? {
        val mag = dto.magnitude?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: return null
        if (mag !in 0.0..10.5) return null

        val coords = parseBmkgCoordinates(dto.coordinates, dto.lintang, dto.bujur) ?: return null
        val (lat, lon) = coords
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null

        val depthKm = dto.kedalaman
            ?.replace("km", "", ignoreCase = true)
            ?.replace(",", ".")
            ?.trim()
            ?.toDoubleOrNull()
            ?.coerceIn(0.0, 1000.0) ?: 10.0

        val eventTimeMs = parseBmkgTimestamp(dto.dateTime, dto.tanggal, dto.jam) ?: return null
        val location = dto.wilayah?.trim()?.take(290)?.takeIf { it.isNotEmpty() } ?: "Wilayah Indonesia"

        val potensiRaw = dto.potensi?.trim()
        val (tsunamiStatus, tsunamiMessage) = classifyBmkgTsunami(potensiRaw)

        val shakemapUrl = dto.shakemap?.trim()?.takeIf { it.isNotEmpty() }?.let { file ->
            if (file.startsWith("http")) file else "${EndpointConfig.BMKG_SHAKEMAP_BASE}$file"
        }?.take(490)

        val safeRef = sanitizeId("bmkg_${eventTimeMs / 1000}_${(mag * 10).toInt()}")

        return RawSeismicEvent(
            source = "BMKG",
            refId = safeRef,
            magnitude = mag,
            latitude = lat,
            longitude = lon,
            depthKm = depthKm,
            locationName = location,
            eventTimeMs = eventTimeMs,
            tsunamiStatus = tsunamiStatus,
            tsunamiMessage = tsunamiMessage?.take(290),
            feltReport = dto.dirasakan?.trim()?.takeIf { it.isNotEmpty() && it != "-" }?.take(290),
            shakemapUrl = shakemapUrl
        )
    }

    fun parseUsgsFeature(feature: UsgsFeatureDto): RawSeismicEvent? {
        val props = feature.properties ?: return null
        val coords = feature.geometry?.coordinates ?: return null
        if (coords.size < 2) return null

        val lon = coords[0]
        val lat = coords[1]
        val depthKm = (coords.getOrNull(2) ?: 10.0).coerceIn(0.0, 1000.0)
        val mag = props.mag ?: return null
        val timeMs = props.time ?: return null
        if (mag !in 0.0..10.5 || lat !in -90.0..90.0 || lon !in -180.0..180.0 || timeMs <= 0L) return null

        val location = props.place?.trim()?.take(290)?.takeIf { it.isNotEmpty() } ?: "Indonesia Region"
        val (tsunamiStatus, tsunamiMessage) = when (props.tsunami) {
            1 -> TsunamiStatus.AVAILABLE to "Informasi potensi tsunami tersedia di feed resmi USGS."
            else -> TsunamiStatus.UNKNOWN to "Belum ada konfirmasi tsunami resmi BMKG."
        }
        val feltReport = props.felt?.takeIf { it > 0 }?.let { "$it laporan terasa (USGS DYFI)" }
        val safeId = sanitizeId("usgs_${feature.id ?: timeMs}")

        return RawSeismicEvent(
            source = "USGS",
            refId = safeId,
            magnitude = mag,
            latitude = lat,
            longitude = lon,
            depthKm = depthKm,
            locationName = location,
            eventTimeMs = timeMs,
            tsunamiStatus = tsunamiStatus,
            tsunamiMessage = tsunamiMessage,
            feltReport = feltReport,
            shakemapUrl = null
        )
    }

    private fun parseBmkgCoordinates(
        coordsStr: String?,
        lintang: String?,
        bujur: String?
    ): Pair<Double, Double>? {
        coordsStr?.split(",")?.takeIf { it.size == 2 }?.let { parts ->
            val lat = parts[0].trim().toDoubleOrNull()
            val lon = parts[1].trim().toDoubleOrNull()
            if (lat != null && lon != null) return lat to lon
        }
        val lat = lintang?.let { raw ->
            val clean = raw.uppercase(Locale.US)
            val num = clean.replace("LS", "").replace("LU", "").replace(",", ".").trim().toDoubleOrNull()
            when {
                num == null -> null
                clean.contains("LS") -> -abs(num)
                else -> abs(num)
            }
        }
        val lon = bujur?.let { raw ->
            val clean = raw.uppercase(Locale.US)
            val num = clean.replace("BT", "").replace("BB", "").replace(",", ".").trim().toDoubleOrNull()
            when {
                num == null -> null
                clean.contains("BB") -> -abs(num)
                else -> abs(num)
            }
        }
        return if (lat != null && lon != null) lat to lon else null
    }

    private fun parseBmkgTimestamp(isoDateTime: String?, tanggal: String?, jam: String?): Long? {
        if (!isoDateTime.isNullOrBlank()) {
            for (pattern in isoFormats) {
                try {
                    val sdf = SimpleDateFormat(pattern, Locale.US)
                    sdf.timeZone = TimeZone.getTimeZone("UTC")
                    val parsed = sdf.parse(isoDateTime.trim())
                    if (parsed != null) return parsed.time
                } catch (_: Exception) { }
            }
        }
        if (!tanggal.isNullOrBlank() && !jam.isNullOrBlank()) {
            val cleanTime = jam.replace("WIB", "", ignoreCase = true)
                .replace("WITA", "", ignoreCase = true)
                .replace("WIT", "", ignoreCase = true)
                .trim()
            try {
                val sdf = SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.forLanguageTag("id-ID"))
                sdf.timeZone = TimeZone.getTimeZone("Asia/Jakarta")
                val parsed = sdf.parse("${tanggal.trim()} $cleanTime")
                if (parsed != null) return parsed.time
            } catch (_: Exception) { }
        }
        return null
    }

    private fun classifyBmkgTsunami(potensi: String?): Pair<TsunamiStatus, String?> {
        if (potensi.isNullOrBlank()) {
            return TsunamiStatus.UNKNOWN to "Belum ada informasi tsunami resmi yang tersedia."
        }
        val lower = potensi.lowercase(Locale.US)
        return when {
            lower.contains("tidak berpotensi tsunami") ->
                TsunamiStatus.NONE to "Tidak ada potensi tsunami berdasarkan informasi resmi BMKG."
            lower.contains("berpotensi tsunami") || lower.contains("peringatan dini tsunami") ->
                TsunamiStatus.AVAILABLE to potensi
            else ->
                TsunamiStatus.UNKNOWN to potensi
        }
    }

    /**
     * Deduplicates within each source and merges cross-source BMKG + USGS events
     * that match on time, coordinates, magnitude, and depth tolerances.
     */
    fun mergeEvents(
        rawEvents: List<RawSeismicEvent>,
        userId: String,
        settings: DeviceSettings?
    ): MergeResult {
        val sorted = rawEvents.sortedWith(
            compareByDescending<RawSeismicEvent> { it.source == "BMKG" }
                .thenByDescending { it.eventTimeMs }
        )

        val buckets = mutableListOf<MutableList<RawSeismicEvent>>()
        var duplicates = 0

        for (event in sorted) {
            val matchedBucket = buckets.firstOrNull { bucket ->
                bucket.any { existing -> isSameEarthquake(existing, event) }
            }
            if (matchedBucket != null) {
                duplicates++
                matchedBucket.add(event)
            } else {
                buckets.add(mutableListOf(event))
            }
        }

        val userLoc = extractUserCoordinates(settings)
        val merged = buckets.map { group ->
            val bmkg = group.firstOrNull { it.source == "BMKG" }
            val usgs = group.firstOrNull { it.source == "USGS" }
            val primary = bmkg ?: usgs ?: group.first()
            val sources = buildList {
                if (bmkg != null) add("BMKG")
                if (usgs != null) add("USGS")
            }.ifEmpty { listOf(primary.source) }

            val tsunamiStatus = when {
                bmkg?.tsunamiStatus == TsunamiStatus.AVAILABLE || usgs?.tsunamiStatus == TsunamiStatus.AVAILABLE ->
                    TsunamiStatus.AVAILABLE
                bmkg?.tsunamiStatus == TsunamiStatus.NONE -> TsunamiStatus.NONE
                else -> primary.tsunamiStatus
            }
            val tsunamiMessage = when {
                bmkg?.tsunamiStatus == TsunamiStatus.AVAILABLE -> bmkg.tsunamiMessage
                usgs?.tsunamiStatus == TsunamiStatus.AVAILABLE -> usgs.tsunamiMessage
                bmkg?.tsunamiMessage != null -> bmkg.tsunamiMessage
                else -> usgs?.tsunamiMessage
            }

            val inIndonesia = EndpointConfig.isInsideIndonesiaRegion(primary.latitude, primary.longitude)
            val distKm = userLoc?.let { (uLat, uLon) ->
                haversineKm(uLat, uLon, primary.latitude, primary.longitude)
            }
            val risk = calculateRiskLevel(
                magnitude = primary.magnitude,
                depthKm = primary.depthKm,
                distanceKm = distKm,
                inIndonesia = inIndonesia,
                tsunamiStatus = tsunamiStatus,
                hasShakemapOrFelt = !primary.shakemapUrl.isNullOrBlank() || !primary.feltReport.isNullOrBlank()
            )

            val stableDocId = sanitizeId(
                if (bmkg != null) bmkg.refId else primary.refId
            )

            EarthquakeRecord(
                id = stableDocId,
                userId = userId,
                externalId = stableDocId,
                sources = sources,
                magnitude = primary.magnitude,
                latitude = primary.latitude,
                longitude = primary.longitude,
                depthKm = primary.depthKm,
                locationName = bmkg?.locationName ?: primary.locationName,
                eventTimeMs = primary.eventTimeMs,
                tsunamiStatus = tsunamiStatus.code,
                tsunamiMessage = tsunamiMessage,
                feltReport = bmkg?.feltReport ?: usgs?.feltReport,
                shakemapUrl = bmkg?.shakemapUrl,
                bmkgRefId = bmkg?.refId,
                usgsRefId = usgs?.refId,
                inIndonesia = inIndonesia,
                riskLevel = risk.level
            )
        }.sortedByDescending { it.eventTimeMs }

        return MergeResult(mergedEvents = merged, duplicateCount = duplicates)
    }

    fun isSameEarthquake(a: RawSeismicEvent, b: RawSeismicEvent): Boolean {
        if (a.refId == b.refId) return true
        val timeDiff = abs(a.eventTimeMs - b.eventTimeMs)
        if (timeDiff > EndpointConfig.DUP_TIME_WINDOW_MS) return false
        val distKm = haversineKm(a.latitude, a.longitude, b.latitude, b.longitude)
        if (distKm > EndpointConfig.DUP_DISTANCE_KM) return false
        val magDiff = abs(a.magnitude - b.magnitude)
        if (magDiff > EndpointConfig.DUP_MAG_TOLERANCE) return false
        val depthDiff = abs(a.depthKm - b.depthKm)
        return depthDiff <= EndpointConfig.DUP_DEPTH_TOLERANCE_KM
    }

    fun calculateRiskLevel(
        magnitude: Double,
        depthKm: Double,
        distanceKm: Double?,
        inIndonesia: Boolean,
        tsunamiStatus: TsunamiStatus,
        hasShakemapOrFelt: Boolean
    ): RiskLevel {
        val t = EndpointConfig.RiskThresholds
        // Official tsunami advisory always escalates to highest warning
        if (tsunamiStatus == TsunamiStatus.AVAILABLE && inIndonesia) {
            return RiskLevel.PERINGATAN_TINGGI
        }

        val shallowFactor = depthKm <= t.SHALLOW_DEPTH_KM

        val isLevel3 = (magnitude >= t.LEVEL_3_MAG_MAJOR && (inIndonesia || (distanceKm ?: 9999.0) <= 600.0)) ||
            (distanceKm != null && distanceKm <= t.LEVEL_3_DIST_KM && magnitude >= t.LEVEL_3_MAG_NEAR && shallowFactor) ||
            (distanceKm != null && distanceKm <= t.LEVEL_3_EXTREME_CLOSE_KM && magnitude >= t.LEVEL_3_EXTREME_CLOSE_MAG && shallowFactor)

        if (isLevel3) return RiskLevel.PERINGATAN_TINGGI

        val isLevel2 = (magnitude >= t.LEVEL_2_MAG_SIGNIFICANT && inIndonesia && shallowFactor) ||
            (distanceKm != null && distanceKm <= t.LEVEL_2_DIST_KM && magnitude >= t.LEVEL_2_MAG_NEAR) ||
            (distanceKm != null && distanceKm <= 180.0 && magnitude >= 4.5 && shallowFactor)

        if (isLevel2) return RiskLevel.PERINGATAN

        val isLevel1 = (magnitude >= t.LEVEL_1_MAG && inIndonesia && (shallowFactor || hasShakemapOrFelt)) ||
            (distanceKm != null && distanceKm <= t.LEVEL_1_DIST_KM && magnitude >= 4.2) ||
            (magnitude >= 5.5 && inIndonesia)

        if (isLevel1) return RiskLevel.WASPADA

        return RiskLevel.INFO
    }

    fun shouldNotifyUser(
        record: EarthquakeRecord,
        settings: DeviceSettings,
        distanceKm: Double?
    ): Boolean {
        if (!settings.notificationsEnabled) return false
        // Only alert for recent events (last 2 hours) so initial sync doesn't spam old history
        val ageMs = System.currentTimeMillis() - record.eventTimeMs
        if (ageMs > 2L * 60L * 60L * 1000L) return false

        if (settings.allQuakesAlert) return true
        if (record.tsunamiEnum == TsunamiStatus.AVAILABLE && record.inIndonesia) return true

        val meetsMinMag = record.magnitude >= settings.minimumMagnitude
        val isMajor = record.magnitude >= EndpointConfig.RiskThresholds.LEVEL_2_MAG_SIGNIFICANT && record.inIndonesia
        val isNear = distanceKm != null && distanceKm <= settings.alertRadiusKm && meetsMinMag

        if (settings.majorQuakeAlert && isMajor) return true
        if (settings.nearQuakeAlert && isNear) return true
        return meetsMinMag && record.riskLevel >= RiskLevel.PERINGATAN.level
    }

    /**
     * Determines whether an earthquake parameter revision is significant enough
     * to send an EARTHQUAKE UPDATE notification (avoids noisy minor updates).
     */
    fun shouldNotifySignificantUpdate(
        previousMag: Double,
        previousDepthKm: Double,
        previousTsunamiStatus: String,
        updated: EarthquakeRecord
    ): Boolean {
        val magDelta = abs(updated.magnitude - previousMag)
        val depthDelta = abs(updated.depthKm - previousDepthKm)
        val tsunamiEscalated = previousTsunamiStatus != TsunamiStatus.AVAILABLE.code &&
            updated.tsunamiStatus == TsunamiStatus.AVAILABLE.code
        return magDelta >= 0.3 || depthDelta >= 25.0 || tsunamiEscalated
    }

    /**
     * Checks whether this device has already received a non-test notification
     * for the given event ID (or revision key).
     */
    fun isAlreadyNotified(
        notifiedEventIds: Set<String>,
        eventKey: String
    ): Boolean = notifiedEventIds.contains(eventKey)

    fun extractUserCoordinates(settings: DeviceSettings?): Pair<Double, Double>? {
        if (settings == null) return null
        if (LocationMode.fromCode(settings.locationMode) == LocationMode.DISABLED) return null
        val lat = settings.userLat ?: return null
        val lon = settings.userLon ?: return null
        return lat to lon
    }

    fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }

    fun sanitizeId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_")
            .take(120)
            .ifBlank { "eq_${System.currentTimeMillis()}" }
    }
}
