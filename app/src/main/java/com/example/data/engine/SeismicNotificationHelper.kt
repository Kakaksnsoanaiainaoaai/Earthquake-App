package com.example.data.engine

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.DeviceSettings
import com.example.data.model.EarthquakeRecord
import com.example.data.model.RiskLevel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object SeismicNotificationHelper {
    const val CHANNEL_HIGH = "QUAKE_ALERT_HIGH"
    const val CHANNEL_NORMAL = "QUAKE_ALERT_NORMAL"
    const val CHANNEL_INFO = "QUAKE_INFO"
    const val EXTRA_EARTHQUAKE_ID = "extra_earthquake_id"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val highChannel = NotificationChannel(
            CHANNEL_HIGH,
            "QUAKE ALERT HIGH",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Peringatan gempa tingkat tinggi, dekat, atau berpotensi tsunami"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 150, 400, 150, 600)
            setSound(alarmSound, audioAttrs)
        }

        val normalChannel = NotificationChannel(
            CHANNEL_NORMAL,
            "QUAKE ALERT NORMAL",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Peringatan gempa waspada yang memenuhi ambang pengguna"
            enableVibration(true)
        }

        val infoChannel = NotificationChannel(
            CHANNEL_INFO,
            "QUAKE INFO",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Informasi gempa ringan dan notifikasi uji sistem tanpa suara keras"
            setSound(null, null)
            enableVibration(false)
        }

        manager.createNotificationChannel(highChannel)
        manager.createNotificationChannel(normalChannel)
        manager.createNotificationChannel(infoChannel)
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }
    }

    fun channelForRiskLevel(level: Int): String = when {
        level >= RiskLevel.PERINGATAN.level -> CHANNEL_HIGH
        level == RiskLevel.WASPADA.level -> CHANNEL_NORMAL
        else -> CHANNEL_INFO
    }

    fun buildAlertContent(record: EarthquakeRecord, distanceKm: Double?): Pair<String, String> {
        val risk = record.riskEnum
        val prefix = when (risk) {
            RiskLevel.PERINGATAN_TINGGI -> "QUAKE ALERT — TINGGI"
            RiskLevel.PERINGATAN -> "QUAKE ALERT"
            RiskLevel.WASPADA -> "WASPADA GEMPA"
            RiskLevel.INFO -> "INFO GEMPA"
        }
        val magStr = String.format(Locale.US, "M%.1f", record.magnitude)
        val depthStr = String.format(Locale.US, "%.0f km", record.depthKm)
        val distLine = distanceKm?.let { String.format(Locale.US, "\nJarak Anda: %.0f km", it) } ?: ""
        val timeFmt = SimpleDateFormat("HH:mm:ss 'WIB'", Locale.forLanguageTag("id-ID")).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }
        val timeStr = timeFmt.format(Date(record.eventTimeMs))
        val sourcesStr = record.sources.joinToString(" + ").ifEmpty { "BMKG" }
        val body = "$magStr — ${record.locationName}\nKedalaman: $depthStr$distLine\nWaktu: $timeStr • Sumber: $sourcesStr"
        return prefix to body
    }

    fun buildUpdateContent(
        record: EarthquakeRecord,
        previousMag: Double,
        previousDepthKm: Double,
        tsunamiEscalated: Boolean
    ): Pair<String, String> {
        val title = "EARTHQUAKE UPDATE"
        val details = buildList {
            if (kotlin.math.abs(record.magnitude - previousMag) >= 0.3) {
                add(
                    "Magnitudo diperbarui: M${String.format(Locale.US, "%.1f", previousMag)} → M${String.format(Locale.US, "%.1f", record.magnitude)}"
                )
            }
            if (kotlin.math.abs(record.depthKm - previousDepthKm) >= 25.0) {
                add(
                    "Kedalaman diperbarui: ${String.format(Locale.US, "%.0f", previousDepthKm)} km → ${String.format(Locale.US, "%.0f", record.depthKm)} km"
                )
            }
            if (tsunamiEscalated) {
                add("Status tsunami diperbarui: INFORMASI TSUNAMI TERSEDIA")
            }
        }.joinToString("\n")
        val body = "$details\nLokasi: ${record.locationName}\nSumber: ${record.sources.joinToString(" + ")}"
        return title to body
    }

    fun showEarthquakeNotification(
        context: Context,
        record: EarthquakeRecord,
        distanceKm: Double?,
        settings: DeviceSettings
    ): Pair<Boolean, String?> {
        val (title, body) = buildAlertContent(record, distanceKm)
        return dispatchNotification(
            context = context,
            notifId = record.id.hashCode(),
            channelId = channelForRiskLevel(record.riskLevel),
            title = title,
            summary = "${String.format(Locale.US, "M%.1f", record.magnitude)} — ${record.locationName}",
            bigBody = body,
            deepLinkQuakeId = record.id,
            highPriority = record.riskLevel >= RiskLevel.PERINGATAN.level,
            soundEnabled = settings.soundEnabled && record.riskLevel >= RiskLevel.WASPADA.level,
            vibrationEnabled = settings.vibrationEnabled && record.riskLevel >= RiskLevel.WASPADA.level
        )
    }

    fun showEarthquakeUpdateNotification(
        context: Context,
        record: EarthquakeRecord,
        previousMag: Double,
        previousDepthKm: Double,
        tsunamiEscalated: Boolean,
        settings: DeviceSettings
    ): Pair<Boolean, String?> {
        val (title, body) = buildUpdateContent(record, previousMag, previousDepthKm, tsunamiEscalated)
        return dispatchNotification(
            context = context,
            notifId = "${record.id}_upd_${(record.magnitude * 10).toInt()}".hashCode(),
            channelId = if (tsunamiEscalated || record.riskLevel >= RiskLevel.PERINGATAN.level) CHANNEL_HIGH else CHANNEL_NORMAL,
            title = title,
            summary = "M${String.format(Locale.US, "%.1f", record.magnitude)} — ${record.locationName}",
            bigBody = body,
            deepLinkQuakeId = record.id,
            highPriority = tsunamiEscalated || record.riskLevel >= RiskLevel.PERINGATAN.level,
            soundEnabled = settings.soundEnabled,
            vibrationEnabled = settings.vibrationEnabled
        )
    }

    fun showTestNotification(
        context: Context,
        settings: DeviceSettings
    ): Pair<Boolean, String?> {
        val body = "Ini adalah TEST NOTIFICATION (bukan gempa asli). " +
            "Ambang aktif: M${String.format(Locale.US, "%.1f", settings.minimumMagnitude)} • " +
            "Radius: ${settings.alertRadiusKm} km."
        return dispatchNotification(
            context = context,
            notifId = 999001,
            channelId = CHANNEL_INFO,
            title = "TEST NOTIFICATION — Quake Alert",
            summary = "Uji saluran notifikasi Android berhasil.",
            bigBody = body,
            deepLinkQuakeId = null,
            highPriority = false,
            soundEnabled = false,
            vibrationEnabled = false
        )
    }

    private fun dispatchNotification(
        context: Context,
        notifId: Int,
        channelId: String,
        title: String,
        summary: String,
        bigBody: String,
        deepLinkQuakeId: String?,
        highPriority: Boolean,
        soundEnabled: Boolean,
        vibrationEnabled: Boolean
    ): Pair<Boolean, String?> {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) {
            return false to "Izin notifikasi sistem belum diberikan"
        }

        val detailIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            if (!deepLinkQuakeId.isNullOrBlank()) {
                putExtra(EXTRA_EARTHQUAKE_ID, deepLinkQuakeId)
            }
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notifId,
            detailIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(summary)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigBody))
            .setPriority(if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!deepLinkQuakeId.isNullOrBlank()) {
            builder.addAction(0, "Lihat Detail", pendingIntent)
        }
        if (!soundEnabled) {
            builder.setSilent(true)
        }
        if (vibrationEnabled && soundEnabled) {
            builder.setVibrate(longArrayOf(0, 350, 150, 400))
        }

        return try {
            NotificationManagerCompat.from(context).notify(notifId, builder.build())
            true to null
        } catch (e: SecurityException) {
            false to (e.localizedMessage ?: "SecurityException saat mengirim notifikasi")
        } catch (e: Exception) {
            false to (e.localizedMessage ?: "Gagal menampilkan notifikasi")
        }
    }
}
