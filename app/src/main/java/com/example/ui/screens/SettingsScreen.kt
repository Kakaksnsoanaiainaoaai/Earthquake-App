package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.engine.SeismicNotificationHelper
import com.example.data.model.IndonesianCities
import com.example.data.model.LocationMode
import com.example.ui.components.FormatUtils
import com.example.ui.state.QuakeViewModel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.RadarCyan
import com.example.ui.theme.RiskTinggiColor
import com.example.ui.theme.SlateCard
import com.example.ui.theme.StatusActiveGreen
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TextTertiary
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    viewModel: QuakeViewModel,
    onSignOut: () -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    var showCityPicker by remember { mutableStateOf(false) }

    val notificationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.saveSettings { it.copy(notificationsEnabled = granted) }
    }

    val locationPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { perms ->
        val granted = perms[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            perms[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (granted) {
            viewModel.fetchCurrentGpsLocation()
        } else {
            viewModel.disableLocation()
        }
    }

    val hasSystemNotifPerm = SeismicNotificationHelper.hasNotificationPermission(context)

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Pengaturan Alert",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Preferensi tersinkronisasi aman di Cloud Firestore",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )
            }
        }

        // Notification Toggles
        item {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = SlateCard,
                border = BorderStroke(1.dp, HairlineBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("NOTIFIKASI PERANGKAT", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    Spacer(Modifier.height(8.dp))

                    SettingToggleRow(
                        title = "Push Notification",
                        subtitle = if (hasSystemNotifPerm) "Izin sistem aktif" else "Izin sistem belum diaktifkan",
                        checked = settings.notificationsEnabled,
                        testTag = "toggle_push_notifications"
                    ) { enabled ->
                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasSystemNotifPerm) {
                            notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.saveSettings { it.copy(notificationsEnabled = enabled) }
                        }
                    }
                    HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(vertical = 4.dp))
                    SettingToggleRow(
                        title = "Alert Gempa Dekat",
                        subtitle = "Dalam radius alert pilihan Anda",
                        checked = settings.nearQuakeAlert,
                        testTag = "toggle_near_quake"
                    ) { v -> viewModel.saveSettings { it.copy(nearQuakeAlert = v) } }
                    HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(vertical = 4.dp))
                    SettingToggleRow(
                        title = "Alert Gempa Besar",
                        subtitle = "Gempa signifikan M ≥ 6.0 di Indonesia",
                        checked = settings.majorQuakeAlert,
                        testTag = "toggle_major_quake"
                    ) { v -> viewModel.saveSettings { it.copy(majorQuakeAlert = v) } }
                    HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(vertical = 4.dp))
                    SettingToggleRow(
                        title = "Alert Semua Gempa",
                        subtitle = "Termasuk gempa kecil yang baru terdeteksi",
                        checked = settings.allQuakesAlert,
                        testTag = "toggle_all_quakes"
                    ) { v -> viewModel.saveSettings { it.copy(allQuakesAlert = v) } }
                    HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(vertical = 4.dp))
                    SettingToggleRow(
                        title = "Suara Notifikasi",
                        subtitle = "Putar nada peringatan saat alert diterima",
                        checked = settings.soundEnabled,
                        testTag = "toggle_sound"
                    ) { v -> viewModel.saveSettings { it.copy(soundEnabled = v) } }
                    HorizontalDivider(color = HairlineBorder, modifier = Modifier.padding(vertical = 4.dp))
                    SettingToggleRow(
                        title = "Getaran (Vibration)",
                        subtitle = "Pola getar peringatan darurat jika didukung",
                        checked = settings.vibrationEnabled,
                        testTag = "toggle_vibration"
                    ) { v -> viewModel.saveSettings { it.copy(vibrationEnabled = v) } }
                }
            }
        }

        // Threshold Sliders
        item {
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
                    Text("AMBANG BATAS PERINGATAN", style = MaterialTheme.typography.labelSmall, color = TextTertiary)

                    // Minimum Magnitude
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Minimum Magnitudo", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "M ${FormatUtils.formatMagnitude(settings.minimumMagnitude)}",
                            style = MaterialTheme.typography.titleMedium,
                            color = RadarCyan
                        )
                    }
                    Slider(
                        value = settings.minimumMagnitude.toFloat(),
                        onValueChange = { v ->
                            val rounded = (v * 2).roundToInt() / 2.0
                            viewModel.saveSettings { it.copy(minimumMagnitude = rounded) }
                        },
                        valueRange = 3.0f..7.5f,
                        steps = 8,
                        colors = SliderDefaults.colors(thumbColor = RadarCyan, activeTrackColor = RadarCyan)
                    )

                    // Alert Radius
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Radius Alert", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${settings.alertRadiusKm} km",
                            style = MaterialTheme.typography.titleMedium,
                            color = RadarCyan
                        )
                    }
                    Slider(
                        value = settings.alertRadiusKm.toFloat(),
                        onValueChange = { v ->
                            val rounded = (v / 50f).roundToInt() * 50
                            viewModel.saveSettings { it.copy(alertRadiusKm = rounded.coerceIn(50, 1500)) }
                        },
                        valueRange = 50f..1500f,
                        steps = 28,
                        colors = SliderDefaults.colors(thumbColor = RadarCyan, activeTrackColor = RadarCyan)
                    )

                    // Polling interval (foreground)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Interval Polling Aktif", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${settings.pollingIntervalSec} dtk",
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusActiveGreen
                        )
                    }
                    Slider(
                        value = settings.pollingIntervalSec.toFloat(),
                        onValueChange = { v ->
                            val rounded = (v / 30f).roundToInt() * 30
                            viewModel.saveSettings { it.copy(pollingIntervalSec = rounded.coerceIn(30, 300)) }
                        },
                        valueRange = 30f..300f,
                        steps = 8,
                        colors = SliderDefaults.colors(thumbColor = StatusActiveGreen, activeTrackColor = StatusActiveGreen)
                    )
                    Text(
                        text = "Pemantauan latar belakang berjalan otomatis melalui Android WorkManager (interval minimum OS 15 menit).",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextTertiary
                    )
                }
            }
        }

        // User Location Privacy Controls
        item {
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
                    Text("LOKASI PERHITUNGAN JARAK (PRIVAT)", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    val mode = LocationMode.fromCode(settings.locationMode)
                    Text(
                        text = "Mode aktif: ${mode.displayLabel}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (mode == LocationMode.DISABLED) {
                            "Akses lokasi dinonaktifkan. Seluruh data gempa tetap ditampilkan."
                        } else {
                            "Area: ${settings.userLocationLabel ?: "Ditentukan"} (koordinat disimpan privat dan tidak pernah dipublikasikan)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                locationPermLauncher.launch(
                                    arrayOf(
                                        Manifest.permission.ACCESS_FINE_LOCATION,
                                        Manifest.permission.ACCESS_COARSE_LOCATION
                                    )
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("location_gps_button")
                        ) {
                            Text("Gunakan GPS", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showCityPicker = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("location_manual_button")
                        ) {
                            Text("Pilih Kota", maxLines = 1)
                        }
                    }
                    TextButton(
                        onClick = { viewModel.disableLocation() },
                        modifier = Modifier.testTag("location_disable_button")
                    ) {
                        Text("Nonaktifkan Akses Lokasi", color = TextSecondary)
                    }
                }
            }
        }

        // Test Notification Card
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
                    Text("UJI NOTIFIKASI PERANGKAT", style = MaterialTheme.typography.labelSmall, color = TextTertiary)
                    Text(
                        text = "Tombol ini hanya mengirim notifikasi uji bertanda [TEST] dan tidak dianggap sebagai gempa asli.",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                    Button(
                        onClick = {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasSystemNotifPerm) {
                                notificationPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            } else {
                                viewModel.sendTestNotification("SETTINGS_TEST")
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RadarCyan,
                            contentColor = ObsidianBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("test_notification_button")
                    ) {
                        Text("Test Notification", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        // Sign Out
        item {
            OutlinedButton(
                onClick = onSignOut,
                border = BorderStroke(1.dp, RiskTinggiColor.copy(alpha = 0.5f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = RiskTinggiColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sign_out_button")
            ) {
                Text("Keluar dari Akun Google")
            }
        }

        item { Spacer(Modifier.height(16.dp)) }
    }

    if (showCityPicker) {
        AlertDialog(
            onDismissRequest = { showCityPicker = false },
            containerColor = SlateCard,
            title = { Text("Pilih Kota Referensi") },
            text = {
                LazyColumn(modifier = Modifier.height(340.dp)) {
                    items(IndonesianCities.PRESETS) { city ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.selectManualCity(city)
                                    showCityPicker = false
                                }
                                .padding(vertical = 12.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(city.name, style = MaterialTheme.typography.titleMedium)
                                Text(city.province, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                            }
                            Text(
                                text = FormatUtils.formatLatLon(city.lat, city.lon),
                                style = MaterialTheme.typography.labelSmall,
                                color = TextTertiary
                            )
                        }
                        HorizontalDivider(color = HairlineBorder)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showCityPicker = false }) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = ObsidianBg,
                checkedTrackColor = RadarCyan
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}
