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
    const val CHANNEL_CRITICAL = "quake_alerts_critical"
    const val CHANNEL_STANDARD = "quake_alerts_standard"
    const val CHANNEL_TEST = "quake_alerts_test"
    const val EXTRA_EARTHQUAKE_ID = "extra_earthquake_id"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val alarmSound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val audioAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        val criticalChannel = NotificationChannel(
            CHANNEL_CRITICAL,
            "Peringatan Gempa Tinggi",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Peringatan segera untuk gempa signifikan, dekat, atau berpotensi tsunami"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 400, 150, 400, 150, 600)
            setSound(alarmSound, audioAttrs)
        }

        val standardChannel = NotificationChannel(
            CHANNEL_STANDARD,
            "Info & Waspada Gempa",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Pembaruan gempa yang memenuhi ambang magnitudo atau radius"
            enableVibration(true)
        }

        val testChannel = NotificationChannel(
            CHANNEL_TEST,
            "Notifikasi Uji Sistem",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "Khusus pengujian notifikasi dari Pengaturan atau Admin"
        }

        manager.createNotificationChannel(criticalChannel)
        manager.createNotificationChannel(standardChannel)
        manager.createNotificationChannel(testChannel)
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

    fun buildAlertContent(record: EarthquakeRecord, distanceKm: Double?): Pair<String, String> {
        val risk = record.riskEnum
        val prefix = when (risk) {
            RiskLevel.PERINGATAN_TINGGI -> "PERINGATAN TINGGI GEMPA"
            RiskLevel.PERINGATAN -> "PERINGATAN GEMPA"
            RiskLevel.WASPADA -> "WASPADA GEMPA"
            RiskLevel.INFO -> "INFO GEMPA"
        }
        val magStr = String.format(Locale.US, "M%.1f", record.magnitude)
        val depthStr = String.format(Locale.US, "%.0f km", record.depthKm)
        val distLine = distanceKm?.let { String.format(Locale.US, "\nJarak: %.0f km", it) } ?: ""
        val timeFmt = SimpleDateFormat("HH:mm:ss 'WIB'", Locale.forLanguageTag("id-ID")).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }
        val timeStr = timeFmt.format(Date(record.eventTimeMs))
        val sourcesStr = record.sources.joinToString(" + ").ifEmpty { "BMKG" }
        val body = "$magStr — ${record.locationName}\nKedalaman: $depthStr$distLine\nWaktu: $timeStr • Sumber: $sourcesStr\nKetuk untuk melihat detail."
        return prefix to body
    }

    /**
     * Dispatches a real Android system notification.
     * Returns Pair(success, errorMessageOrNull).
     */
    fun showEarthquakeNotification(
        context: Context,
        record: EarthquakeRecord,
        distanceKm: Double?,
        settings: DeviceSettings
    ): Pair<Boolean, String?> {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) {
            return false to "Izin notifikasi sistem belum diberikan"
        }

        val (title, body) = buildAlertContent(record, distanceKm)
        val channelId = if (record.riskLevel >= RiskLevel.PERINGATAN.level) {
            CHANNEL_CRITICAL
        } else {
            CHANNEL_STANDARD
        }

        val detailIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_EARTHQUAKE_ID, record.id)
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            record.id.hashCode(),
            detailIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("${String.format(Locale.US, "M%.1f", record.magnitude)} — ${record.locationName}")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(
                if (record.riskLevel >= RiskLevel.PERINGATAN.level)
                    NotificationCompat.PRIORITY_HIGH
                else
                    NotificationCompat.PRIORITY_DEFAULT
            )
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .addAction(0, "Lihat Detail", pendingIntent)

        if (!settings.soundEnabled) {
            builder.setSilent(true)
        }
        if (settings.vibrationEnabled && settings.soundEnabled) {
            builder.setVibrate(longArrayOf(0, 350, 150, 400))
        }

        return try {
            NotificationManagerCompat.from(context).notify(record.id.hashCode(), builder.build())
            true to null
        } catch (e: SecurityException) {
            false to (e.localizedMessage ?: "SecurityException saat mengirim notifikasi")
        } catch (e: Exception) {
            false to (e.localizedMessage ?: "Gagal menampilkan notifikasi")
        }
    }

    fun showTestNotification(
        context: Context,
        settings: DeviceSettings
    ): Pair<Boolean, String?> {
        ensureChannels(context)
        if (!hasNotificationPermission(context)) {
            return false to "Izin notifikasi sistem belum diberikan"
        }

        val openIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            999001,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val body = "Ini adalah NOTIFIKASI UJI (bukan gempa asli). " +
            "Ambang aktif: M${String.format(Locale.US, "%.1f", settings.minimumMagnitude)} • " +
            "Radius: ${settings.alertRadiusKm} km."

        val builder = NotificationCompat.Builder(context, CHANNEL_TEST)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("[TEST] Quake Alert Indonesia")
            .setContentText("Uji saluran notifikasi berhasil aktif.")
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (!settings.soundEnabled) {
            builder.setSilent(true)
        }

        return try {
            NotificationManagerCompat.from(context).notify(999001, builder.build())
            true to null
        } catch (e: Exception) {
            false to (e.localizedMessage ?: "Gagal mengirim notifikasi uji")
        }
    }
}
