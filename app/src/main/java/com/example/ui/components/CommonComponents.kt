package com.example.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.DataSourceState
import com.example.data.model.RiskLevel
import com.example.data.model.TsunamiStatus
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RiskInfoBg
import com.example.ui.theme.RiskInfoColor
import com.example.ui.theme.RiskPeringatanBg
import com.example.ui.theme.RiskPeringatanColor
import com.example.ui.theme.RiskTinggiBg
import com.example.ui.theme.RiskTinggiColor
import com.example.ui.theme.RiskWaspadaBg
import com.example.ui.theme.RiskWaspadaColor
import com.example.ui.theme.SlateCard
import com.example.ui.theme.SourceBmkgColor
import com.example.ui.theme.SourceUsgsColor
import com.example.ui.theme.StatusActiveGreen
import com.example.ui.theme.StatusActiveGreenBg
import com.example.ui.theme.StatusOfflineAmber
import com.example.ui.theme.StatusOfflineAmberBg
import com.example.ui.theme.TextSecondary

fun riskColor(level: RiskLevel): Color = when (level) {
    RiskLevel.INFO -> RiskInfoColor
    RiskLevel.WASPADA -> RiskWaspadaColor
    RiskLevel.PERINGATAN -> RiskPeringatanColor
    RiskLevel.PERINGATAN_TINGGI -> RiskTinggiColor
}

fun riskContainerColor(level: RiskLevel): Color = when (level) {
    RiskLevel.INFO -> RiskInfoBg
    RiskLevel.WASPADA -> RiskWaspadaBg
    RiskLevel.PERINGATAN -> RiskPeringatanBg
    RiskLevel.PERINGATAN_TINGGI -> RiskTinggiBg
}

@Composable
fun RiskLevelBadge(level: RiskLevel, compact: Boolean = false) {
    val fg = riskColor(level)
    val bg = riskContainerColor(level)
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Text(
            text = if (compact) level.shortLabel else "LEVEL ${level.level} · ${level.label}",
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun SourceBadge(source: String) {
    val isBmkg = source.equals("BMKG", ignoreCase = true)
    val color = if (isBmkg) SourceBmkgColor else SourceUsgsColor
    Surface(
        shape = RoundedCornerShape(4.dp),
        color = color.copy(alpha = 0.14f),
        border = BorderStroke(0.5.dp, color.copy(alpha = 0.45f))
    ) {
        Text(
            text = source.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun PulsingStatusDot(color: Color, active: Boolean) {
    val transition = rememberInfiniteTransition(label = "status_pulse")
    val alpha by transition.animateFloat(
        initialValue = if (active) 0.4f else 1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(900),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )
    Box(
        modifier = Modifier
            .size(9.dp)
            .alpha(if (active) alpha else 0.9f)
            .clip(CircleShape)
            .background(color)
    )
}

@Composable
fun SystemStatusPill(state: DataSourceState, isSyncing: Boolean) {
    val (label, fg, bg, pulse) = when {
        isSyncing -> Quad("Menyinkronkan...", RadarCyan, SlateCard, true)
        state == DataSourceState.ACTIVE -> Quad("Monitoring aktif", StatusActiveGreen, StatusActiveGreenBg, true)
        state == DataSourceState.DEGRADED -> Quad("Satu sumber aktif", StatusOfflineAmber, StatusOfflineAmberBg, true)
        state == DataSourceState.OFFLINE -> Quad("Sumber data offline", StatusOfflineAmber, StatusOfflineAmberBg, false)
        else -> Quad("Inisialisasi", TextSecondary, SlateCard, false)
    }
    Surface(
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.4f))
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            PulsingStatusDot(color = fg, active = pulse)
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
fun SourceUnavailableBanner(onRetry: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = StatusOfflineAmberBg,
        border = BorderStroke(1.dp, StatusOfflineAmber.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.CloudOff,
                contentDescription = "Sumber data tidak tersedia",
                tint = StatusOfflineAmber,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "DATA SOURCE TEMPORARILY UNAVAILABLE",
                    style = MaterialTheme.typography.labelSmall,
                    color = StatusOfflineAmber,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "BMKG dan USGS sedang tidak dapat diakses. Data yang ditampilkan mungkin bukan yang terbaru.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = onRetry,
                colors = ButtonDefaults.buttonColors(
                    containerColor = StatusOfflineAmber,
                    contentColor = Color(0xFF0A0F14)
                ),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text("Coba", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun TsunamiStatusBanner(status: TsunamiStatus, officialMessage: String?) {
    val (fg, bg, icon, fallbackText) = when (status) {
        TsunamiStatus.NONE -> Quad(
            StatusActiveGreen,
            StatusActiveGreenBg,
            Icons.Outlined.VerifiedUser,
            "Tidak ada potensi tsunami berdasarkan informasi resmi yang tersedia."
        )
        TsunamiStatus.AVAILABLE -> Quad(
            RiskTinggiColor,
            RiskTinggiBg,
            Icons.Outlined.WarningAmber,
            "INFORMASI TSUNAMI TERSEDIA — Segera rujuk peringatan resmi BMKG."
        )
        TsunamiStatus.UNKNOWN -> Quad(
            StatusOfflineAmber,
            StatusOfflineAmberBg,
            Icons.Outlined.Info,
            "Belum ada konfirmasi status tsunami dari sumber resmi."
        )
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = "Status Tsunami",
                tint = fg,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = when (status) {
                        TsunamiStatus.NONE -> "STATUS TSUNAMI: AMAN (RESMI)"
                        TsunamiStatus.AVAILABLE -> "INFORMASI TSUNAMI TERSEDIA"
                        TsunamiStatus.UNKNOWN -> "STATUS TSUNAMI: MENUNGGU KONFIRMASI"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = fg,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = officialMessage?.takeIf { it.isNotBlank() } ?: fallbackText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@Composable
fun MetricCell(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueColor: Color = MaterialTheme.colorScheme.onSurface
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF0E151D))
            .border(1.dp, HairlineBorder, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 9.dp)
    ) {
        Text(
            text = label.uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ErrorStateCard(message: String, onRetry: (() -> Unit)? = null) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = RiskTinggiBg,
        border = BorderStroke(1.dp, RiskTinggiColor.copy(alpha = 0.4f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.ErrorOutline,
                    contentDescription = "Kesalahan",
                    tint = RiskTinggiColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "Terjadi Gangguan",
                    style = MaterialTheme.typography.titleMedium,
                    color = RiskTinggiColor
                )
            }
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (onRetry != null) {
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RiskTinggiColor,
                        contentColor = Color.White
                    )
                ) {
                    Text("Coba Lagi")
                }
            }
        }
    }
}
