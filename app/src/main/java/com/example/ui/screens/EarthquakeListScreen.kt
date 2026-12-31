package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UiState
import com.example.ui.components.ErrorStateCard
import com.example.ui.state.QuakeViewModel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.SlateCard
import com.example.ui.theme.TextSecondary

@Composable
fun EarthquakeListScreen(
    viewModel: QuakeViewModel,
    onOpenDetail: (String) -> Unit
) {
    val earthquakesState by viewModel.earthquakesState.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val nowTick by viewModel.nowTickMs.collectAsStateWithLifecycle()

    val allEvents = (earthquakesState as? UiState.Success)?.data.orEmpty()
    val filtered = remember(allEvents, filters, nowTick) {
        allEvents.filter { eq ->
            val passMag = eq.magnitude >= filters.minMagnitude
            val passRegion = filters.regionQuery.isBlank() ||
                eq.locationName.contains(filters.regionQuery, ignoreCase = true)
            val passSource = when (filters.sourceFilter) {
                "BMKG" -> eq.sources.contains("BMKG")
                "USGS" -> eq.sources.contains("USGS")
                "MERGED" -> eq.sources.size >= 2
                else -> true
            }
            val passRisk = filters.riskFilter == null || eq.riskLevel == filters.riskFilter
            val maxHours = filters.dateRangeHours
            val passDate = maxHours == null ||
                (nowTick - eq.eventTimeMs) <= maxHours.toLong() * 3600_000L
            passMag && passRegion && passSource && passRisk && passDate
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Riwayat Gempa",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "${filtered.size} dari ${allEvents.size} event tersimpan",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
                if (filters.minMagnitude > 0 || filters.regionQuery.isNotBlank() ||
                    filters.sourceFilter != "ALL" || filters.riskFilter != null ||
                    filters.dateRangeHours != null
                ) {
                    TextButton(
                        onClick = { viewModel.updateFilters { com.example.ui.state.HistoryFilters() } },
                        modifier = Modifier.testTag("reset_filters_button")
                    ) {
                        Text("Reset")
                    }
                }
            }
        }

        // Region search bar
        item {
            OutlinedTextField(
                value = filters.regionQuery,
                onValueChange = { q -> viewModel.updateFilters { it.copy(regionQuery = q) } },
                placeholder = { Text("Cari wilayah (mis. Jawa, Aceh, Papua)") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = "Cari") },
                trailingIcon = {
                    if (filters.regionQuery.isNotEmpty()) {
                        IconButton(onClick = { viewModel.updateFilters { it.copy(regionQuery = "") } }) {
                            Icon(Icons.Outlined.Clear, contentDescription = "Hapus pencarian")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = SlateCard,
                    unfocusedContainerColor = SlateCard,
                    focusedBorderColor = RadarCyan,
                    unfocusedBorderColor = HairlineBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("history_region_search")
            )
        }

        // Filter row 1: Magnitude & Date
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(0.0 to "Semua M", 4.5 to "M≥4.5", 5.0 to "M≥5.0", 6.0 to "M≥6.0").forEach { (mag, label) ->
                    FilterChip(
                        selected = filters.minMagnitude == mag,
                        onClick = { viewModel.updateFilters { it.copy(minMagnitude = mag) } },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                            selectedLabelColor = RadarCyan
                        )
                    )
                }
                listOf(null to "Semua Waktu", 24 to "24 Jam", 72 to "3 Hari", 168 to "7 Hari").forEach { (hrs, label) ->
                    FilterChip(
                        selected = filters.dateRangeHours == hrs,
                        onClick = { viewModel.updateFilters { it.copy(dateRangeHours = hrs) } },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                            selectedLabelColor = RadarCyan
                        )
                    )
                }
            }
        }

        // Filter row 2: Source & Risk level
        item {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("ALL" to "Semua Sumber", "BMKG" to "BMKG", "USGS" to "USGS", "MERGED" to "BMKG+USGS").forEach { (src, label) ->
                    FilterChip(
                        selected = filters.sourceFilter == src,
                        onClick = { viewModel.updateFilters { it.copy(sourceFilter = src) } },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                            selectedLabelColor = RadarCyan
                        )
                    )
                }
                listOf(null to "Semua Level", 3 to "L3 Tinggi", 2 to "L2 Peringatan", 1 to "L1 Waspada", 0 to "L0 Info").forEach { (lvl, label) ->
                    FilterChip(
                        selected = filters.riskFilter == lvl,
                        onClick = { viewModel.updateFilters { it.copy(riskFilter = lvl) } },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = RadarCyan.copy(alpha = 0.2f),
                            selectedLabelColor = RadarCyan
                        )
                    )
                }
            }
        }

        if (earthquakesState is UiState.Error) {
            item {
                ErrorStateCard(
                    message = (earthquakesState as UiState.Error).message,
                    onRetry = { viewModel.refreshNow() }
                )
            }
        } else if (filtered.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = SlateCard,
                    border = BorderStroke(1.dp, HairlineBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Outlined.Search,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(32.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "Tidak ada gempa sesuai filter",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Coba ubah ambang magnitudo, sumber, atau rentang tanggal.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        } else {
            items(filtered, key = { it.id }) { eq ->
                EarthquakeListRow(
                    record = eq,
                    distanceKm = viewModel.distanceToUserKm(eq),
                    nowTickMs = nowTick,
                    onClick = { onOpenDetail(eq.id) }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}
