package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.data.config.EndpointConfig
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun AboutScreen(onBack: () -> Unit) {
    BackHandler(onBack = onBack)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
                }
                Spacer(Modifier.width(4.dp))
                Text("Tentang & Sumber Data", style = MaterialTheme.typography.headlineMedium)
            }
        }

        item {
            InfoCard(
                title = "PRINSIP UTAMA",
                body = "Quake Alert Indonesia adalah sistem pemantauan dan peringatan berbasis data gempa yang SUDAH TERDETEKSI secara resmi. Aplikasi ini bukan alat prediksi gempa bumi."
            )
        }

        item {
            InfoCard(
                title = "SUMBER DATA RESMI",
                body = "1. BMKG (Badan Meteorologi, Klimatologi, dan Geofisika) — Sumber utama melalui feed resmi TEWS Open Data:\n" +
                    "• ${EndpointConfig.BMKG_BASE_URL}${EndpointConfig.BMKG_AUTOGEMPA_PATH}\n" +
                    "• ${EndpointConfig.BMKG_BASE_URL}${EndpointConfig.BMKG_TERKINI_PATH}\n" +
                    "• ${EndpointConfig.BMKG_BASE_URL}${EndpointConfig.BMKG_DIRASAKAN_PATH}\n\n" +
                    "2. USGS (United States Geological Survey) — Sumber pembanding & fallback:\n" +
                    "• ${EndpointConfig.USGS_BASE_URL}${EndpointConfig.USGS_QUERY_PATH}"
            )
        }

        item {
            InfoCard(
                title = "ARSITEKTUR & PEMROSESAN",
                body = "BMKG + USGS Feed → Bounded Retry → Deduplikasi Lintas Sumber (waktu, jarak, magnitudo, kedalaman) → Perhitungan Risiko Level 0–3 → Cloud Firestore → Notifikasi Sistem Android (WorkManager latar belakang & polling aktif)."
            )
        }

        item {
            InfoCard(
                title = "CATATAN NOTIFIKASI LATAR BELAKANG",
                body = "Versi Android ini menjalankan pemantauan otomatis di latar belakang menggunakan Jetpack WorkManager dan mengirimkan notifikasi sistem berprioritas tinggi. Untuk pengiriman server-push lintas perangkat secara instan melalui Firebase Cloud Messaging (FCM), aktifkan FCM dan hubungkan backend Cloud Functions di Firebase Console."
            )
        }

        item {
            InfoCard(
                title = "PRIVASI LOKASI",
                body = "Koordinat lokasi pengguna hanya digunakan secara lokal dan privat pada akun Anda untuk menghitung jarak ke episentrum serta menentukan tingkat peringatan relevan. Data lokasi tidak pernah dibagikan secara publik."
            )
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateCard,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.labelSmall, color = RadarCyan)
            Text(body, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
    }
}
