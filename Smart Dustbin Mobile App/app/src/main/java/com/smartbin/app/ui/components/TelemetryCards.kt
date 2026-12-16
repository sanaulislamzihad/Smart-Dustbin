package com.smartbin.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartbin.app.model.LidStatus
import com.smartbin.app.model.TelemetrySample
import com.smartbin.app.ui.theme.LocalSmartBinPalette
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun LidControlCard(
    lidStatus: LidStatus,
    onSetLidOpen: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSmartBinPalette.current
    val isOpen = lidStatus == LidStatus.OPEN
    val statusColor by animateColorAsState(
        targetValue = when (lidStatus) {
            LidStatus.OPEN -> palette.cyan
            LidStatus.CLOSED -> palette.emerald
            LidStatus.UNKNOWN -> palette.textMuted
        },
        animationSpec = tween(350),
        label = "lidStatusColor"
    )
    val animatedTilt by animateFloatAsState(
        targetValue = if (isOpen) -36f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "miniLidTilt"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.cardBackground)
            .border(
                width = 1.dp,
                color = if (isOpen) palette.cyan.copy(alpha = 0.45f) else palette.cardBorder,
                shape = RoundedCornerShape(24.dp)
            )
            .padding(18.dp)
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
                // Animated Mini Lid Icon
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(statusColor.copy(alpha = 0.13f))
                        .border(1.dp, statusColor.copy(alpha = 0.30f), RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(30.dp)) {
                        val w = size.width
                        val h = size.height
                        // Bin base silhouette
                        drawRoundRect(
                            color = statusColor.copy(alpha = 0.4f),
                            topLeft = Offset(w * 0.22f, h * 0.48f),
                            size = Size(w * 0.56f, h * 0.40f),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
                            style = Stroke(width = 2.2.dp.toPx())
                        )
                        // Animated pivoting lid line
                        val pivot = Offset(w * 0.18f, h * 0.40f)
                        rotate(degrees = animatedTilt, pivot = pivot) {
                            drawLine(
                                color = statusColor,
                                start = pivot,
                                end = Offset(w * 0.84f, h * 0.40f),
                                strokeWidth = 3.dp.toPx(),
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column {
                    Text(
                        text = "LID STATUS",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(statusColor)
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = when (lidStatus) {
                                LidStatus.OPEN -> "Open"
                                LidStatus.CLOSED -> "Closed"
                                LidStatus.UNKNOWN -> "Unknown"
                            },
                            color = palette.textPrimary,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Text(
                        text = if (isOpen) "Motorized cover raised" else "Sealed & odor locked",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                }
            }

            // Segmented Open / Close Action Buttons
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.cardElevated)
                    .border(1.dp, palette.cardBorder, RoundedCornerShape(16.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                LidActionPill(
                    label = "Open",
                    icon = Icons.Rounded.LockOpen,
                    selected = isOpen,
                    activeColor = palette.cyan,
                    onClick = { onSetLidOpen(true) }
                )
                LidActionPill(
                    label = "Close",
                    icon = Icons.Rounded.Lock,
                    selected = lidStatus == LidStatus.CLOSED,
                    activeColor = palette.emerald,
                    onClick = { onSetLidOpen(false) }
                )
            }
        }
    }
}

@Composable
private fun LidActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    activeColor: Color,
    onClick: () -> Unit
) {
    val palette = LocalSmartBinPalette.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (selected) activeColor.copy(alpha = 0.20f) else Color.Transparent,
        border = if (selected) BorderStroke(1.dp, activeColor.copy(alpha = 0.50f)) else null,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) activeColor else palette.textSecondary,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                color = if (selected) activeColor else palette.textSecondary,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}

@Composable
fun TemperatureCard(
    temperatureCelsius: Float,
    useFahrenheit: Boolean,
    samples: List<TelemetrySample>,
    onToggleUnit: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSmartBinPalette.current
    val displayTemp = if (useFahrenheit) temperatureCelsius * 9f / 5f + 32f else temperatureCelsius
    val unit = if (useFahrenheit) "°F" else "°C"

    val tempAccent by animateColorAsState(
        targetValue = when {
            temperatureCelsius >= 40f -> palette.coral
            temperatureCelsius >= 32f -> palette.amber
            temperatureCelsius < 16f -> palette.cyan
            else -> palette.emerald
        },
        animationSpec = tween(450),
        label = "tempAccent"
    )
    val animatedFraction by animateFloatAsState(
        targetValue = (temperatureCelsius / 55f).coerceIn(0.05f, 1f),
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "tempFraction"
    )

    val statusText = when {
        temperatureCelsius >= 40f -> "High Heat"
        temperatureCelsius >= 32f -> "Warm"
        temperatureCelsius < 16f -> "Cool"
        else -> "Optimal"
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(palette.cardBackground)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(tempAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Thermostat,
                            contentDescription = "Temperature",
                            tint = tempAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "TEMP",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.cardElevated,
                    border = BorderStroke(1.dp, palette.cardBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleUnit)
                ) {
                    Text(
                        text = unit,
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Radial Gauge + Value
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp),
                contentAlignment = Alignment.Center
            ) {
                RadialGaugeCanvas(
                    fraction = animatedFraction,
                    accentColor = tempAccent,
                    trackColor = palette.binInteriorTrack,
                    modifier = Modifier.size(102.dp)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = String.format(Locale.US, "%.1f°", displayTemp),
                        color = palette.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = statusText,
                        color = tempAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            MiniSparkline(
                values = samples.map { it.tempCelsius },
                lineColor = tempAccent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            )
        }
    }
}

@Composable
fun HumidityCard(
    humidityPercent: Float,
    samples: List<TelemetrySample>,
    modifier: Modifier = Modifier
) {
    val palette = LocalSmartBinPalette.current
    val clamped = humidityPercent.coerceIn(0f, 100f)

    val humAccent by animateColorAsState(
        targetValue = when {
            clamped >= 80f -> palette.coral
            clamped >= 68f -> palette.amber
            clamped < 30f -> palette.amber
            else -> palette.cyan
        },
        animationSpec = tween(450),
        label = "humAccent"
    )

    val animatedFraction by animateFloatAsState(
        targetValue = (clamped / 100f).coerceIn(0.02f, 1f),
        animationSpec = tween(700, easing = FastOutSlowInEasing),
        label = "humFraction"
    )

    val statusText = when {
        clamped >= 80f -> "Damp Risk"
        clamped >= 68f -> "Humid"
        clamped < 30f -> "Dry Air"
        else -> "Balanced"
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(24.dp))
            .background(palette.cardBackground)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
            .padding(16.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(humAccent.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.WaterDrop,
                            contentDescription = "Humidity",
                            tint = humAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "HUMIDITY",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.8.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = palette.cardElevated,
                    border = BorderStroke(1.dp, palette.cardBorder)
                ) {
                    Text(
                        text = "RH",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp),
                contentAlignment = Alignment.Center
            ) {
                RadialGaugeCanvas(
                    fraction = animatedFraction,
                    accentColor = humAccent,
                    trackColor = palette.binInteriorTrack,
                    modifier = Modifier.size(102.dp)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "${clamped.roundToInt()}%",
                        color = palette.textPrimary,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold
                    )
                    Text(
                        text = statusText,
                        color = humAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            MiniSparkline(
                values = samples.map { it.humidity },
                lineColor = humAccent,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(26.dp)
            )
        }
    }
}

@Composable
private fun RadialGaugeCanvas(
    fraction: Float,
    accentColor: Color,
    trackColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val strokeWidth = 9.dp.toPx()
        val inset = strokeWidth / 2f + 3.dp.toPx()
        val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
        val topLeft = Offset(inset, inset)
        val startAngle = 140f
        val maxSweep = 260f

        drawArc(
            color = trackColor,
            startAngle = startAngle,
            sweepAngle = maxSweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        val sweep = maxSweep * fraction.coerceIn(0f, 1f)
        drawArc(
            brush = Brush.sweepGradient(
                colors = listOf(
                    accentColor.copy(alpha = 0.55f),
                    accentColor,
                    accentColor.copy(alpha = 0.85f)
                )
            ),
            startAngle = startAngle,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )

        // Glowing tip dot at end of arc
        val tipAngleRad = Math.toRadians((startAngle + sweep).toDouble())
        val radius = arcSize.width / 2f
        val cx = size.width / 2f + (radius * cos(tipAngleRad)).toFloat()
        val cy = size.height / 2f + (radius * sin(tipAngleRad)).toFloat()
        drawCircle(
            color = accentColor.copy(alpha = 0.35f),
            radius = 7.dp.toPx(),
            center = Offset(cx, cy)
        )
        drawCircle(
            color = Color.White,
            radius = 3.dp.toPx(),
            center = Offset(cx, cy)
        )
    }
}

@Composable
private fun MiniSparkline(
    values: List<Float>,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        if (values.size < 2) {
            drawLine(
                color = lineColor.copy(alpha = 0.25f),
                start = Offset(0f, size.height * 0.6f),
                end = Offset(size.width, size.height * 0.6f),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round
            )
            return@Canvas
        }
        val minVal = values.minOrNull() ?: 0f
        val maxVal = values.maxOrNull() ?: 1f
        val range = (maxVal - minVal).coerceAtLeast(1f)
        val stepX = size.width / (values.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        values.forEachIndexed { index, value ->
            val x = index * stepX
            val normalized = (value - minVal) / range
            val y = size.height - 4.dp.toPx() - normalized * (size.height - 8.dp.toPx())
            if (index == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, size.height)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(size.width, size.height)
        fillPath.close()

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = 0.24f),
                    Color.Transparent
                )
            )
        )
        drawPath(
            path = linePath,
            color = lineColor,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
        )
    }
}

private enum class TrendMetric(val label: String) {
    LEVEL("Fill %"),
    TEMP("Temp"),
    HUMIDITY("Humidity")
}

@Composable
fun TelemetryTrendCard(
    samples: List<TelemetrySample>,
    useFahrenheit: Boolean,
    modifier: Modifier = Modifier
) {
    val palette = LocalSmartBinPalette.current
    var selectedMetric by remember { mutableStateOf(TrendMetric.LEVEL) }

    val values = remember(samples, selectedMetric, useFahrenheit) {
        samples.map { sample ->
            when (selectedMetric) {
                TrendMetric.LEVEL -> sample.fillLevel
                TrendMetric.TEMP -> if (useFahrenheit) sample.tempCelsius * 9f / 5f + 32f else sample.tempCelsius
                TrendMetric.HUMIDITY -> sample.humidity
            }
        }
    }

    val chartColor = when (selectedMetric) {
        TrendMetric.LEVEL -> palette.emerald
        TrendMetric.TEMP -> palette.amber
        TrendMetric.HUMIDITY -> palette.cyan
    }

    val unitSuffix = when (selectedMetric) {
        TrendMetric.LEVEL -> "%"
        TrendMetric.TEMP -> if (useFahrenheit) "°F" else "°C"
        TrendMetric.HUMIDITY -> "%"
    }

    val minVal = values.minOrNull()
    val maxVal = values.maxOrNull()
    val latestVal = values.lastOrNull()

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.cardBackground)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
            .padding(18.dp)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "TELEMETRY HISTORY",
                        color = palette.textSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.sp
                    )
                    Text(
                        text = "${samples.size} recent readings",
                        color = palette.textMuted,
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.cardElevated)
                        .border(1.dp, palette.cardBorder, RoundedCornerShape(12.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    TrendMetric.entries.forEach { metric ->
                        val active = metric == selectedMetric
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (active) chartColor.copy(alpha = 0.20f) else Color.Transparent
                                )
                                .clickable { selectedMetric = metric }
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = metric.label,
                                color = if (active) chartColor else palette.textSecondary,
                                fontSize = 11.sp,
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
            ) {
                val w = size.width
                val h = size.height
                val topPad = 10.dp.toPx()
                val bottomPad = 10.dp.toPx()
                val usableH = (h - topPad - bottomPad).coerceAtLeast(10f)

                // Subtle horizontal reference gridlines
                listOf(0f, 0.5f, 1f).forEach { row ->
                    val y = topPad + usableH * row
                    drawLine(
                        color = palette.cardBorder.copy(alpha = 0.55f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx()
                    )
                }

                if (values.size >= 2) {
                    val low = when (selectedMetric) {
                        TrendMetric.LEVEL, TrendMetric.HUMIDITY -> minOf(0f, values.min())
                        TrendMetric.TEMP -> (values.min() - 2f)
                    }
                    val high = when (selectedMetric) {
                        TrendMetric.LEVEL, TrendMetric.HUMIDITY -> maxOf(100f, values.max())
                        TrendMetric.TEMP -> (values.max() + 2f)
                    }
                    val span = (high - low).coerceAtLeast(1f)
                    val stepX = w / (values.size - 1)

                    val points = values.mapIndexed { index, v ->
                        val x = index * stepX
                        val norm = ((v - low) / span).coerceIn(0f, 1f)
                        val y = topPad + usableH * (1f - norm)
                        Offset(x, y)
                    }

                    val linePath = Path()
                    val areaPath = Path()
                    points.forEachIndexed { idx, pt ->
                        if (idx == 0) {
                            linePath.moveTo(pt.x, pt.y)
                            areaPath.moveTo(pt.x, h)
                            areaPath.lineTo(pt.x, pt.y)
                        } else {
                            val prev = points[idx - 1]
                            val midX = (prev.x + pt.x) / 2f
                            linePath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                            areaPath.cubicTo(midX, prev.y, midX, pt.y, pt.x, pt.y)
                        }
                    }
                    areaPath.lineTo(points.last().x, h)
                    areaPath.close()

                    drawPath(
                        path = areaPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                chartColor.copy(alpha = 0.28f),
                                Color.Transparent
                            )
                        )
                    )
                    drawPath(
                        path = linePath,
                        color = chartColor,
                        style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                    )

                    val lastPt = points.last()
                    drawCircle(
                        color = chartColor.copy(alpha = 0.28f),
                        radius = 7.dp.toPx(),
                        center = lastPt
                    )
                    drawCircle(
                        color = chartColor,
                        radius = 3.5.dp.toPx(),
                        center = lastPt
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                StatPill(
                    label = "Min",
                    value = minVal?.let { formatMetricValue(it, selectedMetric, unitSuffix) } ?: "--"
                )
                StatPill(
                    label = "Current",
                    value = latestVal?.let { formatMetricValue(it, selectedMetric, unitSuffix) } ?: "--",
                    accentColor = chartColor
                )
                StatPill(
                    label = "Peak",
                    value = maxVal?.let { formatMetricValue(it, selectedMetric, unitSuffix) } ?: "--"
                )
            }
        }
    }
}

@Composable
private fun StatPill(
    label: String,
    value: String,
    accentColor: Color? = null
) {
    val palette = LocalSmartBinPalette.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(palette.cardElevated)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "$label: ",
            color = palette.textMuted,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium
        )
        Text(
            text = value,
            color = accentColor ?: palette.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

private fun formatMetricValue(value: Float, metric: TrendMetric, suffix: String): String {
    return when (metric) {
        TrendMetric.TEMP -> String.format(Locale.US, "%.1f%s", value, suffix)
        TrendMetric.LEVEL, TrendMetric.HUMIDITY -> "${value.roundToInt()}$suffix"
    }
}

@Composable
fun OledBillboardCard(
    currentAdText: String,
    onUploadAdText: (String) -> Unit,
    onSyncClock: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalSmartBinPalette.current
    var draftAd by remember(currentAdText) { mutableStateOf(currentAdText) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(palette.cardBackground)
            .border(1.dp, palette.cardBorder, RoundedCornerShape(24.dp))
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.cyan.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Campaign,
                            contentDescription = "OLED Ad",
                            tint = palette.cyan,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "OLED AD & CLOCK SYNC",
                            color = palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.9.sp
                        )
                        Text(
                            text = "Shown on bin when idle",
                            color = palette.textMuted,
                            fontSize = 12.sp
                        )
                    }
                }

                OutlinedButton(
                    onClick = onSyncClock,
                    border = BorderStroke(1.dp, palette.emerald.copy(alpha = 0.45f)),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = palette.emerald,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Sync Clock",
                        color = palette.emerald,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = draftAd,
                    onValueChange = { if (it.length <= 44) draftAd = it },
                    placeholder = { Text("Enter ad text (max 44 chars)...", fontSize = 13.sp) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = palette.cyan,
                        unfocusedBorderColor = palette.cardBorder,
                        focusedTextColor = palette.textPrimary,
                        unfocusedTextColor = palette.textPrimary
                    )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = { onUploadAdText(draftAd) },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = palette.cyan)
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Send,
                        contentDescription = "Upload Ad",
                        tint = Color(0xFF04141F),
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "Upload",
                        color = Color(0xFF04141F),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("KEEP CLEAN!", "SAVE EARTH", "RECYCLE ME", "SMART ECO BIN").forEach { preset ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (currentAdText == preset) palette.cyan.copy(alpha = 0.18f) else palette.cardElevated,
                        border = BorderStroke(
                            1.dp,
                            if (currentAdText == preset) palette.cyan.copy(alpha = 0.55f) else palette.cardBorder
                        ),
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                draftAd = preset
                                onUploadAdText(preset)
                            }
                    ) {
                        Text(
                            text = preset,
                            color = if (currentAdText == preset) palette.cyan else palette.textSecondary,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}
