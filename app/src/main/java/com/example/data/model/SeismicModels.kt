package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class RiskLevel(val level: Int, val label: String, val shortLabel: String) {
    INFO(0, "INFO", "INFO"),
    WASPADA(1, "WASPADA", "WASPADA"),
    PERINGATAN(2, "PERINGATAN", "PERINGATAN"),
    PERINGATAN_TINGGI(3, "PERINGATAN TINGGI", "TINGGI");

    companion object {
        fun fromInt(value: Int): RiskLevel =
            entries.firstOrNull { it.level == value } ?: INFO
    }
}

enum class TsunamiStatus(val code: String) {
    NONE("NONE"),
    AVAILABLE("AVAILABLE"),
    UNKNOWN("UNKNOWN");

    companion object {
        fun fromCode(raw: String?): TsunamiStatus =
            entries.firstOrNull { it.code == raw } ?: UNKNOWN
    }
}

enum class LocationMode(val code: String, val displayLabel: String) {
    AUTO("AUTO", "Lokasi Saat Ini (GPS)"),
    MANUAL("MANUAL", "Pilih Kota Manual"),
    DISABLED("DISABLED", "Nonaktifkan Lokasi");

    companion object {
        fun fromCode(raw: String?): LocationMode =
            entries.firstOrNull { it.code == raw } ?: DISABLED
    }
}

enum class DataSourceState {
    IDLE,
    ACTIVE,
    DEGRADED,
    OFFLINE
}

@Keep
@IgnoreExtraProperties
data class DeviceSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val notificationsEnabled: Boolean = true,
    val nearQuakeAlert: Boolean = true,
    val majorQuakeAlert: Boolean = true,
    val allQuakesAlert: Boolean = false,
    val soundEnabled: Boolean = true,
    val vibrationEnabled: Boolean = true,
    val minimumMagnitude: Double = 5.0,
    val alertRadiusKm: Int = 300,
    val locationMode: String = LocationMode.MANUAL.code,
    val userLat: Double? = -6.2088,
    val userLon: Double? = 106.8456,
    val userLocationLabel: String? = "Jakarta",
    val pollingIntervalSec: Int = 60,
    val deviceToken: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EarthquakeRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val externalId: String = "",
    val sources: List<String> = emptyList(),
    val magnitude: Double = 0.0,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val depthKm: Double = 0.0,
    val locationName: String = "",
    val eventTimeMs: Long = 0L,
    val tsunamiStatus: String = TsunamiStatus.UNKNOWN.code,
    val tsunamiMessage: String? = null,
    val feltReport: String? = null,
    val shakemapUrl: String? = null,
    val bmkgRefId: String? = null,
    val usgsRefId: String? = null,
    val inIndonesia: Boolean = true,
    val riskLevel: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val riskEnum: RiskLevel get() = RiskLevel.fromInt(riskLevel)
    val tsunamiEnum: TsunamiStatus get() = TsunamiStatus.fromCode(tsunamiStatus)
}

@Keep
@IgnoreExtraProperties
data class NotificationLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val earthquakeId: String = "",
    val title: String = "",
    val body: String = "",
    val magnitude: Double = 0.0,
    val depthKm: Double = 0.0,
    val distanceKm: Double? = null,
    val riskLevel: Int = 0,
    val source: String = "",
    val status: String = "SENT",
    val testNotification: Boolean = false,
    val errorMessage: String? = null,
    @ServerTimestamp val sentAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SystemLog(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = "API_FETCH",
    val source: String = "SYSTEM",
    val message: String = "",
    val severity: String = "INFO",
    @ServerTimestamp val createdAt: Timestamp? = null
)

data class SourceHealthStatus(
    val sourceName: String,
    val reachable: Boolean = false,
    val lastFetchMs: Long = 0L,
    val eventCount: Int = 0,
    val lastError: String? = null
)

data class IndonesianCity(
    val name: String,
    val province: String,
    val lat: Double,
    val lon: Double
)

object IndonesianCities {
    val PRESETS = listOf(
        IndonesianCity("Jakarta", "DKI Jakarta", -6.2088, 106.8456),
        IndonesianCity("Bandung", "Jawa Barat", -6.9175, 107.6191),
        IndonesianCity("Semarang", "Jawa Tengah", -6.9667, 110.4167),
        IndonesianCity("Yogyakarta", "DI Yogyakarta", -7.7956, 110.3695),
        IndonesianCity("Surabaya", "Jawa Timur", -7.2575, 112.7521),
        IndonesianCity("Denpasar", "Bali", -8.6500, 115.2167),
        IndonesianCity("Mataram", "NTB", -8.5833, 116.1167),
        IndonesianCity("Kupang", "NTT", -10.1772, 123.6070),
        IndonesianCity("Banda Aceh", "Aceh", 5.5483, 95.3238),
        IndonesianCity("Medan", "Sumatera Utara", 3.5952, 98.6722),
        IndonesianCity("Padang", "Sumatera Barat", -0.9471, 100.4172),
        IndonesianCity("Bengkulu", "Bengkulu", -3.8004, 102.2655),
        IndonesianCity("Bandar Lampung", "Lampung", -5.4292, 105.2611),
        IndonesianCity("Pontianak", "Kalimantan Barat", -0.0263, 109.3425),
        IndonesianCity("Balikpapan", "Kalimantan Timur", -1.2379, 116.8529),
        IndonesianCity("Makassar", "Sulawesi Selatan", -5.1477, 119.4327),
        IndonesianCity("Palu", "Sulawesi Tengah", -0.8917, 119.8707),
        IndonesianCity("Manado", "Sulawesi Utara", 1.4748, 124.8421),
        IndonesianCity("Ambon", "Maluku", -3.6954, 128.1814),
        IndonesianCity("Ternate", "Maluku Utara", 0.7893, 127.3775),
        IndonesianCity("Jayapura", "Papua", -2.5337, 140.7181)
    )
}

data class GroundingSource(
    val title: String,
    val url: String
)

data class GroundedSummary(
    val text: String,
    val queries: List<String> = emptyList(),
    val sources: List<GroundingSource> = emptyList()
)

sealed interface UiState<out T> {
    data object Idle : UiState<Nothing>
    data object Loading : UiState<Nothing>
    data class Streaming<T>(val data: T) : UiState<T>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
