package com.example

import com.example.data.engine.EarthquakeProcessor
import com.example.data.engine.SeismicNotificationHelper
import com.example.data.model.BmkgGempaDto
import com.example.data.model.DeviceSettings
import com.example.data.model.EarthquakeRecord
import com.example.data.model.LocationMode
import com.example.data.model.RiskLevel
import com.example.data.model.TsunamiStatus
import com.example.data.model.UsgsFeatureDto
import com.example.data.model.UsgsGeometryDto
import com.example.data.model.UsgsPropertiesDto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EarthquakeProcessorTest {

    @Test
    fun parseBmkgDto_parsesValidEventAndShakemap() {
        val dto = BmkgGempaDto(
            tanggal = "30 Des 2026",
            jam = "14:00:00 WIB",
            dateTime = "2026-12-30T07:00:00+00:00",
            coordinates = "-7.45,107.12",
            lintang = "7.45 LS",
            bujur = "107.12 BT",
            magnitude = "5.8",
            kedalaman = "12 km",
            wilayah = "120 km Barat Daya Garut",
            potensi = "Tidak berpotensi tsunami",
            dirasakan = "III-IV Garut",
            shakemap = "20261230140000.mmi.jpg"
        )
        val parsed = EarthquakeProcessor.parseBmkgDto(dto)
        assertNotNull(parsed)
        assertEquals("BMKG", parsed!!.source)
        assertEquals(5.8, parsed.magnitude, 0.001)
        assertEquals(-7.45, parsed.latitude, 0.001)
        assertEquals(107.12, parsed.longitude, 0.001)
        assertEquals(12.0, parsed.depthKm, 0.001)
        assertEquals(TsunamiStatus.NONE, parsed.tsunamiStatus)
        assertTrue(parsed.shakemapUrl!!.endsWith("20261230140000.mmi.jpg"))
    }

    @Test
    fun parseBmkgDto_rejectsInvalidMagnitude() {
        val dto = BmkgGempaDto(
            dateTime = "2026-12-30T07:00:00+00:00",
            coordinates = "-7.45,107.12",
            magnitude = "99.9"
        )
        assertNull(EarthquakeProcessor.parseBmkgDto(dto))
    }

    @Test
    fun parseUsgsFeature_parsesValidGeoJsonEvent() {
        val feature = UsgsFeatureDto(
            id = "us7000xyz",
            properties = UsgsPropertiesDto(
                mag = 5.7,
                place = "118 km SSW of Garut, Indonesia",
                time = 1798614020000L,
                tsunami = 0,
                felt = 14
            ),
            geometry = UsgsGeometryDto(
                type = "Point",
                coordinates = listOf(107.18, -7.42, 15.0)
            )
        )
        val parsed = EarthquakeProcessor.parseUsgsFeature(feature)
        assertNotNull(parsed)
        assertEquals("USGS", parsed!!.source)
        assertEquals(5.7, parsed.magnitude, 0.001)
        assertEquals(-7.42, parsed.latitude, 0.001)
        assertEquals(107.18, parsed.longitude, 0.001)
        assertEquals(15.0, parsed.depthKm, 0.001)
        assertEquals(TsunamiStatus.UNKNOWN, parsed.tsunamiStatus)
    }

    @Test
    fun mergeEvents_deduplicatesMatchingBmkgAndUsgsIntoOneEvent() {
        val baseTime = System.currentTimeMillis() - 60_000L
        val bmkg = EarthquakeProcessor.parseBmkgDto(
            BmkgGempaDto(
                dateTime = "2026-12-30T07:00:00+00:00",
                coordinates = "-7.45,107.12",
                magnitude = "6.2",
                kedalaman = "10 km",
                wilayah = "Selatan Jawa Barat",
                potensi = "Tidak berpotensi tsunami"
            )
        )!!.copy(eventTimeMs = baseTime)

        val usgs = EarthquakeProcessor.parseUsgsFeature(
            UsgsFeatureDto(
                id = "us7000merge",
                properties = UsgsPropertiesDto(mag = 6.1, place = "South of Java", time = baseTime + 25_000L),
                geometry = UsgsGeometryDto("Point", listOf(107.25, -7.49, 18.0))
            )
        )!!

        val settings = DeviceSettings(
            userId = "u1",
            locationMode = LocationMode.MANUAL.code,
            userLat = -6.2088,
            userLon = 106.8456
        )
        val merged = EarthquakeProcessor.mergeEvents(listOf(bmkg, usgs), "u1", settings)
        assertEquals(1, merged.mergedEvents.size)
        assertEquals(1, merged.duplicateCount)
        assertEquals(listOf("BMKG", "USGS"), merged.mergedEvents.first().sources)
        assertNotNull(merged.mergedEvents.first().bmkgRefId)
        assertNotNull(merged.mergedEvents.first().usgsRefId)
    }

    @Test
    fun haversineKm_calculatesJakartaToBandungAccurately() {
        val dist = EarthquakeProcessor.haversineKm(-6.2088, 106.8456, -6.9175, 107.6191)
        assertTrue("Expected ~116 km, got $dist", dist in 105.0..130.0)
    }

    @Test
    fun calculateRiskLevel_escalatesForTsunamiAndNearShallowQuake() {
        val tsunamiRisk = EarthquakeProcessor.calculateRiskLevel(
            magnitude = 6.0,
            depthKm = 20.0,
            distanceKm = 400.0,
            inIndonesia = true,
            tsunamiStatus = TsunamiStatus.AVAILABLE,
            hasShakemapOrFelt = true
        )
        assertEquals(RiskLevel.PERINGATAN_TINGGI, tsunamiRisk)

        val nearShallow = EarthquakeProcessor.calculateRiskLevel(
            magnitude = 5.6,
            depthKm = 10.0,
            distanceKm = 80.0,
            inIndonesia = true,
            tsunamiStatus = TsunamiStatus.NONE,
            hasShakemapOrFelt = true
        )
        assertEquals(RiskLevel.PERINGATAN_TINGGI, nearShallow)

        val smallFar = EarthquakeProcessor.calculateRiskLevel(
            magnitude = 3.5,
            depthKm = 120.0,
            distanceKm = 900.0,
            inIndonesia = true,
            tsunamiStatus = TsunamiStatus.UNKNOWN,
            hasShakemapOrFelt = false
        )
        assertEquals(RiskLevel.INFO, smallFar)
    }

    @Test
    fun shouldNotifyUser_respectsThresholdsAndRecentWindow() {
        val now = System.currentTimeMillis()
        val settings = DeviceSettings(
            userId = "u1",
            notificationsEnabled = true,
            nearQuakeAlert = true,
            majorQuakeAlert = true,
            allQuakesAlert = false,
            minimumMagnitude = 5.0,
            alertRadiusKm = 300
        )

        val recentNear = EarthquakeRecord(
            id = "eq1", magnitude = 5.4, eventTimeMs = now - 60_000L, inIndonesia = true, riskLevel = 2
        )
        assertTrue(EarthquakeProcessor.shouldNotifyUser(recentNear, settings, distanceKm = 150.0))

        val oldEvent = recentNear.copy(eventTimeMs = now - 5L * 3600_000L)
        assertFalse(EarthquakeProcessor.shouldNotifyUser(oldEvent, settings, distanceKm = 150.0))

        val smallFar = EarthquakeRecord(
            id = "eq2", magnitude = 4.2, eventTimeMs = now - 60_000L, inIndonesia = true, riskLevel = 0
        )
        assertFalse(EarthquakeProcessor.shouldNotifyUser(smallFar, settings, distanceKm = 700.0))
    }

    @Test
    fun shouldNotifySignificantUpdate_filtersMinorChanges() {
        val minorUpdate = EarthquakeRecord(magnitude = 6.8, depthKm = 12.0, tsunamiStatus = TsunamiStatus.NONE.code)
        assertFalse(
            EarthquakeProcessor.shouldNotifySignificantUpdate(6.7, 10.0, TsunamiStatus.NONE.code, minorUpdate)
        )

        val majorMagUpdate = EarthquakeRecord(magnitude = 6.9, depthKm = 12.0, tsunamiStatus = TsunamiStatus.NONE.code)
        assertTrue(
            EarthquakeProcessor.shouldNotifySignificantUpdate(6.5, 12.0, TsunamiStatus.NONE.code, majorMagUpdate)
        )

        val tsunamiUpgrade = EarthquakeRecord(magnitude = 6.5, depthKm = 12.0, tsunamiStatus = TsunamiStatus.AVAILABLE.code)
        assertTrue(
            EarthquakeProcessor.shouldNotifySignificantUpdate(6.5, 12.0, TsunamiStatus.NONE.code, tsunamiUpgrade)
        )
    }

    @Test
    fun isAlreadyNotified_deduplicatesCorrectly() {
        val sent = setOf("bmkg_123", "bmkg_123_m68")
        assertTrue(EarthquakeProcessor.isAlreadyNotified(sent, "bmkg_123"))
        assertFalse(EarthquakeProcessor.isAlreadyNotified(sent, "bmkg_999"))
    }

    @Test
    fun channelForRiskLevel_mapsToThreeRequiredChannels() {
        assertEquals(SeismicNotificationHelper.CHANNEL_HIGH, SeismicNotificationHelper.channelForRiskLevel(3))
        assertEquals(SeismicNotificationHelper.CHANNEL_HIGH, SeismicNotificationHelper.channelForRiskLevel(2))
        assertEquals(SeismicNotificationHelper.CHANNEL_NORMAL, SeismicNotificationHelper.channelForRiskLevel(1))
        assertEquals(SeismicNotificationHelper.CHANNEL_INFO, SeismicNotificationHelper.channelForRiskLevel(0))
    }
}
