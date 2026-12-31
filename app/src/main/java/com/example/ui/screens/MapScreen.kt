package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.RiskLevel
import com.example.data.model.UiState
import com.example.ui.components.FormatUtils
import com.example.ui.components.IndonesiaSeismicMap
import com.example.ui.components.RiskLevelBadge
import com.example.ui.components.SourceBadge
import com.example.ui.components.riskColor
import com.example.ui.state.QuakeViewModel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SlateCardElevated
import com.example.ui.theme.TextSecondary

@Composable
fun MapScreen(
    viewModel: QuakeViewModel,
    onOpenDetail: (String) -> Unit
) {
    val earthquakesState by viewModel.earthquakesState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val selectedId by viewModel.selectedMapQuakeId.collectAsStateWithLifecycle()
    val nowTick by viewModel.nowTickMs.collectAsStateWithLifecycle()

    val earthquakes = (earthquakesState as? UiState.Success)?.data.orEmpty()
    val selectedQuake = earthquakes.firstOrNull { it.id == selectedId } ?: earthquakes.firstOrNull()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(
                text = "Peta Episentrum Indonesia",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Cubit untuk zoom · Geser peta · Ketuk marker episentrum",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary
            )
        }

        // Legend bar
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = SlateCard,
            border = BorderStroke(1.dp, HairlineBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LegendItem(RiskLevel.INFO, "L0 Info")
                LegendItem(RiskLevel.WASPADA, "L1 Waspada")
                LegendItem(RiskLevel.PERINGATAN, "L2 Peringatan")
                LegendItem(RiskLevel.PERINGATAN_TINGGI, "L3 Tinggi")
            }
        }

        // Main Interactive Map
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            IndonesiaSeismicMap(
                earthquakes = earthquakes,
                userLat = if (settings.locationMode != "DISABLED") settings.userLat else null,
                userLon = if (settings.locationMode != "DISABLED") settings.userLon else null,
                alertRadiusKm = settings.alertRadiusKm,
                selectedQuakeId = selectedQuake?.id,
                interactive = true,
                onQuakeTap = { viewModel.selectMapQuake(it.id) },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("full_seismic_map")
            )
        }

        // Selected Earthquake Overlay Card
        if (selectedQuake != null) {
            val accent = riskColor(selectedQuake.riskEnum)
            val dist = viewModel.distanceToUserKm(selectedQuake)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateCardElevated,
                border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenDetail(selectedQuake.id) }
                    .testTag("map_selected_quake_card")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RiskLevelBadge(selectedQuake.riskEnum, compact = true)
                            selectedQuake.sources.forEach { SourceBadge(it) }
                        }
                        Text(
                            text = FormatUtils.formatRelativeAgo(selectedQuake.eventTimeMs, nowTick),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "M${FormatUtils.formatMagnitude(selectedQuake.magnitude)}",
                            style = MaterialTheme.typography.displayMedium,
                            color = accent,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedQuake.locationName,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "Dalam ${FormatUtils.formatDepth(selectedQuake.depthKm)} · Jarak ${FormatUtils.formatDistance(dist)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }

                    Button(
                        onClick = { onOpenDetail(selectedQuake.id) },
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RadarCyan,
                            contentColor = ObsidianBg
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("map_view_detail_button")
                    ) {
                        Text("Lihat Detail Gempa", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendItem(level: RiskLevel, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(riskColor(level))
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1
        )
    }
}
