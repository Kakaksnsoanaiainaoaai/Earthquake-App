package com.example.ui.state

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.engine.EarthquakeProcessor
import com.example.data.engine.SeismicNotificationHelper
import com.example.data.model.DataSourceState
import com.example.data.model.DeviceSettings
import com.example.data.model.EarthquakeRecord
import com.example.data.model.GroundedSummary
import com.example.data.model.IndonesianCity
import com.example.data.model.LocationMode
import com.example.data.model.NotificationLog
import com.example.data.model.SourceHealthStatus
import com.example.data.model.SystemLog
import com.example.data.model.UiState
import com.example.data.repository.AiAnalysisRepository
import com.example.data.repository.SeismicRepository
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.util.Locale

data class HistoryFilters(
    val minMagnitude: Double = 0.0,
    val regionQuery: String = "",
    val sourceFilter: String = "ALL", // ALL, BMKG, USGS, MERGED
    val riskFilter: Int? = null,      // null = all, 0..3
    val dateRangeHours: Int? = null   // null = all, 24, 72, 168
)

data class PollingStatusUi(
    val overallState: DataSourceState = DataSourceState.IDLE,
    val isSyncing: Boolean = false,
    val lastSyncTimeMs: Long = 0L,
    val bmkgHealth: SourceHealthStatus = SourceHealthStatus("BMKG"),
    val usgsHealth: SourceHealthStatus = SourceHealthStatus("USGS"),
    val lastDuplicateMergedCount: Int = 0
)

class QuakeViewModel(
    private val uid: String,
    private val appContext: Context,
    private val repository: SeismicRepository = SeismicRepository(appContext),
    private val aiRepository: AiAnalysisRepository = AiAnalysisRepository()
) : ViewModel() {

    private val _pollingStatus = MutableStateFlow(PollingStatusUi())
    val pollingStatus: StateFlow<PollingStatusUi> = _pollingStatus.asStateFlow()

    private val _nowTickMs = MutableStateFlow(System.currentTimeMillis())
    val nowTickMs: StateFlow<Long> = _nowTickMs.asStateFlow()

    private val _filters = MutableStateFlow(HistoryFilters())
    val filters: StateFlow<HistoryFilters> = _filters.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _selectedMapQuakeId = MutableStateFlow<String?>(null)
    val selectedMapQuakeId: StateFlow<String?> = _selectedMapQuakeId.asStateFlow()

    // AI states (Deep Thinking & Google Search Grounding)
    private val _deepAnalysisState = MutableStateFlow<Map<String, UiState<String>>>(emptyMap())
    val deepAnalysisState: StateFlow<Map<String, UiState<String>>> = _deepAnalysisState.asStateFlow()

    private val _groundedNewsState = MutableStateFlow<UiState<GroundedSummary>>(UiState.Idle)
    val groundedNewsState: StateFlow<UiState<GroundedSummary>> = _groundedNewsState.asStateFlow()

    private val _detailGroundingState = MutableStateFlow<Map<String, UiState<GroundedSummary>>>(emptyMap())
    val detailGroundingState: StateFlow<Map<String, UiState<GroundedSummary>>> = _detailGroundingState.asStateFlow()

    val isDeviceOnline: StateFlow<Boolean> = com.example.data.engine.NetworkMonitor.observeOnline(appContext)
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = true
        )

    // Two-tier Firestore Flow unwrapping (never swallows CancellationException!)
    val settingsState: StateFlow<DeviceSettings> = repository.observeSettings(uid)
        .map { it ?: DeviceSettings(userId = uid) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            Log.e(TAG, "Settings observe error", fsErr ?: error)
            emit(DeviceSettings(userId = uid))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = DeviceSettings(userId = uid)
        )

    val earthquakesState: StateFlow<UiState<List<EarthquakeRecord>>> = repository.observeEarthquakes(uid)
        .map<List<EarthquakeRecord>, UiState<List<EarthquakeRecord>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            emit(UiState.Error(root.message ?: "Gagal memuat riwayat gempa dari database."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val notificationLogsState: StateFlow<UiState<List<NotificationLog>>> = repository.observeNotificationLogs(uid)
        .map<List<NotificationLog>, UiState<List<NotificationLog>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            emit(UiState.Error(root.message ?: "Gagal memuat log notifikasi."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    val systemLogsState: StateFlow<UiState<List<SystemLog>>> = repository.observeSystemLogs(uid)
        .map<List<SystemLog>, UiState<List<SystemLog>>> { UiState.Success(it) }
        .catch { error ->
            val fsErr = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (fsErr == null && error is CancellationException) throw error
            val root = fsErr ?: error
            emit(UiState.Error(root.message ?: "Gagal memuat log sistem."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = UiState.Loading
        )

    init {
        viewModelScope.launch {
            repository.ensureDefaultSettings(uid)
            refreshNow()
        }
        // Ticker for live "Last updated: xx seconds ago"
        viewModelScope.launch {
            while (true) {
                delay(1_000L)
                _nowTickMs.value = System.currentTimeMillis()
            }
        }
        // Active foreground polling loop respecting user-configured interval (30..300s)
        viewModelScope.launch {
            while (true) {
                val intervalSec = settingsState.value.pollingIntervalSec.coerceIn(30, 300)
                delay(intervalSec * 1_000L)
                refreshNow()
            }
        }
    }

    fun refreshNow() {
        if (_pollingStatus.value.isSyncing) return
        viewModelScope.launch {
            _pollingStatus.value = _pollingStatus.value.copy(isSyncing = true)
            try {
                val outcome = repository.syncAndProcessEarthquakes(
                    context = appContext,
                    uid = uid,
                    settings = settingsState.value,
                    allowRealNotifications = true
                )
                _pollingStatus.value = PollingStatusUi(
                    overallState = outcome.overallState,
                    isSyncing = false,
                    lastSyncTimeMs = outcome.lastSyncTimeMs,
                    bmkgHealth = outcome.bmkgHealth,
                    usgsHealth = outcome.usgsHealth,
                    lastDuplicateMergedCount = outcome.duplicateCount
                )
                if (outcome.overallState == DataSourceState.OFFLINE) {
                    _feedbackMessage.value = "Sumber data BMKG & USGS sementara tidak dapat diakses."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Refresh failed", e)
                _pollingStatus.value = _pollingStatus.value.copy(
                    isSyncing = false,
                    overallState = DataSourceState.OFFLINE
                )
            }
        }
    }

    fun distanceToUserKm(record: EarthquakeRecord): Double? {
        val coords = EarthquakeProcessor.extractUserCoordinates(settingsState.value) ?: return null
        return EarthquakeProcessor.haversineKm(coords.first, coords.second, record.latitude, record.longitude)
    }

    fun updateFilters(transform: (HistoryFilters) -> HistoryFilters) {
        _filters.value = transform(_filters.value)
    }

    fun selectMapQuake(id: String?) {
        _selectedMapQuakeId.value = id
    }

    fun clearFeedback() {
        _feedbackMessage.value = null
    }

    fun saveSettings(transform: (DeviceSettings) -> DeviceSettings) {
        val updated = transform(settingsState.value)
        viewModelScope.launch {
            val result = repository.updateSettings(updated)
            if (result.isFailure) {
                _feedbackMessage.value = "Gagal menyimpan pengaturan ke database."
            }
        }
    }

    fun selectManualCity(city: IndonesianCity) {
        saveSettings {
            it.copy(
                locationMode = LocationMode.MANUAL.code,
                userLat = city.lat,
                userLon = city.lon,
                userLocationLabel = "${city.name}, ${city.province}"
            )
        }
        _feedbackMessage.value = "Lokasi manual diatur ke ${city.name}."
    }

    fun disableLocation() {
        saveSettings {
            it.copy(locationMode = LocationMode.DISABLED.code)
        }
        _feedbackMessage.value = "Akses lokasi dinonaktifkan. Seluruh data gempa tetap tampil."
    }

    @SuppressLint("MissingPermission")
    fun fetchCurrentGpsLocation() {
        viewModelScope.launch {
            try {
                val client = LocationServices.getFusedLocationProviderClient(appContext)
                val location = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null).await()
                    ?: client.lastLocation.await()
                if (location != null) {
                    saveSettings {
                        it.copy(
                            locationMode = LocationMode.AUTO.code,
                            userLat = location.latitude,
                            userLon = location.longitude,
                            userLocationLabel = "Lokasi GPS Perangkat"
                        )
                    }
                    _feedbackMessage.value = "Lokasi perangkat berhasil diperbarui."
                } else {
                    _feedbackMessage.value = "Sinyal lokasi belum tersedia. Anda dapat memilih kota secara manual."
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Failed to get device location", e)
                _feedbackMessage.value = "Tidak dapat mengambil lokasi saat ini."
            }
        }
    }

    fun sendTestNotification(sourceTag: String = "SETTINGS_TEST") {
        viewModelScope.launch {
            val currentSettings = settingsState.value
            val (sent, err) = SeismicNotificationHelper.showTestNotification(appContext, currentSettings)
            val title = "[TEST] Quake Alert Indonesia"
            val body = "Notifikasi uji dikirim dari $sourceTag (bukan gempa asli). " +
                "Ambang: M${String.format(Locale.US, "%.1f", currentSettings.minimumMagnitude)}, " +
                "Radius: ${currentSettings.alertRadiusKm} km."
            repository.recordNotificationLog(
                uid = uid,
                earthquakeId = "test_${System.currentTimeMillis()}",
                title = title,
                body = body,
                magnitude = currentSettings.minimumMagnitude,
                depthKm = 10.0,
                distanceKm = null,
                riskLevel = 0,
                source = sourceTag,
                status = if (sent) "TEST" else "FAILED",
                testNotification = true,
                errorMessage = err
            )
            _feedbackMessage.value = if (sent) {
                "Notifikasi uji berhasil dikirim."
            } else {
                err ?: "Gagal mengirim notifikasi uji."
            }
        }
    }

    // --- Firebase AI Logic: Deep Seismic Thinking (gemini-4-carbon, ThinkingLevel.HIGH) ---

    fun runDeepSeismicAnalysis(record: EarthquakeRecord) {
        val currentMap = _deepAnalysisState.value.toMutableMap()
        currentMap[record.id] = UiState.Loading
        _deepAnalysisState.value = currentMap

        viewModelScope.launch {
            try {
                val distKm = distanceToUserKm(record)
                val cityLabel = settingsState.value.userLocationLabel
                var emittedAny = false
                var finalText = ""

                aiRepository.streamDeepSeismicAnalysis(record, distKm, cityLabel)
                    .collect { text ->
                        emittedAny = true
                        finalText = text
                        _deepAnalysisState.value = _deepAnalysisState.value + (record.id to UiState.Streaming(text))
                    }

                if (emittedAny && finalText.isNotBlank()) {
                    _deepAnalysisState.value = _deepAnalysisState.value + (record.id to UiState.Success(finalText))
                } else {
                    _deepAnalysisState.value = _deepAnalysisState.value + (
                        record.id to UiState.Error("Model tidak mengembalikan analisis.")
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Deep seismic analysis failed", e)
                _deepAnalysisState.value = _deepAnalysisState.value + (
                    record.id to UiState.Error(e.localizedMessage ?: "Analisis mendalam gagal dijalankan.")
                )
            }
        }
    }

    // --- Firebase AI Logic: Google Search Grounding (gemini-helium + googleSearch tool) ---

    fun refreshLatestGroundedNews() {
        _groundedNewsState.value = UiState.Loading
        viewModelScope.launch {
            try {
                val summary = aiRepository.searchVerifiedUpdates(record = null)
                _groundedNewsState.value = UiState.Success(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Grounded news failed", e)
                _groundedNewsState.value = UiState.Error(
                    e.localizedMessage ?: "Gagal memuat pembaruan pencarian resmi."
                )
            }
        }
    }

    fun searchVerifiedUpdatesForEvent(record: EarthquakeRecord) {
        _detailGroundingState.value = _detailGroundingState.value + (record.id to UiState.Loading)
        viewModelScope.launch {
            try {
                val summary = aiRepository.searchVerifiedUpdates(record = record)
                _detailGroundingState.value = _detailGroundingState.value + (record.id to UiState.Success(summary))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Event grounded search failed", e)
                _detailGroundingState.value = _detailGroundingState.value + (
                    record.id to UiState.Error(e.localizedMessage ?: "Pencarian terverifikasi gagal.")
                )
            }
        }
    }

    companion object {
        private const val TAG = "QuakeViewModel"
    }
}
