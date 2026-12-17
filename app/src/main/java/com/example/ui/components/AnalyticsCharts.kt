package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AnalyticsSummary
import com.example.data.model.OutletRecord
import com.example.ui.theme.JetBrainsMonoFamily
import kotlin.math.max

@Composable
fun RealTimeAnalyticsPanel(
    analytics: AnalyticsSummary,
    activeOutlet: OutletRecord?,
    selectedVisitDay: String,
    selectedCycle: String,
    onSelectVisitDay: (String) -> Unit,
    onSelectCycle: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // 1. Interactive Visit Day Bar Chart
        VisitDayBarChartCard(
            analytics = analytics,
            activeVisitDay = selectedVisitDay,
            onBarClick = onSelectVisitDay
        )

        // 2. Interactive Cycle Donut Chart
        CycleDonutChartCard(
            analytics = analytics,
            activeCycle = selectedCycle,
            onCycleClick = onSelectCycle
        )

        // 3. MUH Breakdown Progress Bars
        MuhDistributionCard(analytics = analytics)

        // 4. Geo-Coordinate Scatter Plot
        GeoScatterMapCard(
            analytics = analytics,
            activeOutlet = activeOutlet
        )
    }
}

@Composable
private fun VisitDayBarChartCard(
    analytics: AnalyticsSummary,
    activeVisitDay: String,
    onBarClick: (String) -> Unit
) {
    var inspectedIndex by remember(analytics.byVisitDay) { mutableStateOf<Int?>(null) }
    val primaryColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val mutedColor = MaterialTheme.colorScheme.surfaceVariant
    val gridColor = MaterialTheme.colorScheme.outlineVariant

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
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
                Column {
                    Text(
                        text = "Distribusi Outlet per Visit Day",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Ketuk batang grafik untuk menyaring hari kunjungan",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (activeVisitDay.isNotBlank()) {
                    TextButton(onClick = { onBarClick("") }) {
                        Text("Semua")
                    }
                }
            }

            if (analytics.byVisitDay.isEmpty()) {
                Text(
                    text = "Belum ada data Visit Day.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val maxVal = max(1, analytics.byVisitDay.maxOf { it.count })
                val items = analytics.byVisitDay

                val animatedFractions = items.map { item ->
                    val target = item.count.toFloat() / maxVal.toFloat()
                    animateFloatAsState(
                        targetValue = target,
                        animationSpec = tween(durationMillis = 450),
                        label = "bar_${item.label}"
                    ).value
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(items) {
                                detectTapGestures { offset ->
                                    if (items.isNotEmpty()) {
                                        val slotWidth = size.width / items.size.toFloat()
                                        val tappedIdx = (offset.x / slotWidth)
                                            .toInt()
                                            .coerceIn(0, items.lastIndex)
                                        inspectedIndex = tappedIdx
                                        val tappedDay = items[tappedIdx].label
                                        onBarClick(
                                            if (activeVisitDay.equals(tappedDay, ignoreCase = true)) ""
                                            else tappedDay
                                        )
                                    }
                                }
                            }
                    ) {
                        val chartHeight = size.height - 16f
                        // Horizontal guide lines
                        listOf(0.25f, 0.5f, 0.75f, 1f).forEach { ratio ->
                            val y = chartHeight * (1f - ratio)
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f))
                            )
                        }

                        val slotWidth = size.width / items.size.toFloat()
                        val barWidth = (slotWidth * 0.54f).coerceAtMost(64f)

                        items.forEachIndexed { index, item ->
                            val fraction = animatedFractions[index]
                            val barHeight = (chartHeight * fraction).coerceAtLeast(10f)
                            val left = index * slotWidth + (slotWidth - barWidth) / 2f
                            val top = chartHeight - barHeight

                            val isSelected = activeVisitDay.equals(item.label, ignoreCase = true) ||
                                inspectedIndex == index

                            drawRoundRect(
                                color = mutedColor.copy(alpha = 0.45f),
                                topLeft = Offset(left, 0f),
                                size = Size(barWidth, chartHeight),
                                cornerRadius = CornerRadius(12f, 12f)
                            )

                            drawRoundRect(
                                color = if (isSelected) secondaryColor else primaryColor,
                                topLeft = Offset(left, top),
                                size = Size(barWidth, barHeight),
                                cornerRadius = CornerRadius(12f, 12f)
                            )
                        }
                    }
                }

                // X-axis Labels + Live Counts
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    items.forEach { item ->
                        val isSelected = activeVisitDay.equals(item.label, ignoreCase = true)
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    onBarClick(if (isSelected) "" else item.label)
                                }
                                .padding(vertical = 4.dp)
                        ) {
                            Text(
                                text = "${item.count}",
                                style = MaterialTheme.typography.labelLarge,
                                fontFamily = JetBrainsMonoFamily,
                                color = if (isSelected) secondaryColor else MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = item.label.take(3),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) secondaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CycleDonutChartCard(
    analytics: AnalyticsSummary,
    activeCycle: String,
    onCycleClick: (String) -> Unit
) {
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFF8B5CF6),
        Color(0xFFEC4899)
    )

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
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
                Column {
                    Text(
                        text = "Proporsi per Cycle",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Komposisi real-time dataset aktif",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (activeCycle.isNotBlank()) {
                    TextButton(onClick = { onCycleClick("") }) {
                        Text("Reset")
                    }
                }
            }

            if (analytics.byCycle.isEmpty()) {
                Text(
                    text = "Belum ada data Cycle.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val total = max(1, analytics.byCycle.sumOf { it.count })
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier.size(132.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val slices = analytics.byCycle
                        val animatedSweeps = slices.map { slice ->
                            animateFloatAsState(
                                targetValue = (slice.count.toFloat() / total.toFloat()) * 360f,
                                animationSpec = tween(durationMillis = 500),
                                label = "donut_${slice.label}"
                            ).value
                        }

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val strokeWidth = 28f
                            var startAngle = -90f
                            slices.forEachIndexed { idx, _ ->
                                val sweep = animatedSweeps[idx]
                                val gap = if (slices.size > 1) 4f else 0f
                                drawArc(
                                    color = palette[idx % palette.size],
                                    startAngle = startAngle,
                                    sweepAngle = (sweep - gap).coerceAtLeast(1f),
                                    useCenter = false,
                                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                                )
                                startAngle += sweep
                            }
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "$total",
                                style = MaterialTheme.typography.headlineSmall,
                                fontFamily = JetBrainsMonoFamily,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Outlet",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        analytics.byCycle.forEachIndexed { idx, item ->
                            val pct = ((item.count * 100f) / total).toInt()
                            val isSelected = activeCycle.equals(item.label, ignoreCase = true)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        else Color.Transparent
                                    )
                                    .clickable {
                                        onCycleClick(if (isSelected) "" else item.label)
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp)
                                            .clip(CircleShape)
                                            .background(palette[idx % palette.size])
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = item.label,
                                        style = MaterialTheme.typography.labelLarge
                                    )
                                }
                                Text(
                                    text = "${item.count} ($pct%)",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = JetBrainsMonoFamily,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MuhDistributionCard(analytics: AnalyticsSummary) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Sebaran per MUH NAME",
                style = MaterialTheme.typography.titleMedium
            )
            if (analytics.byMuh.isEmpty()) {
                Text(
                    text = "Belum ada data MUH.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val maxCount = max(1, analytics.byMuh.maxOf { it.count })
                analytics.byMuh.take(6).forEach { item ->
                    val progress by animateFloatAsState(
                        targetValue = item.count.toFloat() / maxCount.toFloat(),
                        animationSpec = tween(450),
                        label = "muh_${item.label}"
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = item.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "${item.count} outlet",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMonoFamily,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(CircleShape),
                            color = MaterialTheme.colorScheme.primary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun GeoScatterMapCard(
    analytics: AnalyticsSummary,
    activeOutlet: OutletRecord?
) {
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val pointColor = MaterialTheme.colorScheme.primary
    val activeColor = MaterialTheme.colorScheme.secondary

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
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
                Column {
                    Text(
                        text = "Peta Koordinat Lat/Long",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "${analytics.validGeoCount} titik GPS aktif • Titik hijau = outlet terpilih",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (analytics.geoPoints.isEmpty()) {
                Text(
                    text = "Tidak ada koordinat Latitude/Longitude yang valid.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val points = analytics.geoPoints
                val minLat = points.minOf { it.lat }
                val maxLat = points.maxOf { it.lat }
                val minLng = points.minOf { it.lng }
                val maxLng = points.maxOf { it.lng }

                val latSpan = (maxLat - minLat).takeIf { it > 0.0001 } ?: 0.01
                val lngSpan = (maxLng - minLng).takeIf { it > 0.0001 } ?: 0.01

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f))
                        .padding(14.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        // Radar grid lines
                        listOf(0.25f, 0.5f, 0.75f).forEach { ratio ->
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, size.height * ratio),
                                end = Offset(size.width, size.height * ratio),
                                strokeWidth = 1f
                            )
                            drawLine(
                                color = gridColor,
                                start = Offset(size.width * ratio, 0f),
                                end = Offset(size.width * ratio, size.height),
                                strokeWidth = 1f
                            )
                        }

                        points.forEach { pt ->
                            val nx = ((pt.lng - minLng) / lngSpan).toFloat().coerceIn(0f, 1f)
                            val ny = (1f - ((pt.lat - minLat) / latSpan).toFloat()).coerceIn(0f, 1f)
                            val cx = nx * size.width
                            val cy = ny * size.height
                            val isActive = activeOutlet?.outletCode == pt.outletCode

                            if (isActive) {
                                drawCircle(
                                    color = activeColor.copy(alpha = 0.25f),
                                    radius = 24f,
                                    center = Offset(cx, cy)
                                )
                                drawCircle(
                                    color = activeColor,
                                    radius = 11f,
                                    center = Offset(cx, cy)
                                )
                            } else {
                                drawCircle(
                                    color = pointColor.copy(alpha = 0.78f),
                                    radius = 7f,
                                    center = Offset(cx, cy)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
