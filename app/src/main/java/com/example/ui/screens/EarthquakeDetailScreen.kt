package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Psychology
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.UiState
import com.example.ui.components.FormatUtils
import com.example.ui.components.IndonesiaSeismicMap
import com.example.ui.components.MetricCell
import com.example.ui.components.RiskLevelBadge
import com.example.ui.components.SourceBadge
import com.example.ui.components.TsunamiStatusBanner
import com.example.ui.components.riskColor
import com.example.ui.state.QuakeViewModel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RiskTinggiColor
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateCardElevated
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun EarthquakeDetailScreen(
    quakeId: String,
    viewModel: QuakeViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val earthquakesState by viewModel.earthquakesState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val deepMap by viewModel.deepAnalysisState.collectAsStateWithLifecycle()
    val groundingMap by viewModel.detailGroundingState.collectAsStateWithLifecycle()

    val record = (earthquakesState as? UiState.Success)?.data?.firstOrNull { it.id == quakeId }

    if (record == null) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .padding(16.dp)
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Kembali")
            }
            Spacer(Modifier.height(24.dp))
            Text("Data gempa tidak ditemukan.", color = TextSecondary)
        }
        return
    }

    val distanceKm = viewModel.distanceToUserKm(record)
    val accent = riskColor(record.riskEnum)
    val deepState = deepMap[record.id] ?: UiState.Idle
    val groundingState = groundingMap[record.id] ?: UiState.Idle

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Back & Header
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier.testTag("detail_back_button")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Kembali",
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                Spacer(Modifier.width(4.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Detail Kejadian Gempa",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "ID: ${record.externalId}",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                }
            }
        }

        // Magnitude + Badges Hero
        item {
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = SlateCardElevated,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RiskLevelBadge(record.riskEnum)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            record.sources.forEach { SourceBadge(it) }
                        }
                    }

                    Text(
                        text = "M${FormatUtils.formatMagnitude(record.magnitude)}",
                        style = MaterialTheme.typography.displayLarge,
                        color = accent,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = record.locationName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    Text(
                        text = FormatUtils.formatWibFull(record.eventTimeMs),
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )

                    if (record.sources.size >= 2) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = RadarCyan.copy(alpha = 0.1f),
                            border = BorderStroke(0.5.dp, RadarCyan.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = "Event terverifikasi silang dari BMKG & USGS dan digabung menjadi satu kejadian.",
                                style = MaterialTheme.typography.bodySmall,
                                color = RadarCyan,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }
        }

        // Tsunami Official Status Banner
        item {
            TsunamiStatusBanner(
                status = record.tsunamiEnum,
                officialMessage = record.tsunamiMessage
            )
        }

        // Telemetry Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCell("Kedalaman", FormatUtils.formatDepth(record.depthKm), Modifier.weight(1f))
                    MetricCell("Jarak Anda", FormatUtils.formatDistance(distanceKm), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCell("Koordinat", FormatUtils.formatLatLon(record.latitude, record.longitude), Modifier.weight(1f))
                    MetricCell("Wilayah ID", if (record.inIndonesia) "Indonesia" else "Luar Batas Utama", Modifier.weight(1f))
                }
            }
        }

        // Felt report (MMI / Dirasakan)
        if (!record.feltReport.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateCard,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "LAPORAN DIRASAKAN (MMI / DYFI)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = record.feltReport,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        // Official BMKG Shakemap
        if (!record.shakemapUrl.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = SlateCard,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "PETA GUNCANGAN (SHAKEMAP BMKG)",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                        AsyncImage(
                            model = record.shakemapUrl,
                            contentDescription = "Peta guncangan Shakemap resmi BMKG",
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                        )
                    }
                }
            }
        }

        // Focused Map Preview
        item {
            IndonesiaSeismicMap(
                earthquakes = listOf(record),
                userLat = if (settings.locationMode != "DISABLED") settings.userLat else null,
                userLon = if (settings.locationMode != "DISABLED") settings.userLon else null,
                alertRadiusKm = settings.alertRadiusKm,
                selectedQuakeId = record.id,
                interactive = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
            )
        }

        // High-Thinking Gemini Analysis (gemini-4-carbon, ThinkingLevel.HIGH, no maxOutputTokens)
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateCard,
                border = BorderStroke(1.dp, RadarCyan.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Outlined.Psychology,
                            contentDescription = "Analisis Risiko Mendalam",
                            tint = RadarCyan,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Analisis Risiko Mendalam",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Evaluasi tektonik, dampak relatif & panduan keselamatan",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                        }
                    }

                    when (deepState) {
                        is UiState.Idle -> {
                            Button(
                                onClick = { viewModel.runDeepSeismicAnalysis(record) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RadarCyan,
                                    contentColor = ObsidianBg
                                ),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("run_deep_analysis_button")
                            ) {
                                Text("Jalankan Analisis Mendalam", fontWeight = FontWeight.Bold)
                            }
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
                                    text = "Menganalisis parameter seismik dan konteks tektonik...",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                        is UiState.Streaming -> {
                            Text(
                                text = deepState.data,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        is UiState.Success -> {
                            Text(
                                text = deepState.data,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        is UiState.Error -> {
                            Text(
                                text = deepState.message,
                                style = MaterialTheme.typography.bodySmall,
                                color = RiskTinggiColor
                            )
                            Button(
                                onClick = { viewModel.runDeepSeismicAnalysis(record) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RadarCyan,
                                    contentColor = ObsidianBg
                                )
                            ) {
                                Text("Coba Ulang")
                            }
                        }
                    }
                }
            }
        }

        // Google Search Grounding for this specific earthquake (gemini-helium + googleSearch)
        item {
            GroundedNewsCard(
                state = groundingState,
                title = "Berita & Update Terverifikasi",
                onFetch = { viewModel.searchVerifiedUpdatesForEvent(record) }
            )
        }

        // Data source reference IDs & last updated
        item {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = SlateCard,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "METADATA SUMBER",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextTertiary
                    )
                    record.bmkgRefId?.let {
                        Text("Ref BMKG: $it", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    record.usgsRefId?.let {
                        Text("Ref USGS: $it", style = MaterialTheme.typography.labelSmall, color = TextSecondary)
                    }
                    record.updatedAt?.let {
                        Text(
                            "Pembaruan terakhir: ${FormatUtils.formatWibFull(it.toDate().time)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}
