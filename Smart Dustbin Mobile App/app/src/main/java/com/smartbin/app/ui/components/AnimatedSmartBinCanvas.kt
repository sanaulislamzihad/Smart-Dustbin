package com.smartbin.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.smartbin.app.model.LidStatus
import com.smartbin.app.ui.theme.LocalSmartBinPalette
import com.smartbin.app.ui.theme.levelAccentColor
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun AnimatedSmartBinHero(
    fillLevelPercent: Float,
    lidStatus: LidStatus,
    fullThresholdPercent: Int,
    modifier: Modifier = Modifier
) {
    val palette = LocalSmartBinPalette.current
    val clampedLevel = fillLevelPercent.coerceIn(0f, 100f)
    val isFull = clampedLevel.roundToInt() >= fullThresholdPercent
    val isLidOpen = lidStatus == LidStatus.OPEN

    val animatedLevel by animateFloatAsState(
        targetValue = clampedLevel,
        animationSpec = tween(durationMillis = 850, easing = FastOutSlowInEasing),
        label = "fillLevel"
    )

    val lidAngle by animateFloatAsState(
        targetValue = if (isLidOpen) -38f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "lidAngle"
    )

    val accentColor by animateColorAsState(
        targetValue = palette.levelAccentColor(clampedLevel, fullThresholdPercent),
        animationSpec = tween(durationMillis = 500),
        label = "accentColor"
    )

    val lidGlowColor by animateColorAsState(
        targetValue = when (lidStatus) {
            LidStatus.OPEN -> palette.cyan
            LidStatus.CLOSED -> palette.emerald.copy(alpha = 0.7f)
            LidStatus.UNKNOWN -> palette.textMuted
        },
        animationSpec = tween(durationMillis = 400),
        label = "lidGlow"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "binMotion")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val secondaryWavePhase by infiniteTransition.animateFloat(
        initialValue = (2f * PI).toFloat(),
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "secondaryWavePhase"
    )
    val pulseFactor by infiniteTransition.animateFloat(
        initialValue = 0.7f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulseFactor"
    )
    val particleProgress by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "particleProgress"
    )

    val cardBrush = Brush.verticalGradient(
        colors = listOf(palette.cardBackground, palette.cardElevated)
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(cardBrush)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = if (isFull) 0.55f * pulseFactor else 0.30f),
                        palette.cardBorder
                    )
                ),
                shape = RoundedCornerShape(28.dp)
            )
            .padding(horizontal = 20.dp, vertical = 18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top status row inside hero card
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = lidGlowColor.copy(alpha = 0.14f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        lidGlowColor.copy(alpha = 0.40f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isLidOpen) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = lidGlowColor,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = when (lidStatus) {
                                LidStatus.OPEN -> "LID OPEN"
                                LidStatus.CLOSED -> "LID CLOSED"
                                LidStatus.UNKNOWN -> "LID IDLE"
                            },
                            color = lidGlowColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(50),
                    color = accentColor.copy(alpha = if (isFull) 0.22f * pulseFactor else 0.14f),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        accentColor.copy(alpha = 0.45f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (isFull) {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(accentColor)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                        }
                        Text(
                            text = when {
                                isFull -> "BIN FULL"
                                clampedLevel >= 70f -> "FILLING FAST"
                                else -> "OPTIMAL"
                            },
                            color = accentColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Main Interactive / Animated Smart Bin Illustration
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(272.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    val centerX = w / 2f

                    // Ambient radial glow behind the smart bin
                    val glowAlpha = if (isFull) 0.28f * pulseFactor else 0.18f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                accentColor.copy(alpha = glowAlpha),
                                Color.Transparent
                            ),
                            center = Offset(centerX, h * 0.58f),
                            radius = h * 0.54f
                        ),
                        radius = h * 0.54f,
                        center = Offset(centerX, h * 0.58f)
                    )

                    // Geometry proportions for Smart Bin body
                    val topWidth = minOf(w * 0.52f, 188.dp.toPx())
                    val bottomWidth = topWidth * 0.80f
                    val binTopY = h * 0.30f
                    val binBottomY = h * 0.91f
                    val binHeight = binBottomY - binTopY

                    val topLeftX = centerX - topWidth / 2f
                    val topRightX = centerX + topWidth / 2f
                    val bottomLeftX = centerX - bottomWidth / 2f
                    val bottomRightX = centerX + bottomWidth / 2f

                    // Subtle ground shadow under the bin base
                    drawOval(
                        color = Color.Black.copy(alpha = if (palette.isDark) 0.42f else 0.14f),
                        topLeft = Offset(bottomLeftX - 10.dp.toPx(), binBottomY - 4.dp.toPx()),
                        size = Size(bottomWidth + 20.dp.toPx(), 14.dp.toPx())
                    )

                    // Outer Bin Body Path (tapered rounded-bottom trapezoid)
                    val cornerRadius = 18.dp.toPx()
                    val binOuterPath = Path().apply {
                        moveTo(topLeftX, binTopY)
                        lineTo(topRightX, binTopY)
                        lineTo(bottomRightX + 4.dp.toPx(), binBottomY - cornerRadius)
                        quadraticTo(
                            bottomRightX, binBottomY,
                            bottomRightX - cornerRadius, binBottomY
                        )
                        lineTo(bottomLeftX + cornerRadius, binBottomY)
                        quadraticTo(
                            bottomLeftX, binBottomY,
                            bottomLeftX - 4.dp.toPx(), binBottomY - cornerRadius
                        )
                        close()
                    }

                    // Fill base glass chamber
                    drawPath(
                        path = binOuterPath,
                        color = palette.binGlassFill
                    )

                    // Inset chamber path for fluid fill clipping
                    val wallInset = 6.dp.toPx()
                    val innerTopLeftX = topLeftX + wallInset
                    val innerTopRightX = topRightX - wallInset
                    val innerBottomLeftX = bottomLeftX + wallInset
                    val innerBottomRightX = bottomRightX - wallInset
                    val innerTopY = binTopY + wallInset
                    val innerBottomY = binBottomY - wallInset
                    val innerHeight = innerBottomY - innerTopY

                    val binInnerPath = Path().apply {
                        moveTo(innerTopLeftX, innerTopY)
                        lineTo(innerTopRightX, innerTopY)
                        lineTo(innerBottomRightX + 2.dp.toPx(), innerBottomY - 12.dp.toPx())
                        quadraticTo(
                            innerBottomRightX, innerBottomY,
                            innerBottomRightX - 12.dp.toPx(), innerBottomY
                        )
                        lineTo(innerBottomLeftX + 12.dp.toPx(), innerBottomY)
                        quadraticTo(
                            innerBottomLeftX, innerBottomY,
                            innerBottomLeftX - 2.dp.toPx(), innerBottomY - 12.dp.toPx()
                        )
                        close()
                    }

                    // Clipped Animated Liquid / Waste Fill Level with Dual Sine Waves
                    clipPath(binInnerPath) {
                        val fillFraction = (animatedLevel / 100f).coerceIn(0f, 1f)
                        if (fillFraction > 0.005f) {
                            val surfaceY = innerBottomY - (innerHeight * fillFraction)
                            val waveAmp = if (fillFraction > 0.97f || fillFraction < 0.03f) {
                                2.dp.toPx()
                            } else {
                                5.5.dp.toPx()
                            }

                            // Back wave (lighter glow crest)
                            val backWavePath = Path().apply {
                                moveTo(innerTopLeftX - 10f, innerBottomY + 10f)
                                lineTo(innerTopLeftX - 10f, surfaceY)
                                val steps = 36
                                val span = (innerTopRightX - innerTopLeftX) + 20f
                                for (i in 0..steps) {
                                    val x = (innerTopLeftX - 10f) + span * (i / steps.toFloat())
                                    val normalizedX = (i / steps.toFloat()) * (2f * PI).toFloat()
                                    val y = surfaceY + sin(normalizedX * 1.4f + secondaryWavePhase) * (waveAmp * 0.75f)
                                    lineTo(x, y)
                                }
                                lineTo(innerTopRightX + 10f, innerBottomY + 10f)
                                close()
                            }
                            drawPath(
                                path = backWavePath,
                                color = accentColor.copy(alpha = 0.34f)
                            )

                            // Front primary gradient fill wave
                            val frontWavePath = Path().apply {
                                moveTo(innerTopLeftX - 10f, innerBottomY + 10f)
                                lineTo(innerTopLeftX - 10f, surfaceY)
                                val steps = 36
                                val span = (innerTopRightX - innerTopLeftX) + 20f
                                for (i in 0..steps) {
                                    val x = (innerTopLeftX - 10f) + span * (i / steps.toFloat())
                                    val normalizedX = (i / steps.toFloat()) * (2f * PI).toFloat()
                                    val y = surfaceY + sin(normalizedX * 1.6f + wavePhase) * waveAmp
                                    lineTo(x, y)
                                }
                                lineTo(innerTopRightX + 10f, innerBottomY + 10f)
                                close()
                            }
                            drawPath(
                                path = frontWavePath,
                                brush = Brush.verticalGradient(
                                    colors = listOf(
                                        accentColor.copy(alpha = 0.92f),
                                        accentColor.copy(alpha = 0.62f)
                                    ),
                                    startY = surfaceY - waveAmp,
                                    endY = innerBottomY
                                )
                            )

                            // Bright glowing meniscus line along front wave top
                            val crestPath = Path().apply {
                                val steps = 36
                                val span = (innerTopRightX - innerTopLeftX) + 20f
                                for (i in 0..steps) {
                                    val x = (innerTopLeftX - 10f) + span * (i / steps.toFloat())
                                    val normalizedX = (i / steps.toFloat()) * (2f * PI).toFloat()
                                    val y = surfaceY + sin(normalizedX * 1.6f + wavePhase) * waveAmp
                                    if (i == 0) moveTo(x, y) else lineTo(x, y)
                                }
                            }
                            drawPath(
                                path = crestPath,
                                color = Color.White.copy(alpha = 0.55f),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )

                            // Subtle rising shimmer particles inside fill chamber
                            val bubbleSeeds = listOf(0.22f, 0.44f, 0.68f, 0.82f)
                            bubbleSeeds.forEachIndexed { index, xFrac ->
                                val phaseShift = (particleProgress + index * 0.27f) % 1f
                                val bx = innerBottomLeftX + (innerBottomRightX - innerBottomLeftX) * xFrac +
                                    sin(phaseShift * 6f + index) * 4.dp.toPx()
                                val travelHeight = (innerBottomY - surfaceY).coerceAtLeast(10f)
                                val by = innerBottomY - (travelHeight * phaseShift)
                                if (by > surfaceY + 6.dp.toPx()) {
                                    drawCircle(
                                        color = Color.White.copy(alpha = (1f - phaseShift) * 0.40f),
                                        radius = (2.2f + (index % 2)).dp.toPx(),
                                        center = Offset(bx, by)
                                    )
                                }
                            }
                        }

                        // Dashed full-threshold line inside chamber (e.g. 90%)
                        val thresholdY = innerBottomY - innerHeight * (fullThresholdPercent / 100f)
                        drawLine(
                            color = palette.coral.copy(alpha = 0.72f),
                            start = Offset(innerTopLeftX + 6.dp.toPx(), thresholdY),
                            end = Offset(innerTopRightX - 6.dp.toPx(), thresholdY),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                        )
                    }

                    // Calibration level ticks on right interior side (25%, 50%, 75%)
                    listOf(0.25f, 0.50f, 0.75f).forEach { fraction ->
                        val tickY = innerBottomY - innerHeight * fraction
                        val slopeT = (tickY - binTopY) / binHeight
                        val rightEdgeAtY = topRightX + (bottomRightX - topRightX) * slopeT
                        drawLine(
                            color = palette.textMuted.copy(alpha = 0.55f),
                            start = Offset(rightEdgeAtY - 16.dp.toPx(), tickY),
                            end = Offset(rightEdgeAtY - 6.dp.toPx(), tickY),
                            strokeWidth = 1.5.dp.toPx(),
                            cap = StrokeCap.Round
                        )
                    }

                    // Glass reflection highlight along left inside edge
                    drawLine(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = if (palette.isDark) 0.22f else 0.55f),
                                Color.White.copy(alpha = 0.03f)
                            ),
                            startY = innerTopY + 8.dp.toPx(),
                            endY = innerBottomY - 18.dp.toPx()
                        ),
                        start = Offset(innerTopLeftX + 10.dp.toPx(), innerTopY + 12.dp.toPx()),
                        end = Offset(innerBottomLeftX + 12.dp.toPx(), innerBottomY - 22.dp.toPx()),
                        strokeWidth = 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )

                    // Outer Bin Shell Outline
                    drawPath(
                        path = binOuterPath,
                        color = palette.binShellStroke,
                        style = Stroke(width = 2.6.dp.toPx(), join = StrokeJoin.Round)
                    )

                    // Reinforced Top Collar / Rim
                    val collarHeight = 11.dp.toPx()
                    drawRoundRect(
                        color = palette.binShellStroke,
                        topLeft = Offset(topLeftX - 7.dp.toPx(), binTopY - 3.dp.toPx()),
                        size = Size(topWidth + 14.dp.toPx(), collarHeight),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
                    )

                    // Ultrasonic sensor wave arcs radiating when LID IS OPEN
                    if (isLidOpen) {
                        val sensorOrigin = Offset(centerX, binTopY - 24.dp.toPx())
                        for (ring in 0..2) {
                            val progress = ((particleProgress * 1.8f + ring * 0.33f) % 1f)
                            val arcRadius = (18f + progress * 34f).dp.toPx()
                            drawArc(
                                color = palette.cyan.copy(alpha = (1f - progress) * 0.55f),
                                startAngle = 215f,
                                sweepAngle = 110f,
                                useCenter = false,
                                topLeft = Offset(
                                    sensorOrigin.x - arcRadius,
                                    sensorOrigin.y - arcRadius
                                ),
                                size = Size(arcRadius * 2f, arcRadius * 2f),
                                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }

                    // Hinged Animated Motorized Lid (pivots cleanly at top-left hinge pin)
                    val hingePivot = Offset(topLeftX - 4.dp.toPx(), binTopY - 5.dp.toPx())
                    rotate(degrees = lidAngle, pivot = hingePivot) {
                        val lidLeft = topLeftX - 10.dp.toPx()
                        val lidWidth = topWidth + 20.dp.toPx()
                        val lidThickness = 15.dp.toPx()
                        val lidTop = binTopY - lidThickness - 3.dp.toPx()

                        // Lid main dome/cap
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    if (palette.isDark) Color(0xFF283C57) else Color(0xFF64748B),
                                    if (palette.isDark) Color(0xFF1A293D) else Color(0xFF475569)
                                )
                            ),
                            topLeft = Offset(lidLeft, lidTop),
                            size = Size(lidWidth, lidThickness),
                            cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx())
                        )
                        drawRoundRect(
                            color = palette.binShellStroke,
                            topLeft = Offset(lidLeft, lidTop),
                            size = Size(lidWidth, lidThickness),
                            cornerRadius = CornerRadius(9.dp.toPx(), 9.dp.toPx()),
                            style = Stroke(width = 1.6.dp.toPx())
                        )

                        // Top handle / sensor housing module
                        val handleW = 54.dp.toPx()
                        val handleH = 8.dp.toPx()
                        drawRoundRect(
                            color = if (palette.isDark) Color(0xFF334B6B) else Color(0xFF334155),
                            topLeft = Offset(centerX - handleW / 2f, lidTop - handleH + 2.dp.toPx()),
                            size = Size(handleW, handleH),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx())
                        )

                        // Glowing LED indicator strip along front/center of lid
                        val ledWidth = lidWidth * 0.42f
                        drawRoundRect(
                            color = lidGlowColor,
                            topLeft = Offset(centerX - ledWidth / 2f, lidTop + lidThickness * 0.45f),
                            size = Size(ledWidth, 3.5.dp.toPx()),
                            cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                        )
                    }

                    // Hinge pin circle on left collar
                    drawCircle(
                        color = lidGlowColor,
                        radius = 4.5.dp.toPx(),
                        center = hingePivot
                    )
                    drawCircle(
                        color = palette.cardBackground,
                        radius = 2.dp.toPx(),
                        center = hingePivot
                    )
                }

                // Crisp high-contrast percentage readout centered inside the lower-middle bin area
                Column(
                    modifier = Modifier
                        .padding(top = 72.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(
                            if (palette.isDark) Color(0xCC09121E) else Color(0xDDFFFFFF)
                        )
                        .border(
                            width = 1.dp,
                            color = accentColor.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(18.dp)
                        )
                        .padding(horizontal = 18.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${animatedLevel.roundToInt()}%",
                        color = palette.textPrimary,
                        fontSize = 34.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1).sp
                    )
                    Text(
                        text = "FILL LEVEL",
                        color = palette.textSecondary,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 1.2.sp
                    )
                }
            }

            // Bottom telemetry footer inside hero card
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Sensors,
                        contentDescription = null,
                        tint = palette.textSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Free Space: ${(100 - clampedLevel.roundToInt()).coerceAtLeast(0)}%",
                        color = palette.textSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }

                Text(
                    text = "Alert ≥ $fullThresholdPercent%",
                    color = if (isFull) palette.coral else palette.textMuted,
                    fontSize = 12.sp,
                    fontWeight = if (isFull) FontWeight.Bold else FontWeight.Medium
                )
            }
        }
    }
}
