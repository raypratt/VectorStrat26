package com.example.vectorstrat26.ui.heatmap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.sp
import com.example.vectorstrat26.R
import com.example.vectorstrat26.data.model.HeatmapLayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Renders the field image with heat-gradient zone overlays.
 *
 * @param zoneCounts  Map from layer → (zoneLabel → count). Pre-filtered by phase/scope/teams.
 * @param activeLayers  Which layers to draw.
 * @param isRedAlliance  True when the selected teams are Red alliance (affects zone positions).
 */
@Composable
fun HeatmapCanvas(
    zoneCounts: Map<HeatmapLayer, Map<String, Int>>,
    activeLayers: Set<HeatmapLayer>,
    isRedAlliance: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier) {
        Image(
            painter = painterResource(R.drawable.field_2026_cropped),
            contentDescription = "Field",
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.FillBounds  // container is already correct aspect ratio
        )

        Canvas(modifier = Modifier.matchParentSize()) {
            // Always draw zone outlines as spatial reference
            drawAllZoneOutlines(isRedAlliance)

            // Draw load zones first (widest, should be under shoot)
            if (HeatmapLayer.LOAD in activeLayers) {
                val counts = zoneCounts[HeatmapLayer.LOAD] ?: emptyMap()
                val max = counts.values.maxOrNull()?.toFloat() ?: 1f
                getLoadZones(isRedAlliance).forEach { zone ->
                    val count = counts[zone.label] ?: 0
                    if (count > 0) drawRectZone(zone, heatColor(count / max))
                }
            }

            // Ferry zones on top of load
            if (HeatmapLayer.FERRY in activeLayers) {
                val counts = zoneCounts[HeatmapLayer.FERRY] ?: emptyMap()
                val max = counts.values.maxOrNull()?.toFloat() ?: 1f
                getFerryZones(isRedAlliance).forEach { zone ->
                    val count = counts[zone.label] ?: 0
                    if (count > 0) drawRectZone(zone, heatColor(count / max))
                }
            }

            // Shoot zones on top (most precise, most strategically important)
            if (HeatmapLayer.SHOOT in activeLayers) {
                val counts = zoneCounts[HeatmapLayer.SHOOT] ?: emptyMap()
                val max = counts.values.maxOrNull()?.toFloat() ?: 1f
                getShootZones(isRedAlliance).forEach { zone ->
                    val count = counts[zone.label] ?: 0
                    if (count > 0) drawHeatZone(zone, heatColor(count / max))
                }
            }

        }
    }
}

// ---------------------------------------------------------------------------
// Heat color: green (low) → yellow (mid) → red (high), alpha scales with intensity
// ---------------------------------------------------------------------------

private fun heatColor(intensity: Float): Color {
    val r: Float
    val g: Float
    if (intensity < 0.5f) {
        val t = intensity * 2f
        r = t
        g = 1f
    } else {
        val t = (intensity - 0.5f) * 2f
        r = 1f
        g = 1f - t
    }
    val alpha = 0.20f + intensity * 0.60f  // 0.20 at min → 0.80 at max
    return Color(red = r, green = g, blue = 0f, alpha = alpha)
}

// ---------------------------------------------------------------------------
// Zone drawing dispatchers
// ---------------------------------------------------------------------------

private fun DrawScope.drawHeatZone(zone: HeatZone, color: Color) {
    when (zone) {
        is HalfCircleHeatZone -> drawHalfCircle(zone, color)
        is AnnularHeatZone    -> drawAnnular(zone, color)
        is RectArcHeatZone    -> drawRectArc(zone, color)
        is RectHeatZone       -> drawRectZone(zone, color)
    }
}

private fun DrawScope.drawRectZone(zone: RectHeatZone, color: Color) {
    drawRect(
        color = color,
        topLeft = Offset(zone.left * size.width, zone.top * size.height),
        size = Size(
            (zone.right - zone.left) * size.width,
            (zone.bottom - zone.top) * size.height
        )
    )
}

// ---------------------------------------------------------------------------
// Arc/sector zone drawing (ported from VectorScout26 ShootLocationSelector)
// ---------------------------------------------------------------------------

private fun DrawScope.drawHalfCircle(zone: HalfCircleHeatZone, color: Color) {
    val cx = zone.centerX * size.width
    val cy = zone.centerY * size.height
    val rx = zone.radiusX * size.width
    val ry = zone.radiusY * size.height

    val path = Path().apply {
        moveTo(cx, cy)
        arcTo(
            rect = Rect(cx - rx, cy - ry, cx + rx, cy + ry),
            startAngleDegrees = zone.startAngle,
            sweepAngleDegrees = zone.sweepAngle,
            forceMoveTo = false
        )
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawAnnular(zone: AnnularHeatZone, color: Color) {
    val cx = zone.centerX * size.width
    val cy = zone.centerY * size.height
    val innerRx = zone.innerRadiusX * size.width
    val innerRy = zone.innerRadiusY * size.height
    val outerRx = zone.outerRadiusX * size.width
    val outerRy = zone.outerRadiusY * size.height

    val startRad = zone.startAngle * PI.toFloat() / 180f
    val outerStartX = cx + outerRx * cos(startRad)
    val outerStartY = cy + outerRy * sin(startRad)

    val endAngle = zone.startAngle + zone.sweepAngle
    val endRad = endAngle * PI.toFloat() / 180f
    val innerEndX = cx + innerRx * cos(endRad)
    val innerEndY = cy + innerRy * sin(endRad)

    val path = Path().apply {
        moveTo(outerStartX, outerStartY)
        arcTo(
            rect = Rect(cx - outerRx, cy - outerRy, cx + outerRx, cy + outerRy),
            startAngleDegrees = zone.startAngle,
            sweepAngleDegrees = zone.sweepAngle,
            forceMoveTo = false
        )
        lineTo(innerEndX, innerEndY)
        arcTo(
            rect = Rect(cx - innerRx, cy - innerRy, cx + innerRx, cy + innerRy),
            startAngleDegrees = endAngle,
            sweepAngleDegrees = -zone.sweepAngle,
            forceMoveTo = false
        )
        close()
    }
    drawPath(path, color)
}

private fun DrawScope.drawRectArc(zone: RectArcHeatZone, color: Color) {
    val cx = zone.centerX * size.width
    val cy = zone.centerY * size.height
    val innerRx = zone.innerRadiusX * size.width
    val innerRy = zone.innerRadiusY * size.height

    val tl = Offset(zone.topLeft.x * size.width,     zone.topLeft.y * size.height)
    val tr = Offset(zone.topRight.x * size.width,    zone.topRight.y * size.height)
    val br = Offset(zone.bottomRight.x * size.width, zone.bottomRight.y * size.height)
    val bl = Offset(zone.bottomLeft.x * size.width,  zone.bottomLeft.y * size.height)

    val path = Path().apply {
        moveTo(tl.x, tl.y)
        lineTo(tr.x, tr.y)
        lineTo(br.x, br.y)
        lineTo(bl.x, bl.y)
        val endAngle = zone.startAngle + zone.sweepAngle
        arcTo(
            rect = Rect(cx - innerRx, cy - innerRy, cx + innerRx, cy + innerRy),
            startAngleDegrees = endAngle,
            sweepAngleDegrees = -zone.sweepAngle,
            forceMoveTo = false
        )
        close()
    }
    drawPath(path, color)
}

// ---------------------------------------------------------------------------
// Always-visible outlines + labels for every zone (spatial reference)
// ---------------------------------------------------------------------------

private fun DrawScope.drawAllZoneOutlines(isRedAlliance: Boolean) {
    val outline = Color.White.copy(alpha = 0.55f)
    val sw = 1.5f

    // Load zone outlines
    getLoadZones(isRedAlliance).forEach { zone ->
        drawRect(
            color = outline,
            topLeft = Offset(zone.left * size.width, zone.top * size.height),
            size = Size((zone.right - zone.left) * size.width, (zone.bottom - zone.top) * size.height),
            style = Stroke(width = sw)
        )
        drawZoneLabel(
            zone.label,
            (zone.left + zone.right) / 2f * size.width,
            (zone.top + zone.bottom) / 2f * size.height
        )
    }

    // Shoot zone outlines
    getShootZones(isRedAlliance).forEach { zone ->
        when (zone) {
            is HalfCircleHeatZone -> {
                val cx = zone.centerX * size.width
                val cy = zone.centerY * size.height
                val rx = zone.radiusX * size.width
                val ry = zone.radiusY * size.height
                val path = Path().apply {
                    moveTo(cx, cy)
                    arcTo(Rect(cx - rx, cy - ry, cx + rx, cy + ry), zone.startAngle, zone.sweepAngle, false)
                    close()
                }
                drawPath(path, outline, style = Stroke(width = sw))
                drawZoneLabel(zone.label, cx, cy)
            }
            is AnnularHeatZone -> {
                val cx = zone.centerX * size.width
                val cy = zone.centerY * size.height
                val innerRx = zone.innerRadiusX * size.width
                val innerRy = zone.innerRadiusY * size.height
                val outerRx = zone.outerRadiusX * size.width
                val outerRy = zone.outerRadiusY * size.height
                val startRad = zone.startAngle * PI.toFloat() / 180f
                val endAngle = zone.startAngle + zone.sweepAngle
                val endRad = endAngle * PI.toFloat() / 180f
                val path = Path().apply {
                    moveTo(cx + outerRx * cos(startRad), cy + outerRy * sin(startRad))
                    arcTo(Rect(cx - outerRx, cy - outerRy, cx + outerRx, cy + outerRy), zone.startAngle, zone.sweepAngle, false)
                    lineTo(cx + innerRx * cos(endRad), cy + innerRy * sin(endRad))
                    arcTo(Rect(cx - innerRx, cy - innerRy, cx + innerRx, cy + innerRy), endAngle, -zone.sweepAngle, false)
                    close()
                }
                drawPath(path, outline, style = Stroke(width = sw))
                val midAngleRad = (zone.startAngle + zone.sweepAngle / 2f) * PI.toFloat() / 180f
                val midRx = (innerRx + outerRx) / 2f
                val midRy = (innerRy + outerRy) / 2f
                drawZoneLabel(zone.label, cx + midRx * cos(midAngleRad), cy + midRy * sin(midAngleRad))
            }
            is RectArcHeatZone -> {
                val cx = zone.centerX * size.width
                val cy = zone.centerY * size.height
                val innerRx = zone.innerRadiusX * size.width
                val innerRy = zone.innerRadiusY * size.height
                val tl = Offset(zone.topLeft.x * size.width, zone.topLeft.y * size.height)
                val tr = Offset(zone.topRight.x * size.width, zone.topRight.y * size.height)
                val br = Offset(zone.bottomRight.x * size.width, zone.bottomRight.y * size.height)
                val bl = Offset(zone.bottomLeft.x * size.width, zone.bottomLeft.y * size.height)
                val endAngle = zone.startAngle + zone.sweepAngle
                val path = Path().apply {
                    moveTo(tl.x, tl.y)
                    lineTo(tr.x, tr.y)
                    lineTo(br.x, br.y)
                    lineTo(bl.x, bl.y)
                    arcTo(Rect(cx - innerRx, cy - innerRy, cx + innerRx, cy + innerRy), endAngle, -zone.sweepAngle, false)
                    close()
                }
                drawPath(path, outline, style = Stroke(width = sw))
                drawZoneLabel(zone.label, (tl.x + tr.x + br.x + bl.x) / 4f, (tl.y + tr.y + br.y + bl.y) / 4f)
            }
            is RectHeatZone -> { /* covered by load zones above */ }
        }
    }
}

private fun DrawScope.drawZoneLabel(label: String, x: Float, y: Float) {
    drawIntoCanvas { canvas ->
        val paint = android.graphics.Paint().apply {
            color = android.graphics.Color.WHITE
            textSize = 11.sp.toPx()
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
            setShadowLayer(3f, 0f, 0f, android.graphics.Color.BLACK)
        }
        canvas.nativeCanvas.drawText(label, x, y + paint.textSize / 3f, paint)
    }
}
