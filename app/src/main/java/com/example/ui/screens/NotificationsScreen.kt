package com.example.ui.screens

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsNone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.RiskLevel
import com.example.data.model.UiState
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FormatUtils
import com.example.ui.components.RiskLevelBadge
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
fun NotificationsScreen(
    viewModel: QuakeViewModel
) {
    val logsState by viewModel.notificationLogsState.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Riwayat Notifikasi",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Log pengiriman peringatan gempa & notifikasi uji perangkat",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        when (logsState) {
            is UiState.Error -> {
                item { ErrorStateCard((logsState as UiState.Error).message) }
            }
            is UiState.Success -> {
                val logs = (logsState as UiState.Success).data
                if (logs.isEmpty()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = SlateCard,
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.NotificationsNone,
                                    contentDescription = null,
                                    tint = TextSecondary,
                                    modifier = Modifier.size(36.dp)
                                )
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Belum ada notifikasi tercatat",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "Notifikasi dikirim otomatis ketika gempa baru memenuhi kriteria ambang Anda, atau saat Anda menekan Test Notification.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                } else {
                    items(logs, key = { it.id }) { log ->
                        val statusColor = when (log.status) {
                            "SENT" -> StatusActiveGreen
                            "TEST" -> RadarCyan
                            "FAILED" -> RiskTinggiColor
                            else -> StatusOfflineAmber
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = SlateCard,
                            border = BorderStroke(1.dp, HairlineBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = statusColor.copy(alpha = 0.14f),
                                            border = BorderStroke(0.5.dp, statusColor.copy(alpha = 0.5f))
                                        ) {
                                            Text(
                                                text = if (log.testNotification) "TEST" else log.status,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = statusColor,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                        if (!log.testNotification) {
                                            RiskLevelBadge(RiskLevel.fromInt(log.riskLevel), compact = true)
                                        }
                                    }
                                    Text(
                                        text = log.sentAt?.let { FormatUtils.formatDateShort(it.toDate().time) } ?: "Baru saja",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextTertiary
                                    )
                                }
                                Text(
                                    text = log.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = log.body,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                                if (!log.errorMessage.isNullOrBlank()) {
                                    Text(
                                        text = "Error: ${log.errorMessage}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RiskTinggiColor
                                    )
                                }
                            }
                        }
                    }
                }
            }
            else -> Unit
        }
        item { Spacer(Modifier.height(12.dp)) }
    }
}
