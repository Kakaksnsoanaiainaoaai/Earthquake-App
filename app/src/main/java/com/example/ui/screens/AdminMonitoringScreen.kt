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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.engine.SeismicNotificationHelper
import com.example.data.model.DataSourceState
import com.example.data.model.UiState
import com.example.ui.components.FormatUtils
import com.example.ui.components.MetricCell
import com.example.ui.state.QuakeViewModel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RiskTinggiColor
import com.example.ui.theme.SlateCard
import com.example.ui.theme.StatusActiveGreen
import com.example.ui.theme.StatusOfflineAmber
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary

@Composable
fun AdminMonitoringScreen(
    viewModel: QuakeViewModel,
    onBack: () -> Unit
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val polling by viewModel.pollingStatus.collectAsStateWithLifecycle()
    val eqState by viewModel.earthquakesState.collectAsStateWithLifecycle()
    val notifState by viewModel.notificationLogsState.collectAsStateWithLifecycle()
    val sysState by viewModel.systemLogsState.collectAsStateWithLifecycle()

    val earthquakes = (eqState as? UiState.Success)?.data.orEmpty()
    val notifLogs = (notifState as? UiState.Success)?.data.orEmpty()
    val sysLogs = (sysState as? UiState.Success)?.data.orEmpty()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val notifPermOk = SeismicNotificationHelper.hasNotificationPermission(context)
    val sentCount = notifLogs.count { it.status == "SENT" && !it.testNotification }
    val failedCount = notifLogs.count { it.status == "FAILED" }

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
                Column {
                    Text("Admin Monitoring", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "Telemetri sistem, status API resmi & log operasional",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary
                    )
                }
            }
        }

        // Core Service Status Matrix
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateCard,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("STATUS KOMPONEN SISTEM", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    StatusRow(
                        "Android App Version",
                        "v${com.example.BuildConfig.VERSION_NAME} (${com.example.BuildConfig.VERSION_CODE})",
                        true
                    )
                    StatusRow("System Status", if (polling.overallState != DataSourceState.OFFLINE) "OPERATIONAL" else "OFFLINE", polling.overallState != DataSourceState.OFFLINE)
                    StatusRow("BMKG Status", if (polling.bmkgHealth.reachable) "ONLINE (${polling.bmkgHealth.eventCount} event)" else (polling.bmkgHealth.lastError ?: "OFFLINE"), polling.bmkgHealth.reachable)
                    StatusRow("USGS Status", if (polling.usgsHealth.reachable) "ONLINE (${polling.usgsHealth.eventCount} event)" else (polling.usgsHealth.lastError ?: "OFFLINE"), polling.usgsHealth.reachable)
                    StatusRow("Database (Firestore)", if (eqState !is UiState.Error) "CONNECTED" else "ERROR", eqState !is UiState.Error)
                    StatusRow("Notification Service", if (notifPermOk) "READY" else "PERMISSION DENIED", notifPermOk)
                    StatusRow(
                        "Device Token",
                        if (!settings.deviceToken.isNullOrBlank()) "REGISTERED" else "PENDING",
                        !settings.deviceToken.isNullOrBlank()
                    )
                }
            }
        }

        // Telemetry Metrics Grid
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCell("Last BMKG Sync", FormatUtils.formatRelativeAgo(polling.bmkgHealth.lastFetchMs), Modifier.weight(1f))
                    MetricCell("Last USGS Sync", FormatUtils.formatRelativeAgo(polling.usgsHealth.lastFetchMs), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCell("Notif Sent", "$sentCount", Modifier.weight(1f), valueColor = StatusActiveGreen)
                    MetricCell("Notif Failed", "$failedCount", Modifier.weight(1f), valueColor = if (failedCount > 0) RiskTinggiColor else MaterialTheme.colorScheme.onSurface)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MetricCell("Total Events", "${earthquakes.size}", Modifier.weight(1f))
                    MetricCell("Total Logs", "${notifLogs.size}", Modifier.weight(1f))
                }
                MetricCell(
                    label = "Last Processed Earthquake",
                    value = earthquakes.firstOrNull()?.let { "M${FormatUtils.formatMagnitude(it.magnitude)} · ${it.locationName}" } ?: "Belum ada",
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // Admin Actions
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { viewModel.sendTestNotification("ADMIN_TEST") },
                    colors = ButtonDefaults.buttonColors(containerColor = RadarCyan, contentColor = ObsidianBg),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("admin_send_test_button")
                ) {
                    Text("Send Test Alert", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = { viewModel.refreshNow() },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("admin_force_poll_button")
                ) {
                    Text("Poll Sekarang")
                }
            }
        }

        // Structured Operational Logs
        item {
            Text(
                "LOG OPERASIONAL TERBARU",
                style = MaterialTheme.typography.labelSmall,
                color = TextTertiary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        items(sysLogs, key = { it.id }) { log ->
            val sevColor = when (log.severity) {
                "ERROR" -> RiskTinggiColor
                "WARN" -> StatusOfflineAmber
                else -> StatusActiveGreen
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = SlateCard,
                border = BorderStroke(0.5.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${log.category} · ${log.source}",
                            style = MaterialTheme.typography.labelSmall,
                            color = sevColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = log.createdAt?.let { FormatUtils.formatDateShort(it.toDate().time) } ?: "—",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextTertiary
                        )
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = log.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }
}

@Composable
private fun StatusRow(label: String, value: String, healthy: Boolean) {
    val color = if (healthy) StatusActiveGreen else StatusOfflineAmber
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
