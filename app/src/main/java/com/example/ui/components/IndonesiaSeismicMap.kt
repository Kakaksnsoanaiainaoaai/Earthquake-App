package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.data.model.EarthquakeRecord
import com.example.data.model.RiskLevel
import com.example.ui.theme.HairlineBorder
import com.example.ui.theme.RadarCyan
import kotlin.math.cos
import kotlin.math.hypot

/**
 * Interactive dark-tactical vector map of the Indonesian archipelago rendered on Compose Canvas.
 * Supports pan, pinch-zoom (when fullScreen/interactive), real lat/lon projection,
 * Sunda/Banda subduction zone arcs, user alert radius ring, pulsing epicenter ripple,
 * and tappable color-coded seismic markers.
 */
@Composable
fun IndonesiaSeismicMap(
    earthquakes: List<EarthquakeRecord>,
    modifier: Modifier = Modifier,
    userLat: Double? = null,
    userLon: Double? = null,
    alertRadiusKm: Int = 300,
    selectedQuakeId: String? = null,
    interactive: Boolean = true,
    onQuakeTap: ((EarthquakeRecord) -> Unit)? = null
) {
    val minLon = 93.0
    val maxLon = 143.0
    val minLat = -12.8
    val maxLat = 7.6

    var scale by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }

    val pulseTransition = rememberInfiniteTransition(label = "epicenter_pulse")
    val pulseProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_ring"
    )

    fun project(lat: Double, lon: Double, w: Float, h: Float): Offset {
        val xNorm = ((lon - minLon) / (maxLon - minLon)).toFloat()
        val yNorm = ((maxLat - lat) / (maxLat - minLat)).toFloat()
        val baseX = xNorm * w
        val baseY = yNorm * h
        val cx = w / 2f
        val cy = h / 2f
        return Offset(
            x = (baseX - cx) * scale + cx + panOffset.x,
            y = (baseY - cy) * scale + cy + panOffset.y
        )
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF070C11))
            .border(1.dp, HairlineBorder, RoundedCornerShape(14.dp))
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (interactive) {
                        Modifier.pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                val newScale = (scale * zoom).coerceIn(1f, 3.8f)
                                scale = newScale
                                val maxPanX = size.width * (newScale - 1f) * 0.55f
                                val maxPanY = size.height * (newScale - 1f) * 0.55f
                                panOffset = Offset(
                                    x = (panOffset.x + pan.x).coerceIn(-maxPanX, maxPanX),
                                    y = (panOffset.y + pan.y).coerceIn(-maxPanY, maxPanY)
                                )
                            }
                        }
                    } else Modifier
                )
                .then(
                    if (onQuakeTap != null) {
                        Modifier.pointerInput(earthquakes, scale, panOffset) {
                            detectTapGestures { tap ->
                                val w = size.width.toFloat()
                                val h = size.height.toFloat()
                                var closest: EarthquakeRecord? = null
                                var bestDist = 44f
                                for (eq in earthquakes) {
                                    val pt = project(eq.latitude, eq.longitude, w, h)
                                    val d = hypot(tap.x - pt.x, tap.y - pt.y)
                                    if (d < bestDist) {
                                        bestDist = d
                                        closest = eq
                                    }
                                }
                                closest?.let(onQuakeTap)
                            }
                        }
                    } else Modifier
                )
        ) {
            val w = size.width
            val h = size.height

            // 1. Graticule (lat/lon grid)
            val gridColor = Color(0xFF14202C)
            val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 8f), 0f)
            for (lon in 95..140 step 5) {
                val p1 = project(maxLat, lon.toDouble(), w, h)
                val p2 = project(minLat, lon.toDouble(), w, h)
                drawLine(gridColor, p1, p2, strokeWidth = 1f, pathEffect = dash)
            }
            for (lat in -10..5 step 5) {
                val p1 = project(lat.toDouble(), minLon, w, h)
                val p2 = project(lat.toDouble(), maxLon, w, h)
                drawLine(gridColor, p1, p2, strokeWidth = 1f, pathEffect = dash)
            }

            // 2. Tectonic subduction arc (Sunda Trench -> Banda Arc)
            val trenchPath = Path()
            TectonicLines.SUNDA_BANDA_TRENCH.forEachIndexed { idx, (lat, lon) ->
                val p = project(lat, lon, w, h)
                if (idx == 0) trenchPath.moveTo(p.x, p.y) else trenchPath.lineTo(p.x, p.y)
            }
            drawPath(
                path = trenchPath,
                color = Color(0xFF0EA5E9).copy(alpha = 0.28f),
                style = Stroke(width = 1.6f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f))
            )

            // 3. Indonesian archipelago island polygons
            val landFill = Color(0xFF172431)
            val landStroke = Color(0xFF2D455C)
            for (island in IndonesiaCoastlines.ISLANDS) {
                val path = Path()
                island.forEachIndexed { idx, (lat, lon) ->
                    val pt = project(lat, lon, w, h)
                    if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                }
                path.close()
                drawPath(path, color = landFill)
                drawPath(path, color = landStroke, style = Stroke(width = 1.15f))
            }

            // 4. User location & alert radius circle (strictly local visual only)
            if (userLat != null && userLon != null) {
                val userPt = project(userLat, userLon, w, h)
                val kmPerDegLon = 111.32 * cos(Math.toRadians(userLat)).coerceAtLeast(0.5)
                val pxPerDegLon = (w / (maxLon - minLon).toFloat()) * scale
                val radiusPx = ((alertRadiusKm / kmPerDegLon).toFloat() * pxPerDegLon).coerceIn(10f, w * 0.9f)

                drawCircle(
                    color = RadarCyan.copy(alpha = 0.08f),
                    radius = radiusPx,
                    center = userPt
                )
                drawCircle(
                    color = RadarCyan.copy(alpha = 0.38f),
                    radius = radiusPx,
                    center = userPt,
                    style = Stroke(width = 1.2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f))
                )
                drawCircle(color = RadarCyan, radius = 4.5f, center = userPt)
                drawCircle(color = Color.White, radius = 2.0f, center = userPt)
            }

            // 5. Earthquake epicenter markers (draw low risk first, high risk & selected on top)
            val ordered = earthquakes.sortedWith(
                compareBy<EarthquakeRecord> { it.id == selectedQuakeId }
                    .thenBy { it.riskLevel }
                    .thenBy { it.eventTimeMs }
            )
            val latestId = earthquakes.maxByOrNull { it.eventTimeMs }?.id

            for (eq in ordered) {
                val pt = project(eq.latitude, eq.longitude, w, h)
                if (pt.x < -30f || pt.x > w + 30f || pt.y < -30f || pt.y > h + 30f) continue

                val markerColor = riskColor(RiskLevel.fromInt(eq.riskLevel))
                val baseRadius = ((eq.magnitude - 3.0).coerceAtLeast(0.8) * 3.4f).toFloat()
                    .coerceIn(4.5f, 15f)
                val isSelected = eq.id == selectedQuakeId
                val isLatest = eq.id == latestId

                // Animated ripple for latest or selected or level 3 quake
                if (isLatest || isSelected || eq.riskLevel >= 3) {
                    val rippleR = baseRadius + pulseProgress * (baseRadius * 2.1f)
                    drawCircle(
                        color = markerColor.copy(alpha = (1f - pulseProgress) * 0.55f),
                        radius = rippleR,
                        center = pt,
                        style = Stroke(width = if (isSelected) 2.2f else 1.5f)
                    )
                }

                // Soft outer halo
                drawCircle(
                    color = markerColor.copy(alpha = if (isSelected) 0.32f else 0.18f),
                    radius = baseRadius * 1.65f,
                    center = pt
                )
                // Core marker
                drawCircle(
                    color = markerColor,
                    radius = if (isSelected) baseRadius * 1.15f else baseRadius,
                    center = pt
                )
                if (isSelected) {
                    drawCircle(
                        color = Color.White,
                        radius = baseRadius * 1.25f,
                        center = pt,
                        style = Stroke(width = 2f)
                    )
                }
            }
        }
    }
}

private object TectonicLines {
    val SUNDA_BANDA_TRENCH: List<Pair<Double, Double>> = listOf(
        5.8 to 93.8, 3.2 to 95.3, 0.2 to 97.6, -2.8 to 99.6, -5.6 to 102.2,
        -7.2 to 104.8, -8.5 to 108.0, -9.4 to 112.0, -9.9 to 116.0, -10.3 to 120.5,
        -9.7 to 124.2, -7.8 to 127.8, -5.8 to 130.6, -4.5 to 132.8
    )
}

private object IndonesiaCoastlines {
    val SUMATRA = listOf(
        5.55 to 95.32, 4.70 to 97.90, 3.60 to 98.75, 2.00 to 99.80, 0.50 to 101.60,
        -0.90 to 103.40, -2.60 to 104.80, -4.40 to 105.80, -5.85 to 105.70,
        -5.80 to 104.60, -4.20 to 102.60, -2.10 to 100.80, -0.50 to 99.80,
        1.80 to 98.40, 3.80 to 96.60, 5.10 to 95.25
    )

    val JAVA = listOf(
        -6.05 to 105.85, -6.10 to 106.95, -6.70 to 108.60, -6.85 to 110.50,
        -6.85 to 112.60, -7.75 to 114.40, -8.65 to 114.35, -8.40 to 112.30,
        -7.90 to 110.10, -7.50 to 107.60, -6.95 to 106.05
    )

    val BALI_NUSA_TENGGARA = listOf(
        -8.15 to 114.50, -8.20 to 115.60, -8.75 to 115.65, -8.75 to 114.60
    )

    val LOMBOK_SUMBAWA = listOf(
        -8.25 to 116.05, -8.15 to 118.95, -8.85 to 119.05, -8.90 to 116.10
    )

    val FLORES = listOf(
        -8.30 to 119.85, -8.20 to 122.95, -8.75 to 123.00, -8.85 to 119.95
    )

    val TIMOR = listOf(
        -10.25 to 123.50, -8.40 to 127.00, -9.20 to 126.90, -10.35 to 124.20
    )

    val KALIMANTAN = listOf(
        1.40 to 109.10, 1.50 to 112.50, 2.30 to 114.80, 4.10 to 117.70,
        1.80 to 118.90, 0.20 to 117.60, -1.60 to 116.50, -3.70 to 116.10,
        -3.50 to 113.80, -3.10 to 111.30, -1.20 to 109.30, 0.20 to 109.00
    )

    val SULAWESI = listOf(
        1.55 to 125.10, 1.00 to 121.40, 0.60 to 119.80, -1.50 to 119.20,
        -3.80 to 118.90, -5.60 to 119.60, -5.40 to 120.50, -3.60 to 121.00,
        -4.90 to 122.60, -3.20 to 122.50, -1.20 to 123.40, -0.50 to 121.40,
        0.55 to 123.30
    )

    val HALMAHERA = listOf(
        1.80 to 127.70, 1.30 to 128.60, 0.30 to 128.60, -0.80 to 128.00,
        0.20 to 127.40, 1.10 to 127.50
    )

    val SERAM_AMBON = listOf(
        -2.90 to 127.80, -3.15 to 130.70, -3.85 to 130.50, -3.55 to 127.95
    )

    val PAPUA = listOf(
        -0.50 to 131.20, -1.20 to 133.90, -2.10 to 136.30, -1.90 to 138.90,
        -2.60 to 141.00, -9.10 to 141.00, -8.30 to 137.80, -5.50 to 135.80,
        -4.30 to 133.20, -2.80 to 131.80, -1.60 to 130.60
    )

    val ISLANDS = listOf(
        SUMATRA, JAVA, BALI_NUSA_TENGGARA, LOMBOK_SUMBAWA, FLORES, TIMOR,
        KALIMANTAN, SULAWESI, HALMAHERA, SERAM_AMBON, PAPUA
    )
}
