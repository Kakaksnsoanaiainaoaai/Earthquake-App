package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DataSourceState
import com.example.data.model.EarthquakeRecord
import com.example.data.model.GroundedSummary
import com.example.data.model.UiState
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FormatUtils
import com.example.ui.components.IndonesiaSeismicMap
import com.example.ui.components.MetricCell
import com.example.ui.components.RiskLevelBadge
import com.example.ui.components.SourceBadge
import com.example.ui.components.SourceUnavailableBanner
import com.example.ui.components.SystemStatusPill
import com.example.ui.components.TsunamiStatusBanner
import com.example.ui.components.riskColor
import com.example.ui.state.QuakeViewModel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateCardElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun DashboardScreen(
    viewModel: QuakeViewModel,
    onOpenDetail: (String) -> Unit,
    onOpenMap: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenAdmin: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val polling by viewModel.pollingStatus.collectAsStateWithLifecycle()
    val nowTick by viewModel.nowTickMs.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val earthquakesState by viewModel.earthquakesState.collectAsStateWithLifecycle()
    val groundedNews by viewModel.groundedNewsState.collectAsStateWithLifecycle()
    val isOnline by viewModel.isDeviceOnline.collectAsStateWithLifecycle()

    val earthquakes = (earthquakesState as? UiState.Success)?.data.orEmpty()
    val latest = earthquakes.firstOrNull()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Header Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Quake Alert",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = FormatUtils.formatLastUpdated(polling.lastSyncTimeMs, nowTick),
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { viewModel.refreshNow() },
                        modifier = Modifier.testTag("dashboard_refresh_button")
                    ) {
                        if (polling.isSyncing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp,
                                color = RadarCyan
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Outlined.Refresh,
                                contentDescription = "Perbarui data gempa",
                                tint = MaterialTheme.colorScheme.onBackground
                            )
                        }
                    }
                    IconButton(
                        onClick = onOpenAdmin,
                        modifier = Modifier.testTag("dashboard_admin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AdminPanelSettings,
                            contentDescription = "Monitoring Admin",
                            tint = TextSecondary
                        )
                    }
                    IconButton(
                        onClick = onOpenAbout,
                        modifier = Modifier.testTag("dashboard_about_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Info,
                            contentDescription = "Tentang Aplikasi",
                            tint = TextSecondary
                        )
                    }
                }
            }
        }

        // System status strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                SystemStatusPill(
                    state = if (!isOnline) DataSourceState.OFFLINE else polling.overallState,
                    isSyncing = polling.isSyncing
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SourceHealthChip("BMKG", isOnline && polling.bmkgHealth.reachable)
                    SourceHealthChip("USGS", isOnline && polling.usgsHealth.reachable)
                }
            }
        }

        // Offline / Unavailable Warning Banner
        if (!isOnline || polling.overallState == DataSourceState.OFFLINE) {
            item {
                SourceUnavailableBanner(onRetry = { viewModel.refreshNow() })
            }
        }

        // Latest Earthquake Hero Card
        item {
            when (earthquakesState) {
                is UiState.Loading -> {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = SlateCard,
                        border = BorderStroke(1.dp, HairlineBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(180.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator(color = RadarCyan, strokeWidth = 2.5.dp)
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    "Mengambil data resmi BMKG & USGS...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
                is UiState.Error -> {
                    ErrorStateCard(
                        message = (earthquakesState as UiState.Error).message,
                        onRetry = { viewModel.refreshNow() }
                    )
                }
                else -> {
                    if (latest != null) {
                        LatestEarthquakeHeroCard(
                            record = latest,
                            distanceKm = viewModel.distanceToUserKm(latest),
                            nowTickMs = nowTick,
                            onClick = { onOpenDetail(latest.id) }
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = SlateCard,
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    "Belum ada event tersimpan",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "Tekan tombol perbarui untuk mengambil data gempa terbaru dari BMKG dan USGS.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                Button(
                                    onClick = { viewModel.refreshNow() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = RadarCyan,
                                        contentColor = ObsidianBg
                                    )
                                ) {
                                    Text("Ambil Data Sekarang")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Interactive Indonesia Map Preview
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Peta Episentrum Indonesia",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    TextButton(
                        onClick = onOpenMap,
                        modifier = Modifier.testTag("open_full_map_button")
                    ) {
                        Icon(Icons.Outlined.Map, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Layar Penuh")
                    }
                }
                IndonesiaSeismicMap(
                    earthquakes = earthquakes,
                    userLat = if (settings.locationMode != "DISABLED") settings.userLat else null,
                    userLon = if (settings.locationMode != "DISABLED") settings.userLon else null,
                    alertRadiusKm = settings.alertRadiusKm,
                    selectedQuakeId = latest?.id,
                    interactive = false,
                    onQuakeTap = { onOpenDetail(it.id) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .testTag("dashboard_map_preview")
                )
            }
        }

        // Google Search Grounding Card (gemini-helium + googleSearch tool)
        item {
            GroundedNewsCard(
                state = groundedNews,
                onFetch = { viewModel.refreshLatestGroundedNews() }
            )
        }

        // Quick Threshold Summary Strip
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlateCard,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSettings)
                    .testTag("dashboard_settings_strip")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "KONFIGURASI PERINGATAN AKTIF",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Min M${FormatUtils.formatMagnitude(settings.minimumMagnitude)} · Radius ${settings.alertRadiusKm} km · ${settings.userLocationLabel ?: "Lokasi nonaktif"}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = "Ubah pengaturan",
                        tint = RadarCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }

        // Recent Earthquakes Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Gempa Terbaru",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = onOpenHistory,
                    modifier = Modifier.testTag("open_history_button")
                ) {
                    Text("Lihat Semua")
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.AutoMirrored.Outlined.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                }
            }
        }

        items(earthquakes.take(6), key = { it.id }) { eq ->
            EarthquakeListRow(
                record = eq,
                distanceKm = viewModel.distanceToUserKm(eq),
                nowTickMs = nowTick,
                onClick = { onOpenDetail(eq.id) }
            )
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun SourceHealthChip(name: String, ok: Boolean) {
    val color = if (ok) com.example.ui.theme.StatusActiveGreen else TextTertiary
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.4f))
    ) {
        Text(
            text = "$name ${if (ok) "OK" else "—"}",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun LatestEarthquakeHeroCard(
    record: EarthquakeRecord,
    distanceKm: Double?,
    nowTickMs: Long,
    onClick: () -> Unit
) {
    val accent = riskColor(record.riskEnum)
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SlateCardElevated,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("latest_quake_hero_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "GEMPA TERDETEKSI TERBARU",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    fontWeight = FontWeight.Bold
                )
                RiskLevelBadge(record.riskEnum)
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "M${FormatUtils.formatMagnitude(record.magnitude)}",
                        style = MaterialTheme.typography.displayMedium,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = record.locationName,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "${FormatUtils.formatWibShort(record.eventTimeMs)} · ${FormatUtils.formatRelativeAgo(record.eventTimeMs, nowTickMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        record.sources.forEach { SourceBadge(it) }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MetricCell("Kedalaman", FormatUtils.formatDepth(record.depthKm), Modifier.weight(1f))
                MetricCell("Jarak Anda", FormatUtils.formatDistance(distanceKm), Modifier.weight(1f))
            }

            TsunamiStatusBanner(
                status = record.tsunamiEnum,
                officialMessage = record.tsunamiMessage
            )
        }
    }
}

@Composable
fun EarthquakeListRow(
    record: EarthquakeRecord,
    distanceKm: Double?,
    nowTickMs: Long,
    onClick: () -> Unit
) {
    val accent = riskColor(record.riskEnum)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = SlateCard,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("quake_item_${record.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .width(64.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.14f))
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = FormatUtils.formatMagnitude(record.magnitude),
                    style = MaterialTheme.typography.headlineMedium,
                    color = accent,
                    fontWeight = FontWeight.Bold
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.locationName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Dalam ${FormatUtils.formatDepth(record.depthKm)} · Jarak ${FormatUtils.formatDistance(distanceKm)} · ${FormatUtils.formatRelativeAgo(record.eventTimeMs, nowTickMs)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RiskLevelBadge(record.riskEnum, compact = true)
                    record.sources.forEach { SourceBadge(it) }
                }
            }
        }
    }
}

@Composable
fun GroundedNewsCard(
    state: UiState<GroundedSummary>,
    onFetch: () -> Unit,
    title: String = "Ringkasan Resmi via Google Search"
) {
    val context = LocalContext.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = SlateCard,
        border = BorderStroke(1.dp, HairlineBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Public,
                        contentDescription = "Google Search Grounding",
                        tint = RadarCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                TextButton(
                    onClick = onFetch,
                    enabled = state !is UiState.Loading,
                    modifier = Modifier.testTag("fetch_grounded_news_button")
                ) {
                    Text(if (state is UiState.Success) "Perbarui" else "Cari")
                }
            }

            when (state) {
                is UiState.Idle -> {
                    Text(
                        text = "Gunakan Google Search untuk memeriksa pembaruan resmi terkini dari BMKG, BNPB, dan BPBD terkait aktivitas gempa.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
                is UiState.Loading -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = RadarCyan
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Memeriksa laporan resmi terbaru...",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
                is UiState.Error -> {
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = com.example.ui.theme.RiskTinggiColor
                    )
                }
                is UiState.Success -> {
                    val summary = state.data
                    Text(
                        text = summary.text,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (summary.sources.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "SUMBER TERVERIFIKASI",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                        summary.sources.take(4).forEach { src ->
                            Text(
                                text = "↗ ${src.title}",
                                style = MaterialTheme.typography.bodySmall,
                                color = RadarCyan,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        runCatching {
                                            context.startActivity(
                                                Intent(Intent.ACTION_VIEW, Uri.parse(src.url))
                                            )
                                        }
                                    }
                                    .padding(vertical = 3.dp)
                            )
                        }
                    }
                }
                is UiState.Streaming -> Unit
            }
        }
    }
}
