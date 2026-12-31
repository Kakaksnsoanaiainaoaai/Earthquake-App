package com.example.ui.components

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

object FormatUtils {
    private val wibFormatter = SimpleDateFormat("dd MMM yyyy • HH:mm:ss 'WIB'", Locale.forLanguageTag("id-ID")).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }

    private val shortTimeFormatter = SimpleDateFormat("HH:mm 'WIB'", Locale.forLanguageTag("id-ID")).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }

    private val shortDateFormatter = SimpleDateFormat("dd MMM HH:mm", Locale.forLanguageTag("id-ID")).apply {
        timeZone = TimeZone.getTimeZone("Asia/Jakarta")
    }

    fun formatWibFull(epochMs: Long): String {
        if (epochMs <= 0L) return "—"
        return wibFormatter.format(Date(epochMs))
    }

    fun formatWibShort(epochMs: Long): String {
        if (epochMs <= 0L) return "—"
        return shortTimeFormatter.format(Date(epochMs))
    }

    fun formatDateShort(epochMs: Long): String {
        if (epochMs <= 0L) return "—"
        return shortDateFormatter.format(Date(epochMs))
    }

    fun formatRelativeAgo(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (epochMs <= 0L) return "Belum ada data"
        val diffSec = ((nowMs - epochMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60 -> "$diffSec detik lalu"
            diffSec < 3600 -> "${diffSec / 60} menit lalu"
            diffSec < 86400 -> "${diffSec / 3600} jam lalu"
            else -> "${diffSec / 86400} hari lalu"
        }
    }

    fun formatLastUpdated(epochMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (epochMs <= 0L) return "Menunggu sinkronisasi pertama..."
        val diffSec = ((nowMs - epochMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60 -> "Terakhir diperbarui: $diffSec detik lalu"
            diffSec < 3600 -> "Terakhir diperbarui: ${diffSec / 60} menit lalu"
            else -> "Terakhir diperbarui: ${diffSec / 3600} jam lalu"
        }
    }

    fun formatMagnitude(mag: Double): String = String.format(Locale.US, "%.1f", mag)

    fun formatDepth(depthKm: Double): String = String.format(Locale.US, "%.0f km", depthKm)

    fun formatDistance(distanceKm: Double?): String =
        distanceKm?.let { String.format(Locale.US, "%.0f km", it) } ?: "Lokasi nonaktif"

    fun formatLatLon(lat: Double, lon: Double): String {
        val latDir = if (lat < 0) "LS" else "LU"
        val lonDir = if (lon < 0) "BB" else "BT"
        return String.format(Locale.US, "%.2f° %s, %.2f° %s", abs(lat), latDir, abs(lon), lonDir)
    }
}
