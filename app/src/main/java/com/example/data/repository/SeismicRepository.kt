package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.engine.EarthquakeProcessor
import com.example.data.engine.RawSeismicEvent
import com.example.data.engine.SeismicNotificationHelper
import com.example.data.model.DataSourceState
import com.example.data.model.DeviceSettings
import com.example.data.model.EarthquakeRecord
import com.example.data.model.NotificationLog
import com.example.data.model.SourceHealthStatus
import com.example.data.model.SystemLog
import com.example.data.remote.SeismicNetworkClient
import com.example.data.remote.withExponentialBackoff
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID

data class SyncOutcome(
    val overallState: DataSourceState,
    val bmkgHealth: SourceHealthStatus,
    val usgsHealth: SourceHealthStatus,
    val syncedEventsCount: Int,
    val newEventsCount: Int,
    val duplicateCount: Int,
    val notificationsSentCount: Int,
    val lastSyncTimeMs: Long
)

class SeismicRepository(
    private val db: FirebaseFirestore
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val auth = Firebase.auth
    private val bmkg = SeismicNetworkClient.bmkgService
    private val usgs = SeismicNetworkClient.usgsService

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun userRoot(uid: String) = db.collection("users").document(uid)

    // --- Real-time Observers (first-party snapshots() + ServerTimestampBehavior.ESTIMATE) ---

    fun observeSettings(uid: String): Flow<DeviceSettings?> = flow {
        val path = "users/$uid/settings/$SETTINGS_DOC_ID"
        emitAll(
            userRoot(uid).collection("settings").document(SETTINGS_DOC_ID)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(DeviceSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeEarthquakes(uid: String): Flow<List<EarthquakeRecord>> = flow {
        val path = "users/$uid/earthquakes"
        emitAll(
            userRoot(uid).collection("earthquakes")
                .orderBy("eventTimeMs", Query.Direction.DESCENDING)
                .limit(100)
                .snapshots()
                .map { snap ->
                    snap.toObjects(EarthquakeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeNotificationLogs(uid: String): Flow<List<NotificationLog>> = flow {
        val path = "users/$uid/notification_logs"
        emitAll(
            userRoot(uid).collection("notification_logs")
                .orderBy("sentAt", Query.Direction.DESCENDING)
                .limit(80)
                .snapshots()
                .map { snap ->
                    snap.toObjects(NotificationLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeSystemLogs(uid: String): Flow<List<SystemLog>> = flow {
        val path = "users/$uid/system_logs"
        emitAll(
            userRoot(uid).collection("system_logs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(60)
                .snapshots()
                .map { snap ->
                    snap.toObjects(SystemLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    val fsErr = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (fsErr == null && error is CancellationException) throw error
                    if (auth.currentUser?.uid == uid) {
                        handleFirestoreError(fsErr ?: error, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    // --- Settings CRUD ---

    suspend fun ensureDefaultSettings(uid: String): Result<DeviceSettings> {
        val docRef = userRoot(uid).collection("settings").document(SETTINGS_DOC_ID)
        return try {
            val snap = docRef.get().await()
            if (snap.exists()) {
                val parsed = snap.toObject(DeviceSettings::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                if (parsed != null) return Result.success(parsed)
            }
            val token = "qa_android_${UUID.randomUUID().toString().replace("-", "").take(20)}"
            val payload = mapOf(
                "userId" to uid,
                "notificationsEnabled" to true,
                "nearQuakeAlert" to true,
                "majorQuakeAlert" to true,
                "allQuakesAlert" to false,
                "soundEnabled" to true,
                "vibrationEnabled" to true,
                "minimumMagnitude" to 5.0,
                "alertRadiusKm" to 300,
                "locationMode" to "MANUAL",
                "userLat" to -6.2088,
                "userLon" to 106.8456,
                "userLocationLabel" to "Jakarta",
                "pollingIntervalSec" to 60,
                "deviceToken" to token,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(
                DeviceSettings(
                    id = SETTINGS_DOC_ID,
                    userId = uid,
                    deviceToken = token
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun updateSettings(updated: DeviceSettings): Result<Unit> {
        var path = "users/${auth.currentUser?.uid ?: "unauthenticated"}/settings/$SETTINGS_DOC_ID"
        return try {
            val uid = requireUserId()
            val docRef = userRoot(uid).collection("settings").document(SETTINGS_DOC_ID)
            path = docRef.path
            val safeMinMag = updated.minimumMagnitude.coerceIn(1.0, 9.5)
            val safeRadius = updated.alertRadiusKm.coerceIn(10, 5000)
            val safeInterval = updated.pollingIntervalSec.coerceIn(30, 300)

            val snap = docRef.get().await()
            if (!snap.exists()) {
                val createPayload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "notificationsEnabled" to updated.notificationsEnabled,
                    "nearQuakeAlert" to updated.nearQuakeAlert,
                    "majorQuakeAlert" to updated.majorQuakeAlert,
                    "allQuakesAlert" to updated.allQuakesAlert,
                    "soundEnabled" to updated.soundEnabled,
                    "vibrationEnabled" to updated.vibrationEnabled,
                    "minimumMagnitude" to safeMinMag,
                    "alertRadiusKm" to safeRadius,
                    "locationMode" to updated.locationMode,
                    "pollingIntervalSec" to safeInterval,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                updated.userLat?.let { createPayload["userLat"] = it.coerceIn(-90.0, 90.0) }
                updated.userLon?.let { createPayload["userLon"] = it.coerceIn(-180.0, 180.0) }
                updated.userLocationLabel?.take(120)?.let { createPayload["userLocationLabel"] = it }
                updated.deviceToken?.take(256)?.let { createPayload["deviceToken"] = it }
                docRef.set(createPayload).await()
            } else {
                val patch = mutableMapOf<String, Any>(
                    "notificationsEnabled" to updated.notificationsEnabled,
                    "nearQuakeAlert" to updated.nearQuakeAlert,
                    "majorQuakeAlert" to updated.majorQuakeAlert,
                    "allQuakesAlert" to updated.allQuakesAlert,
                    "soundEnabled" to updated.soundEnabled,
                    "vibrationEnabled" to updated.vibrationEnabled,
                    "minimumMagnitude" to safeMinMag,
                    "alertRadiusKm" to safeRadius,
                    "locationMode" to updated.locationMode,
                    "pollingIntervalSec" to safeInterval,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                updated.userLat?.let { patch["userLat"] = it.coerceIn(-90.0, 90.0) }
                updated.userLon?.let { patch["userLon"] = it.coerceIn(-180.0, 180.0) }
                updated.userLocationLabel?.take(120)?.let { patch["userLocationLabel"] = it }
                updated.deviceToken?.take(256)?.let { patch["deviceToken"] = it }
                docRef.update(patch).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Logging helpers ---

    suspend fun recordSystemLog(
        uid: String,
        category: String,
        source: String,
        message: String,
        severity: String = "INFO"
    ): Result<Unit> {
        val logId = "sys_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val docRef = userRoot(uid).collection("system_logs").document(logId)
        return try {
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "category" to category,
                    "source" to source.take(64),
                    "message" to message.take(390),
                    "severity" to severity,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    suspend fun recordNotificationLog(
        uid: String,
        earthquakeId: String,
        title: String,
        body: String,
        magnitude: Double,
        depthKm: Double,
        distanceKm: Double?,
        riskLevel: Int,
        source: String,
        status: String,
        testNotification: Boolean,
        errorMessage: String? = null
    ): Result<Unit> {
        val logId = "notif_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(6)}"
        val docRef = userRoot(uid).collection("notification_logs").document(logId)
        return try {
            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "earthquakeId" to EarthquakeProcessor.sanitizeId(earthquakeId),
                "title" to title.take(195),
                "body" to body.take(490),
                "magnitude" to magnitude.coerceIn(0.0, 10.5),
                "depthKm" to depthKm.coerceIn(0.0, 1000.0),
                "riskLevel" to riskLevel.coerceIn(0, 3),
                "source" to source.take(60),
                "status" to status,
                "testNotification" to testNotification,
                "sentAt" to FieldValue.serverTimestamp()
            )
            distanceKm?.takeIf { it in 0.0..25000.0 }?.let { payload["distanceKm"] = it }
            errorMessage?.take(290)?.let { payload["errorMessage"] = it }
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- End-to-End Official Seismic Sync Pipeline (BMKG + USGS -> Dedup -> Firestore -> Notification) ---

    suspend fun syncAndProcessEarthquakes(
        context: Context,
        uid: String,
        settings: DeviceSettings,
        allowRealNotifications: Boolean = true
    ): SyncOutcome {
        val now = System.currentTimeMillis()
        val rawEvents = mutableListOf<RawSeismicEvent>()

        // 1. Fetch official BMKG feeds independently with bounded exponential backoff
        var bmkgHealth = SourceHealthStatus("BMKG", reachable = false, lastFetchMs = now)
        try {
            val bmkgFetched = mutableListOf<RawSeismicEvent>()
            val autoRes = withExponentialBackoff { bmkg.getAutoGempa() }
            autoRes.infoGempa?.gempa?.let { EarthquakeProcessor.parseBmkgDto(it)?.let(bmkgFetched::add) }

            runCatching {
                val terkiniRes = withExponentialBackoff(maxAttempts = 2) { bmkg.getGempaTerkini() }
                terkiniRes.infoGempa?.gempa?.forEach { dto ->
                    EarthquakeProcessor.parseBmkgDto(dto)?.let(bmkgFetched::add)
                }
            }
            runCatching {
                val dirasakanRes = withExponentialBackoff(maxAttempts = 2) { bmkg.getGempaDirasakan() }
                dirasakanRes.infoGempa?.gempa?.forEach { dto ->
                    EarthquakeProcessor.parseBmkgDto(dto)?.let(bmkgFetched::add)
                }
            }

            if (bmkgFetched.isEmpty()) {
                bmkgHealth = bmkgHealth.copy(reachable = false, lastError = "Response BMKG kosong")
                recordSystemLog(uid, "API_ERROR", "BMKG", "Feed BMKG mengembalikan data kosong", "WARN")
            } else {
                rawEvents.addAll(bmkgFetched)
                bmkgHealth = SourceHealthStatus(
                    sourceName = "BMKG",
                    reachable = true,
                    lastFetchMs = System.currentTimeMillis(),
                    eventCount = bmkgFetched.size
                )
                recordSystemLog(uid, "API_FETCH", "BMKG", "Berhasil mengambil ${bmkgFetched.size} event resmi BMKG")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Gagal terhubung ke API BMKG"
            bmkgHealth = bmkgHealth.copy(reachable = false, lastError = msg)
            recordSystemLog(uid, "API_ERROR", "BMKG", "Error BMKG: $msg", "ERROR")
        }

        // 2. Fetch official USGS GeoJSON feed (runs even if BMKG fails!)
        var usgsHealth = SourceHealthStatus("USGS", reachable = false, lastFetchMs = now)
        try {
            val sevenDaysAgoMs = now - 7L * 24L * 60L * 60L * 1000L
            val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            val startIso = isoFmt.format(Date(sevenDaysAgoMs))
            val usgsRes = withExponentialBackoff {
                usgs.queryIndonesiaEvents(startTimeIso = startIso)
            }
            val usgsFetched = usgsRes.features.orEmpty().mapNotNull { EarthquakeProcessor.parseUsgsFeature(it) }
            rawEvents.addAll(usgsFetched)
            usgsHealth = SourceHealthStatus(
                sourceName = "USGS",
                reachable = true,
                lastFetchMs = System.currentTimeMillis(),
                eventCount = usgsFetched.size
            )
            recordSystemLog(uid, "API_FETCH", "USGS", "Berhasil mengambil ${usgsFetched.size} event resmi USGS")
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            val msg = e.localizedMessage ?: "Gagal terhubung ke API USGS"
            usgsHealth = usgsHealth.copy(reachable = false, lastError = msg)
            recordSystemLog(uid, "API_ERROR", "USGS", "Error USGS: $msg", "ERROR")
        }

        val overallState = when {
            bmkgHealth.reachable && usgsHealth.reachable -> DataSourceState.ACTIVE
            bmkgHealth.reachable || usgsHealth.reachable -> DataSourceState.DEGRADED
            else -> DataSourceState.OFFLINE
        }

        if (rawEvents.isEmpty()) {
            return SyncOutcome(
                overallState = overallState,
                bmkgHealth = bmkgHealth,
                usgsHealth = usgsHealth,
                syncedEventsCount = 0,
                newEventsCount = 0,
                duplicateCount = 0,
                notificationsSentCount = 0,
                lastSyncTimeMs = System.currentTimeMillis()
            )
        }

        // 3. Deduplicate & merge BMKG + USGS
        val mergeResult = EarthquakeProcessor.mergeEvents(rawEvents, uid, settings)
        if (mergeResult.duplicateCount > 0) {
            recordSystemLog(
                uid,
                "DUPLICATE",
                "PROCESSOR",
                "Menggabungkan ${mergeResult.duplicateCount} event duplikat lintas sumber BMKG/USGS"
            )
        }

        // 4. Load existing IDs to avoid duplicate writes/notifications
        val eqCol = userRoot(uid).collection("earthquakes")
        val existingDocs = try {
            eqCol.limit(150).get().await().documents.associateBy { it.id }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, eqCol.path)
            emptyMap()
        }
        val wasInitialSeed = existingDocs.isEmpty()

        // 4b. Load previously notified event keys for strict deduplication
        val notifCol = userRoot(uid).collection("notification_logs")
        val notifiedKeys = try {
            notifCol.limit(200).get().await().documents
                .filter { it.getBoolean("testNotification") != true && it.getString("status") == "SENT" }
                .mapNotNull { it.getString("earthquakeId") }
                .toMutableSet()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, notifCol.path)
            mutableSetOf()
        }

        val userCoords = EarthquakeProcessor.extractUserCoordinates(settings)
        var newEventsCount = 0
        var notifSentCount = 0

        // Persist up to 45 most recent merged events per cycle
        val toPersist = mergeResult.mergedEvents.take(45)
        for (record in toPersist) {
            val docId = EarthquakeProcessor.sanitizeId(record.id)
            val existing = existingDocs[docId]
            val docRef = eqCol.document(docId)
            try {
                if (existing == null) {
                    val createMap = buildEarthquakeCreateMap(uid, record)
                    docRef.set(createMap).await()
                    newEventsCount++

                    if (!wasInitialSeed && allowRealNotifications && !EarthquakeProcessor.isAlreadyNotified(notifiedKeys, docId)) {
                        val distKm = userCoords?.let { (uLat, uLon) ->
                            EarthquakeProcessor.haversineKm(uLat, uLon, record.latitude, record.longitude)
                        }
                        if (EarthquakeProcessor.shouldNotifyUser(record, settings, distKm)) {
                            val (title, body) = SeismicNotificationHelper.buildAlertContent(record, distKm)
                            val (sent, err) = SeismicNotificationHelper.showEarthquakeNotification(
                                context, record, distKm, settings
                            )
                            recordNotificationLog(
                                uid = uid,
                                earthquakeId = docId,
                                title = title,
                                body = body,
                                magnitude = record.magnitude,
                                depthKm = record.depthKm,
                                distanceKm = distKm,
                                riskLevel = record.riskLevel,
                                source = record.sources.joinToString("+"),
                                status = if (sent) "SENT" else "FAILED",
                                testNotification = false,
                                errorMessage = err
                            )
                            if (sent) {
                                notifiedKeys.add(docId)
                                notifSentCount++
                                recordSystemLog(
                                    uid, "NOTIFY_SENT", "NOTIFIER",
                                    "Alert terkirim: M${String.format(Locale.US, "%.1f", record.magnitude)} ${record.locationName}"
                                )
                            } else {
                                recordSystemLog(
                                    uid, "NOTIFY_FAILED", "NOTIFIER",
                                    "Alert gagal: ${err ?: "unknown"}", "WARN"
                                )
                            }
                        }
                    }
                } else {
                    // Only update if new source merged or key fields changed
                    val prevSources = (existing.get("sources") as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    val prevRisk = (existing.get("riskLevel") as? Number)?.toInt() ?: 0
                    val prevMag = (existing.get("magnitude") as? Number)?.toDouble() ?: record.magnitude
                    val prevDepth = (existing.get("depthKm") as? Number)?.toDouble() ?: record.depthKm
                    val prevTsunami = existing.getString("tsunamiStatus") ?: ""
                    val prevShakemap = existing.getString("shakemapUrl")
                    val changed = prevSources.toSet() != record.sources.toSet() ||
                        prevRisk != record.riskLevel ||
                        kotlin.math.abs(prevMag - record.magnitude) >= 0.05 ||
                        kotlin.math.abs(prevDepth - record.depthKm) >= 1.0 ||
                        prevTsunami != record.tsunamiStatus ||
                        (prevShakemap.isNullOrBlank() && !record.shakemapUrl.isNullOrBlank())

                    if (changed) {
                        val updateMap = mutableMapOf<String, Any>(
                            "sources" to record.sources.take(2),
                            "magnitude" to record.magnitude.coerceIn(0.0, 10.5),
                            "latitude" to record.latitude.coerceIn(-90.0, 90.0),
                            "longitude" to record.longitude.coerceIn(-180.0, 180.0),
                            "depthKm" to record.depthKm.coerceIn(0.0, 1000.0),
                            "locationName" to record.locationName.take(295),
                            "eventTimeMs" to record.eventTimeMs,
                            "tsunamiStatus" to record.tsunamiStatus,
                            "inIndonesia" to record.inIndonesia,
                            "riskLevel" to record.riskLevel.coerceIn(0, 3),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                        record.tsunamiMessage?.take(295)?.let { updateMap["tsunamiMessage"] = it }
                        record.feltReport?.take(295)?.let { updateMap["feltReport"] = it }
                        record.shakemapUrl?.take(495)?.let { updateMap["shakemapUrl"] = it }
                        record.bmkgRefId?.take(125)?.let { updateMap["bmkgRefId"] = it }
                        record.usgsRefId?.take(125)?.let { updateMap["usgsRefId"] = it }
                        docRef.update(updateMap).await()
                        recordSystemLog(
                            uid, "EVENT_UPDATE", "PROCESSOR",
                            "Parameter diperbarui: ${record.locationName} (M${String.format(Locale.US, "%.1f", prevMag)} -> M${String.format(Locale.US, "%.1f", record.magnitude)})"
                        )

                        // Only send update notification on SIGNIFICANT parameter change & deduplicate by revision key
                        val tsunamiEscalated = prevTsunami != com.example.data.model.TsunamiStatus.AVAILABLE.code &&
                            record.tsunamiStatus == com.example.data.model.TsunamiStatus.AVAILABLE.code
                        val revKey = "${docId}_m${(record.magnitude * 10).toInt()}"
                        if (!wasInitialSeed && allowRealNotifications &&
                            EarthquakeProcessor.shouldNotifySignificantUpdate(prevMag, prevDepth, prevTsunami, record) &&
                            !EarthquakeProcessor.isAlreadyNotified(notifiedKeys, revKey)
                        ) {
                            val distKm = userCoords?.let { (uLat, uLon) ->
                                EarthquakeProcessor.haversineKm(uLat, uLon, record.latitude, record.longitude)
                            }
                            if (EarthquakeProcessor.shouldNotifyUser(record, settings, distKm)) {
                                val (title, body) = SeismicNotificationHelper.buildUpdateContent(
                                    record, prevMag, prevDepth, tsunamiEscalated
                                )
                                val (sent, err) = SeismicNotificationHelper.showEarthquakeUpdateNotification(
                                    context, record, prevMag, prevDepth, tsunamiEscalated, settings
                                )
                                recordNotificationLog(
                                    uid = uid,
                                    earthquakeId = revKey,
                                    title = title,
                                    body = body,
                                    magnitude = record.magnitude,
                                    depthKm = record.depthKm,
                                    distanceKm = distKm,
                                    riskLevel = record.riskLevel,
                                    source = record.sources.joinToString("+"),
                                    status = if (sent) "SENT" else "FAILED",
                                    testNotification = false,
                                    errorMessage = err
                                )
                                if (sent) {
                                    notifiedKeys.add(revKey)
                                    notifSentCount++
                                }
                            }
                        }
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                handleFirestoreError(e, OperationType.WRITE, docRef.path)
            }
        }

        if (newEventsCount > 0) {
            recordSystemLog(
                uid, "NEW_EVENT", "PROCESSOR",
                "Menyimpan $newEventsCount event gempa baru ke database Firestore"
            )
        }

        return SyncOutcome(
            overallState = overallState,
            bmkgHealth = bmkgHealth,
            usgsHealth = usgsHealth,
            syncedEventsCount = toPersist.size,
            newEventsCount = newEventsCount,
            duplicateCount = mergeResult.duplicateCount,
            notificationsSentCount = notifSentCount,
            lastSyncTimeMs = System.currentTimeMillis()
        )
    }

    private fun buildEarthquakeCreateMap(uid: String, record: EarthquakeRecord): Map<String, Any> {
        val map = mutableMapOf<String, Any>(
            "userId" to uid,
            "externalId" to record.externalId.take(125),
            "sources" to record.sources.ifEmpty { listOf("BMKG") }.take(2),
            "magnitude" to record.magnitude.coerceIn(0.0, 10.5),
            "latitude" to record.latitude.coerceIn(-90.0, 90.0),
            "longitude" to record.longitude.coerceIn(-180.0, 180.0),
            "depthKm" to record.depthKm.coerceIn(0.0, 1000.0),
            "locationName" to record.locationName.take(295).ifBlank { "Indonesia" },
            "eventTimeMs" to record.eventTimeMs.coerceAtLeast(1L),
            "tsunamiStatus" to record.tsunamiStatus,
            "inIndonesia" to record.inIndonesia,
            "riskLevel" to record.riskLevel.coerceIn(0, 3),
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        record.tsunamiMessage?.take(295)?.let { map["tsunamiMessage"] = it }
        record.feltReport?.take(295)?.let { map["feltReport"] = it }
        record.shakemapUrl?.take(495)?.let { map["shakemapUrl"] = it }
        record.bmkgRefId?.take(125)?.let { map["bmkgRefId"] = it }
        record.usgsRefId?.take(125)?.let { map["usgsRefId"] = it }
        return map
    }

    suspend fun getEarthquakeById(uid: String, eqId: String): Result<EarthquakeRecord?> {
        val docRef = userRoot(uid).collection("earthquakes").document(eqId)
        return try {
            val snap = docRef.get().await()
            val item = if (snap.exists()) {
                snap.toObject(EarthquakeRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            } else null
            Result.success(item)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.GET, docRef.path)
            Result.failure(e)
        }
    }

    companion object {
        const val SETTINGS_DOC_ID = "alert_prefs"
    }
}
